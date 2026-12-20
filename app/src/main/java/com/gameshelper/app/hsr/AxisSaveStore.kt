package com.gameshelper.app.hsr

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom

/** 保存的一份行动轴：队伍 + 模式 + T 数 + 逐动改招记录（key "成员-回合" -> BASIC/SKILL） */
data class SavedAxis(
    val id: String,
    val name: String,
    val teamId: String?,
    val modeIdx: Int,
    val t: Int,
    val overrides: Map<String, String> = emptyMap(),
    /** 手动选人队伍的角色 ID；为空表示使用 teamId 对应的编队 */
    val memberIds: List<String> = emptyList(),
    /** 逐动技能目标（key "成员-回合" -> 敌人下标） */
    val targets: Map<String, String> = emptyMap()
)

class AxisSaveStore(ctx: Context) {
    private val file = File(ctx.applicationContext.filesDir, "hsr_axes.json")
    val items = ArrayList<SavedAxis>()

    private fun newId(): String {
        val b = ByteArray(6); SecureRandom().nextBytes(b)
        return b.joinToString("") { "%02x".format(it) }
    }

    fun rawSnapshot(): JSONObject =
        runCatching { if (file.exists()) JSONObject(file.readText()) else JSONObject() }.getOrElse { JSONObject() }

    @Synchronized
    fun replaceFrom(root: JSONObject) {
        file.writeText(root.toString())
        load()
    }

    @Synchronized
    fun load() {
        items.clear()
        if (!file.exists()) return
        runCatching {
            val root = JSONObject(file.readText())
            val arr = root.optJSONArray("axes") ?: return
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val ov = LinkedHashMap<String, String>()
                o.optJSONObject("overrides")?.let { m ->
                    val ks = m.keys()
                    while (ks.hasNext()) { val k = ks.next(); ov[k] = m.optString(k) }
                }
                items += SavedAxis(
                    id = o.optString("id"),
                    name = o.optString("name", "轴"),
                    teamId = o.optString("teamId").ifBlank { null },
                    modeIdx = o.optInt("modeIdx", 0),
                    t = o.optInt("t", 0),
                    overrides = ov,
                    memberIds = stringList(o.optJSONArray("memberIds")),
                    targets = parseTargets(o.optJSONObject("targets"))
                )
            }
        }
    }

    @Synchronized
    fun save() {
        runCatching {
            val root = JSONObject()
            val arr = org.json.JSONArray()
            for (a in items) {
                val o = JSONObject()
                o.put("id", a.id); o.put("name", a.name)
                o.put("teamId", a.teamId ?: JSONObject.NULL)
                o.put("modeIdx", a.modeIdx); o.put("t", a.t)
                o.put("memberIds", JSONArray(a.memberIds))
                val ov = JSONObject(); a.overrides.forEach { (k, v) -> ov.put(k, v) }
                o.put("overrides", ov)
                val tg = JSONObject(); a.targets.forEach { (k, v) -> tg.put(k, v) }
                if (a.targets.isNotEmpty()) o.put("targets", tg)
                arr.put(o)
            }
            root.put("axes", arr)
            file.writeText(root.toString())
        }
    }

    @Synchronized
    fun add(
        name: String,
        teamId: String?,
        modeIdx: Int,
        t: Int,
        overrides: Map<String, String>,
        memberIds: List<String> = emptyList(),
        targets: Map<String, String> = emptyMap()
    ): SavedAxis {
        val a = SavedAxis(newId(), name.ifBlank { "轴 ${items.size + 1}" }, teamId, modeIdx, t, overrides, memberIds, targets)
        items.add(a); save(); return a
    }

    @Synchronized
    fun remove(id: String) {
        items.removeAll { it.id == id }; save()
    }

    companion object {
        private const val PREFIX = "FFX1:"

        /** 分享码：分享轴为一段可复制的短码（FFX1: + URL-safe Base64 的紧凑 JSON） */
        fun encode(a: SavedAxis): String {
            val o = JSONObject()
            o.put("n", a.name)
            o.put("tm", a.teamId ?: JSONObject.NULL)
            o.put("mi", a.modeIdx)
            o.put("t", a.t)
            if (a.memberIds.isNotEmpty()) o.put("ms", JSONArray(a.memberIds))
            val ov = JSONObject()
            a.overrides.forEach { (k, v) -> ov.put(k, if (v == "SKILL") "S" else "B") }
            o.put("ov", ov)
            if (a.targets.isNotEmpty()) {
                val tg = JSONObject()
                a.targets.forEach { (k, v) -> tg.put(k, v) }
                o.put("tg", tg)
            }
            val b = o.toString().toByteArray(Charsets.UTF_8)
            return PREFIX + android.util.Base64.encodeToString(
                b,
                android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
            )
        }

        /** 解析分享码，失败返回 null */
        fun decode(codeRaw: String): SavedAxis? {
            val s = codeRaw.trim()
            if (!s.startsWith(PREFIX)) return null
            return runCatching {
                val bytes = android.util.Base64.decode(
                    s.removePrefix(PREFIX),
                    android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
                )
                val o = JSONObject(String(bytes, Charsets.UTF_8))
                val ov = LinkedHashMap<String, String>()
                o.optJSONObject("ov")?.let { m ->
                    val ks = m.keys()
                    while (ks.hasNext()) {
                        val k = ks.next()
                        ov[k] = if (m.optString(k) == "S") "SKILL" else "BASIC"
                    }
                }
                val b = ByteArray(6); SecureRandom().nextBytes(b)
                SavedAxis(
                    id = b.joinToString("") { "%02x".format(it) },
                    name = o.optString("n", "分享轴"),
                    teamId = o.optString("tm").ifBlank { null },
                    modeIdx = o.optInt("mi", 0),
                    t = o.optInt("t", 0),
                    overrides = ov,
                    memberIds = stringList(o.optJSONArray("ms")),
                    targets = parseTargets(o.optJSONObject("tg"))
                )
            }.getOrNull()
        }

        private fun parseTargets(obj: JSONObject?): Map<String, String> {
            if (obj == null) return emptyMap()
            val out = LinkedHashMap<String, String>()
            val ks = obj.keys()
            while (ks.hasNext()) {
                val k = ks.next()
                val v = obj.optString(k)
                if (k.isNotBlank() && v.isNotBlank()) out[k] = v
            }
            return out
        }

        private fun stringList(arr: JSONArray?): List<String> {
            if (arr == null) return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                arr.optString(i).takeIf { it.isNotBlank() }
            }
        }
    }
}
