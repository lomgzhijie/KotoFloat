package com.kotofloat.app.service

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.kotofloat.app.data.TranslationEntry
import kotlin.math.abs

/**
 * Manages the draggable floating bubble and the translucent live-subtitle panel.
 */
class OverlayBubbleController(
    private val context: Context,
    private val windowManager: WindowManager,
    private val callbacks: Callbacks
) {
    interface Callbacks {
        fun onToggleAutoMonitor()
        fun onSingleTranslate()
        fun onOpenRegionSelector()
        fun onOpenReplyDialog()
        fun onClearHistory()
        fun onStopService()
    }

    enum class BubbleStatus(val label: String, val dotColorHex: String) {
        IDLE("待机", "#94A3B8"),
        MONITORING("实时监控中", "#10B981"),
        TRANSLATING("AI 翻译中...", "#F59E0B"),
        ERROR("需检查配置", "#EF4444")
    }

    private var bubbleView: FrameLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var bubbleDotView: View? = null

    private var panelView: LinearLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var brandTitleView: TextView? = null
    private var statusBadgeView: TextView? = null
    private var monitorToggleBtn: TextView? = null
    private var entriesContainer: LinearLayout? = null
    private var entriesScrollView: ScrollView? = null
    private var emptyHintView: TextView? = null

    private var isPanelVisible = false
    private var isMonitoring = false
    private var panelAlpha = 0.92f

    private val overlayType: Int
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    fun show(initialAlpha: Float = 0.92f) {
        panelAlpha = initialAlpha.coerceIn(0.45f, 1.0f)
        if (bubbleView == null) {
            createBubbleView()
        }
        if (panelView == null) {
            createPanelView()
        }
        setPanelVisible(true)
    }

    fun setPanelAlpha(alpha: Float) {
        panelAlpha = alpha.coerceIn(0.45f, 1.0f)
        panelView?.alpha = panelAlpha
    }

    fun setEngineBadge(modeLabel: String) {
        brandTitleView?.text = "⋮⋮ KotoFloat · $modeLabel"
    }

    fun setTemporarilyHiddenForCapture(hidden: Boolean) {
        val visibility = if (hidden) View.INVISIBLE else View.VISIBLE
        if (isPanelVisible) {
            panelView?.visibility = visibility
        }
        bubbleView?.visibility = visibility
    }

    fun updateStatus(status: BubbleStatus, monitoring: Boolean) {
        isMonitoring = monitoring
        bubbleDotView?.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(status.dotColorHex))
            setStroke(dp(2), Color.parseColor("#0F172A"))
        }
        statusBadgeView?.text = status.label
        statusBadgeView?.setTextColor(Color.parseColor(status.dotColorHex))

        monitorToggleBtn?.apply {
            text = if (monitoring) "⏸ 停止实时" else "▶ 实时监控"
            background = GradientDrawable().apply {
                setColor(Color.parseColor(if (monitoring) "#059669" else "#4F46E5"))
                cornerRadius = dp(12).toFloat()
            }
        }
    }

    fun renderHistory(entries: List<TranslationEntry>, statusMessage: String? = null) {
        val container = entriesContainer ?: return
        container.removeAllViews()

        if (entries.isEmpty()) {
            emptyHintView?.visibility = View.VISIBLE
            emptyHintView?.text = statusMessage
                ?: "打开 GRAVITY 或任意日文应用：\n1. 点「框选」框住聊天消息区\n2. 点「实时监控」自动翻译新日语\n3. 点「回复」打中文秒变地道日语"
            return
        }

        emptyHintView?.visibility = View.GONE
        entries.forEachIndexed { idx, entry ->
            container.addView(buildEntryCard(entry), LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                if (idx > 0) topMargin = dp(8)
            })
        }

        if (!statusMessage.isNullOrBlank()) {
            val msgView = TextView(context).apply {
                text = statusMessage
                setTextColor(Color.parseColor("#FBBF24"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(dp(4), dp(6), dp(4), dp(2))
            }
            container.addView(msgView)
        }

        entriesScrollView?.post {
            entriesScrollView?.fullScroll(View.FOCUS_DOWN)
        }
    }

    fun setPanelVisible(visible: Boolean) {
        isPanelVisible = visible
        panelView?.visibility = if (visible) View.VISIBLE else View.GONE
    }

    fun destroy() {
        bubbleView?.let { runCatching { windowManager.removeView(it) } }
        panelView?.let { runCatching { windowManager.removeView(it) } }
        bubbleView = null
        panelView = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createBubbleView() {
        val size = dp(52)
        val wrapper = FrameLayout(context)

        val circle = TextView(context).apply {
            text = "言"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            setTypeface(typeface, Typeface.BOLD)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#4F46E5"), Color.parseColor("#7C3AED"))
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(2), Color.parseColor("#A5B4FC"))
            }
            elevation = dp(6).toFloat()
        }
        wrapper.addView(circle, FrameLayout.LayoutParams(size, size))

        val dotSize = dp(13)
        val dot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#94A3B8"))
                setStroke(dp(2), Color.parseColor("#0F172A"))
            }
        }
        bubbleDotView = dot
        wrapper.addView(dot, FrameLayout.LayoutParams(dotSize, dotSize, Gravity.TOP or Gravity.END))

        val screenWidth = context.resources.displayMetrics.widthPixels
        val params = WindowManager.LayoutParams(
            size,
            size,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenWidth - size - dp(12)
            y = dp(180)
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        var downTime = 0L

        wrapper.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    downTime = System.currentTimeMillis()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = initialX + dx
                    params.y = initialY + dy
                    windowManager.updateViewLayout(wrapper, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val elapsed = System.currentTimeMillis() - downTime
                    if (!moved) {
                        if (elapsed >= 450L) {
                            callbacks.onSingleTranslate()
                        } else {
                            setPanelVisible(!isPanelVisible)
                        }
                    } else {
                        // Gently snap bubble to left or right edge
                        params.x = if (params.x + size / 2 < screenWidth / 2) dp(8) else screenWidth - size - dp(8)
                        windowManager.updateViewLayout(wrapper, params)
                    }
                    true
                }
                else -> false
            }
        }

        windowManager.addView(wrapper, params)
        bubbleView = wrapper
        bubbleParams = params
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createPanelView() {
        val screenWidth = context.resources.displayMetrics.widthPixels
        val panelWidth = (screenWidth * 0.88f).toInt().coerceAtLeast(dp(280))

        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            alpha = panelAlpha
            setPadding(dp(12), dp(10), dp(12), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EE0F172A"))
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), Color.parseColor("#334155"))
            }
            elevation = dp(10).toFloat()
        }

        // Draggable header bar
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(8))
        }

        val brand = TextView(context).apply {
            text = "⋮⋮ KotoFloat"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTypeface(typeface, Typeface.BOLD)
        }
        brandTitleView = brand

        val statusBadge = TextView(context).apply {
            text = "待机"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(dp(10), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        statusBadgeView = statusBadge

        val clearBtn = TextView(context).apply {
            text = "清空"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(dp(8), dp(2), dp(8), dp(2))
            setOnClickListener { callbacks.onClearHistory() }
        }
        val minBtn = TextView(context).apply {
            text = "—"
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(8), dp(2), dp(8), dp(2))
            setOnClickListener { setPanelVisible(false) }
        }
        val stopBtn = TextView(context).apply {
            text = "✕"
            setTextColor(Color.parseColor("#F87171"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(8), dp(2), dp(4), dp(2))
            setOnClickListener { callbacks.onStopService() }
        }

        header.addView(brand)
        header.addView(statusBadge)
        header.addView(clearBtn)
        header.addView(minBtn)
        header.addView(stopBtn)
        panel.addView(header)

        // Action pills row
        val controlsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val liveBtn = makeControlPill("▶ 实时监控", "#4F46E5") { callbacks.onToggleAutoMonitor() }
        monitorToggleBtn = liveBtn
        val onceBtn = makeControlPill("译一次", "#1E293B", strokeHex = "#475569") { callbacks.onSingleTranslate() }
        val regionBtn = makeControlPill("框选", "#1E293B", strokeHex = "#475569") { callbacks.onOpenRegionSelector() }
        val replyBtn = makeControlPill("💬 回复", "#7C3AED") { callbacks.onOpenReplyDialog() }

        controlsRow.addView(liveBtn, pillLayoutParams(weight = 1.25f))
        controlsRow.addView(onceBtn, pillLayoutParams(weight = 0.9f, marginStartDp = 6))
        controlsRow.addView(regionBtn, pillLayoutParams(weight = 0.78f, marginStartDp = 6))
        controlsRow.addView(replyBtn, pillLayoutParams(weight = 1.0f, marginStartDp = 6))

        panel.addView(controlsRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) })

        // Subtitle feed scroll area
        val scrollView = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
        }
        entriesScrollView = scrollView

        val feedWrapper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val emptyHint = TextView(context).apply {
            text = "打开 GRAVITY 或任意日文应用：\n1. 点「框选」框住聊天消息区\n2. 点「实时监控」自动翻译新日语\n3. 点「回复」打中文秒变地道日语"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        emptyHintView = emptyHint

        val listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        entriesContainer = listContainer

        feedWrapper.addView(emptyHint)
        feedWrapper.addView(listContainer)
        scrollView.addView(feedWrapper)

        panel.addView(scrollView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(195)
        ))

        val params = WindowManager.LayoutParams(
            panelWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (screenWidth - panelWidth) / 2
            y = dp(72)
        }

        // Allow dragging the panel by its header bar
        var startX = 0
        var startY = 0
        var downX = 0f
        var downY = 0f
        header.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    downX = event.rawX
                    downY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - downX).toInt()
                    params.y = startY + (event.rawY - downY).toInt()
                    windowManager.updateViewLayout(panel, params)
                    true
                }
                else -> false
            }
        }

        windowManager.addView(panel, params)
        panelView = panel
        panelParams = params
    }

    private fun buildEntryCard(entry: TranslationEntry): View {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#334155"))
            }
            setOnClickListener {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("KotoFloat Translation", entry.translatedChinese))
                Toast.makeText(context, "已复制译文", Toast.LENGTH_SHORT).show()
            }
        }

        // Chinese translation (primary)
        val zhView = TextView(context).apply {
            text = entry.translatedChinese
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setLineSpacing(dp(2).toFloat(), 1f)
        }
        card.addView(zhView)

        // Tone + slang badge row
        if (entry.toneNote.isNotBlank() || entry.slangNote.isNotBlank()) {
            val metaText = buildString {
                if (entry.toneNote.isNotBlank()) append("「${entry.toneNote}」")
                if (entry.slangNote.isNotBlank()) {
                    if (isNotEmpty()) append("  ")
                    append("💡 ${entry.slangNote}")
                }
            }
            val metaView = TextView(context).apply {
                text = metaText
                setTextColor(Color.parseColor("#FCD34D"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding(0, dp(4), 0, 0)
            }
            card.addView(metaView)
        }

        // Original Japanese (subtle reference)
        val jpView = TextView(context).apply {
            text = entry.sourceJapanese.replace("\n", " / ")
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            maxLines = 2
            setPadding(0, dp(3), 0, 0)
        }
        card.addView(jpView)

        return card
    }

    private fun makeControlPill(
        label: String,
        bgHex: String,
        strokeHex: String? = null,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(6), dp(7), dp(6), dp(7))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = dp(12).toFloat()
                if (strokeHex != null) {
                    setStroke(dp(1), Color.parseColor(strokeHex))
                }
            }
            setOnClickListener { onClick() }
        }
    }

    private fun pillLayoutParams(weight: Float, marginStartDp: Int = 0): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight).apply {
            if (marginStartDp > 0) marginStart = dp(marginStartDp)
        }
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
