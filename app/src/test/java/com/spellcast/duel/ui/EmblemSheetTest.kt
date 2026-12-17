package com.spellcast.duel.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Every menu emblem draws something; a contact sheet is saved for review. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class EmblemSheetTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun allEmblemsDraw() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            Column(Modifier.background(Color(0xFF140A26))) {
                for (row in EmblemKind.entries.chunked(4)) Row {
                    for (k in row) Column {
                        Emblem(k, Modifier.size(100.dp))
                        Text(k.name, color = Color.White, fontSize = 10.sp)
                    }
                }
            }
        }
        rule.mainClock.advanceTimeBy(1200)
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File("build/snapshots").mkdirs()
        java.io.FileOutputStream(File("build/snapshots/emblems.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // each emblem cell has plenty of non-background pixels
        val cell = (100 * 2)
        for ((i, k) in EmblemKind.entries.withIndex()) {
            val x0 = (i % 4) * cell
            val y0 = (i / 4) * (cell + 30)
            var lit = 0
            for (y in y0 until y0 + cell step 4) for (x in x0 until x0 + cell step 4) {
                val p = bmp.getPixel(x, y)
                if (((p shr 16) and 0xFF) + ((p shr 8) and 0xFF) + (p and 0xFF) > 200) lit++
            }
            assertTrue("$k is nearly empty ($lit)", lit > 150)
        }
    }
}
