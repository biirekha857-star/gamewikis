package com.gameshelper.app.pack

import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * 资源包文件解析。
 *
 * 应用本体不再内置游戏数据：资源包（公告以外的 hsr 下 JSON、modules/、wiki_icons/ 等）
 * 下载并解压到 `filesDir/packs/<gameId>/`，这里按相对路径查找文件；
 * 找不到时再回退到 APK assets（向后兼容、也方便开发调试）。
 */
object PackAssets {

    private val roots = ConcurrentHashMap<String, File>()

    fun packDir(ctx: Context, gameId: String): File =
        File(ctx.applicationContext.filesDir, "packs/$gameId")

    /** 扫描已解压的资源包目录并登记。 */
    @Synchronized
    fun refresh(ctx: Context) {
        val base = File(ctx.applicationContext.filesDir, "packs")
        roots.clear()
        base.listFiles()?.forEach { dir ->
            if (dir.isDirectory && !dir.name.startsWith("_tmp")) roots[dir.name] = dir
        }
    }

    @Synchronized
    fun register(gameId: String, dir: File) {
        if (dir.isDirectory) roots[gameId] = dir else roots.remove(gameId)
    }

    @Synchronized
    fun remove(gameId: String) {
        roots.remove(gameId)
    }

    /** 相对路径规范化：去掉开头的 `/`，拒绝目录穿越（只拦独立的 ".." 路径段，多点文件名合法）。 */
    private fun normalize(path: String): String? {
        val p = path.trim().replace('\\', '/').trimStart('/')
        if (p.isEmpty() || p.split('/').any { it == ".." }) return null
        return p
    }

    /** 在已安装资源包中查找文件；找到返回真实文件。 */
    fun resolve(path: String): File? {
        val p = normalize(path) ?: return null
        for (root in roots.values) {
            val f = File(root, p)
            if (f.isFile) return f
        }
        return null
    }

    fun open(ctx: Context, path: String): InputStream? {
        resolve(path)?.let { file ->
            return runCatching { FileInputStream(file) }.getOrNull()
        }
        val p = normalize(path) ?: return null
        return runCatching { ctx.applicationContext.assets.open(p) }.getOrNull()
    }

    fun readText(ctx: Context, path: String): String? =
        open(ctx, path)?.use { input ->
            runCatching { input.bufferedReader().use { it.readText() } }.getOrNull()
        }
}
