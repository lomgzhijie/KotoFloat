package com.kotofloat.app.ocr

import kotlin.math.max

/**
 * Smart Japanese text filtering and deduplication so auto-monitoring only calls AI
 * when genuinely new Japanese chat content appears.
 */
object TextChangeDetector {

    private val HIRAGANA_RANGE = '\u3040'..'\u309F'
    private val KATAKANA_RANGE = '\u30A0'..'\u30FF'
    private val CJK_RANGE = '\u4E00'..'\u9FFF'

    fun containsJapaneseKana(text: String): Boolean {
        return text.any { it in HIRAGANA_RANGE || it in KATAKANA_RANGE }
    }

    fun containsKanaOrCjk(text: String): Boolean {
        return text.any { it in HIRAGANA_RANGE || it in KATAKANA_RANGE || it in CJK_RANGE }
    }

    /**
     * For live auto-monitor: require at least 1 Kana character (prevents translating our own
     * Chinese subtitle text or pure English/numeric UI elements).
     */
    fun isLikelyJapaneseForAutoMonitor(text: String): Boolean {
        val cleaned = normalize(text)
        if (cleaned.length < 2) return false
        return containsJapaneseKana(cleaned)
    }

    /**
     * For manual single-tap translation: accept Kana or Kanji/CJK text (e.g. menu buttons like 設定 / 投稿).
     */
    fun isTranslatableForManualShot(text: String): Boolean {
        val cleaned = normalize(text)
        return cleaned.isNotEmpty() && containsKanaOrCjk(cleaned)
    }

    fun normalize(text: String): String {
        return text.replace(Regex("[\\s\\p{Punct}。、・「」『』【】（）()\\[\\]!?！？…~〜]+"), "")
            .lowercase()
    }

    /**
     * Returns true if the newly captured OCR text is meaningfully different from the previous one.
     */
    fun isMeaningfullyDifferent(previous: String, current: String): Boolean {
        val prevNorm = normalize(previous)
        val currNorm = normalize(current)
        if (currNorm.isEmpty()) return false
        if (prevNorm.isEmpty()) return true
        if (prevNorm == currNorm) return false

        // Compute character multiset overlap (fast, robust against slight OCR flicker)
        val similarity = characterOverlapSimilarity(prevNorm, currNorm)
        return similarity < 0.84
    }

    /**
     * When chat scrolls, extract newly appearing lines compared to previous frame so we focus
     * translation on the newest messages while avoiding repeating old ones.
     */
    fun extractNewLinesOrFallback(previous: String, current: String): String {
        if (previous.isBlank()) return current
        val prevSet = previous.lines().map { normalize(it) }.filter { it.length >= 2 }.toSet()
        val newLines = current.lines().filter { line ->
            val norm = normalize(line)
            norm.length >= 2 && norm !in prevSet
        }
        return if (newLines.isNotEmpty()) {
            newLines.joinToString("\n")
        } else {
            current
        }
    }

    private fun characterOverlapSimilarity(a: String, b: String): Double {
        val countsA = mutableMapOf<Char, Int>()
        for (c in a) countsA[c] = (countsA[c] ?: 0) + 1
        var common = 0
        for (c in b) {
            val left = countsA[c] ?: 0
            if (left > 0) {
                common++
                countsA[c] = left - 1
            }
        }
        val denom = max(a.length, b.length)
        return if (denom == 0) 1.0 else common.toDouble() / denom.toDouble()
    }
}
