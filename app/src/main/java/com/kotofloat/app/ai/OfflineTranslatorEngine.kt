package com.kotofloat.app.ai

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.kotofloat.app.data.ReplyResult
import com.kotofloat.app.data.TranslationEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * 100% free, zero-API-key on-device Japanese <-> Chinese translator powered by Google ML Kit.
 * Downloads both language packs once and works completely offline afterwards.
 */
class OfflineTranslatorEngine {

    private val jpToZhClient = lazy {
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.JAPANESE)
            .setTargetLanguage(TranslateLanguage.CHINESE)
            .build()
        Translation.getClient(options)
    }

    private val zhToJpClient = lazy {
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.CHINESE)
            .setTargetLanguage(TranslateLanguage.JAPANESE)
            .build()
        Translation.getClient(options)
    }

    private val downloadLock = Mutex()
    private val languages = listOf(TranslateLanguage.JAPANESE to "日语", TranslateLanguage.CHINESE to "中文")
    private val downloadConditions = DownloadConditions.Builder().build()

    private suspend fun installed(tag: String) = RemoteModelManager.getInstance()
        .isModelDownloaded(TranslateRemoteModel.Builder(tag).build()).await()

    suspend fun isOfflineModelDownloaded(): Boolean = withContext(Dispatchers.IO) {
        try {
            withTimeoutOrNull(10_000) { languages.all { installed(it.first) } } ?: false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun ensureModelDownloaded(onProgress: (String) -> Unit = {}): Result<Unit> =
        downloadLock.withLock {
            prepareLanguagePacks(languages, onProgress, ::installed) { tag ->
                RemoteModelManager.getInstance()
                    .download(TranslateRemoteModel.Builder(tag).build(), downloadConditions).await()
            }
        }

    suspend fun translateJapaneseToChinese(
        japaneseText: String,
        showSlangTips: Boolean = true
    ): Result<TranslationEntry> = withContext(Dispatchers.IO) {
        try {
            ensureModelDownloaded().getOrThrow()
            val lines = japaneseText.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val translatedLines = lines.map { line ->
                jpToZhClient.value.translate(line).await().trim()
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
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "离线翻译失败：${e.message}"
                )
            )
        }
    }

    suspend fun translateChineseToJapanese(chineseInput: String): Result<ReplyResult> =
        withContext(Dispatchers.IO) {
            try {
                ensureModelDownloaded().getOrThrow()
                val translated = zhToJpClient.value.translate(chineseInput.trim()).await().trim()
                Result.success(
                    ReplyResult(
                        japanese = translated,
                        readingHint = "",
                        nuanceNote = "离线免费直译（切换到 AI 模式可按敬语/朋友/可爱风格润色）"
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(
                    IllegalStateException("离线中译日失败：${e.message}")
                )
            }
        }

    fun close() {
        if (jpToZhClient.isInitialized()) jpToZhClient.value.close()
        if (zhToJpClient.isInitialized()) zhToJpClient.value.close()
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

internal suspend fun prepareLanguagePacks(
    languages: List<Pair<String, String>>,
    progress: (String) -> Unit,
    installed: suspend (String) -> Boolean,
    timeoutMs: Long = 180_000,
    download: suspend (String) -> Unit
): Result<Unit> {
    for ((index, language) in languages.withIndex()) {
        val (tag, name) = language
        try {
            progress("正在检查${name}语言包（${index + 1}/${languages.size}）")
            val ready = withTimeoutOrNull(timeoutMs) {
                if (!installed(tag)) {
                    progress("正在下载${name}语言包（${index + 1}/${languages.size}）")
                    download(tag)
                    check(installed(tag)) { "下载后校验未通过" }
                }
                true
            }
            if (ready == null) error("等待超时，下载可能仍在后台进行")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.failure(IllegalStateException(
                "${name}语言包未就绪（${e.message ?: e.javaClass.simpleName}）。请检查存储空间和网络能否访问 Google ML Kit，再点重试。", e
            ))
        }
    }
    return Result.success(Unit)
}
