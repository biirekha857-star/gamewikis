package com.gameshelper.app.hsr

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** 遗器库中的一件遗器（原版 relics[] 元素：带 uid 与 equippedBy） */
data class OwnedRelic(val uid: String, val relic: RosterRelic, var equippedBy: String? = null)

/** 光锥库中的一把光锥（原版 lightcones[] 元素：带 uid 与 equippedBy） */
data class OwnedLightcone(val uid: String, val cone: RosterLightcone, var equippedBy: String? = null)

/**
 * 角色仓库本地存储（对齐原版 store 结构：characters / lightcones / relics / trailblazer）。
 */
class RosterStore(ctx: Context) {

    private val file = File(ctx.applicationContext.filesDir, "hsr_roster.json")

    val characters = LinkedHashMap<String, RosterCharacter>()
    val relics = ArrayList<OwnedRelic>()
    val lightcones = ArrayList<OwnedLightcone>()
    var trailblazer: String = "female"

    private fun newUid(): String {
        val bytes = ByteArray(8)
        java.security.SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    @Synchronized
    fun load() {
        characters.clear()
        relics.clear()
        lightcones.clear()
        if (!file.exists()) return
        runCatching {
            val root = JSONObject(file.readText())
            trailblazer = root.optString("trailblazer", "female")
            val co = root.optJSONObject("characters") ?: JSONObject()
            val keys = co.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                characters[k] = parseCharacter(co.getJSONObject(k))
            }
            root.optJSONArray("relics")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    relics += OwnedRelic(
                        uid = o.optString("uid"),
                        relic = parseRelic(o),
                        equippedBy = o.optString("equippedBy").ifBlank { null }
                    )
                }
            }
            root.optJSONArray("lightcones")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    lightcones += OwnedLightcone(
                        uid = o.optString("uid"),
                        cone = RosterLightcone(
                            id = o.optString("id"),
                            level = o.optInt("level", 80),
                            promotion = o.optInt("promotion", 6),
                            superimpose = o.optInt("superimpose", 1)
                        ),
                        equippedBy = o.optString("equippedBy").ifBlank { null }
                    )
                }
            }
        }
    }

    @Synchronized
    fun save() {
        runCatching {
            val root = JSONObject()
            root.put("version", 1)
            root.put("trailblazer", trailblazer)
            val co = JSONObject()
            for ((id, c) in characters) co.put(id, charToJson(c))
            root.put("characters", co)
            val rarr = JSONArray()
            for (o in relics) {
                val jo = relicToJson(o.relic)
                jo.put("uid", o.uid)
                jo.put("equippedBy", o.equippedBy ?: JSONObject.NULL)
                rarr.put(jo)
            }
            root.put("relics", rarr)
            val larr = JSONArray()
            for (o in lightcones) {
                val jo = JSONObject()
                jo.put("id", o.cone.id)
                jo.put("level", o.cone.level)
                jo.put("promotion", o.cone.promotion)
                jo.put("superimpose", o.cone.superimpose)
                jo.put("uid", o.uid)
                jo.put("equippedBy", o.equippedBy ?: JSONObject.NULL)
                larr.put(jo)
            }
            root.put("lightcones", larr)
            file.writeText(root.toString())
        }
    }

    @Synchronized
    fun put(c: RosterCharacter) {
        characters[c.id] = c
        save()
    }

    @Synchronized
    fun remove(id: String) {
        characters.remove(id)
        save()
    }

    fun get(id: String): RosterCharacter? = characters[id]

    /** 导出原始存档 JSON（用于备份） */
    fun rawSnapshot(): JSONObject =
        runCatching { if (file.exists()) JSONObject(file.readText()) else JSONObject() }.getOrElse { JSONObject() }

    /** 用备份内容整体替换并重新加载 */
    @Synchronized
    fun replaceFrom(root: JSONObject) {
        file.writeText(root.toString())
        load()
    }

    // ---------------- 遗器库操作 ----------------

    @Synchronized
    fun addOwnedRelic(r: RosterRelic): OwnedRelic {
        val o = OwnedRelic(newUid(), r, null)
        relics.add(o)
        save()
        return o
    }

    @Synchronized
    fun updateOwnedRelic(owned: OwnedRelic, r: RosterRelic) {
        val idx = relics.indexOf(owned)
        if (idx < 0) return
        val equipped = owned.equippedBy
        relics[idx] = OwnedRelic(owned.uid, r, equipped)
        val cid = equipped
        if (cid != null) {
            val c = characters[cid]
            val slot = HsrData.piece(r.pieceId)?.slot
            if (c != null && slot != null) characters[cid] = c.copy(relics = c.relics + (slot to r))
        }
        save()
    }

    @Synchronized
    fun deleteOwnedRelic(owned: OwnedRelic) {
        unequipRelic(owned)
        relics.remove(owned)
        save()
    }

    @Synchronized
    fun equipRelic(charId: String, owned: OwnedRelic) {
        val ch = characters[charId] ?: return
        val slot = HsrData.piece(owned.relic.pieceId)?.slot ?: return
        // 这件原来穿在别人身上 -> 先摘掉
        owned.equippedBy?.let { prev ->
            if (prev != charId) {
                val pc = characters[prev]
                if (pc != null && pc.relics[slot] == owned.relic) {
                    characters[prev] = pc.copy(relics = pc.relics - slot)
                }
            }
        }
        // 角色该槽位原有遗器若是库里的，解绑
        ch.relics[slot]?.let { old ->
            relics.firstOrNull { it.equippedBy == charId && it.relic == old }?.equippedBy = null
        }
        owned.equippedBy = charId
        characters[charId] = ch.copy(relics = ch.relics + (slot to owned.relic))
        save()
    }

    @Synchronized
    fun unequipRelic(owned: OwnedRelic) {
        val cid = owned.equippedBy ?: return
        val slot = HsrData.piece(owned.relic.pieceId)?.slot ?: return
        val c = characters[cid]
        if (c != null && c.relics[slot] == owned.relic) {
            characters[cid] = c.copy(relics = c.relics - slot)
        }
        owned.equippedBy = null
        save()
    }

    /** 角色详情里直接编辑/卸下某槽位遗器（同步遗器库的 equippedBy） */
    @Synchronized
    fun setCharacterRelic(charId: String, slot: String, r: RosterRelic?) {
        val ch = characters[charId] ?: return
        val old = ch.relics[slot]
        if (old != null) {
            relics.firstOrNull { it.equippedBy == charId && it.relic == old }?.equippedBy = null
        }
        if (r == null) {
            characters[charId] = ch.copy(relics = ch.relics - slot)
        } else {
            relics.firstOrNull { it.equippedBy == null && it.relic == r }?.equippedBy = charId
            characters[charId] = ch.copy(relics = ch.relics + (slot to r))
        }
        save()
    }

    // ---------------- 光锥库操作 ----------------

    @Synchronized
    fun addOwnedCone(c: RosterLightcone): OwnedLightcone {
        val o = OwnedLightcone(newUid(), c, null)
        lightcones.add(o)
        save()
        return o
    }

    @Synchronized
    fun updateOwnedCone(owned: OwnedLightcone, c: RosterLightcone) {
        val idx = lightcones.indexOf(owned)
        if (idx < 0) return
        val equipped = owned.equippedBy
        lightcones[idx] = OwnedLightcone(owned.uid, c, equipped)
        val cid = equipped
        if (cid != null) {
            val ch = characters[cid]
            if (ch != null) characters[cid] = ch.copy(lightcone = c)
        }
        save()
    }

    @Synchronized
    fun deleteOwnedCone(owned: OwnedLightcone) {
        unequipCone(owned)
        lightcones.remove(owned)
        save()
    }

    @Synchronized
    fun equipCone(charId: String, owned: OwnedLightcone) {
        val ch = characters[charId] ?: return
        owned.equippedBy?.let { prev ->
            if (prev != charId) {
                val pc = characters[prev]
                if (pc != null && pc.lightcone == owned.cone) {
                    characters[prev] = pc.copy(lightcone = null)
                }
            }
        }
        ch.lightcone?.let { old ->
            lightcones.firstOrNull { it.equippedBy == charId && it.cone == old }?.equippedBy = null
        }
        owned.equippedBy = charId
        characters[charId] = ch.copy(lightcone = owned.cone)
        save()
    }

    @Synchronized
    fun unequipCone(owned: OwnedLightcone) {
        val cid = owned.equippedBy ?: return
        val c = characters[cid]
        if (c != null && c.lightcone == owned.cone) {
            characters[cid] = c.copy(lightcone = null)
        }
        owned.equippedBy = null
        save()
    }

    @Synchronized
    fun setCharacterCone(charId: String, cone: RosterLightcone?) {
        val ch = characters[charId] ?: return
        ch.lightcone?.let { old ->
            lightcones.firstOrNull { it.equippedBy == charId && it.cone == old }?.equippedBy = null
        }
        if (cone == null) {
            characters[charId] = ch.copy(lightcone = null)
        } else {
            lightcones.firstOrNull { it.equippedBy == null && it.cone == cone }?.equippedBy = charId
            characters[charId] = ch.copy(lightcone = cone)
        }
        save()
    }

    companion object {
        fun relicToJson(r: RosterRelic): JSONObject {
            val ro = JSONObject()
            ro.put("pieceId", r.pieceId)
            ro.put("level", r.level)
            ro.put("mainAffix", r.mainAffix)
            val sa = JSONArray()
            r.subAffixes.forEach { s ->
                sa.put(JSONObject().apply { put("affix", s.affix); put("count", s.count); put("step", s.step) })
            }
            ro.put("subAffixes", sa)
            return ro
        }

        fun parseRelic(r: JSONObject): RosterRelic {
            val subs = ArrayList<RosterSubAffix>()
            r.optJSONArray("subAffixes")?.let { a ->
                for (i in 0 until a.length()) {
                    val s = a.optJSONObject(i) ?: continue
                    subs += RosterSubAffix(s.optString("affix"), s.optInt("count", 0), s.optInt("step", 0))
                }
            }
            return RosterRelic(
                pieceId = r.optString("pieceId"),
                level = r.optInt("level", 0),
                mainAffix = r.optString("mainAffix", "1"),
                subAffixes = subs
            )
        }

        fun buildToJson(b: RosterBuild): JSONObject {
            val o = JSONObject()
            o.put("id", b.id); o.put("name", b.name)
            o.put("level", b.level); o.put("promotion", b.promotion); o.put("eidolon", b.eidolon)
            b.lightcone?.let { lc ->
                o.put("lightcone", JSONObject().apply {
                    put("id", lc.id); put("level", lc.level); put("promotion", lc.promotion); put("superimpose", lc.superimpose)
                })
            } ?: o.put("lightcone", JSONObject.NULL)
            val tr = JSONArray(); b.traces.forEach { tr.put(it) }
            o.put("traces", tr)
            val mt = JSONArray(); b.majorTraces.forEach { mt.put(it) }
            o.put("majorTraces", mt)
            if (b.skills.isNotEmpty()) {
                val sk = JSONObject(); b.skills.forEach { (k, v) -> sk.put(k, v) }
                o.put("skills", sk)
            }
            val rel = JSONObject()
            for ((slot, r) in b.relics) rel.put(slot, relicToJson(r))
            o.put("relics", rel)
            return o
        }

        fun parseBuild(o: JSONObject): RosterBuild {
            val id = o.optString("id")
            val lc = o.optJSONObject("lightcone")?.let {
                RosterLightcone(it.optString("id"), it.optInt("level", 80), it.optInt("promotion", 6), it.optInt("superimpose", 1))
            }
            val traces = ArrayList<String>()
            o.optJSONArray("traces")?.let { a -> for (i in 0 until a.length()) traces += a.optString(i) }
            val major = ArrayList<Boolean>()
            o.optJSONArray("majorTraces")?.let { a -> for (i in 0 until a.length()) major += a.optBoolean(i) }
            val skills = LinkedHashMap<String, Int>()
            o.optJSONObject("skills")?.let { so ->
                val ks = so.keys()
                while (ks.hasNext()) { val k = ks.next(); skills[k] = so.optInt(k) }
            }
            val relics = LinkedHashMap<String, RosterRelic>()
            o.optJSONObject("relics")?.let { ro ->
                val ks = ro.keys()
                while (ks.hasNext()) {
                    val slot = ks.next()
                    val r = ro.optJSONObject(slot) ?: continue
                    relics[slot] = parseRelic(r)
                }
            }
            return RosterBuild(id, o.optString("name", "配装"), o.optInt("level", 80), o.optInt("promotion", 6),
                o.optInt("eidolon", 0), lc, relics, traces, major.ifEmpty { listOf(true, true, true) }, skills)
        }

        fun defaultFor(id: String): RosterCharacter {
            val ch = HsrData.character(id)
            return RosterCharacter(
                id = id,
                level = 80,
                promotion = 6,
                eidolon = 0,
                lightcone = null,
                traces = ch?.statTraces?.keys?.toList() ?: emptyList()
            )
        }

        fun charToJson(c: RosterCharacter): JSONObject {
            val o = JSONObject()
            o.put("id", c.id)
            o.put("level", c.level)
            o.put("promotion", c.promotion)
            o.put("eidolon", c.eidolon)
            c.lightcone?.let { lc ->
                o.put("lightcone", JSONObject().apply {
                    put("id", lc.id); put("level", lc.level); put("promotion", lc.promotion); put("superimpose", lc.superimpose)
                })
            } ?: o.put("lightcone", JSONObject.NULL)
            val tr = JSONArray(); c.traces.forEach { tr.put(it) }
            o.put("traces", tr)
            val mt = JSONArray(); c.majorTraces.forEach { mt.put(it) }
            o.put("majorTraces", mt)
            if (c.skills.isNotEmpty()) {
                val sk = JSONObject(); c.skills.forEach { (k, v) -> sk.put(k, v) }
                o.put("skills", sk)
            }
            val rel = JSONObject()
            for ((slot, r) in c.relics) rel.put(slot, relicToJson(r))
            o.put("relics", rel)
            if (c.builds.isNotEmpty()) {
                val ba = JSONArray()
                c.builds.forEach { ba.put(buildToJson(it)) }
                o.put("builds", ba)
            }
            if (c.customStats.isNotEmpty()) {
                val cs = JSONObject()
                c.customStats.forEach { (k, v) -> cs.put(k, v) }
                o.put("customStats", cs)
            }
            return o
        }

        fun parseCharacter(o: JSONObject): RosterCharacter {
            val id = o.optString("id")
            val lc = o.optJSONObject("lightcone")?.let {
                RosterLightcone(
                    id = it.optString("id"),
                    level = it.optInt("level", 80),
                    promotion = it.optInt("promotion", 6),
                    superimpose = it.optInt("superimpose", 1)
                )
            }
            val traces = ArrayList<String>()
            o.optJSONArray("traces")?.let { a -> for (i in 0 until a.length()) traces += a.optString(i) }
            val major = ArrayList<Boolean>()
            o.optJSONArray("majorTraces")?.let { a -> for (i in 0 until a.length()) major += a.optBoolean(i) }
            val skills = LinkedHashMap<String, Int>()
            o.optJSONObject("skills")?.let { so ->
                val ks = so.keys()
                while (ks.hasNext()) { val k = ks.next(); skills[k] = so.optInt(k) }
            }
            val relics = LinkedHashMap<String, RosterRelic>()
            o.optJSONObject("relics")?.let { ro ->
                val ks = ro.keys()
                while (ks.hasNext()) {
                    val slot = ks.next()
                    val r = ro.optJSONObject(slot) ?: continue
                    relics[slot] = parseRelic(r)
                }
            }
            val builds = ArrayList<RosterBuild>()
            o.optJSONArray("builds")?.let { a ->
                for (i in 0 until a.length()) {
                    val bo = a.optJSONObject(i) ?: continue
                    builds += parseBuild(bo)
                }
            }
            val custom = LinkedHashMap<String, Double>()
            o.optJSONObject("customStats")?.let { cs ->
                val ks = cs.keys()
                while (ks.hasNext()) { val k = ks.next(); custom[k] = cs.optDouble(k, 0.0) }
            }
            return RosterCharacter(
                id = id,
                level = o.optInt("level", 80),
                promotion = o.optInt("promotion", 6),
                eidolon = o.optInt("eidolon", 0),
                lightcone = lc,
                relics = relics,
                traces = traces,
                majorTraces = if (major.isEmpty()) listOf(true, true, true) else major,
                skills = skills,
                builds = builds,
                customStats = custom
            )
        }
    }
}
