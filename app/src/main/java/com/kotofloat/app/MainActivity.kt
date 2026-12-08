package com.kotofloat.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.kotofloat.app.data.AppSettings
import com.kotofloat.app.service.FloatingTranslatorService
import com.kotofloat.app.ui.MainScreen
import com.kotofloat.app.ui.theme.KotoFloatTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val hasOverlayPermission = mutableStateOf(false)
    private val hasNotificationPermission = mutableStateOf(true)

    private val mediaProjectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val serviceIntent = Intent(this, FloatingTranslatorService::class.java).apply {
                action = FloatingTranslatorService.ACTION_START
                putExtra(FloatingTranslatorService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(FloatingTranslatorService.EXTRA_RESULT_DATA, result.data)
            }
            ContextCompat.startForegroundService(this, serviceIntent)
            Toast.makeText(this, "KotoFloat 悬浮翻译已启动，可切换到日文应用啦！", Toast.LENGTH_SHORT).show()
            moveTaskToBack(true)
        } else {
            Toast.makeText(this, "已取消屏幕捕获授权", Toast.LENGTH_SHORT).show()
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        refreshPermissions()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        refreshPermissions()

        val repo = (application as KotoFloatApp).settingsRepository

        setContent {
            val settings by repo.settingsFlow.collectAsState(initial = AppSettings())
            val running by KotoFloatApp.serviceRunning.collectAsState()

            KotoFloatTheme {
                MainScreen(
                    settings = settings,
                    hasOverlayPermission = hasOverlayPermission.value,
                    hasNotificationPermission = hasNotificationPermission.value,
                    isServiceRunning = running,
                    onRequestOverlayPermission = { openOverlaySettings() },
                    onRequestNotificationPermission = { requestNotificationPermission() },
                    onStartFloatingService = { requestScreenCaptureAndStart() },
                    onStopFloatingService = {
                        val stopIntent = Intent(this, FloatingTranslatorService::class.java).apply {
                            action = FloatingTranslatorService.ACTION_STOP
                        }
                        startService(stopIntent)
                    },
                    onSaveEngineMode = { mode ->
                        lifecycleScope.launch { repo.saveEngineMode(mode) }
                    },
                    onSaveApiConfig = { url, key, model ->
                        lifecycleScope.launch { repo.saveApiConfig(url, key, model) }
                    },
                    onSavePreferences = { intervalMs, alpha, tone, showSlang ->
                        lifecycleScope.launch {
                            repo.savePreferences(intervalMs, alpha, tone, showSlang)
                        }
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
    }

    private fun refreshPermissions() {
        hasOverlayPermission.value = Settings.canDrawOverlays(this)
        hasNotificationPermission.value = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        startActivity(intent)
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun requestScreenCaptureAndStart() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "请先授予悬浮窗权限", Toast.LENGTH_SHORT).show()
            openOverlaySettings()
            return
        }
        val projectionManager =
            getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
    }
}
