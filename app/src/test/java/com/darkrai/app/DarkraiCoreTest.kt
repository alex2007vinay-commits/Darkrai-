package com.darkrai.app

import com.darkrai.app.data.model.AspectPreset
import com.darkrai.app.data.model.EffectPreset
import com.darkrai.app.domain.AiPlanParser
import com.darkrai.app.domain.HexColorParser
import com.darkrai.app.domain.TimeFormatters
import com.darkrai.app.domain.ViralScorer
import com.darkrai.app.security.OAuthPkce
import com.darkrai.app.security.PinHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DarkraiCoreTest {

    @Test
    fun parseEditPlan_stripsMarkdownAndClampsValues() {
        val raw = """
            Sure! Here is your plan:
            ```json
            {"aspect":"9:16","effect":"darkrai noir","speed":3.5,"trimStartMs":-100,"trimEndMs":12000,"mute":true,"targetHeight":480,"reason":"punchy"}
            ```
        """.trimIndent()
        val plan = AiPlanParser.parseEditPlan(raw)
        assertEquals(AspectPreset.VERTICAL_9_16, plan.resolveAspect())
        assertEquals(EffectPreset.DARKRAI_NOIR, plan.resolveEffect())
        assertEquals(2.0f, plan.clampedSpeed(), 0.001f)
        assertEquals(0L, plan.trimStartMs)
        assertEquals(12000L, plan.trimEndMs)
        assertEquals(720, plan.clampedHeight())
        assertTrue(plan.mute)
    }

    @Test
    fun parseEditPlan_fallsBackToKeywordsOffline() {
        val plan = AiPlanParser.parseEditPlan("Make it square 1:1 with teal and orange at 1.25x trim first 3s")
        assertEquals(AspectPreset.SQUARE_1_1, plan.resolveAspect())
        assertEquals(EffectPreset.TEAL_ORANGE, plan.resolveEffect())
        assertEquals(1.25f, plan.clampedSpeed(), 0.001f)
        assertEquals(3000L, plan.trimStartMs)
    }

    @Test
    fun parseSeoPackage_prefixesHashtagsAndClampsScore() {
        val raw = """
            {"hooks":["Stop doing this"],"ytTitle":"Fast Tip","hashtags":["shorts","#reels","  "],"keywords":["tips"],"seoScore":140}
        """.trimIndent()
        val seo = AiPlanParser.parseSeoPackage(raw)
        assertEquals(100, seo.seoScore)
        assertEquals(listOf("#shorts", "#reels"), seo.hashtags)
    }

    @Test
    fun viralScorer_computesWeightedScoreAndGatesAutoApprove() {
        val score = ViralScorer.computeScore(hook = 90, retention = 85, seo = 80, timing = 70)
        // 31.5 + 29.75 + 16 + 7 = 84.25 -> 84
        assertEquals(84, score)
        assertTrue(ViralScorer.shouldAutoApprove(score, threshold = 80, enabled = true))
        assertFalse(ViralScorer.shouldAutoApprove(score, threshold = 80, enabled = false))
        assertFalse(ViralScorer.shouldAutoApprove(score, threshold = 90, enabled = true))
    }

    @Test
    fun viralScorer_deterministicAuditBoostsTopHistoricalKeywords() {
        val audit = ViralScorer.computeDeterministicAudit(
            hookText = "Stop making this 10-second mobile edit mistake!",
            transcript = "Here is the exact mobile editing trick to triple watch retention across every single reel you post today.",
            hashtags = "#shorts #reels #editing #viral",
            durationMs = 15_000L,
            seoScore = 88,
            topHistoricalHooks = listOf("Stop making this edit mistake")
        )
        assertTrue(audit.totalScore >= 80)
        assertTrue(audit.usedFallback)
        assertTrue(audit.fixes.isNotEmpty())
    }

    @Test
    fun pinHasher_roundTripAndUniqueSalts() {
        val saltA = PinHasher.generateSaltBase64()
        val saltB = PinHasher.generateSaltBase64()
        assertNotEquals(saltA, saltB)

        val hashA = PinHasher.hashPinBase64("2468", saltA)
        assertTrue(PinHasher.verifyPin("2468", hashA, saltA))
        assertFalse(PinHasher.verifyPin("2469", hashA, saltA))
        assertFalse(PinHasher.isValidPinFormat("12"))
        assertFalse(PinHasher.isValidPinFormat("12ab"))
        assertTrue(PinHasher.isValidPinFormat("123456"))
    }

    @Test
    fun oauthPkce_generatesValidSessionAndParsesCallbacks() {
        val session = OAuthPkce.createSession("google")
        assertTrue(session.codeVerifier.length >= 43)
        assertEquals(OAuthPkce.deriveS256Challenge(session.codeVerifier), session.codeChallenge)

        val url = OAuthPkce.buildGoogleAuthUrl("client-123", session)
        assertTrue(url.contains("code_challenge_method=S256"))
        assertTrue(url.contains("drive.readonly"))

        val codeCb = OAuthPkce.parseCallback("darkrai://oauth/callback?code=abc123&state=${session.state}")
        assertEquals("abc123", codeCb.code)
        assertEquals(session.state, codeCb.state)

        val tokenCb = OAuthPkce.parseCallback("darkrai://oauth/callback#access_token=meta_tok&state=xyz")
        assertEquals("meta_tok", tokenCb.accessToken)
        assertEquals("xyz", tokenCb.state)
    }

    @Test
    fun helpers_hexColorsAndFormatters() {
        assertTrue(HexColorParser.isValidHex("#E11D48"))
        assertFalse(HexColorParser.isValidHex("not-a-color"))
        assertEquals(0xFFE11D48.toInt(), HexColorParser.parseArgb("#E11D48", 0))
        assertEquals("1:05", TimeFormatters.formatMs(65_000L))
        assertEquals("1.4M", TimeFormatters.formatCompactCount(1_420_000L))
        assertEquals("12.5K", TimeFormatters.formatCompactCount(12_500L))
        assertEquals("2.0 MB", TimeFormatters.formatBytes(2L * 1024L * 1024L))
    }
}
