package com.kotofloat.app.ai

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.kotofloat.app.data.ReplyResult
import com.kotofloat.app.data.TranslationEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * 100% free, zero-API-key on-device Japanese <-> Chinese translator powered by Google ML Kit.
 * Downloads the ~30MB language pack once and works completely offline afterwards.
 */
class OfflineTranslatorEngine {

    private val jpToZhTranslator: Translator by lazy {
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.JAPANESE)
            .setTargetLanguage(TranslateLanguage.CHINESE)
            .build()
        Translation.getClient(options)
    }

    private val zhToJpTranslator: Translator by lazy {
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.CHINESE)
            .setTargetLanguage(TranslateLanguage.JAPANESE)
            .build()
        Translation.getClient(options)
    }

    // Allow download over Wi-Fi or mobile data so users on 5G aren't stuck
    private val downloadConditions = DownloadConditions.Builder().build()

    suspend fun isOfflineModelDownloaded(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val manager = RemoteModelManager.getInstance()
            val jpModel = TranslateRemoteModel.Builder(TranslateLanguage.JAPANESE).build()
            val zhModel = TranslateRemoteModel.Builder(TranslateLanguage.CHINESE).build()
            manager.isModelDownloaded(jpModel).await() && manager.isModelDownloaded(zhModel).await()
        }.getOrDefault(false)
    }

    suspend fun ensureModelDownloaded(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            jpToZhTranslator.downloadModelIfNeeded(downloadConditions).await()
            zhToJpTranslator.downloadModelIfNeeded(downloadConditions).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "离线语言包下载失败（首次下载需联网获取 Google ML Kit 词库，国内网络可能需要开启加速）：${e.message}"
                )
            )
        }
    }

    suspend fun translateJapaneseToChinese(
        japaneseText: String,
        showSlangTips: Boolean = true
    ): Result<TranslationEntry> = withContext(Dispatchers.IO) {
        try {
            jpToZhTranslator.downloadModelIfNeeded(downloadConditions).await()
            val lines = japaneseText.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val translatedLines = lines.map { line ->
                jpToZhTranslator.translate(line).await().trim()
            }
            val combined = translatedLines.joinToString("\n").trim()
            val slangHint = if (showSlangTips) detectCommonJapaneseSlang(japaneseText) else ""
            Result.success(
                TranslationEntry(
                    sourceJapanese = japaneseText,
                    translatedChinese = combined.ifBlank { japaneseText },
                    toneNote = "离线免费直译",
                    slangNote = slangHint
                )
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "离线翻译失败（首次使用需下载语言包）：${e.message}"
                )
            )
        }
    }

    suspend fun translateChineseToJapanese(chineseInput: String): Result<ReplyResult> =
        withContext(Dispatchers.IO) {
            try {
                zhToJpTranslator.downloadModelIfNeeded(downloadConditions).await()
                val translated = zhToJpTranslator.translate(chineseInput.trim()).await().trim()
                Result.success(
                    ReplyResult(
                        japanese = translated,
                        readingHint = "",
                        nuanceNote = "离线免费直译（切换到 AI 模式可按敬语/朋友/可爱风格润色）"
                    )
                )
            } catch (e: Exception) {
                Result.failure(
                    IllegalStateException("离线中译日失败：${e.message}")
                )
            }
        }

    fun close() {
        runCatching { jpToZhTranslator.close() }
        runCatching { zhToJpTranslator.close() }
    }

    private fun detectCommonJapaneseSlang(text: String): String {
        val lower = text.lowercase()
        val matches = mutableListOf<String>()
        for ((pattern, explanation) in COMMON_SLANG) {
            if (pattern.containsMatchIn(lower) || pattern.containsMatchIn(text)) {
                matches.add(explanation)
                if (matches.size >= 2) break
            }
        }
        return matches.joinToString("；")
    }

    companion object {
        private val COMMON_SLANG = listOf(
            Regex("草生|くさ|草(?![木花原])") to "「草」= 笑死/哈哈（源自 www 像长草）",
            Regex("それな") to "「それな」= 太懂了/说得太对了",
            Regex("りょ[うっ]?$|りょ！") to "「りょ」= 了解/收到（了解的缩写）",
            Regex("まじ|マジ") to "「マジ」= 真的假的/非常",
            Regex("やばい|ヤバい|ヤバイ") to "「やばい」= 绝了/太厉害了/大事不妙（看语境）",
            Regex("おつ|乙") to "「おつ/乙」= 辛苦了（お疲れ様的简称）",
            Regex("あざす|あざます|ありです") to "「あざす」= 谢啦（ありがとうございます的口语）",
            Regex("ぴえん") to "「ぴえん」= 委屈巴巴/想哭（可爱卖萌）",
            Regex("エモい|えもい") to "「エモい」= 很有氛围感/戳心怀旧",
            Regex("推[しす]") to "「推し」= 本命/最喜欢的角色或人",
            Regex("[\\u3040-\\u30FF\\u4E00-\\u9FFF][wｗ]+") to "句尾「w」= 笑/哈哈"
        )
    }
}
