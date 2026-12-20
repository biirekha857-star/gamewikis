package com.gameshelper.app.gacha

import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Shizuku / Stellar 用户服务。
 * Shizuku 会反射实例化本类并直接当作 IBinder 使用，所以必须是 IShellService.Stub 的子类，而不是 Service。
 */
class GachaShellUserService : IShellService.Stub() {
    override fun exec(command: String): String = runCatching {
        val p = ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start()
        val out = BufferedReader(InputStreamReader(p.inputStream, Charsets.UTF_8), 8192).use { it.readText() }
        p.waitFor()
        out
    }.getOrElse { "ERR: ${it.message}" }

    override fun destroy() { System.exit(0) }
}
