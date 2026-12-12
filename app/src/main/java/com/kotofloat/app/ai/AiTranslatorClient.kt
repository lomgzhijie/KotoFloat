package com.kotofloat.app.ai

import com.kotofloat.app.data.AppSettings
import com.kotofloat.app.data.ProviderPreset
import com.kotofloat.app.data.ReplyResult
import com.kotofloat.app.data.ReplyTone
import com.kotofloat.app.data.TranslationEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

class AiTranslatorClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()
) {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun testConnection(settings: AppSettings): Result<String> = withContext(Dispatchers.IO) {
        if (settings.apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException(
                "免费云端模型也需要 API Key。请填写所选平台的密钥，或切换到「纯离线 0 Key 免费」。"
            ))
        }
        if (settings.baseUrl.isBlank() || settings.model.isBlank()) {
            return@withContext Result.failure(IllegalStateException("请填写 API 地址并选择模型"))
        }
        val messages = JSONArray().apply {
            put(JSONObject().put("role", "user").put("content", "Reply with OK only."))
        }
        callChatCompletion(settings, messages, maxTokens = 128, temperature = null)
            .map { "连接成功！${settings.model} 已返回回复。" }
    }

    private fun apiBase(url: String) = url.trim().trimEnd('/')
        .removeSuffix("/chat/completions").removeSuffix("/models")

    private fun request(url: String, apiKey: String): Request.Builder {
        val key = apiKey.trim().replace(Regex("^Bearer\\s+", RegexOption.IGNORE_CASE), "").trim()
        require(key.all { it.code in 33..126 }) { "API Key 含空格、换行或非法字符，请重新复制。" }
        return Request.Builder().url(url).apply {
            if (key.isNotEmpty()) header("Authorization", "Bearer $key")
        }
    }

    suspend fun fetchAvailableModels(
        baseUrl: String,
        apiKey: String
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        val cleanedBase = apiBase(baseUrl)
        if (cleanedBase.isBlank()) {
            return@withContext Result.failure(IllegalStateException("请先填写 API Base URL"))
        }
        try {
            val requestBuilder = request("$cleanedBase/models", apiKey)
            client.newCall(requestBuilder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(apiError(response.code, body, listing = true))
                }
                val models = parseModelIds(body)
                if (models.isEmpty()) {
                    Result.failure(IOException("接口未返回可用模型列表，请查看控制台示例代码中的 model 名称"))
                } else {
                    Result.success(models)
                }
            }
        } catch (e: Exception) {
            Result.failure(requestError(e))
        }
    }

    private fun parseModelIds(raw: String): List<String> {
        val ids = linkedSetOf<String>()
        try {
            val trimmed = raw.trim()
            if (trimmed.startsWith("[")) {
                extractIdsFromArray(JSONArray(trimmed), ids)
            } else {
                val root = JSONObject(trimmed)
                root.optJSONArray("data")?.let { extractIdsFromArray(it, ids) }
                root.optJSONArray("models")?.let { extractIdsFromArray(it, ids) }
            }
        } catch (_: Exception) {
            // Fall through and return whatever was collected
        }
        return ids.sorted()
    }

    private fun extractIdsFromArray(arr: JSONArray, out: MutableSet<String>) {
        for (i in 0 until arr.length()) {
            val item = arr.opt(i)
            when (item) {
                is String -> if (item.isNotBlank()) out.add(item.trim())
                is JSONObject -> {
                    val id = item.optString("id").ifBlank {
                        item.optString("name").ifBlank { item.optString("model") }
                    }.trim()
                    if (id.isNotBlank()) out.add(id)
                }
            }
        }
    }

    suspend fun translateJapaneseChat(
        settings: AppSettings,
        japaneseText: String,
        recentContext: List<TranslationEntry> = emptyList()
    ): Result<TranslationEntry> = withContext(Dispatchers.IO) {
        if (!settings.isApiConfigured) {
            return@withContext Result.failure(IllegalStateException("尚未配置 AI API Key，请返回 KotoFloat 首页填写"))
        }

        val systemPrompt = buildString {
            appendLine("你是专为日语社交软件（如 GRAVITY、LINE）和日服游戏聊天优化的实时翻译助手。")
            appendLine("输入内容来自屏幕 OCR，可能夹杂少量界面杂字、时间数字或换行，请智能忽略无关 UI 噪点，重点翻译有意义的日语对话或界面文字。")
            appendLine("请严格只返回一个 JSON 对象，不要包含任何多余说明或 Markdown 代码块，字段如下：")
            appendLine("{")
            appendLine("  \"translation\": \"自然地道的简体中文翻译（多条消息可换行保留节奏）\",")
            appendLine("  \"tone\": \"2到8字的语气标签，如：礼貌敬语 / 熟人轻松 / 开玩笑 / 界面按钮\",")
            if (settings.showSlangTips) {
                appendLine("  \"slang\": \"如果出现日语网络用语、缩写或文化梗（如草、w、りょ、それな、草生える等），用一句话简短解释；没有则返回空字符串\"")
            } else {
                appendLine("  \"slang\": \"\"")
            }
            appendLine("}")
        }

        val userContent = buildString {
            if (recentContext.isNotEmpty()) {
                appendLine("【最近聊天参考（仅用于理解上下文，不要重复翻译）】")
                recentContext.takeLast(3).forEach { entry ->
                    appendLine("- ${entry.sourceJapanese.replace("\n", " ").take(80)} => ${entry.translatedChinese.replace("\n", " ").take(80)}")
                }
                appendLine()
            }
            appendLine("【当前屏幕识别到的日文】")
            append(japaneseText)
        }

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            put(JSONObject().put("role", "user").put("content", userContent))
        }

        callChatCompletion(settings, messages, maxTokens = 500, temperature = 0.2).map { raw ->
            parseTranslationJson(japaneseText, raw)
        }
    }

    suspend fun generateJapaneseReply(
        settings: AppSettings,
        chineseInput: String,
        tone: ReplyTone,
        lastReceivedJapanese: String = ""
    ): Result<ReplyResult> = withContext(Dispatchers.IO) {
        if (!settings.isApiConfigured) {
            return@withContext Result.failure(IllegalStateException("尚未配置 AI API Key，请返回 KotoFloat 首页填写"))
        }

        val systemPrompt = buildString {
            appendLine("你是帮中国用户在日语聊天软件（如 GRAVITY、LINE）与日本人自然交流的日语回复助手。")
            appendLine("语气要求：${tone.promptInstruction}")
            appendLine("请严格只返回一个 JSON 对象，不要包含任何 Markdown 标记或多余文本：")
            appendLine("{")
            appendLine("  \"japanese\": \"可直接发送的自然日语消息\",")
            appendLine("  \"reading\": \"简短的平假名/读音提示（方便用户顺便学习读法，纯假名句子可简略）\",")
            appendLine("  \"nuance\": \"一句话中文说明这句话给对方传递的感觉\"")
            appendLine("}")
        }

        val userContent = buildString {
            if (lastReceivedJapanese.isNotBlank()) {
                appendLine("【对方刚刚发来的日语（供语境参考）】")
                appendLine(lastReceivedJapanese.take(200))
                appendLine()
            }
            appendLine("【我想回复的中文意思】")
            append(chineseInput.trim())
        }

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            put(JSONObject().put("role", "user").put("content", userContent))
        }

        callChatCompletion(settings, messages, maxTokens = 400, temperature = 0.5).map { raw ->
            parseReplyJson(raw)
        }
    }

    private fun callChatCompletion(
        settings: AppSettings,
        messages: JSONArray,
        maxTokens: Int,
        temperature: Double?
    ): Result<String> {
        val base = apiBase(settings.baseUrl)

        val bodyJson = JSONObject().apply {
            put("model", settings.model.trim())
            put("messages", messages)
            if (temperature != null) put("temperature", temperature)
            if (base == ProviderPreset.ZHIPU_FREE.baseUrl &&
                settings.model.trim().equals("glm-4.7-flash", ignoreCase = true)
            ) {
                put("thinking", JSONObject().put("type", "disabled"))
            }
            put("max_tokens", maxTokens)
            put("stream", false)
        }

        return try {
            val request = request("$base/chat/completions", settings.apiKey)
                .post(bodyJson.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(request).execute().use { response ->
                val responseText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return Result.failure(apiError(response.code, responseText))
                }
                val root = JSONObject(responseText)
                if (!root.isNull("error")) return Result.failure(apiError(response.code, responseText))
                val choice = root.optJSONArray("choices")?.optJSONObject(0)
                val content = (choice?.optJSONObject("message")?.opt("content") as? String).orEmpty()
                if (content.isBlank()) {
                    val reason = when (choice?.optString("finish_reason")) {
                        "length" -> "模型达到输出上限，未返回正文。请改用非推理模型。"
                        "content_filter" -> "服务商过滤了本次回复。"
                        else -> "未收到模型正文，请确认所选模型支持文本对话。"
                    }
                    Result.failure(IOException(reason))
                } else {
                    Result.success(content.trim())
                }
            }
        } catch (e: Exception) {
            Result.failure(requestError(e))
        }
    }

    private fun requestError(e: Exception): IOException = IOException(when (e) {
        is UnknownHostException -> "无法解析服务商域名，请检查网络及 API 地址。"
        is java.io.InterruptedIOException -> "请求超时，请检查网络或稍后重试。"
        is IllegalArgumentException -> "请检查 API 地址（应以 https:// 或 http:// 开头）和密钥格式。"
        is org.json.JSONException -> "服务商未返回有效 JSON，请检查 API 地址是否指向对话接口。"
        else -> "无法连接服务商，请检查网络和 API 地址（${e.javaClass.simpleName}）。"
    })

    private fun apiError(status: Int, body: String, listing: Boolean = false): IOException {
        val root = runCatching { JSONObject(body) }.getOrNull()
        val error = root?.optJSONObject("error") ?: root
        // Some gateways echo credentials in free-form error messages.
        val code = error?.optString("code")?.takeIf { it.matches(Regex("[0-9]{3,8}")) }
        val hint = when {
            status == 401 -> "密钥无效或已过期，请确认 API Key 来自当前服务商。"
            status == 402 || code == "1113" -> "可用额度不足，请检查模型和账户额度。"
            status == 403 -> "没有访问权限，请检查账户认证和模型授权。"
            status == 429 -> "请求受限，请检查额度或稍后重试。"
            status >= 500 -> "服务暂时不可用，请稍后重试。"
            listing -> "无法拉取列表，可直接选择预设或填写模型名称再测试。"
            else -> "请检查接口地址、模型名称及该模型的对话权限。"
        }
        return IOException("HTTP $status${code?.let { "（错误码 $it）" }.orEmpty()} $hint")
    }

    private fun stripCodeFences(raw: String): String {
        var cleaned = raw.trim()
        if (cleaned.startsWith("```")) {
            cleaned = cleaned.substringAfter('\n', cleaned)
            if (cleaned.endsWith("```")) {
                cleaned = cleaned.substringBeforeLast("```")
            }
        }
        val firstBrace = cleaned.indexOf('{')
        val lastBrace = cleaned.lastIndexOf('}')
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            cleaned = cleaned.substring(firstBrace, lastBrace + 1)
        }
        return cleaned.trim()
    }

    private fun parseTranslationJson(sourceJapanese: String, raw: String): TranslationEntry {
        return try {
            val obj = JSONObject(stripCodeFences(raw))
            val translation = obj.optString("translation").trim().ifBlank { raw.trim() }
            val tone = obj.optString("tone").trim()
            val slang = obj.optString("slang").trim()
            TranslationEntry(
                sourceJapanese = sourceJapanese,
                translatedChinese = translation,
                toneNote = tone,
                slangNote = slang
            )
        } catch (_: Exception) {
            TranslationEntry(
                sourceJapanese = sourceJapanese,
                translatedChinese = raw.trim()
            )
        }
    }

    private fun parseReplyJson(raw: String): ReplyResult {
        return try {
            val obj = JSONObject(stripCodeFences(raw))
            val japanese = obj.optString("japanese").trim().ifBlank { raw.trim() }
            val reading = obj.optString("reading").trim()
            val nuance = obj.optString("nuance").trim()
            ReplyResult(
                japanese = japanese,
                readingHint = reading,
                nuanceNote = nuance
            )
        } catch (_: Exception) {
            ReplyResult(japanese = raw.trim())
        }
    }
}
