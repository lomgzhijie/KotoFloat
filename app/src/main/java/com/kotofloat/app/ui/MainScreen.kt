package com.kotofloat.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kotofloat.app.ai.AiTranslatorClient
import com.kotofloat.app.ai.OfflineTranslatorEngine
import com.kotofloat.app.data.AppSettings
import com.kotofloat.app.data.ProviderPreset
import com.kotofloat.app.data.ReplyTone
import com.kotofloat.app.data.TranslationEngineMode
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    settings: AppSettings,
    hasOverlayPermission: Boolean,
    hasNotificationPermission: Boolean,
    isServiceRunning: Boolean,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onStartFloatingService: () -> Unit,
    onStopFloatingService: () -> Unit,
    onSaveEngineMode: (TranslationEngineMode) -> Unit,
    onSaveApiConfig: (baseUrl: String, apiKey: String, model: String) -> Unit,
    onSavePreferences: (intervalMs: Long, alpha: Float, tone: ReplyTone, showSlang: Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val aiClient = remember { AiTranslatorClient() }
    val offlineEngine = remember { OfflineTranslatorEngine() }

    DisposableEffect(offlineEngine) {
        onDispose { offlineEngine.close() }
    }

    var engineMode by remember { mutableStateOf(settings.engineMode) }
    var baseUrl by remember { mutableStateOf(settings.baseUrl) }
    var apiKey by remember { mutableStateOf(settings.apiKey) }
    var model by remember { mutableStateOf(settings.model) }
    var showApiKey by remember { mutableStateOf(false) }

    var offlineModelReady by remember { mutableStateOf<Boolean?>(null) }
    var downloadingOfflineModel by remember { mutableStateOf(false) }
    var offlineStatusMessage by remember { mutableStateOf<String?>(null) }

    var intervalMs by remember { mutableLongStateOf(settings.monitorIntervalMs) }
    var overlayAlpha by remember { mutableFloatStateOf(settings.overlayAlpha) }
    var defaultTone by remember { mutableStateOf(settings.defaultReplyTone) }
    var showSlangTips by remember { mutableStateOf(settings.showSlangTips) }

    var testingConnection by remember { mutableStateOf(false) }
    var testMessage by remember(baseUrl, apiKey, model) { mutableStateOf<String?>(null) }
    var testSuccess by remember { mutableStateOf(false) }

    // Model discovery dialog states
    var fetchingModels by remember { mutableStateOf(false) }
    var availableModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var showModelPickerDialog by remember { mutableStateOf(false) }
    var modelSearchQuery by remember { mutableStateOf("") }

    // Playground quick-test states
    var demoModeZhToJp by remember { mutableStateOf(false) }
    var demoInput by remember { mutableStateOf("それなw まじで草なんだけど") }
    var demoLoading by remember { mutableStateOf(false) }
    var demoResult by remember { mutableStateOf<String?>(null) }
    var demoCopyText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        offlineModelReady = offlineEngine.isOfflineModelDownloaded()
    }

    LaunchedEffect(settings.engineMode) {
        engineMode = settings.engineMode
    }

    LaunchedEffect(settings.baseUrl, settings.apiKey, settings.model) {
        baseUrl = settings.baseUrl
        apiKey = settings.apiKey
        model = settings.model
    }

    LaunchedEffect(
        settings.monitorIntervalMs,
        settings.overlayAlpha,
        settings.defaultReplyTone,
        settings.showSlangTips
    ) {
        intervalMs = settings.monitorIntervalMs
        overlayAlpha = settings.overlayAlpha
        defaultTone = settings.defaultReplyTone
        showSlangTips = settings.showSlangTips
    }

    if (showModelPickerDialog) {
        val filtered = remember(availableModels, modelSearchQuery) {
            val q = modelSearchQuery.trim().lowercase()
            if (q.isEmpty()) availableModels
            else availableModels.filter { it.lowercase().contains(q) }
        }
        AlertDialog(
            onDismissRequest = { showModelPickerDialog = false },
            title = { Text("选择可用模型 (${availableModels.size})", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = modelSearchQuery,
                        onValueChange = { modelSearchQuery = it },
                        placeholder = { Text("搜索模型，如 deepseek / qwen / flash", fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    if (filtered.isEmpty()) {
                        Text(
                            text = "没有匹配的模型名称",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp)
                        ) {
                            items(filtered) { itemModel ->
                                val isCurrent = itemModel == model.trim()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            model = itemModel
                                            onSaveApiConfig(baseUrl, apiKey, itemModel)
                                            testMessage = null
                                            showModelPickerDialog = false
                                            Toast.makeText(context, "已选择模型：$itemModel", Toast.LENGTH_SHORT).show()
                                        }
                                        .padding(vertical = 10.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = itemModel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isCurrent) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showModelPickerDialog = false }) {
                    Text("关闭")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF4F46E5), Color(0xFF7C3AED))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "言",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "KotoFloat",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                            Text(
                                text = "AI 日语悬浮实时翻译器 · 开源免费",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero launch card
            val canStartNow = hasOverlayPermission && (
                engineMode == TranslationEngineMode.OFFLINE_FREE ||
                    (baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank())
                )
            HeroLaunchCard(
                isRunning = isServiceRunning,
                canStart = canStartNow,
                engineMode = engineMode,
                hasOverlayPermission = hasOverlayPermission,
                onStart = {
                    onSaveEngineMode(engineMode)
                    if (engineMode == TranslationEngineMode.AI_ENHANCED) {
                        onSaveApiConfig(baseUrl, apiKey, model)
                    }
                    onStartFloatingService()
                },
                onStop = onStopFloatingService
            )

            // Step 1: Permissions
            SectionCard(title = "1. 系统权限检查") {
                PermissionRow(
                    title = "悬浮窗权限（在其他 App 上显示翻译）",
                    granted = hasOverlayPermission,
                    actionLabel = "去开启",
                    onAction = onRequestOverlayPermission
                )
                Spacer(Modifier.height(8.dp))
                PermissionRow(
                    title = "通知权限（保持后台服务不被系统杀掉）",
                    granted = hasNotificationPermission,
                    actionLabel = "去开启",
                    onAction = onRequestNotificationPermission
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "注：点击上方「启动悬浮翻译器」时，系统会弹出屏幕捕获确认框，仅用于本地离线 OCR 识别，不会录制保存你的屏幕。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Step 2: Engine Mode & Provider Config
            SectionCard(title = "2. 选择翻译引擎") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TranslationEngineMode.entries.forEach { mode ->
                        FilterChip(
                            selected = engineMode == mode,
                            onClick = {
                                engineMode = mode
                                onSaveEngineMode(mode)
                            },
                            label = { Text(mode.title, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = engineMode.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(10.dp))

                if (engineMode == TranslationEngineMode.OFFLINE_FREE) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = when (offlineModelReady) {
                                        true -> "✅ 离线日中双向词库已就绪（断网可用）"
                                        false -> "离线语言包尚未就绪"
                                        null -> "正在检测离线词库状态..."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (offlineModelReady == true) Color(0xFF10B981)
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "每个语言包约 30 MB，建议使用 Wi-Fi。已下载的语言包会保留，重试时只下载缺少的部分。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    downloadingOfflineModel = true
                                    offlineStatusMessage = null
                                    scope.launch {
                                        val res = offlineEngine.ensureModelDownloaded { offlineStatusMessage = it }
                                        downloadingOfflineModel = false
                                        res.onSuccess {
                                            offlineModelReady = true
                                            offlineStatusMessage = "两个语言包均已就绪，可在下方试译。"
                                        }.onFailure { err ->
                                            offlineModelReady = false
                                            offlineStatusMessage = err.message ?: "下载失败"
                                        }
                                    }
                                },
                                enabled = !downloadingOfflineModel && offlineModelReady != null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (downloadingOfflineModel) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("正在准备语言包…")
                                } else {
                                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(when {
                                        offlineModelReady == true -> "重新校验语言包"
                                        offlineStatusMessage != null -> "重试下载"
                                        else -> "下载日语和中文语言包"
                                    })
                                }
                            }
                            offlineStatusMessage?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = when {
                                        downloadingOfflineModel -> MaterialTheme.colorScheme.primary
                                        offlineModelReady == true -> Color(0xFF10B981)
                                        else -> MaterialTheme.colorScheme.error
                                    }
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "选择服务商（左右滑动查看更多）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProviderPreset.entries.forEach { preset ->
                            val selected = baseUrl.trim().trimEnd('/').equals(preset.baseUrl, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    if (!selected) apiKey = ""
                                    baseUrl = preset.baseUrl
                                    model = preset.defaultModel
                                    testMessage = null
                                },
                                label = { Text(preset.displayName, fontSize = 12.sp) }
                            )
                        }
                    }

                    val activePreset = ProviderPreset.entries.firstOrNull {
                        baseUrl.trim().trimEnd('/').equals(it.baseUrl, ignoreCase = true)
                    }
                    activePreset?.let { preset ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "💡 ${preset.hint}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (activePreset == ProviderPreset.ZHIPU_FREE) {
                        val uriHandler = LocalUriHandler.current
                        TextButton(onClick = {
                            runCatching { uriHandler.openUri("https://bigmodel.cn/usercenter/proj-mgmt/apikeys") }
                                .onFailure { Toast.makeText(context, "请用浏览器打开智谱开放平台", Toast.LENGTH_SHORT).show() }
                        }) { Text("前往智谱获取 API Key ↗") }
                        Text("选择免费模型", style = MaterialTheme.typography.labelMedium)
                        Column {
                            listOf(activePreset.defaultModel, "glm-4-flash-250414").forEach { id ->
                                FilterChip(
                                    selected = model.trim() == id,
                                    onClick = { model = id },
                                    label = { Text(id) },
                                    leadingIcon = if (model.trim() == id) {
                                        { Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp)) }
                                    } else null,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("API Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API Key") },
                        singleLine = true,
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showApiKey = !showApiKey }) {
                                Icon(
                                    imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "显示或隐藏密钥"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = model,
                            onValueChange = { model = it },
                            label = { Text("模型名称 (Model)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val url = baseUrl
                                val key = apiKey
                                fetchingModels = true
                                testMessage = null
                                scope.launch {
                                    val res = try {
                                        aiClient.fetchAvailableModels(url, key)
                                    } finally {
                                        fetchingModels = false
                                    }
                                    if (url != baseUrl || key != apiKey) return@launch
                                    res.onSuccess { list ->
                                        availableModels = list
                                        modelSearchQuery = ""
                                        showModelPickerDialog = true
                                    }.onFailure { err ->
                                        testSuccess = false
                                        testMessage = err.message ?: "获取模型列表失败"
                                    }
                                }
                            },
                            enabled = !fetchingModels && !testingConnection && baseUrl.isNotBlank() &&
                                (activePreset != ProviderPreset.ZHIPU_FREE || apiKey.isNotBlank()),
                            modifier = Modifier.height(54.dp)
                        ) {
                            if (fetchingModels) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("拉取列表", fontSize = 12.sp)
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                onSaveApiConfig(baseUrl, apiKey, model)
                                Toast.makeText(context, "API 配置已保存", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("保存配置")
                        }
                        OutlinedButton(
                            onClick = {
                                val config = settings.copy(
                                    baseUrl = baseUrl.trim(),
                                    apiKey = apiKey.trim(),
                                    model = model.trim()
                                )
                                testingConnection = true
                                testMessage = null
                                scope.launch {
                                    val res = try {
                                        aiClient.testConnection(config)
                                    } finally {
                                        testingConnection = false
                                    }
                                    if (config.baseUrl != baseUrl.trim() || config.apiKey != apiKey.trim() ||
                                        config.model != model.trim()) return@launch
                                    res.onSuccess { msg ->
                                        onSaveApiConfig(config.baseUrl, config.apiKey, config.model)
                                        testSuccess = true
                                        testMessage = msg
                                    }.onFailure { err ->
                                        testSuccess = false
                                        testMessage = err.message ?: "连接失败"
                                    }
                                }
                            },
                            enabled = !testingConnection && !fetchingModels,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (testingConnection) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                            }
                            Text("测试连接")
                        }
                    }

                    testMessage?.let { msg ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (testSuccess) Color(0xFF10B981) else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Step 3: Preferences
            SectionCard(title = "3. 实时监控与回复偏好") {
                Text(
                    text = "实时监控刷新间隔：${String.format("%.1f", intervalMs / 1000f)} 秒（仅文字变化时才调 AI）",
                    style = MaterialTheme.typography.bodySmall
                )
                Slider(
                    value = intervalMs.toFloat(),
                    onValueChange = { intervalMs = (it / 200f).roundToInt() * 200L },
                    onValueChangeFinished = {
                        onSavePreferences(intervalMs, overlayAlpha, defaultTone, showSlangTips)
                    },
                    valueRange = 1000f..4000f
                )

                Text(
                    text = "悬浮字幕卡片不透明度：${(overlayAlpha * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodySmall
                )
                Slider(
                    value = overlayAlpha,
                    onValueChange = { overlayAlpha = it },
                    onValueChangeFinished = {
                        onSavePreferences(intervalMs, overlayAlpha, defaultTone, showSlangTips)
                    },
                    valueRange = 0.50f..1.0f
                )

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "默认「中译日回复」语气：",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    ReplyTone.entries.forEach { tone ->
                        FilterChip(
                            selected = defaultTone == tone,
                            onClick = {
                                defaultTone = tone
                                onSavePreferences(intervalMs, overlayAlpha, defaultTone, showSlangTips)
                            },
                            label = { Text(tone.label, fontSize = 12.sp) }
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("解释日语网络梗 & 语气", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "遇到 草 / りょ / それな 等缩写时附带简短说明",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = showSlangTips,
                        onCheckedChange = {
                            showSlangTips = it
                            onSavePreferences(intervalMs, overlayAlpha, defaultTone, showSlangTips)
                        }
                    )
                }
            }

            // Step 4: Built-in Playground
            SectionCard(title = "4. 内置体验实验室（免切屏试效果）") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !demoModeZhToJp,
                        onClick = {
                            demoModeZhToJp = false
                            demoInput = "それなw まじで草なんだけど"
                            demoResult = null
                            demoCopyText = null
                        },
                        label = { Text("日 → 中（含梗解析）") }
                    )
                    FilterChip(
                        selected = demoModeZhToJp,
                        onClick = {
                            demoModeZhToJp = true
                            demoInput = "哈哈笑死我了，你晚上一般几点打游戏？"
                            demoResult = null
                            demoCopyText = null
                        },
                        label = { Text("中 → 地道日语回复") }
                    )
                }

                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = demoInput,
                    onValueChange = { demoInput = it },
                    label = { Text(if (demoModeZhToJp) "输入想回复的中文" else "输入测试日语") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                Spacer(Modifier.height(8.dp))

                Button(
                    onClick = {
                        if (engineMode == TranslationEngineMode.AI_ENHANCED) {
                            onSaveApiConfig(baseUrl, apiKey, model)
                        }
                        val activeSettings = settings.copy(
                            engineMode = engineMode,
                            baseUrl = baseUrl.trim(),
                            apiKey = apiKey.trim(),
                            model = model.trim(),
                            showSlangTips = showSlangTips,
                            defaultReplyTone = defaultTone
                        )
                        demoLoading = true
                        demoResult = null
                        demoCopyText = null
                        scope.launch {
                            if (!demoModeZhToJp) {
                                val res = if (engineMode == TranslationEngineMode.OFFLINE_FREE) {
                                    offlineEngine.translateJapaneseToChinese(demoInput, showSlangTips).also {
                                        if (it.isSuccess) offlineModelReady = true
                                    }
                                } else {
                                    aiClient.translateJapaneseChat(activeSettings, demoInput)
                                }
                                res.onSuccess { entry ->
                                    demoCopyText = entry.translatedChinese
                                    demoResult = buildString {
                                        appendLine(entry.translatedChinese)
                                        if (entry.toneNote.isNotBlank()) appendLine("模式/语气：${entry.toneNote}")
                                        if (entry.slangNote.isNotBlank()) append("梗解析：${entry.slangNote}")
                                    }.trim()
                                }.onFailure { demoResult = "错误：${it.message}" }
                            } else {
                                val res = if (engineMode == TranslationEngineMode.OFFLINE_FREE) {
                                    offlineEngine.translateChineseToJapanese(demoInput).also {
                                        if (it.isSuccess) offlineModelReady = true
                                    }
                                } else {
                                    aiClient.generateJapaneseReply(activeSettings, demoInput, defaultTone)
                                }
                                res.onSuccess { reply ->
                                    demoCopyText = reply.japanese
                                    demoResult = buildString {
                                        appendLine(reply.japanese)
                                        if (reply.readingHint.isNotBlank()) appendLine("读音：${reply.readingHint}")
                                        if (reply.nuanceNote.isNotBlank()) append("提示：${reply.nuanceNote}")
                                    }.trim()
                                }.onFailure { demoResult = "错误：${it.message}" }
                            }
                            demoLoading = false
                        }
                    },
                    enabled = !demoLoading && demoInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (demoLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    val modeTag = if (engineMode == TranslationEngineMode.OFFLINE_FREE) "离线免费" else "AI"
                    Text(
                        if (demoModeZhToJp) "测试中译日（$modeTag）" else "测试日译中（$modeTag）"
                    )
                }

                demoResult?.let { resultText ->
                    Spacer(Modifier.height(10.dp))
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = resultText,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            demoCopyText?.let { copyStr ->
                                IconButton(onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("KotoFloat", copyStr))
                                    Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
                                }) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "复制")
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun HeroLaunchCard(
    isRunning: Boolean,
    canStart: Boolean,
    engineMode: TranslationEngineMode,
    hasOverlayPermission: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    val gradient = Brush.linearGradient(
        if (isRunning) listOf(Color(0xFF065F46), Color(0xFF0F766E))
        else listOf(Color(0xFF312E81), Color(0xFF4F46E5))
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(gradient)
            .padding(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isRunning) "悬浮翻译器运行中" else "准备就绪",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.2f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (isRunning) "LIVE" else "OFF",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }

            Text(
                text = if (isRunning) {
                    "现在切到 GRAVITY、LINE 或日服手游，点击悬浮球即可实时翻译日语并生成地道回复。"
                } else {
                    "非侵入式悬浮辅助：不修改任何第三方 App，纯本地离线 OCR + 自定义 AI 模型。"
                },
                color = Color.White.copy(alpha = 0.9f),
                style = MaterialTheme.typography.bodySmall
            )

            Button(
                onClick = if (isRunning) onStop else onStart,
                enabled = isRunning || canStart,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = if (isRunning) Color(0xFF065F46) else Color(0xFF312E81),
                    disabledContainerColor = Color.White.copy(alpha = 0.4f),
                    disabledContentColor = Color.White.copy(alpha = 0.8f)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(
                    imageVector = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = null
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = when {
                        isRunning -> "停止悬浮翻译器"
                        canStart -> if (engineMode == TranslationEngineMode.OFFLINE_FREE) {
                            "启动悬浮翻译器（离线免费）"
                        } else {
                            "启动悬浮翻译器（AI 增强）"
                        }
                        !hasOverlayPermission -> "请先开启悬浮窗权限"
                        else -> "请填写 API Key 或切换为纯离线免费模式"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                contentDescription = null,
                tint = if (granted) Color(0xFF10B981) else Color(0xFFF59E0B),
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(text = title, style = MaterialTheme.typography.bodySmall)
        }
        if (!granted) {
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = onAction) {
                Text(actionLabel, fontSize = 12.sp)
            }
        } else {
            Text(
                text = "已开启",
                color = Color(0xFF10B981),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
