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
     * 导入外部数据包（.db）：先写入临时文件校验，通过后落到 filesDir/wikipacks/<gameId>.db。
     * 失败抛带中文原因的异常。
     */
    fun importPack(uri: Uri): WikiMeta {
        val tmp = File(context.cacheDir, "import_wiki_${System.currentTimeMillis()}.db")
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IllegalArgumentException("无法读取所选文件")
            input.use { ins -> tmp.outputStream().use { ins.copyTo(it) } }
            if (tmp.length() == 0L) throw IllegalArgumentException("所选文件为空")
            return importLocalFile(tmp)
        } finally {
            if (tmp.exists()) tmp.delete()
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
