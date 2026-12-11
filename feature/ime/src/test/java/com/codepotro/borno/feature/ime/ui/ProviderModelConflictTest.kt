package com.codepotro.borno.feature.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Gemini/Groq must never share model state: each provider resolves only
 *  its own saved model, cross-provider stored values migrate to that
 *  provider's default, and cache keys differ per provider/model. */
class ProviderModelConflictTest {

    @Test
    fun eachProviderUsesOwnModel() {
        assertEquals(
            "openai/gpt-oss-20b",
            resolveProviderModel("groq", "gemini-3.5-flash-lite", "openai/gpt-oss-20b")
        )
        assertEquals(
            "gemini-3.5-flash-lite",
            resolveProviderModel("gemini", "gemini-3.5-flash-lite", "openai/gpt-oss-20b")
        )
        assertEquals(
            "openai/gpt-oss-120b",
            resolveProviderModel("groq", "gemini-3.8-flash", "openai/gpt-oss-120b")
        )
    }

    @Test
    fun crossProviderStoredModelMigratesToOwnDefault() {
        // Old shared-pref bug: Groq model saved into the Gemini field.
        assertEquals(
            "gemini-3.5-flash-lite",
            resolveProviderModel("gemini", "openai/gpt-oss-20b", "openai/gpt-oss-20b")
        )
        // And Gemini model saved into the Groq field / dead llama model.
        assertEquals(
            "openai/gpt-oss-20b",
            resolveProviderModel("groq", "gemini-3.5-flash-lite", "gemini-3.5-flash-lite")
        )
        assertEquals(
            "openai/gpt-oss-20b",
            resolveProviderModel("groq", "gemini-3.5-flash-lite", "llama-3.1-8b-instant")
        )
    }

    @Test
    fun cacheKeyDiffersPerProviderAndModel() {
        val base = "idiomatic|bn>en|hello"
        assertNotEquals(
            providerCacheKey("groq", "groq", "openai/gpt-oss-20b", base),
            providerCacheKey("gemini", "gemini", "gemini-3.5-flash-lite", base)
        )
        assertNotEquals(
            providerCacheKey("groq", "groq", "openai/gpt-oss-20b", base),
            providerCacheKey("groq", "groq", "openai/gpt-oss-120b", base)
        )
        // Auto-mode fallback dual-write (auto>groq) must never serve
        // a Groq-only lookup: that result came from Gemini.
        assertNotEquals(
            providerCacheKey("auto", "groq", "openai/gpt-oss-20b", base),
            providerCacheKey("groq", "groq", "openai/gpt-oss-20b", base)
        )
    }
}
