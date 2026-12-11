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
}
