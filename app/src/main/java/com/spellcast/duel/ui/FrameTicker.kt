package com.spellcast.duel.ui

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState

/**
 * Calls [onFrame] with the seconds since the last frame, every display frame while on screen
 * (like GameView: Choreographer on a device, a 16 ms timed loop under Robolectric, whose
 * vsyncs fire instantly). Unlike a withFrameNanos loop, this doesn't keep Compose busy.
 */
@Composable
internal fun FrameTicker(key: Any?, onFrame: (dt: Float) -> Unit) {
    val callback = rememberUpdatedState(onFrame)
    DisposableEffect(key) {
        val underTest = android.os.Build.FINGERPRINT == "robolectric"
        val handler = Handler(Looper.getMainLooper())
        var running = true
        var last = 0L
        lateinit var next: () -> Unit
        fun step(now: Long) {
            if (!running) return
            val dt = if (last == 0L) 1f / 60f else ((now - last) / 1e9f).coerceIn(0f, 0.1f)
            last = now
            callback.value(dt)
            next()
        }
        val frame = Choreographer.FrameCallback { step(it) }
        val timed = Runnable { step(SystemClock.uptimeMillis() * 1_000_000L) }
        next = { if (underTest) handler.postDelayed(timed, 16) else Choreographer.getInstance().postFrameCallback(frame) }
        next()
        onDispose {
            running = false
            Choreographer.getInstance().removeFrameCallback(frame)
            handler.removeCallbacks(timed)
        }
    }
}
