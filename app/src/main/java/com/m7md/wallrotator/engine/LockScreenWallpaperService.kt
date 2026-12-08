package com.m7md.wallrotator.engine

import android.app.KeyguardManager
import android.app.WallpaperColors
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.Choreographer
import android.view.SurfaceHolder
import androidx.core.content.ContextCompat
import com.m7md.wallrotator.core.model.ClockSettings
import com.m7md.wallrotator.core.model.MediaType
import com.m7md.wallrotator.core.model.RotationSettings
import com.m7md.wallrotator.core.model.RotationTrigger
import com.m7md.wallrotator.core.model.WallpaperItem
import com.m7md.wallrotator.data.library.WallpaperLibrary
import com.m7md.wallrotator.data.notifications.NotificationRepository
import com.m7md.wallrotator.data.rotation.WallpaperRotator
import com.m7md.wallrotator.data.settings.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The lock-screen engine (skill §1): background image/video + clock, all rendered by this
 * WallpaperService on its own Surface — no overlays on top of the system lock screen.
 *
 * - DataStore flows are collected inside the Engine → every change is visible immediately (§2).
 * - The clock springs up and shrinks when notifications arrive (§4).
 * - Analog hands use canvas.rotate with sweep or tick seconds (§5).
 * - Videos loop muted and are paused the moment the wallpaper is hidden (§6).
 */
@AndroidEntryPoint
class LockScreenWallpaperService : WallpaperService() {

    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var library: WallpaperLibrary
    @Inject lateinit var notificationRepository: NotificationRepository
    @Inject lateinit var rotator: WallpaperRotator
    @Inject lateinit var clockRenderer: ClockRenderer
    @Inject lateinit var fontProvider: ClockFontProvider

    /** Shared by every engine of this service: one SCREEN_ON = at most one rotation. */
    private val lastScreenOnRotation = AtomicLong(0L)

    override fun onCreateEngine(): Engine = LockEngine()

    private inner class LockEngine : Engine() {

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val mainHandler = Handler(Looper.getMainLooper())
        private val choreographer: Choreographer = Choreographer.getInstance()
        private val keyguardManager: KeyguardManager? =
            this@LockScreenWallpaperService.getSystemService(KeyguardManager::class.java)

        private var surfaceWidth = 0
        private var surfaceHeight = 0
        private var visibleNow = false
        private var locked = false

        private var clockSettings = ClockSettings()
        private var rotationSettings = RotationSettings()
        private var hasNotifications = false
        private var currentItem: WallpaperItem? = null

        // ── content ──
        private var background: Bitmap? = null
        private var fadingFrom: Bitmap? = null
        private var fading = false
        private var fadeStartNanos = 0L
        private var videoSource: VideoFrameSource? = null
        private var videoFrame: Bitmap? = null
        private var loadJob: Job? = null
        private var wallpaperColors: WallpaperColors? = null

        // ── animation ──
        private val notificationSpring = ClockSpring(NOTIFICATION_STIFFNESS, NOTIFICATION_DAMPING)
        private val clockVisibility = ClockSpring(VISIBILITY_STIFFNESS, VISIBILITY_DAMPING)
        private var frameScheduled = false
        private var lastFrameNanos = 0L

        private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        private val destination = Rect()

        private val frameCallback = Choreographer.FrameCallback { frameTimeNanos -> onFrame(frameTimeNanos) }
        private val tick = Runnable { requestFrame() }

        private val screenReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> onScreenOff()
                    Intent.ACTION_SCREEN_ON -> onScreenOn()
                    Intent.ACTION_USER_PRESENT -> onUserPresent()
                }
            }
        }

        // ───────────────────────── lifecycle ─────────────────────────

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(false)
            locked = keyguardManager?.isKeyguardLocked ?: false
            clockVisibility.snapTo(if (shouldShowClock()) 1f else 0f)

            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            ContextCompat.registerReceiver(
                this@LockScreenWallpaperService,
                screenReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )

            scope.launch {
                withContext(Dispatchers.IO) { fontProvider.prewarm() }
                requestFrame()
            }
            scope.launch {
                settingsRepository.clock.collect { settings ->
                    clockSettings = settings
                    updateNotificationTarget()
                    requestFrame()
                }
            }
            scope.launch {
                settingsRepository.rotation.collect { rotationSettings = it }
            }
            scope.launch {
                notificationRepository.hasNotifications.collect { has ->
                    hasNotifications = has
                    updateNotificationTarget()
                    requestFrame()
                }
            }
            scope.launch {
                library.current.collect { item -> onCurrentChanged(item) }
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            if (width != surfaceWidth || height != surfaceHeight) {
                surfaceWidth = width
                surfaceHeight = height
                releaseVideo()
                background = null
                fadingFrom = null
                fading = false
                loadCurrent()
            }
            requestFrame()
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            super.onSurfaceRedrawNeeded(holder)
            render(currentFadeProgress(System.nanoTime()))
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            stopFrames()
            videoSource?.pause()
            super.onSurfaceDestroyed(holder)
        }

        /** Battery (skill §6): pause video and stop all frame callbacks the moment we are hidden. */
        override fun onVisibilityChanged(visible: Boolean) {
            visibleNow = visible
            if (visible) {
                refreshLockState()
                videoSource?.play()
                lastFrameNanos = 0L
                catchUpIfDue()
                requestFrame()
            } else {
                videoSource?.pause()
                stopFrames()
                notificationSpring.finish()
                clockVisibility.finish()
                if (fading) finishFade()
            }
        }

        override fun onComputeColors(): WallpaperColors? = wallpaperColors

        override fun onDestroy() {
            stopFrames()
            scope.cancel()
            runCatching { this@LockScreenWallpaperService.unregisterReceiver(screenReceiver) }
            releaseVideo()
            background = null
            fadingFrom = null
            super.onDestroy()
        }

        // ───────────────────────── lock state ─────────────────────────

        private fun shouldShowClock(): Boolean = isPreview || locked

        private fun refreshLockState() {
            locked = keyguardManager?.isKeyguardLocked ?: locked
            clockVisibility.target = if (shouldShowClock()) 1f else 0f
        }

        private fun onScreenOff() {
            locked = true
            // Ready before the screen lights up again: no animation the user could miss.
            clockVisibility.snapTo(1f)
            notificationSpring.finish()
        }

        private fun onScreenOn() {
            refreshLockState()
            rotateForScreenOn()
            requestFrame()
        }

        private fun onUserPresent() {
            locked = false
            clockVisibility.target = if (shouldShowClock()) 1f else 0f
            requestFrame()
        }

        private fun updateNotificationTarget() {
            notificationSpring.target =
                if (hasNotifications && clockSettings.reactToNotifications) 1f else 0f
        }

        // ───────────────────────── rotation ─────────────────────────

        private fun rotateForScreenOn() {
            if (isPreview || !rotationSettings.enabled) return
            when (rotationSettings.trigger) {
                RotationTrigger.OnScreenOn -> {
                    val now = SystemClock.elapsedRealtime()
                    val last = lastScreenOnRotation.get()
                    if (now - last >= SCREEN_ON_DEBOUNCE_MS && lastScreenOnRotation.compareAndSet(last, now)) {
                        launchSafely { rotator.advance() }
                    }
                }
                is RotationTrigger.Every -> catchUpIfDue()
            }
        }

        /** Alarms do not wake the device; a missed deadline is honoured as soon as we are seen. */
        private fun catchUpIfDue() {
            if (isPreview) return
            launchSafely { rotator.advanceIfDue(WallpaperRotator.ENGINE_TOLERANCE_MS) }
        }

        private fun launchSafely(block: suspend () -> Unit) {
            scope.launch {
                try {
                    block()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    Log.w(TAG, "Rotation failed", error)
                }
            }
        }

        // ───────────────────────── content loading ─────────────────────────

        private fun onCurrentChanged(item: WallpaperItem?) {
            val unchanged = item != null && item == currentItem && (background != null || videoSource != null)
            currentItem = item
            if (!unchanged) loadCurrent()
        }

        private fun loadCurrent() {
            loadJob?.cancel()
            val item = currentItem
            if (item == null) {
                val snapshot = takeVideoSnapshot()
                releaseVideo()
                crossfadeTo(null, snapshot)
                return
            }
            if (surfaceWidth <= 0 || surfaceHeight <= 0) return
            val file = library.fileOf(item)
            val width = surfaceWidth
            val height = surfaceHeight

            if (item.type == MediaType.VIDEO && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startVideo(file, width, height)
                return
            }
            loadJob = scope.launch {
                val bitmap = withContext(Dispatchers.IO) {
                    when (item.type) {
                        MediaType.IMAGE -> WallpaperBitmapLoader.loadImage(file, width, height)
                        MediaType.VIDEO -> WallpaperBitmapLoader.loadVideoPoster(file, width, height)
                    }
                }
                if (bitmap != null && width == surfaceWidth && height == surfaceHeight) {
                    val snapshot = takeVideoSnapshot()
                    releaseVideo()
                    crossfadeTo(bitmap, snapshot)
                    updateColorsFrom(bitmap)
                }
            }
        }

        private fun startVideo(file: File, width: Int, height: Int) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
            val snapshot = takeVideoSnapshot()
            releaseVideo()
            var firstFrame = true
            val source = VideoFrameSource(
                context = this@LockScreenWallpaperService,
                file = file,
                width = width,
                height = height,
                onFrame = { frame ->
                    if (firstFrame) {
                        firstFrame = false
                        // Fade from the previous wallpaper into the first video frame.
                        fadingFrom = snapshot ?: background
                        background = null
                        fading = true
                        fadeStartNanos = 0L
                    }
                    videoFrame = frame
                    requestFrame()
                },
                onError = { fallbackToPoster(file, width, height) },
            )
            videoSource = source
            if (visibleNow) source.play()
            loadJob = scope.launch {
                val poster = withContext(Dispatchers.IO) { WallpaperBitmapLoader.loadVideoPoster(file, width, height) }
                poster?.let { updateColorsFrom(it) }
            }
        }

        private fun fallbackToPoster(file: File, width: Int, height: Int) {
            releaseVideo()
            loadJob?.cancel()
            loadJob = scope.launch {
                val poster = withContext(Dispatchers.IO) { WallpaperBitmapLoader.loadVideoPoster(file, width, height) }
                if (poster != null) {
                    crossfadeTo(poster, null)
                    updateColorsFrom(poster)
                }
            }
        }

        private fun crossfadeTo(next: Bitmap?, from: Bitmap?) {
            fadingFrom = from ?: background
            background = next
            fading = true
            fadeStartNanos = 0L
            requestFrame()
        }

        private fun finishFade() {
            fading = false
            fadingFrom = null
        }

        /** Software copy of the last video frame, so a later fade does not depend on a closed buffer. */
        private fun takeVideoSnapshot(): Bitmap? =
            videoFrame?.let { frame -> runCatching { frame.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() }

        private fun releaseVideo() {
            videoSource?.release()
            videoSource = null
            videoFrame = null
        }

        private fun updateColorsFrom(bitmap: Bitmap) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return
            scope.launch {
                val colors = withContext(Dispatchers.Default) {
                    WallpaperBitmapLoader.colorSample(bitmap)?.let { sample ->
                        runCatching { WallpaperColors.fromBitmap(sample) }.getOrNull().also { sample.recycle() }
                    }
                }
                if (colors != null) {
                    wallpaperColors = colors
                    notifyColorsChanged()
                }
            }
        }

        // ───────────────────────── frames ─────────────────────────

        private fun requestFrame() {
            if (!visibleNow || frameScheduled) return
            mainHandler.removeCallbacks(tick)
            frameScheduled = true
            choreographer.postFrameCallback(frameCallback)
        }

        private fun stopFrames() {
            frameScheduled = false
            choreographer.removeFrameCallback(frameCallback)
            mainHandler.removeCallbacks(tick)
            lastFrameNanos = 0L
        }

        private fun onFrame(frameTimeNanos: Long) {
            frameScheduled = false
            if (!visibleNow) return

            val dt = if (lastFrameNanos == 0L) {
                DEFAULT_FRAME_SECONDS
            } else {
                ((frameTimeNanos - lastFrameNanos) / NANOS_PER_SECOND).coerceIn(0f, MAX_FRAME_SECONDS)
            }
            lastFrameNanos = frameTimeNanos

            val notificationMoving = notificationSpring.step(dt)
            val visibilityMoving = clockVisibility.step(dt)

            if (fading && fadeStartNanos == 0L) fadeStartNanos = frameTimeNanos
            val fadeProgress = currentFadeProgress(frameTimeNanos)
            render(fadeProgress)
            if (fading && fadeProgress >= 1f) finishFade()

            val clockShown = clockVisibility.value > CLOCK_VISIBLE_EPSILON
            val continuous = notificationMoving || visibilityMoving || fading ||
                (clockShown && clockSettings.needsContinuousFrames)
            if (continuous) requestFrame() else scheduleTick(clockShown)
        }

        /** Idle clock: wake up exactly at the next second (or minute) boundary. */
        private fun scheduleTick(clockShown: Boolean) {
            mainHandler.removeCallbacks(tick)
            if (!clockShown) return
            val now = System.currentTimeMillis()
            val delay = if (clockSettings.showSeconds) {
                MILLIS_PER_SECOND - now % MILLIS_PER_SECOND
            } else {
                MILLIS_PER_MINUTE - now % MILLIS_PER_MINUTE
            }
            mainHandler.postDelayed(tick, delay + TICK_SLOP_MS)
        }

        private fun currentFadeProgress(nowNanos: Long): Float = when {
            !fading -> 1f
            fadeStartNanos == 0L -> 0f
            else -> ((nowNanos - fadeStartNanos) / FADE_DURATION_NANOS).coerceIn(0f, 1f)
        }

        private fun render(fadeProgress: Float) {
            val holder = surfaceHolder ?: return
            val canvas = lockCanvas(holder) ?: return
            try {
                val width = if (surfaceWidth > 0) surfaceWidth else canvas.width
                val height = if (surfaceHeight > 0) surfaceHeight else canvas.height
                destination.set(0, 0, width, height)
                canvas.drawColor(Color.BLACK)

                val base = videoFrame ?: background
                if (fading) {
                    fadingFrom?.let { drawCover(canvas, it, OPAQUE) }
                    base?.let { drawCover(canvas, it, (fadeProgress * OPAQUE).toInt()) }
                } else {
                    base?.let { drawCover(canvas, it, OPAQUE) }
                }

                clockRenderer.draw(
                    canvas = canvas,
                    width = width,
                    height = height,
                    settings = clockSettings,
                    nowMillis = System.currentTimeMillis(),
                    notificationProgress = notificationSpring.value,
                    visibility = clockVisibility.value,
                )
            } catch (error: RuntimeException) {
                Log.w(TAG, "Draw failed", error)
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }

        private fun lockCanvas(holder: SurfaceHolder): Canvas? = try {
            holder.lockHardwareCanvas()
        } catch (_: RuntimeException) {
            try {
                holder.lockCanvas()
            } catch (_: RuntimeException) {
                null
            }
        }

        private fun drawCover(canvas: Canvas, bitmap: Bitmap, alpha: Int) {
            // Hardware bitmaps (video frames) can only be drawn on a hardware canvas.
            if (bitmap.config == Bitmap.Config.HARDWARE && !canvas.isHardwareAccelerated) return
            if (bitmap.isRecycled) return
            bitmapPaint.alpha = alpha.coerceIn(0, OPAQUE)
            canvas.drawBitmap(bitmap, null, destination, bitmapPaint)
            bitmapPaint.alpha = OPAQUE
        }
    }

    private companion object {
        const val TAG = "LockScreenEngine"

        const val NOTIFICATION_STIFFNESS = 260f
        const val NOTIFICATION_DAMPING = 0.62f
        const val VISIBILITY_STIFFNESS = 320f
        const val VISIBILITY_DAMPING = 1f

        const val FADE_DURATION_NANOS = 650_000_000f
        const val NANOS_PER_SECOND = 1_000_000_000f
        const val DEFAULT_FRAME_SECONDS = 1f / 60f
        const val MAX_FRAME_SECONDS = 1f / 15f
        const val CLOCK_VISIBLE_EPSILON = 0.01f
        const val OPAQUE = 255

        const val MILLIS_PER_SECOND = 1_000L
        const val MILLIS_PER_MINUTE = 60_000L
        const val TICK_SLOP_MS = 15L
        const val SCREEN_ON_DEBOUNCE_MS = 2_000L
    }
}
