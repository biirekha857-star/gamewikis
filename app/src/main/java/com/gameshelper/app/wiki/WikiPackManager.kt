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
 * Wiki 数据包管理：
 * - 内置包：assets/wikipacks 目录下的 db 文件，更新 App 后自动同步到 filesDir/bundled_wikipacks/
 * - 导入包：filesDir/wikipacks/<game_id>.db（同 game_id 覆盖内置包）
 * - 统一校验：只读打开 + schema 校验（缺表 / schemaVersion 不符直接拒绝）
 */
class WikiPackManager(private val context: Context) {

    private val prefs = context.getSharedPreferences("wiki_packs", Context.MODE_PRIVATE)
    private val bundledDir: File get() = File(context.filesDir, "bundled_wikipacks")
    private val importedDir: File get() = File(context.filesDir, "wikipacks")

    private fun assetPackNames(): List<String> =
        runCatching { context.assets.list("wikipacks")?.filter { it.endsWith(".db") }.orEmpty() }
            .getOrDefault(emptyList())
            .sorted()

    /** 应用安装/更新后把内置数据包同步到私有目录（覆盖旧副本）。 */
    private fun syncBundledIfNeeded() {
        val stamp = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        }.getOrDefault(0L)
        if (prefs.getLong(KEY_SYNC_STAMP, -1L) == stamp && bundledDir.isDirectory) return
        bundledDir.mkdirs()
        assetPackNames().forEach { name ->
            runCatching {
                context.assets.open("wikipacks/$name").use { input ->
                    File(bundledDir, name).outputStream().use { input.copyTo(it) }
                }
            }
        }
        prefs.edit().putLong(KEY_SYNC_STAMP, stamp).apply()
    }

    fun availablePacks(): List<WikiPackEntry> {
        syncBundledIfNeeded()
        val byId = LinkedHashMap<String, WikiPackEntry>()
        // 导入包优先（同 game_id 覆盖内置）
        importedDir.listFiles { f -> f.isFile && f.name.endsWith(".db") }
            ?.sortedBy { it.name }
            ?.forEach { file ->
                val meta = WikiRepository.readMetaOnly(file) ?: return@forEach
                byId[meta.gameId] = WikiPackEntry(meta, file, imported = true)
            }
        bundledDir.listFiles { f -> f.isFile && f.name.endsWith(".db") }
            ?.sortedBy { it.name }
            ?.forEach { file ->
                val meta = WikiRepository.readMetaOnly(file) ?: return@forEach
                if (!byId.containsKey(meta.gameId)) byId[meta.gameId] = WikiPackEntry(meta, file, imported = false)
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
            val repo = WikiRepository.open(tmp)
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
            if (!tmp.renameTo(dst)) {
                tmp.copyTo(dst, overwrite = true)
                tmp.delete()
            }
            return meta
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    /** 导出当前数据包（复制当前生效的 .db 文件）。 */
    fun exportPack(gameId: String, uri: Uri) {
        val entry = availablePacks().firstOrNull { it.meta.gameId == gameId }
            ?: throw IllegalArgumentException("找不到该数据包")
        val out = context.contentResolver.openOutputStream(uri) ?: throw IllegalArgumentException("无法写入所选文件")
        out.use { os -> entry.file.inputStream().use { it.copyTo(os) } }
    }

    /** 仅允许删除导入的数据包（内置包删不掉，删除后回退到内置版本）。 */
    fun deleteImported(gameId: String): Boolean {
        val f = File(importedDir, "$gameId.db")
        if (!f.isFile) return false
        return runCatching { f.delete() }.getOrDefault(false)
    }

    companion object {
        const val DEFAULT_GAME_ID = "hsr"
        private const val KEY_SYNC_STAMP = "bundled_sync_stamp"
    }
}
