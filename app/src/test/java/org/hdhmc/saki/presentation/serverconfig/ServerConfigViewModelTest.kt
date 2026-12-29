package org.hdhmc.saki.presentation.serverconfig

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.ConnectionDiagnostics
import org.hdhmc.saki.domain.model.ConnectionFailure
import org.hdhmc.saki.domain.model.ConnectionTestRequest
import org.hdhmc.saki.domain.model.ConnectionTestResult
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.ServerEndpoint
import org.hdhmc.saki.domain.repository.ServerConfigRepository
import org.hdhmc.saki.domain.repository.ServerConnectionTester
import org.hdhmc.saki.presentation.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ServerConfigViewModelTest {
    private val url = "https://music.example.org"
    private val profile = ServerConfig(
        id = 7, name = "Music", username = "user", password = "pass",
        endpoints = listOf(ServerEndpoint(9, "LAN", url), ServerEndpoint(12, "WAN", "http://home:4533", 1)),
    )
    private val profiles = MutableStateFlow(listOf(profile))
    private val saved = mutableListOf<ServerConfig>()
    private var failSave = false
    private var setupCompletions = 0
    private val messages = mutableListOf<UiText>()
    private val attempts = mutableListOf<Attempt>()

    @Test
    fun `validation requires HTTP or HTTPS with an explicit scheme and a host`() {
        val draft = ServerEditorState(name = "Name", username = "user", password = "pass")
        fun errors(address: String) = validateDraft(
            draft.copy(endpoints = listOf(ServerEndpointEditorState(8, baseUrl = address))),
        )
        val invalid = listOf(
            "home:4533", "music.example.org", "ftp://home", "http:home", "https://",
            "http:///path", "http://:80", "https://bad host", "https://home:99999",
        )
        for (address in invalid) {
            assertEquals(address, UiText.resource(R.string.connection_invalid_url), errors(address)[ServerField.Url(8)])
        }
        for (address in listOf("  https://example.org/music  ", "http://127.0.0.1:4533", "https://[::1]", "HTTP://home")) {
            assertTrue(address, errors(address).isEmpty())
        }
    }

    @Test
    fun `errors follow field order and test validation only checks its credentials and URL`() {
        val draft = ServerEditorState(
            name = " ", username = "\t", password = " ", clientName = "", apiVersion = "",
            endpoints = listOf(ServerEndpointEditorState(5, baseUrl = " "), ServerEndpointEditorState(8, baseUrl = url)),
        )
        assertEquals(
            listOf(ServerField.Name, ServerField.Username, ServerField.Password, ServerField.Url(5)),
            validateDraft(draft).keys.toList(),
        )
        assertTrue(ServerField.Form in validateDraft(draft.copy(endpoints = emptyList())))
        val authenticated = draft.copy(username = "user", password = "pass")
        assertTrue(validateDraft(authenticated, testEndpointId = 8).isEmpty())
        assertEquals(
            UiText.resource(R.string.server_config_error_test_endpoint_url),
            validateDraft(authenticated, testEndpointId = 5)[ServerField.Url(5)],
        )
    }

    @Test
    fun `first open goes straight to editing and only a successful first save closes setup`() = withViewModel(emptyList()) { model ->
        model.openManager()
        runCurrent()
        val id = model.editor.endpoints.single().editorId
        model.saveServer()
        runCurrent()
        assertEquals(ServerField.Name, model.editor.errors.keys.first())
        assertFalse(model.uiState.value.isDirty)
        model.updateServerName("Music")
        model.updateUsername("user")
        model.updatePassword("pass")
        model.updateEndpointUrl(id, "missing-scheme")
        model.saveServer()
        runCurrent()
        assertEquals(setOf(ServerField.Url(id)), model.editor.errors.keys)
        assertTrue(saved.isEmpty())
        model.updateEndpointUrl(id, "  $url  ")
        failSave = true
        model.saveServer()
        runCurrent()
        assertTrue(ServerField.Form in model.editor.errors)
        assertTrue(model.uiState.value.isDirty)
        assertEquals(0, setupCompletions)
        failSave = false
        model.saveServer()
        model.saveServer()
        runCurrent()
        assertEquals(url, saved.single().endpoints.single().baseUrl)
        assertNull(model.uiState.value.editor)
        assertEquals(1, setupCompletions)
        model.openManager()
        runCurrent()
        assertNull(model.uiState.value.editor)
    }

    @Test
    fun `returning to a draft keeps it intact and adding a second server leaves the manager open`() = withViewModel { model ->
        model.openManager()
        assertNull(model.uiState.value.editor)
        model.startAddingServer()
        model.updateServerName("Another library")
        model.openManager()
        runCurrent()
        assertEquals("Another library", model.editor.name)
        assertTrue(model.uiState.value.isDirty)
        model.updateUsername("user")
        model.updatePassword("pass")
        model.updateEndpointUrl(model.editor.endpoints.single().editorId, url)
        model.saveServer()
        runCurrent()
        assertEquals("Another library", saved.single().name)
        assertNull(model.uiState.value.editor)
        assertEquals(0, setupCompletions)
        assertEquals(listOf(UiText.resource(R.string.server_config_server_saved)), messages)
    }

    @Test
    fun `normalized values do not prompt but password whitespace and persisted endpoint changes do`() = withViewModel { model ->
        model.editServer(profile.id)
        runCurrent()
        val original = model.editor
        val lan = original.endpoints.first()
        model.updateServerName(" Music ")
        model.updateUsername(" user ")
        model.updateClientName(" ")
        model.updateApiVersion("")
        model.updateEndpointLabel(lan.editorId, "LAN ")
        model.updateEndpointUrl(lan.editorId, " $url/// ")
        runCurrent()
        assertFalse(model.uiState.value.isDirty)
        model.updatePassword("pass ")
        runCurrent()
        assertTrue(model.uiState.value.isDirty)
        model.updatePassword("pass")
        runCurrent()
        assertFalse(model.uiState.value.isDirty)
        assertTrue(original.copy(endpoints = listOf(lan.copy(persistedId = 0), original.endpoints.last()))
            .hasChangesFrom(original))
        model.saveServer()
        runCurrent()
        assertEquals(profile.endpoints, saved.single().endpoints)
        assertEquals(profile.clientName, saved.single().clientName)
        assertEquals(profile.apiVersion, saved.single().apiVersion)
    }

    @Test
    fun `editor identity lasts for one draft and attempts restart on immediate reopen`() = withViewModel { model ->
        model.startAddingServer()
        runCurrent()
        val first = model.editor.editorSessionId
        model.saveServer()
        runCurrent()
        assertEquals(1, model.editor.validationAttempt)
        model.updateUsername("someone")
        runCurrent()
        assertEquals(first, model.editor.editorSessionId)
        assertEquals(1, model.editor.validationAttempt)
        model.dismissEditor()
        model.startAddingServer()
        runCurrent()
        assertTrue(model.editor.editorSessionId != first)
        assertEquals(0, model.editor.validationAttempt)
        model.editServer(profile.id)
        runCurrent()
        val editing = model.editor.editorSessionId
        model.editServer(profile.id)
        runCurrent()
        assertTrue(model.editor.editorSessionId != editing)
    }

    @Test
    fun `last deletion stays in the manager until a fresh visit`() = withViewModel { model ->
        model.openManager()
        model.deleteServer(profile.id)
        runCurrent()
        assertTrue(model.uiState.value.servers.isEmpty())
        assertNull(model.uiState.value.editor)
        assertEquals(0, setupCompletions)
        model.openManager()
        runCurrent()
        assertEquals(0L, model.editor.serverId)
    }

    @Test
    fun `dirty comparison ignores temporary IDs and validation but includes advanced fields`() {
        val draft = ServerEditorState(endpoints = listOf(ServerEndpointEditorState(1)))
        val refreshed = draft.copy(
            endpoints = listOf(ServerEndpointEditorState(2)),
            errors = validateDraft(draft),
            validationAttempt = 1,
        )
        assertFalse(refreshed.hasChangesFrom(draft))
        assertTrue(refreshed.copy(clientName = "custom").hasChangesFrom(draft))
        assertTrue(refreshed.copy(apiVersion = "1.15").hasChangesFrom(draft))
    }

    @Test
    fun `cosmetic edits preserve pending and successful tests and reverting them clears dirty state`() = withViewModel { model ->
        model.editServer(profile.id)
        runCurrent()
        val id = model.editor.endpoints.first().editorId
        model.testEndpoint(id)
        runCurrent()
        val pending = model.editor.endpoints.first().testState
        assertFalse(model.uiState.value.isDirty)
        model.updateEndpointLabel(id, "Tailscale")
        runCurrent()
        assertTrue(model.uiState.value.isDirty)
        assertSame(pending, model.editor.endpoints.first().testState)
        assertTrue(attempts.single().job.isActive)
        attempts.single().result.complete(ConnectionTestResult.Success(url, "1.16.1", 12))
        runCurrent()
        model.updateEndpointLabel(id, "LAN")
        runCurrent()
        assertFalse(model.uiState.value.isDirty)
        assertEquals(EndpointConnectionState.Success("1.16.1", 12), model.editor.endpoints.first().testState)
    }

    @Test
    fun `reorder keeps identity and diagnostics and saves sequential positions without closing manager`() = withViewModel { model ->
        model.openManager()
        assertNull(model.uiState.value.editor)
        model.editServer(profile.id)
        runCurrent()
        val first = model.editor.endpoints.first()
        assertSame(model.editor, model.editor.moveEndpointBy(first.editorId, -1))
        model.testEndpoint(first.editorId)
        runCurrent()
        model.moveEndpoint(first.editorId, 1)
        runCurrent()
        assertTrue(model.uiState.value.isDirty)
        assertTrue(attempts.single().job.isActive)
        attempts.single().result.complete(
            ConnectionTestResult.Failure(
                url, ConnectionFailure.TIMEOUT, address = "home:443",
                diagnostics = ConnectionDiagnostics(true, true, emptyList(), listOf("1.2.3.4"), emptyList()),
            ),
        )
        runCurrent()
        val failure = model.editor.endpoints.last().testState as EndpointConnectionState.Failure
        assertEquals(UiText.resource(R.string.connection_timeout, "home:443"), failure.summary)
        assertEquals(
            listOf(UiText.resource(R.string.connection_validated), UiText.resource(R.string.connection_dns_servers, "1.2.3.4")),
            failure.diagnostics?.parts,
        )
        assertTrue(messages.isEmpty())
        model.saveServer()
        runCurrent()
        assertEquals(listOf(12L, 9L), saved.single().endpoints.map { it.id })
        assertEquals(listOf(0, 1), saved.single().endpoints.map { it.order })
        assertEquals(0, setupCompletions)
    }

    @Test
    fun `retest and URL edits cancel just that attempt while credentials invalidate all endpoints`() = withViewModel { model ->
        model.editServer(profile.id)
        runCurrent()
        val (first, second) = model.editor.endpoints.map { it.editorId }
        model.testEndpoint(first)
        model.testEndpoint(second)
        runCurrent()
        model.testEndpoint(first)
        runCurrent()
        assertTrue(attempts[0].job.isCancelled)
        assertTrue(attempts[1].job.isActive)
        model.updateEndpointUrl(first, "invalid")
        model.testEndpoint(first)
        runCurrent()
        assertEquals(3, attempts.size)
        assertTrue(attempts[2].job.isCancelled)
        assertTrue(attempts[1].job.isActive)
        assertTrue(ServerField.Url(first) in model.editor.errors)
        model.updateEndpointUrl(first, url)
        model.testEndpoint(first)
        runCurrent()
        model.updatePassword("changed")
        runCurrent()
        assertTrue(attempts.all { it.job.isCancelled })
        assertTrue(model.editor.endpoints.all { it.testState == EndpointConnectionState.Idle })
        model.testEndpoint(first)
        model.testEndpoint(second)
        runCurrent()
        model.removeEndpoint(first)
        runCurrent()
        assertTrue(attempts[4].job.isCancelled)
        assertTrue(attempts.last().job.isActive)
        model.dismissEditor()
        runCurrent()
        assertTrue(attempts.last().job.isCancelled)
    }

    private val ServerConfigViewModel.editor get() = checkNotNull(uiState.value.editor)

    private class Attempt(val job: Job) {
        val result = CompletableDeferred<ConnectionTestResult>()
    }

    private fun withViewModel(
        servers: List<ServerConfig> = listOf(profile),
        test: suspend TestScope.(ServerConfigViewModel) -> Unit,
    ) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        profiles.value = servers
        val repository = object : ServerConfigRepository {
            override fun observeServerConfigs() = profiles
            override suspend fun getServerConfig(serverId: Long) = profiles.value.single { it.id == serverId }
            override suspend fun saveServerConfig(config: ServerConfig): Long {
                check(!failSave)
                saved += config
                val id = config.id.takeIf { it != 0L } ?: 1L
                profiles.value = profiles.value.filterNot { it.id == id } + config.copy(id = id)
                return id
            }
            override suspend fun deleteServerConfig(serverId: Long) {
                profiles.value = profiles.value.filterNot { it.id == serverId }
            }
        }
        val tester = object : ServerConnectionTester {
            override suspend fun testConnection(request: ConnectionTestRequest): ConnectionTestResult {
                val attempt = Attempt(currentCoroutineContext().job)
                attempts += attempt
                return attempt.result.await()
            }
        }
        val model = ServerConfigViewModel(repository, tester)
        try {
            backgroundScope.launch { model.uiState.collect {} }
            backgroundScope.launch { model.messages.collect { messages += it } }
            backgroundScope.launch { model.setupCompleted.collect { setupCompletions++ } }
            test(model)
        } finally {
            model.viewModelScope.coroutineContext.job.cancelAndJoin()
            Dispatchers.resetMain()
        }
    }
}
