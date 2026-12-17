package com.spellcast.duel.fx

import com.spellcast.duel.game.GraphicsQuality
import org.junit.Assert.assertEquals
import org.junit.Test

class QualityGovernorTest {
    private fun run(g: QualityGovernor, seconds: Float, fps: Float, start: GraphicsQuality): GraphicsQuality {
        var q = start
        var t = 0f
        while (t < seconds) { q = g.feed(1f / 60f, fps, q); t += 1f / 60f }
        return q
    }

    @Test fun smoothPhoneKeepsItsQuality() = assertEquals(GraphicsQuality.HIGH, run(QualityGovernor(), 60f, 58f, GraphicsQuality.HIGH))

    @Test fun shortHiccupIsIgnored() {
        val g = QualityGovernor()
        var q = run(g, 5f, 60f, GraphicsQuality.HIGH)
        q = run(g, 2f, 25f, q)
        q = run(g, 10f, 60f, q)
        assertEquals(GraphicsQuality.HIGH, q)
    }

    @Test fun slowPhoneStepsDownOneLevelAtATime() {
        val g = QualityGovernor()
        val q1 = run(g, 3f + 4.2f, 30f, GraphicsQuality.HIGH)
        assertEquals(GraphicsQuality.MEDIUM, q1)
        // Still slow: after its own warm-up and wait, one more step, and never below LOW.
        assertEquals(GraphicsQuality.LOW, run(g, 30f, 30f, q1))
    }

    @Test fun noMeasurementNoChange() = assertEquals(GraphicsQuality.HIGH, run(QualityGovernor(), 30f, 0f, GraphicsQuality.HIGH))
}
