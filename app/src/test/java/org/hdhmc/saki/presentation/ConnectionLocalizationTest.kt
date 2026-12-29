package org.hdhmc.saki.presentation

import com.squareup.moshi.Moshi
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.hdhmc.saki.R
import org.hdhmc.saki.data.remote.subsonic.SubsonicApiException
import org.hdhmc.saki.data.remote.subsonic.SubsonicHttpException
import org.hdhmc.saki.data.remote.testCancellableSubsonicConnection
import org.hdhmc.saki.data.remote.testSubsonicConnection
import org.hdhmc.saki.domain.model.ConnectionDiagnostics
import org.hdhmc.saki.domain.model.ConnectionFailure
import org.hdhmc.saki.domain.model.ConnectionTestRequest
import org.hdhmc.saki.domain.model.ConnectionTestResult
import org.hdhmc.saki.domain.model.ConnectionTransport
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.ServerEndpoint
import org.hdhmc.saki.domain.repository.ServerConfigRepository
import org.hdhmc.saki.domain.repository.ServerConnectionTester
import org.hdhmc.saki.presentation.serverconfig.EndpointConnectionState
import org.hdhmc.saki.presentation.serverconfig.ServerConfigViewModel
import org.hdhmc.saki.presentation.serverconfig.ServerEndpointEditorState
import org.hdhmc.saki.presentation.serverconfig.canRestoreAutomaticLabel
import org.hdhmc.saki.presentation.serverconfig.toUiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionLocalizationTest {
    private val moshi = Moshi.Builder().build()
    private val client = OkHttpClient()
    private val endpoint = ServerEndpoint(1, "", "https://example.invalid", 2)

    @Test
    fun `persisted ordinal labels remain literal until the user chooses automatic naming`() {
        val editor = ServerEndpointEditorState(1, persistedId = 5L, label = "Endpoint 1")
        assertTrue(editor.canRestoreAutomaticLabel(0))
        assertFalse(editor.copy(persistedId = 0L).canRestoreAutomaticLabel(0))
        assertFalse(editor.canRestoreAutomaticLabel(1))
        assertFalse(editor.copy(label = "Endpoint 1 (Office)").canRestoreAutomaticLabel(0))
        val stored = endpoint.copy(label = editor.label, order = 0)
        assertEquals(UiText.dynamic("Endpoint 1"), stored.displayLabel())
        assertEquals(UiText.resource(R.string.server_config_endpoint_number, 1), stored.copy(label = "").displayLabel())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `overlapping tests at one URL publish only the latest credentials and snackbar`() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val servers = object : ServerConfigRepository {
            override fun observeServerConfigs() = flowOf(emptyList<ServerConfig>())
            override suspend fun getServerConfig(serverId: Long): ServerConfig? = null
            override suspend fun saveServerConfig(config: ServerConfig): Long = error("not saving")
            override suspend fun deleteServerConfig(serverId: Long) = error("not deleting")
        }
        val pending = mutableMapOf<String, CompletableDeferred<ConnectionTestResult>>()
        val viewModel = ServerConfigViewModel(servers, object : ServerConnectionTester {
            override suspend fun testConnection(request: ConnectionTestRequest): ConnectionTestResult {
                val response = CompletableDeferred<ConnectionTestResult>()
                pending[request.password] = response
                return response.await()
            }
        })
        try {
            val messages = mutableListOf<UiText>()
            backgroundScope.launch { viewModel.uiState.collect {} }
            backgroundScope.launch { viewModel.messages.collect { messages += it } }
            viewModel.startAddingServer()
            runCurrent()
            fun editor() = checkNotNull(viewModel.uiState.value.editor).endpoints.single()
            val id = editor().editorId
            viewModel.updateUsername("user")
            viewModel.updateEndpointUrl(id, endpoint.baseUrl)
            for (password in listOf("wrong", "correct")) {
                viewModel.updatePassword(password)
                viewModel.testEndpoint(id)
                runCurrent()
            }
            pending.getValue("wrong").complete(ConnectionTestResult.Failure(endpoint.baseUrl, ConnectionFailure.REJECTED))
            runCurrent()
            assertTrue(editor().testState is EndpointConnectionState.Testing)
            assertTrue(messages.isEmpty())
            pending.getValue("correct").complete(ConnectionTestResult.Success(endpoint.baseUrl, "1.16", 12))
            runCurrent()
            assertEquals(EndpointConnectionState.Success("1.16", 12), editor().testState)
            assertEquals(listOf(UiText.resource(R.string.server_config_connected_to, endpoint.baseUrl)), messages)
        } finally {
            viewModel.viewModelScope.coroutineContext.job.cancelAndJoin()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `cancelling a blocked test cancels its HTTP call and skips diagnostics`() = runBlocking {
        val started = CompletableDeferred<Call>()
        val release = CountDownLatch(1)
        val blocking = client.newBuilder().addInterceptor { chain ->
            started.complete(chain.call())
            release.await(5, TimeUnit.SECONDS)
            throw IOException("cancelled")
        }.build()
        val job = launch(Dispatchers.IO) {
            val request = ConnectionTestRequest(endpoint.baseUrl, "user", "pass")
            testCancellableSubsonicConnection(request, blocking, moshi) { error("unexpected diagnostics") }
        }
        try {
            val call = withTimeout(5_000) { started.await() }
            job.cancel()
            assertTrue(call.isCanceled())
        } finally {
            release.countDown()
            job.cancelAndJoin()
        }
    }

    @Test
    fun `technical exceptions use the localized fallback but actual API feedback is preserved`() {
        val fallback = R.string.error_load_songs
        listOf(
            IOException("HTTP 500 from localhost"), UnknownHostException("host"),
            IllegalStateException("Bad URL"), SubsonicHttpException(endpoint, 401, "Unauthorized"),
            SubsonicApiException(endpoint, null, "Malformed response", serverMessage = null),
            SubsonicApiException(endpoint, 0, " "), SubsonicApiException(endpoint, 0, "java.io.IOException: broken"),
        ).forEach { assertEquals(UiText.resource(fallback), it.localizedOr(fallback)) }
        assertEquals(UiText.dynamic("账号已停用"), SubsonicApiException(endpoint, 40, "账号已停用").localizedOr(fallback))
        assertEquals(UiText.resource(R.string.server_config_endpoint_number, 3), endpoint.displayLabel())
        assertEquals(UiText.dynamic("Home"), endpoint.copy(label = "Home").displayLabel())
    }

    @Test
    fun `ping maps HTTP empty malformed and rejected responses without leaking transport text`() {
        MockWebServer().use { server ->
            val url = server.url("/")
            val request = ConnectionTestRequest(url.toString(), "test", "pass")
            fun ping(body: String, status: Int = 200): UiText {
                server.enqueue(MockResponse().setResponseCode(status).setBody(body))
                return (testSubsonicConnection(request, client, moshi) as ConnectionTestResult.Failure).toUiText()
            }
            assertEquals(UiText.resource(R.string.connection_http, "${url.host}:${url.port}", 502), ping("internal", 502))
            assertEquals(UiText.resource(R.string.connection_empty_response), ping(""))
            assertEquals(UiText.resource(R.string.connection_invalid_response), ping("<html>"))
            assertEquals(UiText.resource(R.string.connection_rejected), ping("""{"subsonic-response":{"status":"failed"}}"""))
            val error = """{"subsonic-response":{"status":"failed","error":{"message":"账号已停用"}}}"""
            assertEquals(UiText.dynamic("账号已停用"), ping(error))
            server.enqueue(MockResponse().setBody("""{"subsonic-response":{"status":"ok","version":"1.16.1"}}"""))
            assertEquals("1.16.1", (testSubsonicConnection(request, client, moshi) as ConnectionTestResult.Success).serverVersion)
        }
    }

    @Test
    fun `invalid URL and IO categories select resource IDs and omit exception details`() {
        val request = ConnectionTestRequest("invalid", "test", "pass")
        val invalid = testSubsonicConnection(request, client, moshi) as ConnectionTestResult.Failure
        assertEquals(UiText.resource(R.string.connection_invalid_url), invalid.toUiText())
        listOf(
            ConnectException("detail") to R.string.connection_refused,
            UnknownHostException("detail") to R.string.connection_dns,
            SocketTimeoutException("detail") to R.string.connection_timeout,
            SSLException("detail") to R.string.connection_tls,
            IOException("detail") to R.string.connection_io,
        ).forEach { (exception, resource) ->
            val failing = client.newBuilder().addInterceptor { throw exception }.build()
            val result = testSubsonicConnection(request.copy(endpointUrl = endpoint.baseUrl), failing, moshi)
            assertEquals(UiText.resource(resource, "example.invalid:443"), (result as ConnectionTestResult.Failure).toUiText())
        }
    }

    @Test
    fun `network diagnostics remain resources until rendered in the current locale`() {
        val result = ConnectionTestResult.Failure(
            endpoint.baseUrl,
            ConnectionFailure.TIMEOUT,
            address = "host:123",
            diagnostics = ConnectionDiagnostics(true, true, listOf(ConnectionTransport.CELLULAR), listOf("1.2.3.4"), listOf("5.6.7.8")),
        )
        val parts = (result.toUiText() as UiText.Joined).parts
        assertTrue(parts.all { it is UiText.Resource })
        assertTrue(UiText.resource(R.string.connection_dns_servers, "1.2.3.4") in parts)
        assertTrue(UiText.resource(R.string.connection_addresses, "5.6.7.8") in parts)
        assertTrue(UiText.resource(R.string.connection_validated) in parts)
    }
}
