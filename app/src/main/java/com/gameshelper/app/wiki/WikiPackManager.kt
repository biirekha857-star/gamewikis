package com.gameshelper.app.wiki

import android.content.Context
import android.net.Uri
import java.io.File

data class WikiPackEntry(
    val meta: WikiMeta,
    val file: File,
    val imported: Boolean
)

/**
 * Wiki 数据包管理（空壳模式）：
 * - 应用不再内置游戏数据，资源包由下载器解压到 filesDir/packs/<game_id>/ 并把 db 导入到 filesDir/wikipacks/<game_id>.db
 * - 手动导入的 .db 也落在 filesDir/wikipacks/<game_id>.db（同 game_id 覆盖）
 * - 统一校验：只读打开 + schema 校验（缺表 / schemaVersion 不符直接拒绝）
 */
class WikiPackManager(private val context: Context) {

    private val importedDir: File get() = File(context.filesDir, "wikipacks")

    init {
        // 0.3.x 及更早版本会把内置数据包同步到这个目录；升级到空壳后清掉旧副本
        runCatching { File(context.filesDir, "bundled_wikipacks").deleteRecursively() }
    }

    fun availablePacks(): List<WikiPackEntry> {
        val byId = LinkedHashMap<String, WikiPackEntry>()
        importedDir.listFiles { f -> f.isFile && f.name.endsWith(".db") }
            ?.sortedBy { it.name }
            ?.forEach { file ->
                val meta = WikiRepository.readMetaOnly(file) ?: return@forEach
                byId[meta.gameId] = WikiPackEntry(meta, file, imported = true)
            }
        return byId.values.sortedWith(compareBy({ it.meta.gameId != DEFAULT_GAME_ID }, { it.meta.gameId }))
    }

    /** 前台包名 → 对应游戏 id（用于自动识别）。 */
    fun findByPackage(pkg: String): String? =
        availablePacks().firstOrNull { pkg in it.meta.packageNames }?.meta?.gameId

    /**
     * 导入外部数据包：支持两种格式
     * - 裸 .db（旧方式，直接校验导入）
     * - 资源包 zip（与在线下载同构：db + wiki_icons/ 等，按文件头识别自动解包）
     * 失败抛带中文原因的异常。
     */
    fun importPack(uri: Uri): WikiMeta {
        val tmp = File(context.cacheDir, "import_wiki_${System.currentTimeMillis()}.bin")
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IllegalArgumentException("无法读取所选文件")
            input.use { ins -> tmp.outputStream().use { ins.copyTo(it) } }
            if (tmp.length() == 0L) throw IllegalArgumentException("所选文件为空")
            return if (isZipFile(tmp)) importZip(tmp) else importLocalFile(tmp)
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    /** ZIP 本地文件头：PK\x03\x04。 */
    private fun isZipFile(f: File): Boolean =
        runCatching {
            f.inputStream().use { ins ->
                val b = ByteArray(4)
                val n = ins.read(b)
                n == 4 && b[0] == 'P'.code.toByte() && b[1] == 'K'.code.toByte() && b[2] == 3.toByte() && b[3] == 4.toByte()
            }
        }.getOrDefault(false)

    /** 解包资源包 zip：db 导入为 Wiki 数据包，其余文件（图标等）落到 filesDir/packs/<gameId>/。 */
    private fun importZip(zipFile: File): WikiMeta {
        val staging = File(context.cacheDir, "import_pack_${System.currentTimeMillis()}")
        try {
            staging.mkdirs()
            java.util.zip.ZipInputStream(java.io.BufferedInputStream(zipFile.inputStream())).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    // 只拒绝独立的 ".." 路径段（目录穿越）；"J.E.T..png" 这类多点文件名合法
                    if (name.split('/', '\\').any { it == ".." }) throw IllegalArgumentException("资源包内容非法：$name")
                    val out = File(staging, name)
                    if (entry.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        java.io.FileOutputStream(out).use { fos -> zis.copyTo(fos) }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            val dbs = staging.walkTopDown().filter { it.isFile && it.name.endsWith(".db") }.toList()
            if (dbs.isEmpty()) throw IllegalArgumentException("资源包 zip 中没有找到 .db 文件")
            if (dbs.size > 1) throw IllegalArgumentException("资源包 zip 中含有多个 .db 文件，无法确定目标")
            val meta = importLocalFile(dbs[0]) // db 被移入 wikipacks/<gameId>.db
            // 其余文件（wiki_icons 等）落到 packs/<gameId>/，供 PackAssets 读取
            val packDir = File(context.filesDir, "packs/${meta.gameId}")
            packDir.mkdirs()
            staging.walkTopDown().filter { it.isFile && !it.name.endsWith(".db") }.forEach { f ->
                val rel = f.relativeTo(staging).invariantSeparatorsPath
                val dst = File(packDir, rel)
                dst.parentFile?.mkdirs()
                f.copyTo(dst, overwrite = true)
            }
            com.gameshelper.app.pack.PackAssets.register(meta.gameId, packDir)
            return meta
        } finally {
            staging.deleteRecursively()
        }
    }

    /**
     * 导入本地 .db 文件（资源包解压出来的，或上面 importPack 复制的临时文件）：
     * 校验通过后落到 filesDir/wikipacks/<gameId>.db，文件被移走。
     */
    fun importLocalFile(dbFile: File): WikiMeta {
        if (!dbFile.isFile || dbFile.length() == 0L) throw IllegalArgumentException("所选文件为空")
        val repo = WikiRepository.open(dbFile)
        val meta = try {
            repo.meta
        } finally {
            repo.close()
        }
        if (meta.countCharacters + meta.countEquipment + meta.countSets + meta.countMaterials + meta.countGuides == 0) {
            throw IllegalArgumentException("数据包内没有任何条目")
        }
        importedDir.mkdirs()
        val dst = File(importedDir, "${meta.gameId}.db")
        if (dst.exists()) dst.delete()
        if (!dbFile.renameTo(dst)) {
            dbFile.copyTo(dst, overwrite = true)
            dbFile.delete()
        }
        return meta
    }

    /** 导出当前数据包（复制当前生效的 .db 文件）。 */
    fun exportPack(gameId: String, uri: Uri) {
        val entry = availablePacks().firstOrNull { it.meta.gameId == gameId }
            ?: throw IllegalArgumentException("找不到该数据包")
        val out = context.contentResolver.openOutputStream(uri) ?: throw IllegalArgumentException("无法写入所选文件")
        out.use { os -> entry.file.inputStream().use { it.copyTo(os) } }
    }

    /** 删除已下载 / 导入的数据包（当前游戏随后由调用方切换或回到资源包设置页）。 */
    fun deleteImported(gameId: String): Boolean {
        val f = File(importedDir, "$gameId.db")
        if (!f.isFile) return false
        return runCatching { f.delete() }.getOrDefault(false)
    }

    companion object {
        const val DEFAULT_GAME_ID = "hsr"
    }
}
