package com.kotofloat.app.capture

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.WindowManager
import com.kotofloat.app.data.CaptureRegion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Keeps a single reusable MediaProjection + VirtualDisplay + ImageReader session alive
 * (required for smooth Android 14/15 compatibility without repeated consent dialogs).
 */
class ScreenCaptureManager(private val context: Context) {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null
    private var handler: Handler? = null

    private var screenWidth: Int = 1080
    private var screenHeight: Int = 1920
    private var screenDensity: Int = DisplayMetrics.DENSITY_DEFAULT

    private var onProjectionStopped: (() -> Unit)? = null

    val isReady: Boolean
        get() = mediaProjection != null && imageReader != null

    fun start(resultCode: Int, data: Intent, onStopped: () -> Unit) {
        stop()
        onProjectionStopped = onStopped

        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        screenWidth = metrics.widthPixels.coerceAtLeast(360)
        screenHeight = metrics.heightPixels.coerceAtLeast(640)
        screenDensity = metrics.densityDpi

        val thread = HandlerThread("KotoFloatCapture").apply { start() }
        handlerThread = thread
        val bgHandler = Handler(thread.looper)
        handler = bgHandler

        val projectionManager =
            context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = projectionManager.getMediaProjection(resultCode, data)
            ?: throw IllegalStateException("无法获取系统录屏会话")
        mediaProjection = projection

        // Required on Android 14+ BEFORE createVirtualDisplay
        projection.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() {
                    stop()
                    onProjectionStopped?.invoke()
                }
            },
            bgHandler
        )

        val reader = ImageReader.newInstance(
            screenWidth,
            screenHeight,
            PixelFormat.RGBA_8888,
            2
        )
        imageReader = reader

        virtualDisplay = projection.createVirtualDisplay(
            "KotoFloatScreenCapture",
            screenWidth,
            screenHeight,
            screenDensity,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            bgHandler
        )
    }

    suspend fun captureBitmap(region: CaptureRegion? = null): Bitmap? = withContext(Dispatchers.Default) {
        val reader = imageReader ?: return@withContext null

        // Retry briefly in case the VirtualDisplay hasn't pushed a fresh frame yet
        var image = reader.acquireLatestImage()
        var attempts = 0
        while (image == null && attempts < 5) {
            delay(60)
            image = reader.acquireLatestImage()
            attempts++
        }
        val activeImage = image ?: return@withContext null

        try {
            val plane = activeImage.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * screenWidth

            val paddedWidth = screenWidth + rowPadding / pixelStride
            val fullBitmap = Bitmap.createBitmap(paddedWidth, screenHeight, Bitmap.Config.ARGB_8888)
            fullBitmap.copyPixelsFromBuffer(buffer)

            val croppedFull = if (paddedWidth != screenWidth) {
                Bitmap.createBitmap(fullBitmap, 0, 0, screenWidth, screenHeight).also {
                    fullBitmap.recycle()
                }
            } else {
                fullBitmap
            }

            if (region == null || !region.isValid()) {
                return@withContext croppedFull
            }

            val left = (region.left * screenWidth).roundToInt().coerceIn(0, screenWidth - 1)
            val top = (region.top * screenHeight).roundToInt().coerceIn(0, screenHeight - 1)
            val right = (region.right * screenWidth).roundToInt().coerceIn(left + 1, screenWidth)
            val bottom = (region.bottom * screenHeight).roundToInt().coerceIn(top + 1, screenHeight)

            val width = (right - left).coerceAtLeast(1)
            val height = (bottom - top).coerceAtLeast(1)

            Bitmap.createBitmap(croppedFull, left, top, width, height).also {
                if (it !== croppedFull) croppedFull.recycle()
            }
        } finally {
            activeImage.close()
        }
    }

    fun stop() {
        virtualDisplay?.release()
        virtualDisplay = null

        imageReader?.close()
        imageReader = null

        mediaProjection?.stop()
        mediaProjection = null

        handlerThread?.quitSafely()
        handlerThread = null
        handler = null
    }
}
