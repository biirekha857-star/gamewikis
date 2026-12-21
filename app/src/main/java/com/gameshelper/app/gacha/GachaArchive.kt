package com.gameshelper.app.gacha

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 抽卡记录本地归档：
 * 按「游戏 + UID」分别保存，每次获取后与已有归档按记录 id 去重合并，
 * 返回合并后的全部记录用于统计，这样多次获取（或接口只返回近 6 个月）也能保留完整历史。
 * 数据保存在 filesDir/gacha_archive.json。
 */
object GachaArchive {

    private const val FILE_NAME = "gacha_archive.json"

    data class MergeResult(
        val records: List<GachaRecord>, // 合并后的全部记录（按时间倒序）
        val fetchedCount: Int,          // 本次获取到的记录数
        val addedCount: Int,            // 本次新增的记录数
        val totalArchived: Int,         // 合并后归档总数
        val uid: String
    )

    private fun accountKey(game: GachaGame, uid: String): String =
        "${game.name}:${uid.ifBlank { "unknown" }}"

    private fun recordKey(r: GachaRecord, idx: Int = -1): String =
        r.id.ifBlank {
            "x|${r.gachaType}|${r.time}|${r.itemId}|${r.rankType}|${r.itemName}|${r.uid}|${if (idx >= 0) idx else ""}"
        }

    private fun toJson(r: GachaRecord): JSONObject = JSONObject().apply {
        put("id", r.id)
        put("uid", r.uid)
        put("gachaType", r.gachaType)
        put("itemId", r.itemId)
        put("itemName", r.itemName)
        put("itemType", r.itemType)
        put("time", r.time)
        put("rankType", r.rankType)
        put("count", r.count)
    }

    private fun fromJson(game: GachaGame, o: JSONObject): GachaRecord = GachaRecord(
        id = o.optString("id"),
        game = game,
        uid = o.optString("uid"),
        gachaType = o.optString("gachaType"),
        itemId = o.optString("itemId"),
        itemName = o.optString("itemName"),
        itemType = o.optString("itemType"),
        time = o.optString("time"),
        rankType = o.optInt("rankType"),
        count = o.optString("count"),
    )

    /** 读取某个游戏 + UID 的归档记录（按时间倒序）。 */
    @Synchronized
    fun load(ctx: Context, game: GachaGame, uid: String): List<GachaRecord> {
        val file = File(ctx.applicationContext.filesDir, FILE_NAME)
        if (!file.exists()) return emptyList()
        val root = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return emptyList()
        val acc = root.optJSONObject("accounts")?.optJSONObject(accountKey(game, uid)) ?: return emptyList()
        return parseRecords(game, acc.optJSONArray("records")).sortedByDescending { it.time }
    }

    private fun parseRecords(game: GachaGame, arr: JSONArray?): List<GachaRecord> {
        if (arr == null) return emptyList()
        val out = ArrayList<GachaRecord>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out += fromJson(game, o)
        }
        return out
    }

    /**
     * 将本次获取的记录与本地归档按 id 去重合并并落盘。
     * 同一 UID 同一游戏共用一份归档；重复记录只保留一条，新记录追加进归档。
     */
    @Synchronized
    fun mergeAndSave(ctx: Context, game: GachaGame, fetched: List<GachaRecord>): MergeResult {
        val file = File(ctx.applicationContext.filesDir, FILE_NAME)
        val root = if (file.exists()) {
            runCatching { JSONObject(file.readText()) }.getOrNull() ?: JSONObject()
        } else JSONObject()
        val accounts = root.optJSONObject("accounts") ?: JSONObject()
        val uid = fetched.firstOrNull { it.uid.isNotBlank() }?.uid.orEmpty()
        val key = accountKey(game, uid)
        val acc = accounts.optJSONObject(key) ?: JSONObject()

        val merged = LinkedHashMap<String, GachaRecord>()
        for (r in parseRecords(game, acc.optJSONArray("records"))) {
            merged[recordKey(r)] = r
        }
        var added = 0
        for ((idx, r) in fetched.withIndex()) {
            val k = recordKey(r, idx)
            if (k !in merged) added++
            merged[k] = r
        }
        val sorted = merged.values.sortedWith(compareBy<GachaRecord> { it.time }.thenBy { it.id })

        val arr = JSONArray()
        for (r in sorted) arr.put(toJson(r))
        val newAcc = JSONObject().apply {
            put("game", game.name)
            put("uid", uid)
            put("updatedAt", System.currentTimeMillis())
            put("records", arr)
        }
        accounts.put(key, newAcc)
        root.put("version", 1)
        root.put("accounts", accounts)

        val tmp = File(file.parentFile, "$FILE_NAME.tmp")
        runCatching {
            tmp.writeText(root.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(root.toString())
                tmp.delete()
            }
        }

        return MergeResult(
            records = sorted.sortedByDescending { it.time },
            fetchedCount = fetched.size,
            addedCount = added,
            totalArchived = sorted.size,
            uid = uid,
        )
    }

    /** 抽卡规划用：列出本机所有已归档账号（游戏 + UID + 记录）。 */
    data class ArchiveAccount(
        val game: GachaGame,
        val uid: String,
        val records: List<GachaRecord>
    )

    @Synchronized
    fun loadAll(ctx: Context): List<ArchiveAccount> {
        val file = File(ctx.applicationContext.filesDir, FILE_NAME)
        if (!file.exists()) return emptyList()
        val root = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return emptyList()
        val accounts = root.optJSONObject("accounts") ?: return emptyList()
        val out = ArrayList<ArchiveAccount>()
        val keys = accounts.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val acc = accounts.optJSONObject(k) ?: continue
            val game = GachaGame.entries.firstOrNull { it.name == acc.optString("game") } ?: continue
            val recs = parseRecords(game, acc.optJSONArray("records")).sortedByDescending { it.time }
            if (recs.isNotEmpty()) out += ArchiveAccount(game, acc.optString("uid"), recs)
        }
        return out.sortedByDescending { it.records.firstOrNull()?.time ?: "" }
    }
}
