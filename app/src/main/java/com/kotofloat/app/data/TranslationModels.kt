package com.kotofloat.app.data

data class TranslationEntry(
    val id: Long = System.currentTimeMillis(),
    val sourceJapanese: String,
    val translatedChinese: String,
    val toneNote: String = "",
    val slangNote: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)

data class ReplyResult(
    val japanese: String,
    val readingHint: String = "",
    val nuanceNote: String = ""
)
