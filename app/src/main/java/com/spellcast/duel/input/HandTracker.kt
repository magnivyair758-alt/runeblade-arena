package com.spellcast.duel.input

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.hypot

enum class HandStatus { IDLE, STARTING, RUNNING, NO_MODEL, FAILED }

/**
 * One hand. Coordinates are normalized (0..1) in the upright, mirrored camera image
 * (the same orientation the user sees in the front camera preview).
 */
class HandObs(
    val tipX: Float,
    val tipY: Float,
    /** Thumb-to-index distance divided by palm length. Small = pinching. */
    val pinch: Float,
    /** True for the user's real left hand. */
    val left: Boolean,
)

/** All hands seen in one camera frame (0, 1 or 2). */
class HandFrame(
    val hands: List<HandObs>,
    val imageW: Int,
    val imageH: Int,
    val timeMs: Long,
) {
    val present: Boolean get() = hands.isNotEmpty()
}

/**
 * Front camera (CameraX) + MediaPipe Hand Landmarker in LIVE_STREAM mode.
 * Results land in [latest]; the game loop polls it every frame on the main thread.
 */
class HandTracker(private val context: Context) {
    private val _status = MutableStateFlow(HandStatus.IDLE)
    val status: StateFlow<HandStatus> = _status

    val latest = AtomicReference<HandFrame?>(null)
    var usingGpu = false
        private set

    /** How many hands the landmarker tracks: 2, or 1 after a performance fallback. */
    @Volatile var maxHands = 2
        private set
    private val _downgraded = MutableStateFlow(false)
    /** True once two-hand tracking was turned off because the device was too slow. */
    val downgraded: StateFlow<Boolean> = _downgraded
    /** Game frame rate reported by the scene, used for the performance fallback. */
    @Volatile var renderFps = 60f
    /** Detection results per second (debug display). */
    @Volatile var detectionFps = 0f
        private set
    private var windowStart = 0L
    private var windowCount = 0
    private var slowWindows = 0
    private var firstResultAt = 0L

    private var landmarker: HandLandmarker? = null
    private var executor: ExecutorService? = null
    private var provider: ProcessCameraProvider? = null
    @Volatile private var lastTs = 0L
    @Volatile private var stopped = false
    @Volatile private var frameW = 480
    @Volatile private var frameH = 640

    fun start(owner: LifecycleOwner, previewView: PreviewView) {
        if (executor != null) return
        stopped = false
        if (!modelAvailable(context)) {
            _status.value = HandStatus.NO_MODEL
            return
        }
        _status.value = HandStatus.STARTING
        val exec = Executors.newSingleThreadExecutor()
        executor = exec
        exec.execute {
            val lm = createLandmarker()
            if (lm == null) {
                _status.value = HandStatus.FAILED
                return@execute
            }
            if (stopped) { lm.close(); return@execute }
            landmarker = lm
            ContextCompat.getMainExecutor(context).execute { bindCamera(owner, previewView, exec) }
        }
    }

    private fun createLandmarker(): HandLandmarker? {
        val prefs = context.getSharedPreferences("hand_tracker", Context.MODE_PRIVATE)
        // If a previous GPU initialization crashed the process, never try the GPU again.
        val gpuCrashed = prefs.getBoolean("gpu_init_pending", false)
        if (!gpuCrashed) {
            prefs.edit().putBoolean("gpu_init_pending", true).commit()
            val gpu = build(Delegate.GPU, maxHands)
            prefs.edit().putBoolean("gpu_init_pending", false).commit()
            if (gpu != null) { usingGpu = true; return gpu }
        }
        usingGpu = false
        return build(Delegate.CPU, maxHands)
    }

    private fun build(delegate: Delegate, hands: Int): HandLandmarker? = try {
        val base = BaseOptions.builder()
            .setModelAssetPath(MODEL)
            .setDelegate(delegate)
            .build()
        val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumHands(hands)
            .setMinHandDetectionConfidence(0.5f)
            .setMinHandPresenceConfidence(0.5f)
            .setMinTrackingConfidence(0.5f)
            .setResultListener { result: HandLandmarkerResult, _: MPImage -> onResult(result) }
            .setErrorListener { _ -> }
            .build()
        HandLandmarker.createFromOptions(context, options)
    } catch (_: Throwable) {
        null
    }

    private fun bindCamera(owner: LifecycleOwner, previewView: PreviewView, exec: ExecutorService) {
        if (stopped) return
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (stopped) return@addListener
            try {
                val cp = future.get()
                provider = cp
                val selector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                    )
                    .build()
                val preview = Preview.Builder().setResolutionSelector(selector).build()
                preview.setSurfaceProvider(previewView.surfaceProvider)
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(selector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                analysis.setAnalyzer(exec) { proxy -> analyze(proxy) }
                cp.unbindAll()
                cp.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
                _status.value = HandStatus.RUNNING
            } catch (_: Throwable) {
                _status.value = HandStatus.FAILED
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun analyze(proxy: ImageProxy) {
        try {
            val lm = landmarker
            if (lm == null || stopped) return
            val raw = proxy.toBitmap()
            val rotation = proxy.imageInfo.rotationDegrees
            // Rotate upright and mirror, so the image matches the front camera preview.
            val m = Matrix()
            m.postRotate(rotation.toFloat())
            m.postScale(-1f, 1f)
            val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
            frameW = upright.width
            frameH = upright.height
            var ts = SystemClock.uptimeMillis()
            if (ts <= lastTs) ts = lastTs + 1
            lastTs = ts
            lm.detectAsync(BitmapImageBuilder(upright).build(), ts)
        } catch (_: Throwable) {
        } finally {
            proxy.close()
        }
    }

    private fun onResult(result: HandLandmarkerResult) {
        val all = result.landmarks()
        val labels = result.handedness()
        val out = ArrayList<HandObs>(2)
        for ((i, lm) in all.withIndex()) {
            if (lm.size < 21) continue
            val tip = lm[8]
            val thumb = lm[4]
            val wrist = lm[0]
            val mcp = lm[9]
            // Use pixel space so the ratio is independent of the image aspect ratio.
            val palm = hypot((wrist.x() - mcp.x()) * frameW, (wrist.y() - mcp.y()) * frameH).coerceAtLeast(1f)
            val pinch = hypot((thumb.x() - tip.x()) * frameW, (thumb.y() - tip.y()) * frameH) / palm
            val label = labels.getOrNull(i)?.firstOrNull()?.categoryName() ?: ""
            out.add(HandObs(tip.x(), tip.y(), pinch, isUserLeft(label, wrist.x())))
        }
        // Two hands with the same label: trust their positions instead (mirrored view: the
        // user's left hand is on the left side of the image).
        if (out.size == 2 && out[0].left == out[1].left) {
            val firstIsLeft = out[0].tipX < out[1].tipX
            out[0] = HandObs(out[0].tipX, out[0].tipY, out[0].pinch, firstIsLeft)
            out[1] = HandObs(out[1].tipX, out[1].tipY, out[1].pinch, !firstIsLeft)
        }
        latest.set(HandFrame(out, frameW, frameH, result.timestampMs()))
        trackPerformance()
    }

    /**
     * MediaPipe labels handedness assuming a mirrored (selfie) image. We mirror the front camera
     * frames ourselves before detection, so its label already names the user's real hand. If a
     * label is missing, fall back to the side of the image the wrist is on.
     */
    private fun isUserLeft(label: String, wristX: Float): Boolean = when {
        label.equals("Left", ignoreCase = true) -> LABELS_MATCH_USER
        label.equals("Right", ignoreCase = true) -> !LABELS_MATCH_USER
        else -> wristX < 0.5f
    }

    /**
     * Two-hand tracking costs about twice the inference time. If detection or the game frame
     * rate stays too low for a few seconds, rebuild the landmarker for one hand.
     */
    private fun trackPerformance() {
        val now = SystemClock.uptimeMillis()
        if (firstResultAt == 0L) { firstResultAt = now; windowStart = now }
        windowCount++
        val span = now - windowStart
        if (span < 1000) return
        detectionFps = windowCount * 1000f / span
        windowStart = now
        windowCount = 0
        if (maxHands < 2 || now - firstResultAt < 4000) return
        val slow = detectionFps < MIN_DETECTION_FPS || renderFps < MIN_RENDER_FPS
        slowWindows = if (slow) slowWindows + 1 else 0
        if (slowWindows >= 3) downgradeToOneHand()
    }

    private fun downgradeToOneHand() {
        val exec = executor ?: return
        maxHands = 1
        _downgraded.value = true
        exec.execute {
            if (stopped) return@execute
            val one = build(if (usingGpu) Delegate.GPU else Delegate.CPU, 1) ?: return@execute
            val old = landmarker
            landmarker = one
            try { old?.close() } catch (_: Throwable) {}
        }
    }

    fun stop() {
        stopped = true
        try { provider?.unbindAll() } catch (_: Throwable) {}
        provider = null
        val exec = executor
        executor = null
        val lm = landmarker
        landmarker = null
        if (exec != null) {
            // Close the landmarker on its own thread so no detectAsync call can race with it.
            exec.execute { try { lm?.close() } catch (_: Throwable) {} }
            exec.shutdown()
        } else {
            try { lm?.close() } catch (_: Throwable) {}
        }
        latest.set(null)
        _status.value = HandStatus.IDLE
    }

    companion object {
        const val MODEL = "hand_landmarker.task"
        /** See [isUserLeft]: true because frames are mirrored before detection. */
        const val LABELS_MATCH_USER = true
        const val MIN_DETECTION_FPS = 12f
        const val MIN_RENDER_FPS = 28f

        fun modelAvailable(context: Context): Boolean = try {
            context.assets.open(MODEL).use { it.read() >= 0 }
        } catch (_: Throwable) {
            false
        }
    }
}

/**
 * Turns one hand into pen strokes for one [CastInput] slot: maps camera coordinates to the
 * screen (FILL_CENTER crop), smooths the fingertip with its own One Euro filters and detects
 * pinches with hysteresis.
 */
class HandPen(private val input: CastInput, val slot: Int) {
    private val fx = OneEuroFilter()
    private val fy = OneEuroFilter()
    private var pinched = false
    private var releaseFrames = 0
    var lastX = 0f
        private set
    var lastY = 0f
        private set
    var lastSeenMs = 0L
        private set

    val drawing: Boolean get() = pinched

    fun update(obs: HandObs?, frame: HandFrame, viewW: Int, viewH: Int) {
        if (obs == null) {
            lost()
            return
        }
        lastSeenMs = SystemClock.uptimeMillis()
        // FILL_CENTER: scale the image to cover the view, crop the overflow equally.
        val scale = maxOf(viewW.toFloat() / frame.imageW, viewH.toFloat() / frame.imageH)
        val offX = (frame.imageW * scale - viewW) / 2f
        val offY = (frame.imageH * scale - viewH) / 2f
        val sx = obs.tipX * frame.imageW * scale - offX
        val sy = obs.tipY * frame.imageH * scale - offY
        val t = frame.timeMs / 1000.0
        val x = fx.filter(sx, t)
        val y = fy.filter(sy, t)
        lastX = x; lastY = y
        val cursor = input.cursor(slot)
        cursor.visible = true
        cursor.x = x
        cursor.y = y

        if (!pinched) {
            if (obs.pinch < PINCH_DOWN) {
                pinched = true
                releaseFrames = 0
                cursor.pinching = true
                input.begin(slot, x, y, InputSource.AIR)
            }
        } else {
            if (obs.pinch > PINCH_UP) {
                releaseFrames++
                if (releaseFrames >= 2) {
                    pinched = false
                    cursor.pinching = false
                    input.end(slot)
                    return
                }
            } else {
                releaseFrames = 0
            }
            input.move(slot, x, y)
        }
    }

    /** The hand left the frame: finish its stroke. */
    fun lost() {
        input.cursor(slot).visible = false
        if (pinched) { pinched = false; input.cursor(slot).pinching = false; input.end(slot) }
        fx.reset(); fy.reset()
    }

    fun reset() {
        if (pinched) input.cancel(slot)
        pinched = false
        val c = input.cursor(slot)
        c.pinching = false
        c.visible = false
        fx.reset(); fy.reset()
    }

    companion object {
        const val PINCH_DOWN = 0.28f
        const val PINCH_UP = 0.42f
    }
}

/**
 * Routes up to two tracked hands to two pens: slot [CastInput.LEFT] for the user's left hand
 * and [CastInput.RIGHT] for the right hand. A hand that is mid-stroke keeps its slot even if
 * MediaPipe briefly flips its handedness label.
 */
class TwoHandPen(input: CastInput) {
    private val pens = arrayOf(HandPen(input, CastInput.LEFT), HandPen(input, CastInput.RIGHT))
    private var lastTime = -1L

    /** True when a hand was seen in the last 0.6 s. */
    val handRecentlyVisible: Boolean
        get() = pens.any { SystemClock.uptimeMillis() - it.lastSeenMs < 600 }

    fun update(frame: HandFrame?, viewW: Int, viewH: Int) {
        if (frame == null || frame.timeMs == lastTime) return
        lastTime = frame.timeMs
        val hands = frame.hands
        var left: HandObs? = hands.firstOrNull { it.left }
        var right: HandObs? = hands.firstOrNull { !it.left }
        if (hands.size == 1) {
            // Keep continuity: one hand that is close to the other pen's stroke stays with it.
            val h = hands[0]
            val mine = if (h.left) pens[0] else pens[1]
            val other = if (h.left) pens[1] else pens[0]
            if (!mine.drawing && other.drawing) {
                val scale = maxOf(viewW.toFloat() / frame.imageW, viewH.toFloat() / frame.imageH)
                val sx = h.tipX * frame.imageW * scale - (frame.imageW * scale - viewW) / 2f
                val sy = h.tipY * frame.imageH * scale - (frame.imageH * scale - viewH) / 2f
                if (kotlin.math.hypot(sx - other.lastX, sy - other.lastY) < viewW * 0.18f) {
                    if (h.left) { left = null; right = h } else { right = null; left = h }
                }
            }
        }
        pens[0].update(left, frame, viewW, viewH)
        pens[1].update(right, frame, viewW, viewH)
    }

    fun reset() { pens.forEach { it.reset() } }
}
