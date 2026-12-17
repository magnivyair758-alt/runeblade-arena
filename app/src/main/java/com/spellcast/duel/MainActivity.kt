package com.spellcast.duel

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.spellcast.duel.audio.Haptics
import com.spellcast.duel.audio.SoundEngine
import com.spellcast.duel.ui.AppGraph
import com.spellcast.duel.ui.AppRoot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppGraph.init(this)
        Haptics.init(this)
        SoundEngine.init()
        lifecycleScope.launch {
            AppGraph.repo.migrate()
            val p = AppGraph.repo.profile.first()
            SoundEngine.setVolumes(p.musicVolume, p.sfxVolume, p.voiceVolume)
            Haptics.enabled = p.haptics
        }
        hideSystemBars()
        setContent { AppRoot() }
    }

    override fun onStart() {
        super.onStart()
        SoundEngine.resume()
        SoundEngine.setAmbient(true)
    }

    override fun onStop() {
        SoundEngine.setAmbient(false)
        SoundEngine.setPen(false)
        SoundEngine.pause()
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    /** Fullscreen immersive mode; bars come back temporarily with a swipe. */
    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
