package org.hdhmc.saki.data.remote

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLException
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.hdhmc.saki.data.remote.subsonic.SubsonicAuth
import org.hdhmc.saki.di.IoDispatcher
import org.hdhmc.saki.domain.model.ConnectionDiagnostics
import org.hdhmc.saki.domain.model.ConnectionFailure
import org.hdhmc.saki.domain.model.ConnectionTestRequest
import org.hdhmc.saki.domain.model.ConnectionTestResult
import org.hdhmc.saki.domain.model.ConnectionTransport
import org.hdhmc.saki.domain.model.DEFAULT_SUBSONIC_API_VERSION
import org.hdhmc.saki.domain.model.DEFAULT_SUBSONIC_CLIENT
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.repository.ServerConnectionTester

@Singleton
class SubsonicConnectionTester @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val moshi: Moshi,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ServerConnectionTester {
    override suspend fun testConnection(request: ConnectionTestRequest): ConnectionTestResult = withContext(ioDispatcher) {
        if (context.checkSelfPermission(Manifest.permission.INTERNET) != PackageManager.PERMISSION_GRANTED) {
            return@withContext ConnectionTestResult.Failure(request.endpointUrl, ConnectionFailure.NO_PERMISSION)
        }
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager?.activeNetwork
        val client = createRequestClient(network)
        testCancellableSubsonicConnection(request, client, moshi) { host ->
            val capabilities = network?.let { manager.getNetworkCapabilities(it) }
            val properties = network?.let { manager.getLinkProperties(it) }
            ConnectionDiagnostics(
                active = network != null,
                validated = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
                transports = buildList {
                    if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) add(ConnectionTransport.WIFI)
                    if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true) add(ConnectionTransport.CELLULAR)
                    if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) add(ConnectionTransport.VPN)
                    if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true) add(ConnectionTransport.ETHERNET)
                },
                dnsServers = properties?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty(),
                resolvedAddresses = runCatching { client.dns.lookup(host).mapNotNull { it.hostAddress }.distinct() }
                    .getOrDefault(emptyList()),
            )
        }
    }

    private fun createRequestClient(activeNetwork: Network?): OkHttpClient {
        if (activeNetwork == null) return okHttpClient

        return okHttpClient.newBuilder()
            .socketFactory(activeNetwork.socketFactory)
            .dns(
                object : Dns {
                    override fun lookup(hostname: String) =
                        runCatching { activeNetwork.getAllByName(hostname).toList() }
                            .getOrElse { okHttpClient.dns.lookup(hostname) }
                },
            )
            .build()
    }
}

internal suspend fun testCancellableSubsonicConnection(
    request: ConnectionTestRequest,
    client: OkHttpClient,
    moshi: Moshi,
    diagnostics: (String) -> ConnectionDiagnostics?,
): ConnectionTestResult = suspendCancellableCoroutine { continuation ->
    val calls = Call.Factory { ping ->
        client.newCall(ping).also { call -> continuation.invokeOnCancellation { call.cancel() } }
    }
    val result = testSubsonicConnection(request, calls, moshi) { host ->
        if (continuation.isActive) diagnostics(host) else null
    }
    continuation.resume(result)
}

internal fun testSubsonicConnection(
    request: ConnectionTestRequest,
    client: Call.Factory,
    moshi: Moshi,
    diagnostics: (String) -> ConnectionDiagnostics? = { null },
): ConnectionTestResult {
    val endpointUrl = request.endpointUrl.trim().trimEnd('/')
    val baseUrl = endpointUrl.toHttpUrlOrNull()
        ?: return ConnectionTestResult.Failure(endpointUrl, ConnectionFailure.INVALID_URL)
    val server = ServerConfig(
        name = "",
        username = request.username.trim(),
        password = request.password,
        apiVersion = request.apiVersion.ifBlank { DEFAULT_SUBSONIC_API_VERSION },
        clientName = request.clientName.ifBlank { DEFAULT_SUBSONIC_CLIENT },
        endpoints = emptyList(),
    )
    val url = baseUrl.newBuilder().addPathSegments("rest/ping.view")
    SubsonicAuth.baseQuery(server).forEach { (key, value) -> url.addQueryParameter(key, value) }
    val ping = Request.Builder().url(url.build()).build()
    fun failure(reason: ConnectionFailure, status: Int? = null) = ConnectionTestResult.Failure(
        endpointUrl = endpointUrl,
        reason = reason,
        address = "${baseUrl.host}:${baseUrl.port}",
        httpStatus = status,
        diagnostics = diagnostics(baseUrl.host),
    )
    try {
        val startNanos = System.nanoTime()
        client.newCall(ping).execute().use { response ->
            val latencyMs = (System.nanoTime() - startNanos) / 1_000_000
            if (!response.isSuccessful) return failure(ConnectionFailure.HTTP, response.code)
            val body = response.body?.string()
            if (body.isNullOrBlank()) return ConnectionTestResult.Failure(endpointUrl, ConnectionFailure.EMPTY_RESPONSE)
            val result = try {
                moshi.adapter(Map::class.java).fromJson(body)?.get("subsonic-response") as? Map<*, *>
            } catch (_: JsonDataException) {
                null
            } catch (_: IOException) {
                null
            }
            return when (result?.get("status")) {
                "ok" -> ConnectionTestResult.Success(endpointUrl, (result["version"] as? String)?.ifBlank { null }, latencyMs)
                "failed" -> ConnectionTestResult.Failure(
                    endpointUrl,
                    ConnectionFailure.REJECTED,
                    serverMessage = (result["error"] as? Map<*, *>)?.get("message") as? String,
                )
                else -> ConnectionTestResult.Failure(endpointUrl, ConnectionFailure.INVALID_RESPONSE)
            }
        }
    } catch (exception: IOException) {
        return failure(
            when (exception) {
                is UnknownHostException -> ConnectionFailure.DNS
                is ConnectException -> ConnectionFailure.REFUSED
                is SocketTimeoutException -> ConnectionFailure.TIMEOUT
                is SSLException -> ConnectionFailure.TLS
                else -> ConnectionFailure.IO
            },
        )
    }
}
