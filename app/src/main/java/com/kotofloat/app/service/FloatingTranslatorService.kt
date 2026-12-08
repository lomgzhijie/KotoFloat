package com.kotofloat.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.view.WindowManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.kotofloat.app.KotoFloatApp
import com.kotofloat.app.MainActivity
import com.kotofloat.app.R
import com.kotofloat.app.ai.AiTranslatorClient
import com.kotofloat.app.ai.OfflineTranslatorEngine
import com.kotofloat.app.capture.ScreenCaptureManager
import com.kotofloat.app.data.AppSettings
import com.kotofloat.app.data.TranslationEngineMode
import com.kotofloat.app.data.TranslationEntry
import com.kotofloat.app.ocr.JapaneseOcrEngine
import com.kotofloat.app.ocr.TextChangeDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FloatingTranslatorService : Service() {

    companion object {
        const val ACTION_START = "com.kotofloat.app.ACTION_START"
        const val ACTION_STOP = "com.kotofloat.app.ACTION_STOP"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        private const val CHANNEL_ID = "kotofloat_overlay_channel"
        private const val NOTIFICATION_ID = 1001
        private const val MAX_HISTORY = 15
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var windowManager: WindowManager
    private lateinit var captureManager: ScreenCaptureManager
    private lateinit var ocrEngine: JapaneseOcrEngine
    private lateinit var aiClient: AiTranslatorClient
    private lateinit var offlineEngine: OfflineTranslatorEngine
    private lateinit var overlayController: OverlayBubbleController

    private var regionSelector: RegionSelectorOverlay? = null
    private var replyDialog: ReplyDialogOverlay? = null

    private var currentSettings: AppSettings = AppSettings()
    private var monitorJob: Job? = null
    private var isBusyTranslating = false
    private var lastCapturedOcrText: String = ""
    private val history = ArrayList<TranslationEntry>()

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        captureManager = ScreenCaptureManager(this)
        ocrEngine = JapaneseOcrEngine()
        aiClient = AiTranslatorClient()
        offlineEngine = OfflineTranslatorEngine()

        overlayController = OverlayBubbleController(
            context = this,
            windowManager = windowManager,
            callbacks = object : OverlayBubbleController.Callbacks {
                override fun onToggleAutoMonitor() = toggleAutoMonitor()
                override fun onSingleTranslate() = triggerSingleShotTranslate()
                override fun onOpenRegionSelector() = openRegionSelector()
                override fun onOpenReplyDialog() = openReplyDialog()
                override fun onClearHistory() {
                    history.clear()
                    lastCapturedOcrText = ""
                    overlayController.renderHistory(history)
                }
                override fun onStopService() = stopSelf()
            }
        )

        val repo = (application as KotoFloatApp).settingsRepository
        serviceScope.launch {
            repo.settingsFlow.collect { settings ->
                currentSettings = settings
                overlayController.setPanelAlpha(settings.overlayAlpha)
                overlayController.setEngineBadge(
                    if (settings.engineMode == TranslationEngineMode.OFFLINE_FREE) "离线免费" else "AI"
                )
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                startForegroundWithMediaProjectionType()

                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, -1)
                val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultData == null) {
                    Toast.makeText(this, "未获得屏幕捕获授权，请重新启动", Toast.LENGTH_SHORT).show()
                    stopSelf()
                    return START_NOT_STICKY
                }

                try {
                    captureManager.start(resultCode, resultData) {
                        serviceScope.launch {
                            Toast.makeText(
                                this@FloatingTranslatorService,
                                "屏幕捕获已结束，悬浮翻译已停止",
                                Toast.LENGTH_SHORT
                            ).show()
                            stopSelf()
                        }
                    }
                    KotoFloatApp.setServiceRunning(true)
                    overlayController.show(currentSettings.overlayAlpha)
                    overlayController.updateStatus(
                        OverlayBubbleController.BubbleStatus.IDLE,
                        monitoring = false
                    )
                    overlayController.renderHistory(history)
                } catch (e: Exception) {
                    Toast.makeText(this, "启动录屏失败：${e.message}", Toast.LENGTH_LONG).show()
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundWithMediaProjectionType() {
        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun toggleAutoMonitor() {
        if (monitorJob?.isActive == true) {
            stopAutoMonitor()
            return
        }
        if (!currentSettings.isReadyToTranslate) {
            Toast.makeText(this, "当前为 AI 模式，请回首页填写 API Key 或切换为「纯离线免费」", Toast.LENGTH_LONG).show()
            overlayController.updateStatus(OverlayBubbleController.BubbleStatus.ERROR, false)
            return
        }

        lastCapturedOcrText = ""
        overlayController.updateStatus(OverlayBubbleController.BubbleStatus.MONITORING, true)
        monitorJob = serviceScope.launch {
            while (isActive) {
                if (!isBusyTranslating && regionSelector == null && replyDialog == null) {
                    runMonitorTick()
                }
                delay(currentSettings.monitorIntervalMs.coerceIn(1000L, 6000L))
            }
        }
    }

    private fun stopAutoMonitor() {
        monitorJob?.cancel()
        monitorJob = null
        overlayController.updateStatus(OverlayBubbleController.BubbleStatus.IDLE, false)
    }

    private suspend fun runMonitorTick() {
        val bitmap = captureManager.captureBitmap(currentSettings.captureRegion) ?: return
        val recognized = try {
            withContext(Dispatchers.Default) { ocrEngine.recognize(bitmap) }
        } catch (_: Exception) {
            ""
        } finally {
            bitmap.recycle()
        }

        if (!TextChangeDetector.isLikelyJapaneseForAutoMonitor(recognized)) return
        if (!TextChangeDetector.isMeaningfullyDifferent(lastCapturedOcrText, recognized)) return

        val textToTranslate = TextChangeDetector.extractNewLinesOrFallback(lastCapturedOcrText, recognized)
        lastCapturedOcrText = recognized

        if (!TextChangeDetector.isLikelyJapaneseForAutoMonitor(textToTranslate)) return

        isBusyTranslating = true
        overlayController.updateStatus(OverlayBubbleController.BubbleStatus.TRANSLATING, true)
        val result = translateWithActiveEngine(textToTranslate)
        isBusyTranslating = false

        result.onSuccess { entry ->
            appendHistory(entry)
            overlayController.renderHistory(history)
            val stillMonitoring = monitorJob?.isActive == true
            overlayController.updateStatus(
                if (stillMonitoring) OverlayBubbleController.BubbleStatus.MONITORING
                else OverlayBubbleController.BubbleStatus.IDLE,
                stillMonitoring
            )
        }.onFailure { err ->
            overlayController.renderHistory(history, statusMessage = "翻译出错：${err.message}")
            overlayController.updateStatus(OverlayBubbleController.BubbleStatus.ERROR, monitorJob?.isActive == true)
        }
    }

    private fun triggerSingleShotTranslate() {
        if (isBusyTranslating) return
        if (!currentSettings.isReadyToTranslate) {
            Toast.makeText(this, "当前为 AI 模式，请回首页填写 API Key 或切换为「纯离线免费」", Toast.LENGTH_LONG).show()
            return
        }

        serviceScope.launch {
            isBusyTranslating = true
            val wasMonitoring = monitorJob?.isActive == true
            overlayController.updateStatus(OverlayBubbleController.BubbleStatus.TRANSLATING, wasMonitoring)

            // Briefly hide overlay so we don't capture our own subtitle box
            overlayController.setTemporarilyHiddenForCapture(true)
            delay(110)
            val bitmap = captureManager.captureBitmap(currentSettings.captureRegion)
            overlayController.setTemporarilyHiddenForCapture(false)

            if (bitmap == null) {
                isBusyTranslating = false
                overlayController.renderHistory(history, statusMessage = "未能捕获屏幕画面，请稍后重试")
                overlayController.updateStatus(
                    if (wasMonitoring) OverlayBubbleController.BubbleStatus.MONITORING
                    else OverlayBubbleController.BubbleStatus.IDLE,
                    wasMonitoring
                )
                return@launch
            }

            val recognized = try {
                withContext(Dispatchers.Default) { ocrEngine.recognize(bitmap) }
            } catch (e: Exception) {
                ""
            } finally {
                bitmap.recycle()
            }

            if (!TextChangeDetector.isTranslatableForManualShot(recognized)) {
                isBusyTranslating = false
                overlayController.renderHistory(history, statusMessage = "框选区域内暂未识别到日文/文字，可点「框选」调整范围")
                overlayController.updateStatus(
                    if (wasMonitoring) OverlayBubbleController.BubbleStatus.MONITORING
                    else OverlayBubbleController.BubbleStatus.IDLE,
                    wasMonitoring
                )
                return@launch
            }

            lastCapturedOcrText = recognized
            val result = translateWithActiveEngine(recognized)
            isBusyTranslating = false

            result.onSuccess { entry ->
                appendHistory(entry)
                overlayController.setPanelVisible(true)
                overlayController.renderHistory(history)
                overlayController.updateStatus(
                    if (wasMonitoring) OverlayBubbleController.BubbleStatus.MONITORING
                    else OverlayBubbleController.BubbleStatus.IDLE,
                    wasMonitoring
                )
            }.onFailure { err ->
                overlayController.setPanelVisible(true)
                overlayController.renderHistory(history, statusMessage = "翻译失败：${err.message}")
                overlayController.updateStatus(OverlayBubbleController.BubbleStatus.ERROR, wasMonitoring)
            }
        }
    }

    private fun openRegionSelector() {
        if (regionSelector != null) return
        overlayController.setPanelVisible(false)
        val repo = (application as KotoFloatApp).settingsRepository
        regionSelector = RegionSelectorOverlay(
            context = this,
            windowManager = windowManager,
            initialRegion = currentSettings.captureRegion,
            onConfirm = { newRegion ->
                regionSelector = null
                lastCapturedOcrText = ""
                serviceScope.launch { repo.saveCaptureRegion(newRegion) }
                overlayController.setPanelVisible(true)
                Toast.makeText(this, "已更新聊天识别区域", Toast.LENGTH_SHORT).show()
            },
            onCancel = {
                regionSelector = null
                overlayController.setPanelVisible(true)
            }
        ).also { it.show() }
    }

    private fun openReplyDialog() {
        if (replyDialog != null) return
        val lastJp = history.lastOrNull()?.sourceJapanese.orEmpty()
        replyDialog = ReplyDialogOverlay(
            context = this,
            windowManager = windowManager,
            scope = serviceScope,
            selectedTone = currentSettings.defaultReplyTone,
            lastReceivedJapanese = lastJp,
            onGenerate = { chineseText, tone ->
                if (currentSettings.engineMode == TranslationEngineMode.OFFLINE_FREE) {
                    offlineEngine.translateChineseToJapanese(chineseText)
                } else {
                    aiClient.generateJapaneseReply(
                        settings = currentSettings,
                        chineseInput = chineseText,
                        tone = tone,
                        lastReceivedJapanese = lastJp
                    )
                }
            },
            onDismissed = {
                replyDialog = null
            }
        ).also { it.show() }
    }

    private suspend fun translateWithActiveEngine(japaneseText: String): Result<TranslationEntry> {
        return if (currentSettings.engineMode == TranslationEngineMode.OFFLINE_FREE) {
            offlineEngine.translateJapaneseToChinese(
                japaneseText = japaneseText,
                showSlangTips = currentSettings.showSlangTips
            )
        } else {
            aiClient.translateJapaneseChat(
                settings = currentSettings,
                japaneseText = japaneseText,
                recentContext = history
            )
        }
    }

    private fun appendHistory(entry: TranslationEntry) {
        history.add(entry)
        while (history.size > MAX_HISTORY) {
            history.removeAt(0)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingTranslatorService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setContentIntent(openAppIntent)
            .addAction(0, "停止悬浮翻译", stopIntent)
            .setOngoing(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopAutoMonitor()
        regionSelector?.dismiss()
        replyDialog?.dismiss()
        overlayController.destroy()
        captureManager.stop()
        ocrEngine.close()
        offlineEngine.close()
        serviceScope.cancel()
        KotoFloatApp.setServiceRunning(false)
        super.onDestroy()
    }
}
