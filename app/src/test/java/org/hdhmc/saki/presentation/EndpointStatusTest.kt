package org.hdhmc.saki.presentation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EndpointStatusTest {
    @Test
    fun `offline banner waits for the selected server's initial probe but stays during recovery`() {
        val initial = EndpointStatus(
            isProbing = true,
            isProbeComplete = true,
            probeResults = listOf(
                EndpointProbeInfo(
                    id = 1L,
                    label = UiText.dynamic("Primary"),
                    baseUrl = "https://music.example.test",
                    latencyMs = null,
                    reachable = false,
                ),
            ),
        )

        assertTrue(initial.isOfflineDegraded)
        assertFalse(initial.shouldShowOfflineBanner(42L))

        val offline = initial.copy(isProbing = false, settledProbeServerId = 42L)
        assertTrue(offline.shouldShowOfflineBanner(42L))
        assertFalse(offline.shouldShowOfflineBanner(43L))
        assertFalse(offline.copy(isProbeComplete = false).shouldShowOfflineBanner(42L))

        val recovering = offline.copy(isProbing = true)
        assertTrue(recovering.isOfflineDegraded)
        assertTrue(recovering.shouldShowOfflineBanner(42L))
    }

    @Test
    fun `reachable endpoint clears offline degraded during recovery`() {
        val status = EndpointStatus(
            activeEndpointId = 1L,
            settledProbeServerId = 42L,
            isProbing = true,
            isProbeComplete = true,
            probeResults = listOf(
                EndpointProbeInfo(
                    id = 1L,
                    label = UiText.dynamic("Primary"),
                    baseUrl = "https://music.example.test",
                    latencyMs = 12L,
                    reachable = true,
                ),
            ),
        )

        assertFalse(status.isOfflineDegraded)
        assertFalse(status.shouldShowOfflineBanner(42L))
    }
}
