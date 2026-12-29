package org.hdhmc.saki.domain.model

data class ConnectionTestRequest(
    val endpointUrl: String,
    val username: String,
    val password: String,
    val clientName: String = DEFAULT_SUBSONIC_CLIENT,
    val apiVersion: String = DEFAULT_SUBSONIC_API_VERSION,
)

sealed interface ConnectionTestResult {
    val endpointUrl: String

    data class Success(
        override val endpointUrl: String,
        val serverVersion: String?,
        val latencyMs: Long,
    ) : ConnectionTestResult

    data class Failure(
        override val endpointUrl: String,
        val reason: ConnectionFailure,
        val address: String = "",
        val httpStatus: Int? = null,
        val serverMessage: String? = null,
        val diagnostics: ConnectionDiagnostics? = null,
    ) : ConnectionTestResult
}

enum class ConnectionFailure {
    INVALID_URL, NO_PERMISSION, HTTP, EMPTY_RESPONSE, INVALID_RESPONSE, REJECTED, DNS, REFUSED, TIMEOUT, TLS, IO,
}

enum class ConnectionTransport { WIFI, CELLULAR, VPN, ETHERNET }

data class ConnectionDiagnostics(
    val active: Boolean,
    val validated: Boolean,
    val transports: List<ConnectionTransport>,
    val dnsServers: List<String>,
    val resolvedAddresses: List<String>,
)
