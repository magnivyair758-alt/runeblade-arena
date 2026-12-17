package com.spellcast.duel.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.spellcast.duel.game.EnemyKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Survival creatures the player has met are remembered (their card shows only once). */
@RunWith(RobolectricTestRunner::class)
class SeenCreaturesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun metCreaturesAreSavedAndKept() = runBlocking {
        val repo = ProfileRepository(context)
        repo.clearForTest()
        repo.migrate()
        assertTrue(repo.profile.first().seenCreatures.isEmpty())
        repo.markCreaturesSeen(listOf(EnemyKind.WISP, EnemyKind.TROLL_KING))
        repo.markCreaturesSeen(listOf(EnemyKind.WISP, EnemyKind.BATS))
        val p = repo.profile.first()
        assertEquals(setOf("WISP", "TROLL_KING", "BATS"), p.seenCreatures)
        assertTrue(p.metCreature(EnemyKind.BATS))
        assertFalse(p.metCreature(EnemyKind.SKELETON))
        // The first five need no card: they count as met once a run reached their wave.
        assertFalse(p.metCreature(EnemyKind.GOLEM))
        repo.recordSurvival("x", 100, 6)
        assertTrue(repo.profile.first().metCreature(EnemyKind.GOLEM))
        assertFalse(repo.profile.first().metCreature(EnemyKind.WARLOCK))
        // Other progress isn't touched.
        repo.migrate()
        assertEquals(3, repo.profile.first().seenCreatures.size)
    }
}
