package com.codepotro.borno.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ProviderQuotaStateTest {

    @Test
    fun `never hit limit is available`() {
        assertEquals(
            ProviderQuotaState.Status.AVAILABLE,
            ProviderQuotaState.statusOf(0L, 0L, 1_000L)
        )
    }

    @Test
    fun `inside cooldown is exhausted`() {
        assertEquals(
            ProviderQuotaState.Status.EXHAUSTED,
            ProviderQuotaState.statusOf(2_000L, 0L, 1_000L)
        )
    }

    @Test
    fun `cooldown passed without success is reset done`() {
        assertEquals(
            ProviderQuotaState.Status.RESET_DONE,
            ProviderQuotaState.statusOf(2_000L, 500L, 3_000L)
        )
    }

    @Test
    fun `success after cooldown is available again`() {
        assertEquals(
            ProviderQuotaState.Status.AVAILABLE,
            ProviderQuotaState.statusOf(2_000L, 2_500L, 3_000L)
        )
    }

    @Test
    fun `success after quota hit inside cooldown is available`() {
        // Translator ignores the voice cooldown and can succeed
        // inside it: proven working must not stay exhausted.
        assertEquals(
            ProviderQuotaState.Status.AVAILABLE,
            ProviderQuotaState.statusOf(
                cooldownUntilMs = 10_000L,
                lastSuccessMs = 5_000L,
                nowMs = 6_000L,
                lastQuotaHitMs = 4_000L
            )
        )
    }

    @Test
    fun `stale reset done from days ago is just available`() {
        assertEquals(
            ProviderQuotaState.Status.AVAILABLE,
            ProviderQuotaState.statusOf(
                cooldownUntilMs = 2_000L,
                lastSuccessMs = 500L,
                nowMs = 2_000L + 48L * 60 * 60 * 1000,
                lastQuotaHitMs = 1_000L
            )
        )
    }
}
