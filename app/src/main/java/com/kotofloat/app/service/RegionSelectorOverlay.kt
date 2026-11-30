package com.kotofloat.app.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.kotofloat.app.data.CaptureRegion
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Full-screen interactive overlay allowing the user to drag-select the chat region
 * (e.g. GRAVITY / LINE message feed) for live OCR monitoring.
 */
class RegionSelectorOverlay(
    private val context: Context,
    private val windowManager: WindowManager,
    initialRegion: CaptureRegion,
    private val onConfirm: (CaptureRegion) -> Unit,
    private val onCancel: () -> Unit
) {
    private var rootView: FrameLayout? = null
    private var currentRegion: CaptureRegion = initialRegion

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (rootView != null) return

        val container = FrameLayout(context)
        val selectionCanvas = SelectionCanvasView(context, currentRegion) { updated ->
            currentRegion = updated
        }
        container.addView(
            selectionCanvas,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        // Top tip pill
        val tipView = TextView(context).apply {
            text = "在屏幕上拖动框选聊天区域（如日语消息区）"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC0F172A"))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.parseColor("#6366F1"))
            }
        }
        container.addView(
            tipView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply {
                topMargin = dp(48)
            }
        )

        // Bottom action bar
        val bottomBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E60F172A"))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.parseColor("#334155"))
            }
        }

        val cancelBtn = makeActionButton("取消", "#334155") {
            dismiss()
            onCancel()
        }
        val resetBtn = makeActionButton("默认聊天区", "#475569") {
            currentRegion = CaptureRegion()
            selectionCanvas.setNormalizedRegion(currentRegion)
        }
        val confirmBtn = makeActionButton("确认区域", "#4F46E5") {
            val result = currentRegion
            dismiss()
            onConfirm(result)
        }

        bottomBar.addView(cancelBtn)
        bottomBar.addView(spacer(dp(8)))
        bottomBar.addView(resetBtn)
        bottomBar.addView(spacer(dp(8)))
        bottomBar.addView(confirmBtn)

        container.addView(
            bottomBar,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply {
                bottomMargin = dp(48)
            }
        )

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )

        windowManager.addView(container, params)
        rootView = container
    }

    fun dismiss() {
        rootView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        rootView = null
    }

    private fun makeActionButton(label: String, bgHex: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = dp(16).toFloat()
            }
            setOnClickListener { onClick() }
        }
    }

    private fun spacer(widthPx: Int): View = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(widthPx, 1)
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    private class SelectionCanvasView(
        context: Context,
        initialRegion: CaptureRegion,
        private val onRegionChanged: (CaptureRegion) -> Unit
    ) : View(context) {

        private var region: CaptureRegion = initialRegion
        private var startX = 0f
        private var startY = 0f
        private var isDragging = false

        private val dimPaint = Paint().apply {
            color = Color.parseColor("#88020617")
            style = Paint.Style.FILL
        }

        private val clearFillPaint = Paint().apply {
            color = Color.parseColor("#224F46E5")
            style = Paint.Style.FILL
        }

        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
            style = Paint.Style.STROKE
            strokeWidth = 6f
            pathEffect = DashPathEffect(floatArrayOf(18f, 10f), 0f)
        }

        private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#818CF8")
            style = Paint.Style.FILL
        }

        fun setNormalizedRegion(newRegion: CaptureRegion) {
            region = newRegion
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat().coerceAtLeast(1f)
            val h = height.toFloat().coerceAtLeast(1f)

            val rect = RectF(
                region.left * w,
                region.top * h,
                region.right * w,
                region.bottom * h
            )

            // Draw dimmed area outside selection
            canvas.drawRect(0f, 0f, w, rect.top, dimPaint)
            canvas.drawRect(0f, rect.bottom, w, h, dimPaint)
            canvas.drawRect(0f, rect.top, rect.left, rect.bottom, dimPaint)
            canvas.drawRect(rect.right, rect.top, w, rect.bottom, dimPaint)

            // Highlight selected rectangle
            canvas.drawRect(rect, clearFillPaint)
            canvas.drawRect(rect, borderPaint)

            // Corner dots
            val r = 10f
            canvas.drawCircle(rect.left, rect.top, r, cornerPaint)
            canvas.drawCircle(rect.right, rect.top, r, cornerPaint)
            canvas.drawCircle(rect.left, rect.bottom, r, cornerPaint)
            canvas.drawCircle(rect.right, rect.bottom, r, cornerPaint)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            val w = width.toFloat().coerceAtLeast(1f)
            val h = height.toFloat().coerceAtLeast(1f)
            val x = event.x.coerceIn(0f, w)
            val y = event.y.coerceIn(0f, h)

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = x
                    startY = y
                    isDragging = true
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (isDragging && (abs(x - startX) > 20f || abs(y - startY) > 20f)) {
                        val left = min(startX, x) / w
                        val top = min(startY, y) / h
                        val right = max(startX, x) / w
                        val bottom = max(startY, y) / h
                        val candidate = CaptureRegion(left, top, right, bottom)
                        if (candidate.isValid()) {
                            region = candidate
                            onRegionChanged(region)
                            invalidate()
                        }
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isDragging = false
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }
}
