package com.example

import com.example.data.model.FreeLlmModel
import com.example.data.network.OpenRouterClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenRouterRoutingTest {

    @Test
    fun `default model lookup and fallback chain favor fast OpenRouter models`() {
        assertEquals(FreeLlmModel.OPENROUTER_FREE, FreeLlmModel.fromId("nonexistent-model"))
        assertEquals(FreeLlmModel.OPENROUTER_FREE.modelId, FreeLlmModel.FALLBACK_CHAIN.first())

        val lightningIdx = FreeLlmModel.FALLBACK_CHAIN.indexOf(FreeLlmModel.NEMOTRON_LIGHTNING.modelId)
        val ultraIdx = FreeLlmModel.FALLBACK_CHAIN.indexOf(FreeLlmModel.NEMOTRON_ULTRA.modelId)
        assertTrue(lightningIdx in 0 until ultraIdx)
    }

    @Test
    fun `openRouterClient candidate list skips rate-limited models during cooldown`() {
        val client = OpenRouterClient()
        val now = 1_000_000L

        val initial = client.buildModelCandidates(FreeLlmModel.OPENROUTER_FREE, nowMs = now)
        assertEquals("openrouter/free", initial.first())

        client.markModelCooldown("openrouter/free", durationMs = 45_000L, nowMs = now)
        val duringCooldown = client.buildModelCandidates(FreeLlmModel.OPENROUTER_FREE, nowMs = now + 5_000L)
        assertEquals(FreeLlmModel.NEMOTRON_LIGHTNING.modelId, duringCooldown.first())
        assertEquals("openrouter/free", duringCooldown.last())

        val afterCooldown = client.buildModelCandidates(FreeLlmModel.OPENROUTER_FREE, nowMs = now + 50_000L)
        assertEquals("openrouter/free", afterCooldown.first())
    }
}
