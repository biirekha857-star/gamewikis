package com.gameshelper.app.wiki

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import java.io.Closeable
import java.io.File

/**
 * 只读的 Wiki 数据包仓库：一个游戏对应一个 SQLite 文件（*.db）。
 * 只打开当前游戏的库；切换游戏时关闭旧库、读取新库。
 * 搜索走 search_index（名称 / 拼音首字母 / 全拼），列表筛选也在 SQL 里完成，不做全表扫描。
 */
class WikiRepository private constructor(
    private val db: SQLiteDatabase,
    val meta: WikiMeta
) : Closeable {

    override fun close() {
        runCatching { db.close() }
    }

    // ---------- 搜索 ----------

    /** 全实体搜索：支持中文名称、拼音首字母（kfk）、全拼（kafuka），均为包含匹配并按相关度排序。 */
    fun search(query: String, limit: Int = 80): List<SearchHit> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val rawEsc = escapeLike(q)
        val lower = q.lowercase()
        val lowerEsc = escapeLike(lower)
        val sql = """
            SELECT entity_type, entity_id, name, extra FROM search_index
            WHERE game_id = ?
              AND (entity_type <> 'guide' OR ? = 1)
              AND (name LIKE ? ESCAPE '\' OR pinyin LIKE ? ESCAPE '\' OR pinyin_full LIKE ? ESCAPE '\')
            ORDER BY CASE
                WHEN name = ? THEN 0
                WHEN name LIKE ? ESCAPE '\' THEN 1
                WHEN pinyin = ? OR pinyin_full = ? THEN 1
                WHEN pinyin LIKE ? ESCAPE '\' OR pinyin_full LIKE ? ESCAPE '\' THEN 2
                ELSE 3 END,
                length(name), name
            LIMIT ?
        """.trimIndent()
        val args = arrayOf(
            meta.gameId,
            if (WikiFeatures.SHOW_GUIDES) "1" else "0",
            "%$rawEsc%", "%$lowerEsc%", "%$lowerEsc%",
            q, "$rawEsc%", lower, lower, "$lowerEsc%", "$lowerEsc%",
            limit.toString()
        )
        return db.rawQuery(sql, args).use { c ->
            val out = ArrayList<SearchHit>(c.count)
            while (c.moveToNext()) {
                out += SearchHit(c.getString(0), c.getString(1), c.getString(2), c.getString(3) ?: "")
            }
            out
        }
    }

    // ---------- 角色 ----------

    /** HSR 专属查询：图鉴包（schema 101）没有这些表，直接返回空，避免跨包误查。 */
    private val hsrOnly: Boolean get() = !meta.isCodexPack

    fun listCharacters(
        rarity: Int? = null,
        path: String? = null,
        element: String? = null,
        query: String = ""
    ): List<WikiCharacter> {
        if (!hsrOnly) return emptyList()
        val where = ArrayList<String>()
        val args = ArrayList<String>()
        args += meta.gameId // JOIN 里的 game_id
        where += "1 = 1"
        if (rarity != null) {
            where += "c.rarity = ?"
            args += rarity.toString()
        }
        if (!path.isNullOrBlank()) {
            where += "c.path = ?"
            args += path
        }
        if (!element.isNullOrBlank()) {
            where += "c.element = ?"
            args += element
        }
        val cond = searchCondition(
            "i.pinyin", "i.pinyin_full",
            listOf("i.name", "c.name", "c.path", "c.element", "c.role", "c.tags"),
            query, args
        )
        val sql = "SELECT c.* FROM characters c " +
            "LEFT JOIN search_index i ON i.game_id = ? AND i.entity_type = 'character' AND i.entity_id = c.id " +
            "WHERE ${where.joinToString(" AND ")}$cond " +
            "ORDER BY c.rarity DESC, COALESCE(i.pinyin, c.name) ASC"
        return db.rawQuery(sql, args.toTypedArray()).use { c ->
            val out = ArrayList<WikiCharacter>(c.count)
            while (c.moveToNext()) out += c.toCharacter()
            out
        }
    }

    fun getCharacter(id: String): WikiCharacter? =
        if (!hsrOnly) null else
        db.rawQuery("SELECT * FROM characters WHERE id = ?", arrayOf(id)).use { c ->
            if (c.moveToFirst()) c.toCharacter() else null
        }

    fun getEidolons(characterId: String): List<WikiEidolon> =
        if (!hsrOnly) emptyList() else
        db.rawQuery("SELECT * FROM character_eidolons WHERE character_id = ? ORDER BY idx ASC", arrayOf(characterId)).use { c ->
            val out = ArrayList<WikiEidolon>(c.count)
            while (c.moveToNext()) {
                out += WikiEidolon(
                    idx = c.getInt(c.getColumnIndexOrThrow("idx")),
                    name = c.getString(c.getColumnIndexOrThrow("name")) ?: "",
                    description = c.getString(c.getColumnIndexOrThrow("description")) ?: "",
                    icon = c.getString(c.getColumnIndexOrThrow("icon")) ?: ""
                )
            }
            out
        }

    /** 按名称取光锥图标资产路径（找不到返回空串）。 */
    fun equipmentIcon(name: String): String =
        if (!hsrOnly) "" else
        db.rawQuery("SELECT icon FROM equipment WHERE name = ? LIMIT 1", arrayOf(name)).use { c ->
            if (c.moveToFirst()) c.getString(0) ?: "" else ""
        }

    /** 按角色名/ID 取头像图标资产路径（配队成员用，找不到返回空串）。 */
    fun characterIcon(name: String): String {
        if (!hsrOnly) return ""
        val key = ICON_ALIASES[name] ?: name
        return db.rawQuery("SELECT icon FROM characters WHERE id = ? OR name = ? LIMIT 1", arrayOf(key, key)).use { c ->
            if (c.moveToFirst()) c.getString(0) ?: "" else ""
        }
    }

    fun characterPaths(): List<String> = if (!hsrOnly) emptyList() else distinct("SELECT DISTINCT path FROM characters WHERE path != '' ORDER BY path")

    fun characterElements(): List<String> = if (!hsrOnly) emptyList() else distinct("SELECT DISTINCT element FROM characters WHERE element != '' ORDER BY element")

    // ---------- 装备（光锥等） ----------

    fun listEquipment(
        rarity: Int? = null,
        path: String? = null,
        query: String = ""
    ): List<WikiEquipment> {
        if (!hsrOnly) return emptyList()
        val where = ArrayList<String>()
        val args = ArrayList<String>()
        args += meta.gameId
        where += "e.rarity > 0"
        if (rarity != null) {
            where += "e.rarity = ?"
            args += rarity.toString()
        }
        if (!path.isNullOrBlank()) {
            where += "e.path = ?"
            args += path
        }
        val cond = searchCondition(
            "i.pinyin", "i.pinyin_full",
            listOf("i.name", "e.name", "e.path", "e.skill_name", "e.tags", "e.skill_effect"),
            query, args
        )
        val sql = "SELECT e.* FROM equipment e " +
            "LEFT JOIN search_index i ON i.game_id = ? AND i.entity_type = 'equipment' AND i.entity_id = e.id " +
            "WHERE ${where.joinToString(" AND ")}$cond " +
            "ORDER BY e.rarity DESC, COALESCE(i.pinyin, e.name) ASC"
        return db.rawQuery(sql, args.toTypedArray()).use { c ->
            val out = ArrayList<WikiEquipment>(c.count)
            while (c.moveToNext()) out += c.toEquipment()
            out
        }
    }

    fun getEquipment(id: String): WikiEquipment? =
        if (!hsrOnly) null else db.rawQuery("SELECT * FROM equipment WHERE id = ?", arrayOf(id)).use { c ->
            if (c.moveToFirst()) c.toEquipment() else null
        }

    fun equipmentPaths(): List<String> = if (!hsrOnly) emptyList() else distinct("SELECT DISTINCT path FROM equipment WHERE path != '' ORDER BY path")

    // ---------- 遗器套装 ----------

    fun listSets(category: String? = null, query: String = ""): List<WikiSet> {
        if (!hsrOnly) return emptyList()
        val args = ArrayList<String>()
        args += meta.gameId
        val where = ArrayList<String>()
        where += "1 = 1"
        if (!category.isNullOrBlank()) {
            where += "s.category = ?"
            args += category
        }
        val cond = searchCondition(
            "i.pinyin", "i.pinyin_full",
            listOf("i.name", "s.name", "s.category", "s.tags", "s.two_piece", "s.four_piece"),
            query, args
        )
        val sql = "SELECT s.* FROM sets s " +
            "LEFT JOIN search_index i ON i.game_id = ? AND i.entity_type = 'set' AND i.entity_id = s.id " +
            "WHERE ${where.joinToString(" AND ")}$cond " +
            "ORDER BY s.category ASC, COALESCE(i.pinyin, s.name) ASC"
        return db.rawQuery(sql, args.toTypedArray()).use { c ->
            val out = ArrayList<WikiSet>(c.count)
            while (c.moveToNext()) out += c.toSet()
            out
        }
    }

    fun getSet(id: String): WikiSet? =
        if (!hsrOnly) null else db.rawQuery("SELECT * FROM sets WHERE id = ?", arrayOf(id)).use { c ->
            if (c.moveToFirst()) c.toSet() else null
        }

    fun setCategories(): List<String> = if (!hsrOnly) emptyList() else distinct("SELECT DISTINCT category FROM sets WHERE category != '' ORDER BY category")

    // ---------- 材料 ----------

    fun listMaterials(matType: String? = null, rarity: Int? = null, query: String = ""): List<WikiMaterial> {
        if (!hsrOnly) return emptyList()
        val args = ArrayList<String>()
        args += meta.gameId
        val where = ArrayList<String>()
        where += "1 = 1"
        if (!matType.isNullOrBlank()) {
            where += "m.mat_type = ?"
            args += matType
        }
        if (rarity != null) {
            where += "m.rarity = ?"
            args += rarity.toString()
        }
        val cond = searchCondition(
            "i.pinyin", "i.pinyin_full",
            listOf("i.name", "m.name", "m.mat_type", "m.description", "m.notes", "m.obtain"),
            query, args
        )
        val sql = "SELECT m.* FROM materials m " +
            "LEFT JOIN search_index i ON i.game_id = ? AND i.entity_type = 'material' AND i.entity_id = m.id " +
            "WHERE ${where.joinToString(" AND ")}$cond " +
            "ORDER BY m.mat_type ASC, m.rarity DESC, COALESCE(i.pinyin, m.name) ASC"
        return db.rawQuery(sql, args.toTypedArray()).use { c ->
            val out = ArrayList<WikiMaterial>(c.count)
            while (c.moveToNext()) out += c.toMaterial()
            out
        }
    }

    fun getMaterial(id: String): WikiMaterial? =
        if (!hsrOnly) null else db.rawQuery("SELECT * FROM materials WHERE id = ?", arrayOf(id)).use { c ->
            if (c.moveToFirst()) c.toMaterial() else null
        }

    fun materialTypes(): List<String> = if (!hsrOnly) emptyList() else distinct("SELECT DISTINCT mat_type FROM materials WHERE mat_type != '' ORDER BY mat_type")

    fun materialRarities(): List<Int> =
        if (!hsrOnly) emptyList() else
        db.rawQuery("SELECT DISTINCT rarity FROM materials WHERE rarity > 0 ORDER BY rarity DESC", null).use { c ->
            val out = ArrayList<Int>(c.count)
            while (c.moveToNext()) out += c.getInt(0)
            out
        }

    // ---------- 角色配装推荐（光锥 / 遗器 / 词条） ----------

    fun getBuilds(characterId: String): List<WikiBuild> {
        if (!hsrOnly) return emptyList()
        val sql = "SELECT * FROM character_builds WHERE character_id = ? ORDER BY sort ASC, id ASC"
        return db.rawQuery(sql, arrayOf(characterId)).use { c ->
            val out = ArrayList<WikiBuild>(c.count)
            while (c.moveToNext()) out += c.toBuild()
            out
        }
    }

    fun getLoadout(characterId: String): WikiLoadout? =
        if (!hsrOnly) null else
        db.rawQuery("SELECT * FROM character_loadouts WHERE character_id = ?", arrayOf(characterId)).use { c ->
            if (c.moveToFirst()) c.toLoadout() else null
        }

    // ---------- 攻略 ----------

    fun listGuides(query: String = ""): List<WikiGuide> {
        if (!hsrOnly) return emptyList()
        val args = ArrayList<String>()
        args += meta.gameId
        val cond = searchCondition(
            "i.pinyin", "i.pinyin_full",
            listOf("i.name", "g.name", "g.title", "g.description"),
            query, args
        )
        val sql = "SELECT g.* FROM guides g " +
            "LEFT JOIN search_index i ON i.game_id = ? AND i.entity_type = 'guide' AND i.entity_id = g.id " +
            "WHERE 1 = 1$cond " +
            "ORDER BY COALESCE(i.pinyin, g.name) ASC"
        return db.rawQuery(sql, args.toTypedArray()).use { c ->
            val out = ArrayList<WikiGuide>(c.count)
            while (c.moveToNext()) out += c.toGuide()
            out
        }
    }

    fun getGuide(id: String): WikiGuide? =
        if (!hsrOnly) null else db.rawQuery("SELECT * FROM guides WHERE id = ?", arrayOf(id)).use { c ->
            if (c.moveToFirst()) c.toGuide() else null
        }

    // ---------- 内部工具 ----------

    private fun distinct(sql: String): List<String> =
        db.rawQuery(sql, null).use { c ->
            val out = ArrayList<String>()
            while (c.moveToNext()) c.getString(0)?.takeIf { it.isNotEmpty() }?.let { out += it }
            out
        }

    private fun Cursor.s(name: String): String = getString(getColumnIndexOrThrow(name)) ?: ""
    private fun Cursor.i(name: String): Int = getInt(getColumnIndexOrThrow(name))

    private fun Cursor.toCharacter() = WikiCharacter(
        id = s("id"), name = s("name"), rarity = i("rarity"), element = s("element"), path = s("path"),
        role = s("role"), faction = s("faction"), limited = i("limited") != 0, tags = s("tags"),
        soulTags = s("soul_tags"), titleText = s("title_text"), notes = s("notes"), cv = s("cv"),
        version = s("version"), sourceUrl = s("source_url"), icon = s("icon"),
        baseHp = i("base_hp"), baseAtk = i("base_atk"), baseDef = i("base_def"), baseSpd = i("base_spd"),
        energy = i("energy"), traceBonus = s("trace_bonus"), growthJson = s("growth_json")
    )

    private fun Cursor.toEquipment() = WikiEquipment(
        id = s("id"), name = s("name"), kind = s("kind"), rarity = i("rarity"), path = s("path"),
        skillName = s("skill_name"), skillEffect = s("skill_effect"), hp = i("hp"), atk = i("atk"),
        def = i("def"), tags = s("tags"), notes = s("notes"), version = s("version"),
        obtain = s("obtain"), sourceUrl = s("source_url"), icon = s("icon")
    )

    private fun Cursor.toSet(): WikiSet {
        val piecesRaw = s("pieces_json").ifEmpty { "[]" }
        val pieces = ArrayList<WikiSetPiece>()
        runCatching {
            val arr = JSONArray(piecesRaw)
            for (j in 0 until arr.length()) {
                val o = arr.optJSONObject(j) ?: continue
                pieces += WikiSetPiece(
                    slot = o.optString("slot"),
                    name = o.optString("name"),
                    desc = o.optString("desc")
                )
            }
        }
        return WikiSet(
            id = s("id"), name = s("name"), category = s("category"), twoPiece = s("two_piece"),
            fourPiece = s("four_piece"), pieces = pieces, tags = s("tags"), version = s("version"),
            obtain = s("obtain"), sourceUrl = s("source_url"), icon = s("icon")
        )
    }

    private fun Cursor.toMaterial() = WikiMaterial(
        id = s("id"), name = s("name"), matType = s("mat_type"), rarity = i("rarity"),
        description = s("description"), notes = s("notes"), obtain = s("obtain"),
        version = s("version"), sourceUrl = s("source_url"), icon = s("icon")
    )

    private fun Cursor.toBuild(): WikiBuild {
        val lightcones = ArrayList<WikiLightConePick>()
        runCatching {
            val arr = JSONArray(s("lightcones_json").ifEmpty { "[]" })
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val names = ArrayList<String>()
                o.optJSONArray("names")?.let { na ->
                    for (j in 0 until na.length()) names += na.optString(j)
                }
                lightcones += WikiLightConePick(
                    names = names,
                    tag = o.optString("tag", "可选"),
                    summary = o.optString("short", ""),
                    reason = o.optString("reason", "")
                )
            }
        }
        val relics = ArrayList<WikiRelicPick>()
        runCatching {
            val arr = JSONArray(s("relics_json").ifEmpty { "[]" })
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                relics += WikiRelicPick(
                    type = o.optString("type", ""),
                    name = o.optString("name", ""),
                    count = o.optString("count", ""),
                    desc = o.optString("desc", "")
                )
            }
        }
        val stats = LinkedHashMap<String, String>()
        runCatching {
            val obj = org.json.JSONObject(s("stats_json").ifEmpty { "{}" })
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k, "")
                if (v.isNotEmpty()) stats[k] = v
            }
        }
        return WikiBuild(
            id = s("id"),
            characterId = s("character_id"),
            buildName = s("build_name").ifEmpty { "通用" },
            sort = i("sort"),
            lightcones = lightcones,
            relics = relics,
            stats = stats,
            sourceUrl = s("source_url")
        )
    }

    private fun Cursor.toLoadout(): WikiLoadout {
        val lightcones = ArrayList<WikiRecommendedLightCone>()
        runCatching {
            val arr = JSONArray(s("lightcones_json").ifEmpty { "[]" })
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name", "")
                if (name.isBlank()) continue
                lightcones += WikiRecommendedLightCone(
                    name = name,
                    rating = o.optInt("rating", 0),
                    stats = o.optString("stats", ""),
                    wikiId = o.optString("wikiId", ""),
                    icon = o.optString("icon", "")
                )
            }
        }
        val relics = ArrayList<WikiRelicLoadout>()
        runCatching {
            val arr = JSONArray(s("relics_json").ifEmpty { "[]" })
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val main = ArrayList<String>()
                o.optJSONArray("main")?.let { ma ->
                    for (j in 0 until ma.length()) {
                        val v = ma.optString(j)
                        if (v.isNotBlank()) main += v
                    }
                }
                relics += WikiRelicLoadout(
                    tunnel = o.optString("tunnel", ""),
                    planet = o.optString("planet", ""),
                    rating = o.optInt("rating", 0),
                    main = main,
                    sub = o.optString("sub", "")
                )
            }
        }
        val teams = ArrayList<WikiTeam>()
        runCatching {
            val arr = JSONArray(s("teams_json").ifEmpty { "[]" })
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val members = ArrayList<String>()
                o.optJSONArray("members")?.let { ma ->
                    for (j in 0 until ma.length()) {
                        val v = ma.optString(j)
                        if (v.isNotBlank()) members += v
                    }
                }
                val role = o.optString("role", "")
                if (role.isNotBlank() || members.isNotEmpty()) {
                    teams += WikiTeam(role = role, members = members)
                }
            }
        }
        return WikiLoadout(
            characterId = s("character_id"),
            source = s("source"),
            sourceUrl = s("source_url"),
            lightcones = lightcones,
            relics = relics,
            teams = teams
        )
    }

    private fun Cursor.toGuide() = WikiGuide(
        id = s("id"), name = s("name"), title = s("title"), category = s("category"),
        source = s("source"), url = s("url"), description = s("description")
    )

    // ---------- 通用图鉴（schema 101，多游戏聚合） ----------

    /** 列出某类型全部条目（category 非空时按分类过滤，query 走 search_index + 文本列）。 */
    fun listEntries(type: String, category: String = "", query: String = ""): List<WikiEntry> {
        val where = ArrayList<String>()
        val args = ArrayList<String>()
        where += "e.type = ?"
        args += type
        if (category.isNotBlank()) {
            where += "e.category = ?"
            args += category
        }
        if (query.isNotBlank()) {
            where += "(e.name LIKE ? ESCAPE '\\' OR e.subtitle LIKE ? ESCAPE '\\' OR e.tags LIKE ? ESCAPE '\\' " +
                "OR i.pinyin LIKE ? ESCAPE '\\' OR i.pinyin_full LIKE ? ESCAPE '\\')"
            val q = query.trim()
            val esc = escapeLike(q)
            val lower = escapeLike(q.lowercase())
            args += "%$esc%"; args += "%$esc%"; args += "%$esc%"
            args += "%$esc%"; args += "%$lower%"
        }
        val sql = "SELECT e.* FROM entries e " +
            "LEFT JOIN search_index i ON i.game_id = ? AND i.entity_type = e.type AND i.entity_id = e.id " +
            "WHERE ${where.joinToString(" AND ")} " +
            "ORDER BY e.rarity DESC, e.category, e.name ASC"
        val allArgs = ArrayList<String>()
        allArgs += meta.gameId
        allArgs += args
        return db.rawQuery(sql, allArgs.toTypedArray()).use { c ->
            val out = ArrayList<WikiEntry>(c.count)
            while (c.moveToNext()) out += c.toEntry()
            out
        }
    }

    /** 单个条目详情。 */
    fun getEntry(type: String, id: String): WikiEntry? =
        db.rawQuery(
            "SELECT * FROM entries WHERE type = ? AND id = ? LIMIT 1",
            arrayOf(type, id)
        ).use { c -> if (c.moveToNext()) c.toEntry() else null }

    /** 某类型的分类清单（按数量排序）。 */
    fun entryCategories(type: String): List<Pair<String, Int>> =
        db.rawQuery(
            "SELECT category, COUNT(*) FROM entries WHERE type = ? GROUP BY category ORDER BY COUNT(*) DESC",
            arrayOf(type)
        ).use { c ->
            val out = ArrayList<Pair<String, Int>>()
            while (c.moveToNext()) {
                val cat = c.getString(0) ?: ""
                if (cat.isNotBlank()) out += cat to c.getInt(1)
            }
            out
        }

    private fun Cursor.toEntry() = WikiEntry(
        id = s("id"),
        type = s("type"),
        name = s("name"),
        subtitle = s("subtitle"),
        category = s("category"),
        rarity = i("rarity"),
        tags = s("tags"),
        icon = s("icon"),
        summary = s("summary"),
        contentJson = s("content_json"),
        sourceUrl = s("source_url")
    )

    companion object {
        const val SUPPORTED_SCHEMA = 7

        /** 通用图鉴 schema（多游戏聚合）：entries + search_index + meta，任何游戏都能装。 */
        const val SUPPORTED_CODEX_SCHEMA = 101
        private val REQUIRED_TABLES_CODEX = setOf("meta", "entries", "search_index")
        private val ICON_ALIASES = mapOf(
            "仙舟三月七" to "三月七•巡猎",
            "三月七" to "三月七•存护"
        )
        private val REQUIRED_TABLES = setOf(
            "meta", "characters", "equipment", "sets", "materials", "guides",
            "character_builds", "character_loadouts", "character_eidolons", "search_index"
        )

        private fun escapeLike(raw: String): String =
            raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

        /**
         * 列表页的搜索条件：名称 / 首字母 / 全拼 走索引列，其余文本字段兼容中文关键词。
         * 参数顺序与占位符一致：pinyin(contains raw), pinyin_full(contains lower), 其余文本列(contains raw)。
         */
        private fun searchCondition(
            pinyinCol: String,
            fullCol: String,
            textCols: List<String>,
            query: String,
            args: MutableList<String>
        ): String {
            val q = query.trim()
            if (q.isEmpty()) return ""
            val raw = "%${escapeLike(q)}%"
            val lower = "%${escapeLike(q.lowercase())}%"
            args += raw
            args += lower
            textCols.forEach { args += raw }
            val parts = ArrayList<String>(textCols.size + 2)
            parts += "$pinyinCol LIKE ? ESCAPE '\\'"
            parts += "$fullCol LIKE ? ESCAPE '\\'"
            textCols.forEach { parts += "$it LIKE ? ESCAPE '\\'" }
            return " AND (" + parts.joinToString(" OR ") + ")"
        }

        /** 打开数据包并校验 schema；失败抛带原因的异常。 */
        fun open(file: File): WikiRepository {
            if (!file.isFile) throw IllegalStateException("数据包文件不存在")
            val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            val meta = try {
                validate(db)
            } catch (e: Exception) {
                db.close()
                throw e
            }
            return WikiRepository(db, meta)
        }

        /** 只读 meta（用于列出 / 校验数据包，不保留连接）。 */
        fun readMetaOnly(file: File): WikiMeta? =
            runCatching { open(file).use { it.meta } }.getOrNull()

        private fun validate(db: SQLiteDatabase): WikiMeta {
            val tables = HashSet<String>()
            db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
                while (c.moveToNext()) tables += c.getString(0)
            }
            val missing = REQUIRED_TABLES - tables
            if (missing.isNotEmpty()) throw IllegalStateException("不是有效的 Wiki 数据包（缺少表：${missing.joinToString()}）")
            val map = HashMap<String, String>()
            db.rawQuery("SELECT key, value FROM meta", null).use { c ->
                while (c.moveToNext()) map[c.getString(0)] = c.getString(1) ?: ""
            }
            val gameId = map["game_id"]?.takeIf { it.isNotBlank() } ?: throw IllegalStateException("数据包缺少 game_id")
            val schema = map["schema_version"]?.toIntOrNull() ?: throw IllegalStateException("数据包缺少 schema_version")
            if (schema != SUPPORTED_SCHEMA && schema != SUPPORTED_CODEX_SCHEMA) {
                throw IllegalStateException(
                    "数据包版本不兼容：schemaVersion=$schema（当前支持 $SUPPORTED_SCHEMA / $SUPPORTED_CODEX_SCHEMA），请更新 App 或数据包"
                )
            }
            // 双 schema：7 = HSR 专属表；101 = 通用图鉴（entries 表，多游戏聚合）。缺表校验按 schema 分开。
            val required = if (schema == SUPPORTED_CODEX_SCHEMA) REQUIRED_TABLES_CODEX else REQUIRED_TABLES
            val missingTables = required - tables
            if (missingTables.isNotEmpty()) {
                throw IllegalStateException("不是有效的 Wiki 数据包（缺少表：${missingTables.joinToString()}）")
            }
            val entryTypes = runCatching {
                val arr = org.json.JSONArray(map["entry_types"] ?: "[]")
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    EntryTypeSpec(
                        type = o.optString("type"),
                        label = o.optString("label"),
                        count = o.optInt("count")
                    )
                }
            }.getOrDefault(emptyList())
            return WikiMeta(
                gameId = gameId,
                gameName = map["game_name"]?.takeIf { it.isNotBlank() } ?: gameId,
                shortName = map["short_name"] ?: "",
                packVersion = map["pack_version"] ?: "",
                schemaVersion = schema,
                builtAt = map["built_at"] ?: "",
                source = map["source"] ?: "",
                sourceUrl = map["source_url"] ?: "",
                packageNames = (map["package_names"] ?: "").split(',').map { it.trim() }.filter { it.isNotEmpty() },
                equipLabel = map["equip_label"]?.takeIf { it.isNotBlank() } ?: "装备",
                setLabel = map["set_label"]?.takeIf { it.isNotBlank() } ?: "套装",
                unitLabel = map["unit_label"]?.takeIf { it.isNotBlank() } ?: "角色",
                dataNote = map["data_note"] ?: "",
                countCharacters = map["count_characters"]?.toIntOrNull() ?: 0,
                countEquipment = map["count_equipment"]?.toIntOrNull() ?: 0,
                countSets = map["count_sets"]?.toIntOrNull() ?: 0,
                countMaterials = map["count_materials"]?.toIntOrNull() ?: 0,
                countGuides = map["count_guides"]?.toIntOrNull() ?: 0,
                countBuilds = map["count_builds"]?.toIntOrNull() ?: 0,
                countBuildChars = map["count_build_chars"]?.toIntOrNull() ?: 0,
                countLoadouts = map["count_loadouts"]?.toIntOrNull() ?: 0,
                entryTypes = entryTypes
            )
        }
    }
}
