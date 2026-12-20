package com.gameshelper.app.hsr

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom

/** 一支 4 人编队（槽位 0..3，空位为 null） */
data class HsrTeam(
    val id: String,
    val name: String,
    val slots: List<String?> = listOf(null, null, null, null),
    /** 每号位使用的配装方案 id（null = 实际装配） */
    val builds: List<String?> = listOf(null, null, null, null)
)

/** 编队仓库（对齐原版 store：honkai-star-rail/team-builder 的 teams / activeTeamId） */
class TeamStore(ctx: Context) {

    private val file = File(ctx.applicationContext.filesDir, "hsr_teams.json")
    val teams = ArrayList<HsrTeam>()
    var activeTeamId: String? = null

    private fun newId(): String {
        val b = ByteArray(6)
        SecureRandom().nextBytes(b)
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
        teams.clear()
        activeTeamId = null
        if (!file.exists()) return
        runCatching {
            val root = JSONObject(file.readText())
            activeTeamId = root.optString("activeTeamId").ifBlank { null }
            root.optJSONArray("teams")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val slots = ArrayList<String?>()
                    val sa = o.optJSONArray("slots")
                    for (j in 0 until 4) {
                        val v = sa?.optString(j).orEmpty()
                        slots += v.ifBlank { null }
                    }
                    val blds = ArrayList<String?>()
                    val ba2 = o.optJSONArray("builds")
                    for (j in 0 until 4) {
                        val v = ba2?.optString(j).orEmpty()
                        blds += v.ifBlank { null }
                    }
                    teams += HsrTeam(o.optString("id"), o.optString("name", "编队 ${i + 1}"), slots, blds)
                }
            }
        }
    }

    @Synchronized
    fun save() {
        runCatching {
            val root = JSONObject()
            root.put("activeTeamId", activeTeamId ?: JSONObject.NULL)
            val arr = JSONArray()
            for (t in teams) {
                arr.put(JSONObject().apply {
                    put("id", t.id)
                    put("name", t.name)
                    val sa = JSONArray()
                    for (s in t.slots) sa.put(s ?: JSONObject.NULL)
                    put("slots", sa)
                    val ba = JSONArray()
                    for (b in t.builds) ba.put(b ?: JSONObject.NULL)
                    put("builds", ba)
                })
            }
            root.put("teams", arr)
            file.writeText(root.toString())
        }
    }

    @Synchronized
    fun addTeam(name: String, slots: List<String?>, builds: List<String?> = listOf(null, null, null, null)): HsrTeam {
        val t = HsrTeam(newId(), name.ifBlank { "编队 ${teams.size + 1}" }, slots, builds)
        teams.add(t)
        if (activeTeamId == null) activeTeamId = t.id
        save()
        return t
    }

    @Synchronized
    fun updateTeam(t: HsrTeam) {
        val idx = teams.indexOfFirst { it.id == t.id }
        if (idx >= 0) { teams[idx] = t; save() }
    }

    @Synchronized
    fun removeTeam(id: String) {
        teams.removeAll { it.id == id }
        if (activeTeamId == id) activeTeamId = teams.firstOrNull()?.id
        save()
    }

    @Synchronized
    fun setActive(id: String) {
        activeTeamId = id
        save()
    }
}
