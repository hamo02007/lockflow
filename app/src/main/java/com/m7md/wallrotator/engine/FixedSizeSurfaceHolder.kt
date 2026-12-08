package com.m7md.wallrotator.engine

import android.graphics.Canvas
import android.graphics.Rect
import android.view.Surface
import android.view.SurfaceHolder

/**
 * Minimal SurfaceHolder around an ImageReader surface.
 * ExoPlayer.setVideoSurfaceHolder() reads getSurfaceFrame() to learn the output size,
 * which the video-effects pipeline needs before it renders any frame.
 */
internal class FixedSizeSurfaceHolder(
    private val surface: Surface,
    private val width: Int,
    private val height: Int,
) : SurfaceHolder {

    private val callbacks = mutableListOf<SurfaceHolder.Callback>()

    override fun addCallback(callback: SurfaceHolder.Callback) {
        callbacks += callback
    }

    override fun removeCallback(callback: SurfaceHolder.Callback) {
        callbacks -= callback
    }

    override fun isCreating(): Boolean = false

    @Deprecated("Ignored by the platform since API 11")
    override fun setType(type: Int) = Unit

    override fun setFixedSize(width: Int, height: Int) = Unit

    override fun setSizeFromLayout() = Unit

    override fun setFormat(format: Int) = Unit

    override fun setKeepScreenOn(screenOn: Boolean) = Unit

    override fun lockCanvas(): Canvas? = null

    override fun lockCanvas(dirty: Rect?): Canvas? = null

    override fun unlockCanvasAndPost(canvas: Canvas) = Unit

    override fun getSurfaceFrame(): Rect = Rect(0, 0, width, height)

    override fun getSurface(): Surface = surface

    /** Tells ExoPlayer the surface is gone before the ImageReader closes. */
    fun notifyDestroyed() {
        callbacks.toList().forEach { it.surfaceDestroyed(this) }
        callbacks.clear()
    }
}
