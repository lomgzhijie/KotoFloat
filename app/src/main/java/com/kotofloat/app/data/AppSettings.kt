package com.kotofloat.app.data

enum class TranslationEngineMode(
    val key: String,
    val title: String,
    val subtitle: String
) {
    OFFLINE_FREE(
        key = "offline",
        title = "纯离线 0 Key 免费",
        subtitle = "使用 Google ML Kit 在手机上翻译。首次联网下载日语和中文两个语言包，无需选模型或填写密钥。"
    ),
    AI_ENHANCED(
        key = "ai",
        title = "AI 增强（推荐）",
        subtitle = "先选服务商和模型，再填该平台的 API Key。免费云端模型也需要密钥，翻译时会向所选平台发送文字。"
    );

    companion object {
        fun fromKey(key: String?): TranslationEngineMode {
            return entries.firstOrNull { it.key == key } ?: OFFLINE_FREE
        }
    }
}

enum class ProviderPreset(
    val displayName: String,
    val baseUrl: String,
    val defaultModel: String,
    val hint: String
) {
    ZHIPU_FREE(
        displayName = "智谱 GLM（免费模型）",
        baseUrl = "https://open.bigmodel.cn/api/paas/v4",
        defaultModel = "glm-4.7-flash",
        hint = "在智谱开放平台创建 API Key。可直接选择下方 Flash 模型，无需拉取列表。"
    ),
    DOUBAO_ARK(
        displayName = "豆包 (火山方舟)",
        baseUrl = "https://ark.cn-beijing.volces.com/api/v3",
        defaultModel = "doubao-1-5-lite-32k-250115",
        hint = "字节跳动官方豆包 API，每个豆包模型通常送 50 万免费 Token；模型名可点「拉取列表」或填你的推理接入点 ID（ep-...）。"
    ),
    SILICONFLOW(
        displayName = "硅基流动 (免费模型)",
        baseUrl = "https://api.siliconflow.cn/v1",
        defaultModel = "Qwen/Qwen2.5-7B-Instruct",
        hint = "国内直连稳定，Qwen/Qwen2.5-7B-Instruct 等小模型长期免费。"
    ),
    DEEPSEEK(
        displayName = "DeepSeek",
        baseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-chat",
        hint = "性价比极高，中日口语翻译和日语网络梗解析非常自然。"
    ),
    DASHSCOPE(
        displayName = "阿里云百炼",
        baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
        defaultModel = "qwen-plus",
        hint = "国内高速稳定，支持通义千问与托管 DeepSeek；可点「拉取列表」查看精确模型 ID。"
    ),
    GEMINI(
        displayName = "Gemini (免费额度)",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
        defaultModel = "gemini-2.5-flash",
        hint = "Google AI Studio 每天提供免费额度，日语语义与语境理解很强。"
    ),
    OPENAI(
        displayName = "OpenAI",
        baseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        hint = "稳定快速，标准 OpenAI 接口。"
    ),
    CUSTOM(
        displayName = "自定义 / Ollama",
        baseUrl = "http://127.0.0.1:11434/v1",
        defaultModel = "qwen2.5:7b",
        hint = "任意 OpenAI 兼容中转站、专属工作空间或局域网本地模型。"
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
    val engineMode: TranslationEngineMode = TranslationEngineMode.OFFLINE_FREE,
    val baseUrl: String = ProviderPreset.ZHIPU_FREE.baseUrl,
    val apiKey: String = "",
    val model: String = ProviderPreset.ZHIPU_FREE.defaultModel,
    val monitorIntervalMs: Long = 1800L,
    val overlayAlpha: Float = 0.92f,
    val defaultReplyTone: ReplyTone = ReplyTone.CASUAL,
    val captureRegion: CaptureRegion = CaptureRegion(),
    val showSlangTips: Boolean = true
) {
    val isApiConfigured: Boolean
        get() = baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()

    val isReadyToTranslate: Boolean
        get() = engineMode == TranslationEngineMode.OFFLINE_FREE || isApiConfigured
}
