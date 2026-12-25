package com.gameshelper.app.pack

import android.content.Context
import com.gameshelper.app.wiki.WikiMeta
import com.gameshelper.app.wiki.WikiPackManager
import com.gameshelper.app.wiki.WikiRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * 资源包下载与安装：下载 zip → 校验大小 / sha256 → 解压到 filesDir/packs/<gameId>/ →
 * 把包内 *.db 导入为 Wiki 数据包 → 写入版本标记。
 */
class PackInstaller(context: Context) {

    private val appContext = context.applicationContext
    private val packManager = WikiPackManager(appContext)
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    companion object {
        private const val MARKER = ".pack.json"
    }

    /** 已安装资源包版本（从标记文件读取）；手动导入的 .db 没有标记，返回 null。 */
    fun installedVersion(gameId: String): String? {
        val f = File(PackAssets.packDir(appContext, gameId), MARKER)
        if (!f.isFile) return null
        return runCatching {
            JSONObject(f.readText()).optString("version").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    /**
     * 下载并安装资源包。
     * onProgress 的 fraction 为 null 表示已进入「校验 / 解压」阶段。
     */
    suspend fun install(pack: RemotePack, onProgress: (Float?, Long, Long) -> Unit): WikiMeta =
        withContext(Dispatchers.IO) {
            require(pack.gameId.isNotBlank()) { "资源包缺少 gameId" }
            val urls = (listOf(pack.url) + pack.mirrors).filter { it.startsWith("http") }.distinct()
            require(urls.isNotEmpty()) { "资源包下载地址无效" }
            val cacheZip = File(appContext.cacheDir, "pack_${pack.gameId}.zip.tmp")
            if (cacheZip.exists()) cacheZip.delete()
            try {
                var total = 0L
                var lastError: Exception? = null
                // 主源失败时自动切换镜像源（如 Gitee ↔ GitHub）
                for (u in urls) {
                    try {
                        if (cacheZip.exists()) cacheZip.delete()
                        total = download(u, pack, cacheZip, onProgress)
                        lastError = null
                        break
                    } catch (e: Exception) {
                        lastError = e
                        if (cacheZip.exists()) cacheZip.delete()
                    }
                }
                if (lastError != null) throw lastError
                if (pack.size > 0 && cacheZip.length() != pack.size) {
                    throw IllegalStateException("资源包大小不符（应为 ${pack.size} 字节，实际 ${cacheZip.length()} 字节）")
                }
                if (pack.sha256.isNotBlank() && !sha256(cacheZip).equals(pack.sha256, ignoreCase = true)) {
                    throw IllegalStateException("资源包校验失败（sha256 不匹配）")
                }
                onProgress(null, total, total)
                extractAndImport(pack, cacheZip)
            } finally {
                if (cacheZip.exists()) cacheZip.delete()
            }
        }

    /** 删除已下载资源包的本地文件（不动导入的 Wiki 数据库）。 */
    fun removePackFiles(gameId: String) {
        val dir = PackAssets.packDir(appContext, gameId)
        if (dir.exists()) dir.deleteRecursively()
        PackAssets.remove(gameId)
    }

    private fun download(url: String, pack: RemotePack, dst: File, onProgress: (Float?, Long, Long) -> Unit): Long {
        val request = Request.Builder()
            .url(url)
            .header("Cache-Control", "no-cache")
            .build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("下载失败：HTTP ${resp.code}")
            val body = resp.body ?: throw IllegalStateException("下载失败：空响应")
            val total = body.contentLength().takeIf { it > 0 } ?: pack.size
            body.byteStream().use { input ->
                FileOutputStream(dst).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var lastReport = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (done - lastReport >= 128 * 1024 || (total > 0 && done >= total)) {
                            lastReport = done
                            onProgress(if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null, done, total)
                        }
                    }
                }
            }
            return total
        }
    }

    private fun extractAndImport(pack: RemotePack, zip: File): WikiMeta {
        val tmpDir = File(appContext.filesDir, "packs/_tmp_${pack.gameId}")
        if (tmpDir.exists()) tmpDir.deleteRecursively()
        tmpDir.mkdirs()
        try {
            extractZip(zip, tmpDir)
            // 兼容 db 在压缩包根目录或 wikipacks/ 子目录两种打包方式
            val db = sequenceOf(tmpDir, File(tmpDir, "wikipacks"))
                .flatMap { dir -> dir.listFiles()?.asSequence() ?: emptySequence() }
                .firstOrNull { it.isFile && it.name.endsWith(".db") }
                ?: throw IllegalStateException("资源包内缺少数据包文件（*.db）")
            val checked = WikiRepository.readMetaOnly(db)
                ?: throw IllegalStateException("资源包内的数据包校验失败")
            if (checked.gameId != pack.gameId) {
                throw IllegalStateException("资源包与数据包游戏不匹配（${checked.gameId} ≠ ${pack.gameId}）")
            }
            val meta = packManager.importLocalFile(db)

            val target = PackAssets.packDir(appContext, pack.gameId)
            if (target.exists()) target.deleteRecursively()
            target.parentFile?.mkdirs()
            if (!tmpDir.renameTo(target)) {
                tmpDir.copyRecursively(target, overwrite = true)
                tmpDir.deleteRecursively()
            }
            val marker = JSONObject()
                .put("gameId", meta.gameId)
                .put("version", pack.packVersion.ifBlank { meta.packVersion })
                .put("installedAt", System.currentTimeMillis())
            File(target, MARKER).writeText(marker.toString())
            PackAssets.refresh(appContext)
            return meta
        } catch (e: Exception) {
            runCatching { tmpDir.deleteRecursively() }
            throw e
        }
    }

    private fun extractZip(zip: File, targetDir: File) {
        val canonicalRoot = targetDir.canonicalFile
        ZipInputStream(BufferedInputStream(FileInputStream(zip))).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val name = entry.name.replace('\\', '/')
                // 只拒绝独立的 ".." 路径段（目录穿越）；"J.E.T..png" 这类多点文件名合法
                if (name.startsWith("/") || name.split('/').any { it == ".." }) {
                    throw IllegalStateException("资源包内容非法：$name")
                }
                val outFile = File(targetDir, name)
                if (!outFile.canonicalPath.startsWith(canonicalRoot.path + File.separator)) {
                    throw IllegalStateException("资源包内容非法：$name")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { out -> zis.copyTo(out) }
                }
                zis.closeEntry()
            }
        }
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
