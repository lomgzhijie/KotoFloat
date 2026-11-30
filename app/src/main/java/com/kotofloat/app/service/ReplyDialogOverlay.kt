package com.kotofloat.app.service

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.kotofloat.app.data.ReplyResult
import com.kotofloat.app.data.ReplyTone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Focusable floating modal allowing users to type Chinese and immediately generate
 * natural Japanese chat replies with one-tap copy.
 */
class ReplyDialogOverlay(
    private val context: Context,
    private val windowManager: WindowManager,
    private val scope: CoroutineScope,
    private var selectedTone: ReplyTone,
    private val lastReceivedJapanese: String,
    private val onGenerate: suspend (chineseText: String, tone: ReplyTone) -> Result<ReplyResult>,
    private val onDismissed: () -> Unit
) {
    private var rootView: View? = null
    private var latestJapaneseResult: String = ""

    fun show() {
        if (rootView != null) return

        val backdrop = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#88020617"))
            setOnClickListener { dismiss() }
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F50F172A"))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.parseColor("#4F46E5"))
            }
            setOnClickListener { /* Consume clicks inside card */ }
        }

        // Header row
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(context).apply {
            text = "💬 中文 → 地道日语回复"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtn = TextView(context).apply {
            text = "✕"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(dp(10), dp(4), dp(4), dp(4))
            setOnClickListener { dismiss() }
        }
        header.addView(title)
        header.addView(closeBtn)
        card.addView(header)

        // Optional context preview
        if (lastReceivedJapanese.isNotBlank()) {
            val ctxPreview = TextView(context).apply {
                text = "对方刚发：${lastReceivedJapanese.replace("\n", " ").take(46)}"
                setTextColor(Color.parseColor("#94A3B8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1E293B"))
                    cornerRadius = dp(10).toFloat()
                }
            }
            card.addView(ctxPreview, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) })
        }

        // Tone selector row
        val toneRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START
        }
        val toneViews = mutableMapOf<ReplyTone, TextView>()
        fun refreshToneChips() {
            toneViews.forEach { (tone, tv) ->
                val active = tone == selectedTone
                tv.setTextColor(if (active) Color.WHITE else Color.parseColor("#CBD5E1"))
                tv.background = GradientDrawable().apply {
                    setColor(if (active) Color.parseColor("#4F46E5") else Color.parseColor("#1E293B"))
                    cornerRadius = dp(14).toFloat()
                    setStroke(dp(1), if (active) Color.parseColor("#818CF8") else Color.parseColor("#334155"))
                }
            }
        }
        ReplyTone.entries.forEachIndexed { idx, tone ->
            val chip = TextView(context).apply {
                text = tone.label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                setOnClickListener {
                    selectedTone = tone
                    refreshToneChips()
                }
            }
            toneViews[tone] = chip
            toneRow.addView(chip, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                if (idx > 0) marginStart = dp(8)
            })
        }
        refreshToneChips()
        card.addView(toneRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12) })

        // Chinese input box
        val inputBox = EditText(context).apply {
            hint = "输入想回复的中文，例如：哈哈笑死我了，你平时几点打游戏？"
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 2
            maxLines = 4
            gravity = Gravity.TOP or Gravity.START
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1E293B"))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#334155"))
            }
        }
        card.addView(inputBox, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12) })

        // Result box (hidden until generated)
        val resultContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#172554"))
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.parseColor("#38BDF8"))
            }
        }
        val japaneseTextView = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            setTypeface(typeface, Typeface.BOLD)
        }
        val readingTextView = TextView(context).apply {
            setTextColor(Color.parseColor("#93C5FD"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, dp(4), 0, 0)
        }
        val nuanceTextView = TextView(context).apply {
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, dp(4), 0, 0)
        }
        resultContainer.addView(japaneseTextView)
        resultContainer.addView(readingTextView)
        resultContainer.addView(nuanceTextView)
        card.addView(resultContainer, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) })

        // Action buttons row
        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }

        val copyBtn = TextView(context).apply {
            text = "复制并关闭"
            visibility = View.GONE
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#10B981"))
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener {
                if (latestJapaneseResult.isNotBlank()) {
                    copyToClipboard(latestJapaneseResult)
                    Toast.makeText(context, "已复制日语回复，去聊天框粘贴吧！", Toast.LENGTH_SHORT).show()
                    dismiss()
                }
            }
        }

        val generateBtn = TextView(context).apply {
            text = "生成地道日语"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#4F46E5"))
                cornerRadius = dp(12).toFloat()
            }
        }

        generateBtn.setOnClickListener {
            val text = inputBox.text?.toString()?.trim().orEmpty()
            if (text.isBlank()) {
                Toast.makeText(context, "先输入一句你想回复的中文哦", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            generateBtn.isEnabled = false
            generateBtn.text = "生成中..."
            scope.launch {
                val res = onGenerate(text, selectedTone)
                generateBtn.isEnabled = true
                generateBtn.text = "重新生成"
                res.onSuccess { reply ->
                    latestJapaneseResult = reply.japanese
                    japaneseTextView.text = reply.japanese
                    readingTextView.visibility = if (reply.readingHint.isNotBlank()) View.VISIBLE else View.GONE
                    readingTextView.text = "读音：${reply.readingHint}"
                    nuanceTextView.visibility = if (reply.nuanceNote.isNotBlank()) View.VISIBLE else View.GONE
                    nuanceTextView.text = "语气：${reply.nuanceNote}"
                    resultContainer.visibility = View.VISIBLE
                    copyBtn.visibility = View.VISIBLE
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "生成失败", Toast.LENGTH_LONG).show()
                }
            }
        }

        btnRow.addView(copyBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(8) })
        btnRow.addView(generateBtn)
        card.addView(btnRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12) })

        backdrop.addView(
            card,
            FrameLayout.LayoutParams(
                (context.resources.displayMetrics.widthPixels * 0.90f).toInt(),
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        // Note: NOT setting FLAG_NOT_FOCUSABLE so the EditText can receive keyboard input!
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        }

        windowManager.addView(backdrop, params)
        rootView = backdrop

        inputBox.requestFocus()
        inputBox.postDelayed({
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(inputBox, InputMethodManager.SHOW_IMPLICIT)
        }, 120)
    }

    fun dismiss() {
        rootView?.let { view ->
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(view.windowToken, 0)
            runCatching { windowManager.removeView(view) }
        }
        rootView = null
        onDismissed()
    }

    private fun copyToClipboard(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("KotoFloat Japanese Reply", text))
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
