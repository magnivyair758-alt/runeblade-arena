package com.spellcast.duel

import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class LangTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @After
    fun back() = Lang.setForTest(context, Lang.Code.HE)

    @Test
    fun hebrewIsTheDefaultAndEnglishCanBeChosen() {
        assertEquals(Lang.Code.HE, Lang.saved(context))
        Lang.init(context)
        assertEquals("חזרה", tr(R.string.theme_back))
        Lang.setForTest(context, Lang.Code.EN)
        assertEquals("Back", tr(R.string.theme_back))
        assertEquals("Defeat Dragon to open the gate", tr(R.string.megagate_defeat_x_to_open_the_gate, "Dragon"))
    }

    /** Both files hold the same keys with the same placeholders (lint checks this too). */
    @Test
    fun translationsMatch() {
        fun read(p: String): Map<String, String> {
            val s = File(p).readText()
            return Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL).findAll(s).associate { it.groupValues[1] to it.groupValues[2] }
        }
        val en = read("src/main/res/values/strings.xml")
        val he = read("src/main/res/values-iw/strings.xml")
        assertEquals(en.keys, he.keys)
        val ph = Regex("%\\d+\\\$s")
        for ((k, v) in en) {
            assertEquals(k, ph.findAll(v).map { it.value }.toSet(), ph.findAll(he[k]!!).map { it.value }.toSet())
            assertTrue("$k has Hebrew in English", !Regex("[א-ת]").containsMatchIn(v) || k == "app_name" || k.startsWith("lang_"))
        }
    }
}
