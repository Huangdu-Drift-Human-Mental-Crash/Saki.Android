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
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class ServerConfigViewModel @Inject constructor(
    private val serverConfigRepository: ServerConfigRepository,
    private val serverConnectionTester: ServerConnectionTester,
) : ViewModel() {
    private val editorState = MutableStateFlow<ServerEditorState?>(null)
    private val isSaving = MutableStateFlow(false)
    private val snackbarMessages = MutableSharedFlow<UiText>(extraBufferCapacity = 1)
    private var nextEditorId = 0L
    private var editorLoadJob: Job? = null

    val messages = snackbarMessages.asSharedFlow()

    val uiState: StateFlow<ServerConfigUiState> = combine(
        serverConfigRepository.observeServerConfigs(),
        editorState,
        isSaving,
    ) { servers, editor, saving ->
        ServerConfigUiState(
            servers = servers,
            editor = editor,
            isSaving = saving,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ServerConfigUiState(),
    )

    fun startAddingServer() {
        editorLoadJob?.cancel()
        editorState.value = ServerEditorState(
            endpoints = listOf(newEndpoint()),
        )
    }

    fun editServer(serverId: Long) {
        editorLoadJob?.cancel()
        editorLoadJob = viewModelScope.launch {
            val server = serverConfigRepository.getServerConfig(serverId) ?: return@launch
            editorState.value = server.toEditorState()
        }
    }

    fun dismissEditor() {
        editorLoadJob?.cancel()
        editorState.value = null
    }

    fun updateServerName(name: String) {
        updateEditor { copy(name = name, formError = null) }
    }

    fun updateUsername(username: String) {
        updateEditor {
            copy(
                username = username,
                endpoints = endpoints.resetConnectionStates(),
                formError = null,
            )
        }
    }

    fun updatePassword(password: String) {
        updateEditor {
            copy(
                password = password,
                endpoints = endpoints.resetConnectionStates(),
                formError = null,
            )
        }
    }

    fun updateClientName(clientName: String) {
        updateEditor {
            copy(
                clientName = clientName,
                endpoints = endpoints.resetConnectionStates(),
                formError = null,
            )
        }
    }

    fun updateApiVersion(apiVersion: String) {
        updateEditor {
            copy(
                apiVersion = apiVersion,
                endpoints = endpoints.resetConnectionStates(),
                formError = null,
            )
        }
    }

    fun addEndpoint() {
        updateEditor {
            copy(
                endpoints = endpoints + newEndpoint(),
                formError = null,
            )
        }
    }

    fun removeEndpoint(editorId: Long) {
        updateEditor {
            val remaining = endpoints.filterNot { it.editorId == editorId }
            copy(
                endpoints = remaining.ifEmpty { listOf(newEndpoint()) },
                formError = null,
            )
        }
    }

    fun updateEndpointLabel(editorId: Long, label: String) {
        updateEditor {
            copy(
                endpoints = endpoints.map { endpoint ->
                    if (endpoint.editorId == editorId) {
                        endpoint.copy(
                            label = label,
                            testState = EndpointConnectionState.Idle,
                        )
                    } else {
                        endpoint
                    }
                },
                formError = null,
            )
        }
    }

    fun updateEndpointUrl(editorId: Long, baseUrl: String) {
        updateEditor {
            copy(
                endpoints = endpoints.map { endpoint ->
                    if (endpoint.editorId == editorId) {
                        endpoint.copy(
                            baseUrl = baseUrl,
                            testState = EndpointConnectionState.Idle,
                        )
                    } else {
                        endpoint
                    }
                },
                formError = null,
            )
        }
    }

    fun testEndpoint(editorId: Long) {
        val current = editorState.value ?: return
        val endpoint = current.endpoints.firstOrNull { it.editorId == editorId } ?: return
        val validationError = validateForConnectionTest(current, endpoint)
        if (validationError != null) {
            updateEndpointState(editorId) {
                copy(testState = EndpointConnectionState.Failure(validationError))
            }
            return
        }

        val pending = EndpointConnectionState.Testing()
        updateEndpointState(editorId) { copy(testState = pending) }

        viewModelScope.launch {
            val result = serverConnectionTester.testConnection(
                ConnectionTestRequest(
                    endpointUrl = endpoint.baseUrl,
                    username = current.username.trim(),
                    password = current.password,
                    clientName = current.clientName.ifBlank { DEFAULT_SUBSONIC_CLIENT },
                    apiVersion = current.apiVersion.ifBlank { DEFAULT_SUBSONIC_API_VERSION },
                ),
            )

            val latest = editorState.value?.endpoints?.firstOrNull { it.editorId == editorId }
            if (latest?.testState !== pending) return@launch
            when (result) {
                is ConnectionTestResult.Success -> {
                    updateEndpointState(editorId) {
                        copy(
                            testState = EndpointConnectionState.Success(
                                serverVersion = result.serverVersion,
                                latencyMs = result.latencyMs,
                            ),
                        )
                    }
                    snackbarMessages.tryEmit(UiText.resource(R.string.server_config_connected_to, result.endpointUrl))
                }

                is ConnectionTestResult.Failure -> {
                    val message = result.toUiText()
                    updateEndpointState(editorId) {
                        copy(testState = EndpointConnectionState.Failure(message))
                    }
                    snackbarMessages.tryEmit(message)
                }
            }
        }
    }

    fun saveServer() {
        val current = editorState.value ?: return
        val validationError = validateDraft(current)
        if (validationError != null) {
            updateEditor { copy(formError = validationError) }
            return
        }

        viewModelScope.launch {
            isSaving.value = true
            runCatching {
                serverConfigRepository.saveServerConfig(current.toDomain())
            }.onSuccess {
                snackbarMessages.emit(
                    if (current.serverId == 0L) {
                        UiText.resource(R.string.server_config_server_saved)
                    } else {
                        UiText.resource(R.string.server_config_server_updated)
                    },
                )
                editorState.value = null
            }.onFailure { throwable ->
                updateEditor {
                    copy(formError = throwable.localizedOr(R.string.server_config_error_save))
                }
            }
            isSaving.value = false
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
                editorState.value = null
            }
            snackbarMessages.emit(UiText.resource(R.string.server_config_server_removed))
        }
    }

    private fun validateDraft(draft: ServerEditorState): UiText? {
        if (draft.name.isBlank()) return UiText.resource(R.string.server_config_error_enter_name)
        if (draft.username.isBlank()) return UiText.resource(R.string.server_config_error_enter_username)
        if (draft.password.isBlank()) return UiText.resource(R.string.server_config_error_enter_password)
        if (draft.endpoints.isEmpty()) return UiText.resource(R.string.server_config_error_add_endpoint)
        if (draft.endpoints.any { it.baseUrl.isBlank() }) return UiText.resource(R.string.server_config_error_endpoint_url)
        return null
    }

    private fun validateForConnectionTest(
        draft: ServerEditorState,
        endpoint: ServerEndpointEditorState,
    ): UiText? {
        if (draft.username.isBlank()) return UiText.resource(R.string.server_config_error_test_username)
        if (draft.password.isBlank()) return UiText.resource(R.string.server_config_error_test_password)
        if (endpoint.baseUrl.isBlank()) return UiText.resource(R.string.server_config_error_test_endpoint_url)
        return null
    }

    private fun updateEditor(transform: ServerEditorState.() -> ServerEditorState) {
        editorState.update { current ->
            current?.transform()
        }
    }

    private fun updateEndpointState(
        editorId: Long,
        transform: ServerEndpointEditorState.() -> ServerEndpointEditorState,
    ) {
        updateEditor {
            copy(
                endpoints = endpoints.map { endpoint ->
                    if (endpoint.editorId == editorId) endpoint.transform() else endpoint
                },
            )
        }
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
            clientName = clientName.ifBlank { DEFAULT_SUBSONIC_CLIENT }.trim(),
            apiVersion = apiVersion.ifBlank { DEFAULT_SUBSONIC_API_VERSION }.trim(),
            endpoints = endpoints.mapIndexed { index, endpoint ->
                ServerEndpoint(
                    id = endpoint.persistedId,
                    label = endpoint.label.trim(),
                    baseUrl = endpoint.baseUrl.trim(),
                    order = index,
                )
            },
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
    val editor: ServerEditorState? = null,
    val isSaving: Boolean = false,
)

data class ServerEditorState(
    val serverId: Long = 0,
    val name: String = "",
    val username: String = "",
    val password: String = "",
    val clientName: String = DEFAULT_SUBSONIC_CLIENT,
    val apiVersion: String = DEFAULT_SUBSONIC_API_VERSION,
    val endpoints: List<ServerEndpointEditorState> = emptyList(),
    val formError: UiText? = null,
)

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
    ) : EndpointConnectionState
}

private fun List<ServerEndpointEditorState>.resetConnectionStates(): List<ServerEndpointEditorState> {
    return map { endpoint ->
        endpoint.copy(testState = EndpointConnectionState.Idle)
    }
}
