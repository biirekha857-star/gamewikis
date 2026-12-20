package com.gameshelper.app.gacha

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.gameshelper.app.MainActivity
import com.gameshelper.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * 前台服务：以 Shizuku/Stellar 或 Root 身份读取 logcat 并匹配抽卡链接。
 * 游戏打开抽卡历史页时会把含 authkey 的地址打进 logcat。
 */
class GachaCaptureService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile private var logcatProcess: Process? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_SHIZUKU -> {
                startForegroundCompat()
                GachaShell.backend.value = if (GachaShell.isStellar(packageManager)) "Stellar" else "Shizuku"
                GachaShell.reset()
                startCapture(useRoot = false, compatibility = intent.getBooleanExtra(EXTRA_COMPAT, false))
            }
            ACTION_START_ROOT -> {
                startForegroundCompat()
                GachaShell.backend.value = "Root"
                GachaShell.reset()
                startCapture(useRoot = true, compatibility = intent.getBooleanExtra(EXTRA_COMPAT, false))
            }
            ACTION_STOP -> stopCapture()
        }
        return START_NOT_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL_ID, "抽卡链接抓取", NotificationManager.IMPORTANCE_LOW)
            ch.description = "用于前台读取游戏日志获取抽卡链接"
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private fun startForegroundCompat() {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("正在监听抽卡链接")
            .setContentText("请在游戏中打开抽卡历史页面")
            .setSmallIcon(R.drawable.ic_stat_overlay)
            .setOngoing(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pi)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startCapture(useRoot: Boolean, compatibility: Boolean) {
        stopJobOnly()
        GachaShell.running.value = true
        GachaShell.status.value = 5
        GachaShell.error.value = null
        job = scope.launch {
            try {
                if (useRoot) {
                    if (!GachaShell.hasRoot()) {
                        GachaShell.error.value = "仍然无法获取Root权限"
                        GachaShell.status.value = 3
                        stopCapture()
                        return@launch
                    }
                    GachaShell.execRoot("setprop log.tag I; setprop persist.log.tag I")
                    GachaShell.execRoot("logcat -b all -c")
                    if (compatibility) pollRoot() else streamRoot()
                } else {
                    GachaShell.ensureBound(applicationContext)
                    var waited = 0
                    while (!GachaShell.isRemoteReady() && waited < 8000 && scope.isActive) {
                        delay(200)
                        waited += 200
                    }
                    if (!GachaShell.isRemoteReady()) {
                        GachaShell.error.value = "无法连接 ${GachaShell.backend.value} 服务，请确认已授权"
                        GachaShell.status.value = 3
                        stopCapture()
                        return@launch
                    }
                    GachaShell.execRemote("setprop log.tag I; setprop persist.log.tag I")
                    GachaShell.execRemote("logcat -b all -c")
                    pollRemote()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                // 用户主动停止，不是错误
            } catch (e: Exception) {
                GachaShell.error.value = e.message ?: "获取失败"
            } finally {
                GachaShell.running.value = false
                if (GachaShell.status.value == 5) GachaShell.status.value = 3
                stopSelf()
            }
        }
    }

    private suspend fun streamRoot() {
        val p = ProcessBuilder("su", "-c", "logcat").redirectErrorStream(true).start()
        logcatProcess = p
        BufferedReader(InputStreamReader(p.inputStream, Charsets.UTF_8), 8192).use { reader ->
            while (scope.isActive) {
                val line = reader.readLine() ?: break
                GachaLog.extract(line)?.let(::onMatch)
            }
        }
        runCatching { p.destroy() }
        logcatProcess = null
    }

    private suspend fun pollRoot() {
        while (scope.isActive) {
            GachaShell.execRoot("logcat -d -t 4000")?.let { out ->
                GachaLog.extractLast(out)?.let(::onMatch)
            }
            delay(500)
        }
    }

    private suspend fun pollRemote() {
        while (scope.isActive) {
            GachaShell.execRemote("logcat -d -t 4000")?.let { out ->
                GachaLog.extractLast(out)?.let(::onMatch)
            }
            delay(500)
        }
    }

    private fun onMatch(url: String) {
        if (GachaShell.link.value != url) {
            GachaShell.link.value = url
            GachaShell.hits.value = GachaShell.hits.value + 1
            GachaLinks.publish(url, LinkSource.ADB)
        }
    }

    private fun stopJobOnly() {
        runCatching { logcatProcess?.destroy() }
        logcatProcess = null
        job?.cancel()
        job = null
    }

    private fun stopCapture() {
        stopJobOnly()
        GachaShell.running.value = false
        if (GachaShell.status.value == 5) GachaShell.status.value = 3
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        stopJobOnly()
        scope.cancel()
        GachaShell.running.value = false
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "gacha_adb_channel"
        const val NOTIFICATION_ID = 2002
        const val ACTION_START_SHIZUKU = "com.gameshelper.app.gacha.SHIZUKU_START"
        const val ACTION_START_ROOT = "com.gameshelper.app.gacha.ROOT_START"
        const val ACTION_STOP = "com.gameshelper.app.gacha.STOP"
        const val EXTRA_COMPAT = "compat"

        fun start(context: Context, useRoot: Boolean, compatibility: Boolean) {
            val i = Intent(context, GachaCaptureService::class.java).apply {
                action = if (useRoot) ACTION_START_ROOT else ACTION_START_SHIZUKU
                putExtra(EXTRA_COMPAT, compatibility)
            }
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
        }

        fun stop(context: Context) {
            runCatching {
                context.startService(Intent(context, GachaCaptureService::class.java).apply { action = ACTION_STOP })
            }
        }
    }
}
