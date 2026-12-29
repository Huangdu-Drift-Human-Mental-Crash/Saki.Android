package org.hdhmc.saki.presentation.serverconfig

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.ConnectionFailure
import org.hdhmc.saki.domain.model.ConnectionTestRequest
import org.hdhmc.saki.domain.model.ConnectionTestResult
import org.hdhmc.saki.domain.model.ConnectionTransport
import org.hdhmc.saki.domain.model.DEFAULT_SUBSONIC_API_VERSION
import org.hdhmc.saki.domain.model.DEFAULT_SUBSONIC_CLIENT
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.ServerEndpoint
import org.hdhmc.saki.domain.repository.ServerConfigRepository
import org.hdhmc.saki.domain.repository.ServerConnectionTester
import org.hdhmc.saki.presentation.UiText
import org.hdhmc.saki.presentation.localizedOr
import org.hdhmc.saki.presentation.serverFeedbackOr
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@HiltViewModel
class ServerConfigViewModel @Inject constructor(
    private val serverConfigRepository: ServerConfigRepository,
    private val serverConnectionTester: ServerConnectionTester,
) : ViewModel() {
    private val editorState = MutableStateFlow<ServerEditorState?>(null)
    private val isSaving = MutableStateFlow(false)
    private val snackbarMessages = MutableSharedFlow<UiText>(extraBufferCapacity = 1)
    private val firstServerSaved = Channel<Unit>(Channel.CONFLATED)
    private var nextEditorId = 0L
    private var nextEditorSessionId = 0L
    private var editorLoadJob: Job? = null
    private var originalDraft: ServerEditorState? = null
    private val testJobs = mutableMapOf<Long, Job>()

    val messages = snackbarMessages.asSharedFlow()
    val setupCompleted = firstServerSaved.receiveAsFlow()

    val uiState: StateFlow<ServerConfigUiState> = combine(
        serverConfigRepository.observeServerConfigs(),
        editorState,
        isSaving,
    ) { servers, editor, saving ->
        ServerConfigUiState(
            servers = servers,
            serversLoaded = true,
            editor = editor,
            isDirty = editor != null && originalDraft?.let(editor::hasChangesFrom) == true,
            isSaving = saving,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0),
        initialValue = ServerConfigUiState(),
    )

    suspend fun openManager() {
        val state = uiState.first { it.serversLoaded }
        if (state.servers.isEmpty() && editorState.value == null) startAddingServer()
    }

    fun startAddingServer() {
        editorLoadJob?.cancel()
        replaceEditor(ServerEditorState(endpoints = listOf(newEndpoint())))
    }

    fun editServer(serverId: Long) {
        editorLoadJob?.cancel()
        editorLoadJob = viewModelScope.launch {
            val server = serverConfigRepository.getServerConfig(serverId) ?: return@launch
            replaceEditor(server.toEditorState())
        }
    }

    fun dismissEditor() {
        if (isSaving.value) return
        editorLoadJob?.cancel()
        replaceEditor(null)
    }

    private fun replaceEditor(draft: ServerEditorState?) {
        cancelAllTests()
        val editor = draft?.copy(editorSessionId = ++nextEditorSessionId)
        originalDraft = editor
        editorState.value = editor
    }

    private fun cancelAllTests() {
        testJobs.values.toList().forEach { it.cancel() }
        testJobs.clear()
    }

    fun updateServerName(name: String) {
        editDraft(ServerField.Name) { copy(name = name) }
    }

    fun updateUsername(username: String) {
        editDraft(ServerField.Username, resetTests = true) { copy(username = username) }
    }

    fun updatePassword(password: String) {
        editDraft(ServerField.Password, resetTests = true) { copy(password = password) }
    }

    fun updateClientName(clientName: String) {
        editDraft(resetTests = true) { copy(clientName = clientName) }
    }

    fun updateApiVersion(apiVersion: String) {
        editDraft(resetTests = true) { copy(apiVersion = apiVersion) }
    }

    fun addEndpoint() {
        editDraft { copy(endpoints = endpoints + newEndpoint()) }
    }

    fun removeEndpoint(editorId: Long) {
        if (isSaving.value) return
        testJobs.remove(editorId)?.cancel()
        editDraft(ServerField.Url(editorId)) {
            val remaining = endpoints.filterNot { it.editorId == editorId }
            copy(endpoints = remaining.ifEmpty { listOf(newEndpoint()) })
        }
    }

    fun moveEndpoint(editorId: Long, offset: Int) {
        editDraft { moveEndpointBy(editorId, offset) }
    }

    fun updateEndpointLabel(editorId: Long, label: String) {
        editDraft {
            updateEndpoint(editorId) { copy(label = label) }
        }
    }

    fun updateEndpointUrl(editorId: Long, baseUrl: String) {
        editDraft(ServerField.Url(editorId)) {
            updateEndpoint(editorId) {
                if (this.baseUrl == baseUrl) return@updateEndpoint this
                testJobs.remove(editorId)?.cancel()
                copy(baseUrl = baseUrl, testState = EndpointConnectionState.Idle)
            }
        }
    }

    fun testEndpoint(editorId: Long) {
        if (isSaving.value) return
        val current = editorState.value ?: return
        val endpoint = current.endpoints.firstOrNull { it.editorId == editorId } ?: return
        testJobs.remove(editorId)?.cancel()
        val errors = validateDraft(current, testEndpointId = editorId)
        if (errors.isNotEmpty()) {
            editorState.value = current.withErrors(errors)
            return
        }

        val pending = EndpointConnectionState.Testing()
        editorState.value = current.updateEndpoint(editorId) { copy(testState = pending) }
        val request = ConnectionTestRequest(
            endpointUrl = endpoint.baseUrl.trim(),
            username = current.username.trim(),
            password = current.password,
            clientName = current.normalizedClientName,
            apiVersion = current.normalizedApiVersion,
        )
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                val result = serverConnectionTester.testConnection(request)
                val latest = editorState.value ?: return@launch
                if (latest.endpoints.firstOrNull { it.editorId == editorId }?.testState !== pending) return@launch
                val state = when (result) {
                    is ConnectionTestResult.Success -> {
                        snackbarMessages.tryEmit(UiText.resource(R.string.server_config_connected_to, result.endpointUrl))
                        EndpointConnectionState.Success(result.serverVersion, result.latencyMs)
                    }
                    is ConnectionTestResult.Failure -> EndpointConnectionState.Failure(result.toUiText())
                }
                editorState.value = latest.updateEndpoint(editorId) { copy(testState = state) }
            } finally {
                if (testJobs[editorId] === coroutineContext.job) testJobs.remove(editorId)
            }
        }
        testJobs[editorId] = job
        job.start()
    }

    fun saveServer() {
        if (isSaving.value) return
        val current = editorState.value ?: return
        val errors = validateDraft(current)
        if (errors.isNotEmpty()) {
            editorState.value = current.withErrors(errors)
            return
        }

        val firstServer = current.serverId == 0L && uiState.value.serversLoaded && uiState.value.servers.isEmpty()
        isSaving.value = true
        viewModelScope.launch {
            try {
                serverConfigRepository.saveServerConfig(current.toDomain())
                replaceEditor(null)
                when {
                    firstServer -> firstServerSaved.send(Unit)
                    current.serverId == 0L -> snackbarMessages.emit(UiText.resource(R.string.server_config_server_saved))
                    else -> snackbarMessages.emit(UiText.resource(R.string.server_config_server_updated))
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                val error = exception.localizedOr(R.string.server_config_error_save)
                editorState.update { it?.withErrors(mapOf(ServerField.Form to error)) }
            } finally {
                isSaving.value = false
            }
        }
    }

    fun deleteServer(serverId: Long) {
        viewModelScope.launch {
            try {
                serverConfigRepository.deleteServerConfig(serverId)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                snackbarMessages.emit(exception.localizedOr(R.string.server_config_error_delete))
                return@launch
            }
            if (editorState.value?.serverId == serverId) {
                replaceEditor(null)
            }
            snackbarMessages.emit(UiText.resource(R.string.server_config_server_removed))
        }
    }

    private fun editDraft(
        field: ServerField = ServerField.Form,
        resetTests: Boolean = false,
        transform: ServerEditorState.() -> ServerEditorState,
    ) {
        if (isSaving.value) return
        val current = editorState.value ?: return
        val edited = current.transform()
        if (current == edited) return
        if (resetTests) cancelAllTests()
        editorState.value = edited.copy(
            endpoints = if (resetTests) edited.endpoints.resetConnectionStates() else edited.endpoints,
            errors = edited.errors - field - ServerField.Form,
        )
    }

    private fun newEndpoint(): ServerEndpointEditorState {
        nextEditorId += 1
        return ServerEndpointEditorState(
            editorId = nextEditorId,
        )
    }

    private fun ServerConfig.toEditorState(): ServerEditorState {
        return ServerEditorState(
            serverId = id,
            name = name,
            username = username,
            password = password,
            clientName = clientName,
            apiVersion = apiVersion,
            endpoints = endpoints.map { endpoint ->
                nextEditorId += 1
                ServerEndpointEditorState(
                    editorId = nextEditorId,
                    persistedId = endpoint.id,
                    label = endpoint.label,
                    baseUrl = endpoint.baseUrl,
                )
            },
        )
    }

    private fun ServerEditorState.toDomain(): ServerConfig {
        return ServerConfig(
            id = serverId,
            name = name.trim(),
            username = username.trim(),
            password = password,
            clientName = normalizedClientName,
            apiVersion = normalizedApiVersion,
            endpoints = endpoints.mapIndexed { index, endpoint -> endpoint.toDomain(index) },
        )
    }
}

internal fun ConnectionTestResult.Failure.toUiText(): UiText {
    val message = when (reason) {
        ConnectionFailure.INVALID_URL -> UiText.resource(R.string.connection_invalid_url)
        ConnectionFailure.NO_PERMISSION -> UiText.resource(R.string.connection_no_permission)
        ConnectionFailure.HTTP -> UiText.resource(R.string.connection_http, address, httpStatus ?: 0)
        ConnectionFailure.EMPTY_RESPONSE -> UiText.resource(R.string.connection_empty_response)
        ConnectionFailure.INVALID_RESPONSE -> UiText.resource(R.string.connection_invalid_response)
        ConnectionFailure.REJECTED -> serverMessage.serverFeedbackOr(R.string.connection_rejected)
        ConnectionFailure.DNS -> UiText.resource(R.string.connection_dns, address)
        ConnectionFailure.REFUSED -> UiText.resource(R.string.connection_refused, address)
        ConnectionFailure.TIMEOUT -> UiText.resource(R.string.connection_timeout, address)
        ConnectionFailure.TLS -> UiText.resource(R.string.connection_tls, address)
        ConnectionFailure.IO -> UiText.resource(R.string.connection_io, address)
    }
    val network = diagnostics ?: return message
    return UiText.Joined(buildList {
        add(message)
        if (network.resolvedAddresses.isNotEmpty()) {
            add(UiText.resource(R.string.connection_addresses, network.resolvedAddresses.joinToString()))
        }
        if (!network.active) add(UiText.resource(R.string.connection_no_network))
        if (network.transports.isNotEmpty()) {
            val transports = network.transports.map { transport ->
                when (transport) {
                    ConnectionTransport.WIFI -> UiText.resource(R.string.settings_wifi)
                    ConnectionTransport.CELLULAR -> UiText.resource(R.string.settings_mobile)
                    ConnectionTransport.VPN -> UiText.dynamic("VPN")
                    ConnectionTransport.ETHERNET -> UiText.resource(R.string.connection_ethernet)
                }
            }
            add(UiText.resource(R.string.connection_transports, UiText.Joined(transports, ", ")))
        }
        if (network.validated) add(UiText.resource(R.string.connection_validated))
        if (network.dnsServers.isNotEmpty()) {
            add(UiText.resource(R.string.connection_dns_servers, network.dnsServers.joinToString()))
        }
    })
}

data class ServerConfigUiState(
    val servers: List<ServerConfig> = emptyList(),
    val serversLoaded: Boolean = false,
    val editor: ServerEditorState? = null,
    val isDirty: Boolean = false,
    val isSaving: Boolean = false,
)

sealed interface ServerField {
    data object Form : ServerField
    data object Name : ServerField
    data object Username : ServerField
    data object Password : ServerField
    data class Url(val editorId: Long) : ServerField
}

data class ServerEditorState(
    val serverId: Long = 0,
    val name: String = "",
    val username: String = "",
    val password: String = "",
    val clientName: String = DEFAULT_SUBSONIC_CLIENT,
    val apiVersion: String = DEFAULT_SUBSONIC_API_VERSION,
    val endpoints: List<ServerEndpointEditorState> = emptyList(),
    val errors: Map<ServerField, UiText> = emptyMap(),
    val validationAttempt: Int = 0,
    val editorSessionId: Long = 0,
)

private fun ServerEditorState.withErrors(errors: Map<ServerField, UiText>) =
    copy(errors = errors, validationAttempt = validationAttempt + 1)

internal fun validateDraft(
    draft: ServerEditorState,
    testEndpointId: Long? = null,
): Map<ServerField, UiText> = buildMap {
    val saving = testEndpointId == null
    if (saving && draft.name.isBlank()) put(ServerField.Name, UiText.resource(R.string.server_config_error_enter_name))
    if (draft.username.isBlank()) {
        val error = if (saving) R.string.server_config_error_enter_username else R.string.server_config_error_test_username
        put(ServerField.Username, UiText.resource(error))
    }
    if (draft.password.isBlank()) {
        val error = if (saving) R.string.server_config_error_enter_password else R.string.server_config_error_test_password
        put(ServerField.Password, UiText.resource(error))
    }
    if (draft.endpoints.isEmpty()) put(ServerField.Form, UiText.resource(R.string.server_config_error_add_endpoint))
    for (endpoint in draft.endpoints) {
        if (!saving && endpoint.editorId != testEndpointId) continue
        val field = ServerField.Url(endpoint.editorId)
        val url = endpoint.baseUrl.trim()
        if (url.isBlank()) {
            val error = if (saving) {
                R.string.server_config_error_endpoint_url
            } else {
                R.string.server_config_error_test_endpoint_url
            }
            put(field, UiText.resource(error))
        } else if (!url.hasHttpHost()) {
            put(field, UiText.resource(R.string.connection_invalid_url))
        }
    }
}

private fun String.hasHttpHost(): Boolean {
    val parsed = toHttpUrlOrNull() ?: return false
    val prefix = "${parsed.scheme}://"
    if (parsed.host.isBlank() || !startsWith(prefix, ignoreCase = true)) return false
    return when (getOrNull(prefix.length)) {
        null, '/', '\\' -> false
        else -> true
    }
}

private val ServerEditorState.normalizedClientName get() = clientName.trim().ifBlank { DEFAULT_SUBSONIC_CLIENT }
private val ServerEditorState.normalizedApiVersion get() = apiVersion.trim().ifBlank { DEFAULT_SUBSONIC_API_VERSION }

private fun ServerEndpointEditorState.toDomain(index: Int) = ServerEndpoint(
    id = persistedId,
    label = label.trim(),
    baseUrl = baseUrl.trim().trimEnd('/'),
    order = index,
)

internal fun ServerEditorState.hasChangesFrom(original: ServerEditorState): Boolean {
    if (name.trim() != original.name.trim() || username.trim() != original.username.trim() ||
        password != original.password || normalizedClientName != original.normalizedClientName ||
        normalizedApiVersion != original.normalizedApiVersion || endpoints.size != original.endpoints.size
    ) return true
    return endpoints.indices.any { index ->
        original.endpoints[index].toDomain(index) != endpoints[index].toDomain(index)
    }
}

internal fun ServerEditorState.moveEndpointBy(editorId: Long, offset: Int): ServerEditorState {
    val from = endpoints.indexOfFirst { it.editorId == editorId }
    val to = from + offset
    if (from < 0 || to !in endpoints.indices) return this
    return copy(endpoints = endpoints.toMutableList().apply { add(to, removeAt(from)) })
}

private fun ServerEditorState.updateEndpoint(
    editorId: Long,
    transform: ServerEndpointEditorState.() -> ServerEndpointEditorState,
) = copy(endpoints = endpoints.map { if (it.editorId == editorId) it.transform() else it })

data class ServerEndpointEditorState(
    val editorId: Long,
    val persistedId: Long = 0,
    val label: String = "",
    val baseUrl: String = "",
    val testState: EndpointConnectionState = EndpointConnectionState.Idle,
)

internal fun ServerEndpointEditorState.canRestoreAutomaticLabel(index: Int): Boolean =
    persistedId > 0 && label == "Endpoint ${index + 1}"

sealed interface EndpointConnectionState {
    data object Idle : EndpointConnectionState

    class Testing : EndpointConnectionState

    data class Success(
        val serverVersion: String?,
        val latencyMs: Long,
    ) : EndpointConnectionState

    data class Failure(
        val message: UiText,
    ) : EndpointConnectionState {
        val summary = (message as? UiText.Joined)?.parts?.firstOrNull() ?: message
        val diagnostics = (message as? UiText.Joined)?.parts?.drop(1)?.takeIf { it.isNotEmpty() }
            ?.let { UiText.Joined(it, "\n") }
    }
}

private fun List<ServerEndpointEditorState>.resetConnectionStates(): List<ServerEndpointEditorState> {
    return map { endpoint ->
        endpoint.copy(testState = EndpointConnectionState.Idle)
    }
}
