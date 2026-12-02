package com.kotofloat.app.data

enum class ProviderPreset(
    val displayName: String,
    val baseUrl: String,
    val defaultModel: String,
    val hint: String
) {
    DEEPSEEK(
        displayName = "DeepSeek",
        baseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-chat",
        hint = "性价比极高，中日口语翻译非常自然"
    ),
    DASHSCOPE(
        displayName = "阿里云百炼",
        baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
        defaultModel = "qwen-plus",
        hint = "国内高速稳定，支持通义千问与托管 DeepSeek"
    ),
    GEMINI(
        displayName = "Gemini (OpenAI 兼容)",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
        defaultModel = "gemini-2.5-flash",
        hint = "速度快，日语语义与网络梗理解强"
    ),
    SILICONFLOW(
        displayName = "硅基流动 SiliconFlow",
        baseUrl = "https://api.siliconflow.cn/v1",
        defaultModel = "Qwen/Qwen2.5-7B-Instruct",
        hint = "国内直连稳定，支持多种免费/低价模型"
    ),
    OPENAI(
        displayName = "OpenAI",
        baseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        hint = "稳定快速，标准 OpenAI 接口"
    ),
    CUSTOM(
        displayName = "自定义 / Ollama",
        baseUrl = "http://127.0.0.1:11434/v1",
        defaultModel = "qwen2.5:7b",
        hint = "任意 OpenAI 兼容中转或局域网本地模型"
    )
}

enum class ReplyTone(
    val key: String,
    val label: String,
    val promptInstruction: String
) {
    POLITE(
        key = "polite",
        label = "礼貌敬语",
        promptInstruction = "使用自然礼貌的日语敬语（です・ます体），适合初次认识、网友寒暄或保持礼貌距离的聊天，不要像生硬的商务邮件。"
    ),
    CASUAL(
        key = "casual",
        label = "朋友平语",
        promptInstruction = "使用日本年轻人之间自然轻松的平语（タメ口），简短地道，像在 GRAVITY / LINE 上和朋友聊天一样，不要机翻腔。"
    ),
    CUTE(
        key = "cute",
        label = "轻松可爱",
        promptInstruction = "使用亲切柔和、略带可爱活泼感的日语日常聊天语气（可适度用 〜、よ、ね、笑 等自然语气词，但不要过度油腻）。"
    );

    companion object {
        fun fromKey(key: String?): ReplyTone {
            return entries.firstOrNull { it.key == key } ?: CASUAL
        }
    }
}

/**
 * Normalized capture region (0f..1f relative to screen width and height).
 */
data class CaptureRegion(
    val left: Float = 0.03f,
    val top: Float = 0.14f,
    val right: Float = 0.97f,
    val bottom: Float = 0.76f
) {
    fun isValid(): Boolean =
        right > left + 0.05f && bottom > top + 0.05f &&
            left in 0f..1f && top in 0f..1f && right in 0f..1f && bottom in 0f..1f
}

data class AppSettings(
    val baseUrl: String = ProviderPreset.DEEPSEEK.baseUrl,
    val apiKey: String = "",
    val model: String = ProviderPreset.DEEPSEEK.defaultModel,
    val monitorIntervalMs: Long = 1800L,
    val overlayAlpha: Float = 0.92f,
    val defaultReplyTone: ReplyTone = ReplyTone.CASUAL,
    val captureRegion: CaptureRegion = CaptureRegion(),
    val showSlangTips: Boolean = true
) {
    val isApiConfigured: Boolean
        get() = baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()
}
