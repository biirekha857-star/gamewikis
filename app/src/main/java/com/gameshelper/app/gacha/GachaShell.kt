package com.gameshelper.app.gacha

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.gameshelper.app.gacha.IShellService
import kotlinx.coroutines.flow.MutableStateFlow
import rikka.shizuku.Shizuku

/**
 * ADB 抓取后端：Shizuku / Stellar（AIDL 用户服务）或 Root（su）。
 * 逐字还原 HoYoGet Next 的 Shell.kt 与 CaptureState.kt。
 */
object GachaShell {
    const val SHIZUKU_PKG = "moe.shizuku.privileged.api"
    const val STELLAR_PKG = "roro.stellar.manager"
    const val PERMISSION_REQUEST_CODE = 0x1001

    // ---------- 抓取状态 ----------
    /** 0 未安装 / 1 未启动 / 2 未授权 / 3 已就绪 / 5 正在运行 */
    val status = MutableStateFlow(0)
    val running = MutableStateFlow(false)
    val link = MutableStateFlow<String?>(null)
    val error = MutableStateFlow<String?>(null)
    val backend = MutableStateFlow("Shizuku")
    val hits = MutableStateFlow(0)

    fun reset() { link.value = null; error.value = null; hits.value = 0 }

    @Volatile private var remote: IShellService? = null
    @Volatile private var binding = false

    fun isInstalled(pm: PackageManager, pkg: String): Boolean = try {
        pm.getPackageInfo(pkg, 0); true
    } catch (_: Exception) { false }

    fun isStellar(pm: PackageManager): Boolean = isInstalled(pm, STELLAR_PKG)

    fun managerPackage(pm: PackageManager): String? = when {
        isInstalled(pm, STELLAR_PKG) -> STELLAR_PKG
        isInstalled(pm, SHIZUKU_PKG) -> SHIZUKU_PKG
        else -> null
    }

    fun managerLabel(pm: PackageManager): String = when (managerPackage(pm)) {
        STELLAR_PKG -> "Stellar"
        SHIZUKU_PKG -> "Shizuku"
        else -> "Shizuku"
    }

    fun statusOf(pm: PackageManager): Int {
        runCatching {
            if (Shizuku.pingBinder()) {
                return if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) 3 else 2
            }
        }
        return if (managerPackage(pm) == null) 0 else 1
    }

    fun requestPermission() {
        runCatching {
            if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
            }
        }
    }

    fun managerVersion(pm: PackageManager): String = try {
        val pkg = managerPackage(pm) ?: return ""
        pm.getPackageInfo(pkg, 0).versionName.orEmpty()
    } catch (_: Exception) { "" }

    fun hasRoot(): Boolean = try {
        val p = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor() == 0 && out.contains("uid=0")
    } catch (_: Throwable) { false }

    @Synchronized
    fun ensureBound(context: Context) {
        if (remote != null || binding) return
        binding = true
        val args = Shizuku.UserServiceArgs(ComponentName(context, GachaShellUserService::class.java))
            .daemon(false)
            .processNameSuffix("shell")
            .debuggable(false)
            .version(1)
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                remote = IShellService.Stub.asInterface(service)
                binding = false
            }
            override fun onServiceDisconnected(name: ComponentName?) {
                remote = null
                binding = false
            }
        }
        runCatching { Shizuku.bindUserService(args, conn) }.onFailure { binding = false }
    }

    fun execRemote(command: String): String? = try { remote?.exec(command) } catch (_: Throwable) { null }
    fun isRemoteReady(): Boolean = remote != null

    fun unbind() {
        runCatching { remote?.destroy() }
        remote = null
    }

    fun execRoot(command: String): String? = try {
        val p = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        out
    } catch (_: Throwable) { null }
}
