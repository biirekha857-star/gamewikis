package com.gameshelper.app.gacha

/** 抽卡记录统计（rank 5 → 五星，4 → 四星）。 */

data class PoolFiveHit(
    val itemName: String,
    val time: String,
    val pullsSinceLast: Int,          // 距上一个五星的抽数
    val isEarly: Boolean,             // 出金 < 该池硬保底
    val isStandard: Boolean = false,  // 是否「歪」到常驻（非UP）
)

data class GachaPoolStat(
    val poolKey: String,
    val poolName: String,
    val shortName: String,
    val total: Int,
    val fiveCount: Int,
    val fourCount: Int,
    val avgPullsPerFive: Double?,     // 含保底综合出金平均抽数
    val currentPity: Int,             // 距离上次五星已抽
    val history: List<PoolFiveHit>,   // 该池五星记录（按时间倒序）
    val upCount: Int = 0,             // 限定 UP 五星数
    val standardCount: Int = 0,       // 歪到常驻数
)

data class GachaSummary(
    val total: Int,
    val fiveCount: Int,
    val fourCount: Int,
    val fiveRate: Double,
    val currentPity: Int,
    val lastFiveName: String?,
    val pools: List<GachaPoolStat>,
    val monthly: List<MonthlyStat>,
    val uid: String = "",
    val upCount: Int = 0,             // 限定五星总数
    val standardCount: Int = 0,       // 常驻五星总数（含常驻/新手池里的常驻五星）
    val otherCount: Int = 0,          // 其余五星（如装扮池等）
    val notLoseRate: Double? = null,  // 小保底不歪率（%）
    val avgPullsPerUpChar: Double? = null,
    val avgPullsPerUpCone: Double? = null,
    val nickname: String = "",
)

data class MonthlyStat(val month: String, val total: Int, val fiveCount: Int)

object GachaAnalyze {

    /** 各游戏池子 key → 展示名 / 短名 */
    private val poolNames: Map<String, Pair<String, String>> = mapOf(
        "301" to ("角色活动（原神）" to "角色池"), "400" to ("武器活动（原神）" to "武器池"),
        "302" to ("常驻（原神）" to "常驻池"), "500" to ("千星奇域" to "装扮池"),
        "2001" to ("独家频段（绝区零）" to "角色池"), "3001" to ("音擎频段（绝区零）" to "音擎池"),
        "1001" to ("常驻频段（绝区零）" to "常驻池"),
        "11" to ("角色活动（星铁）" to "角色池"), "12" to ("光锥活动（星铁）" to "光锥池"),
        // 星铁联动池（3.4 Fate[UBW] 联动起）：接口为 getLdGachaLog，gacha_type 21/22
        "21" to ("联动角色（星铁）" to "联动角色"), "22" to ("联动光锥（星铁）" to "联动光锥"),
        "1" to ("常驻（星铁）" to "常驻池"), "2" to ("新手（星铁）" to "新手池"),
    )

    /** 各池硬保底（出五星所需抽数） */
    private val hardPity: Map<String, Int> = mapOf(
        "301" to 90, "400" to 80, "302" to 90, "500" to 90,
        "2001" to 90, "3001" to 80, "1001" to 90,
        "11" to 90, "12" to 80, "21" to 90, "22" to 80, "1" to 90, "2" to 50
    )

    /** 属于「限定 UP 池」的 key（能歪/保底计数） */
    private val upPoolKeys: Set<String> = setOf(
        "301", "400", "2001", "3001", "11", "12", "21", "22"
    )

    private val upCharKeys: Set<String> = setOf("301", "2001", "11", "21")
    private val upConeKeys: Set<String> = setOf("400", "3001", "12", "22")

    /** 常驻（非 UP）五星角色 / 光锥名称集合，用于判断「歪」与统计常驻五星。 */
    private val standardNames: Set<String> = setOf(
        // 星铁常驻五星角色
        "姬子", "瓦尔特", "布洛妮娅", "杰帕德", "克拉拉", "彦卿", "白露",
        // 星铁常驻五星光锥
        "银河铁道之夜", "无可取代的东西", "以世界之名", "时节不居", "但战斗还未结束",
        "如泥酣眠", "制胜的瞬间",
        // 原神常驻五星角色
        "迪卢克", "琴", "莫娜", "七七", "刻晴", "提纳里", "迪希雅", "梦见月瑞希",
        // 原神常驻五星武器
        "天空之刃", "天空之翼", "天空之傲", "天空之脊", "天空之卷", "风鹰剑", "和璞鸢",
        "狼的末路", "四风原典", "阿莫斯之弓",
        // 绝区零常驻 S 级代理人（A 级与限定 S 级不算常驻）
        "莱卡恩", "丽娜", "柯蕾妲", "十一号", "格莉丝", "猫又",
        // 绝区零常驻 S 级音擎
        "深海访客", "燃狱齿轮", "拘缚者", "钢铁肉垫", "嵌合编译器", "啜泣摇篮", "硫磺石",
    )

    fun poolName(key: String): String = poolNames[key]?.first ?: "卡池 $key"
    fun poolShortName(key: String): String = poolNames[key]?.second ?: "卡池 $key"
    fun hardPityOf(key: String): Int = hardPity[key] ?: 90
    fun isUpPool(key: String): Boolean = key in upPoolKeys
    fun isCharPool(key: String): Boolean = key in upCharKeys
    fun isConePool(key: String): Boolean = key in upConeKeys
    fun isLinkPool(key: String): Boolean = key == "21" || key == "22"
    fun isStandardName(name: String): Boolean = name in standardNames

    fun analyze(records: List<GachaRecord>): GachaSummary {
        if (records.isEmpty()) return GachaSummary(0, 0, 0, 0.0, 0, null, emptyList(), emptyList())

        val asc = records.sortedBy { it.time }
        val fiveCount = asc.count { it.isFiveStar }
        val fourCount = asc.count { it.isFourStar }
        val uid = asc.firstOrNull { it.uid.isNotBlank() }?.uid.orEmpty()

        val byPool = asc.groupBy { it.gachaType }
        val poolStats = byPool.map { (key, list) ->
            var sinceLast = 0
            val hits = ArrayList<PoolFiveHit>()
            for (r in list) {
                sinceLast++
                if (r.isFiveStar) {
                    hits += PoolFiveHit(
                        r.itemName, r.time, sinceLast, sinceLast < hardPityOf(key),
                        isStandard = isUpPool(key) && isStandardName(r.itemName)
                    )
                    sinceLast = 0
                }
            }
            val five = hits.size
            val std = if (isUpPool(key)) hits.count { it.isStandard } else 0
            GachaPoolStat(
                poolKey = key,
                poolName = poolName(key),
                shortName = poolShortName(key),
                total = list.size,
                fiveCount = five,
                fourCount = list.count { it.isFourStar },
                avgPullsPerFive = if (five > 0) list.size.toDouble() / five else null,
                currentPity = sinceLast,
                history = hits.reversed(),
                upCount = if (isUpPool(key)) five - std else 0,
                standardCount = std,
            )
        }.sortedByDescending { it.total }

        val maxPity = poolStats.maxOfOrNull { it.currentPity } ?: 0
        val lastFive = asc.lastOrNull { it.isFiveStar }

        // 小保底不歪率：UP 五星数 / (UP 五星数 + 歪的次数)
        val allUp = poolStats.filter { isUpPool(it.poolKey) }
        val upCount = allUp.sumOf { it.upCount }
        val loseCount = allUp.sumOf { it.standardCount }
        val notLoseRate = if (upCount + loseCount > 0) upCount * 100.0 / (upCount + loseCount) else null
        // 总结口径：所有池子的五星分别归入限定 / 常驻 / 其他，使三者之和等于总金数
        val allHits = poolStats.flatMap { p -> p.history.map { p.poolKey to it } }
        val totalUp = allHits.count { (key, h) -> isUpPool(key) && !isStandardName(h.itemName) }
        val totalStandard = allHits.count { (_, h) -> isStandardName(h.itemName) }
        val otherCount = (fiveCount - totalUp - totalStandard).coerceAtLeast(0)

        // 每 UP 花费：角色池总抽数 / 角色池 UP 数；光锥池同理
        val charPools = poolStats.filter { isCharPool(it.poolKey) }
        val conePools = poolStats.filter { isConePool(it.poolKey) }
        val charTotal = charPools.sumOf { it.total }
        val charUp = charPools.sumOf { it.upCount }
        val coneTotal = conePools.sumOf { it.total }
        val coneUp = conePools.sumOf { it.upCount }

        val monthly = asc.groupBy { it.time.take(7) }.map { (m, list) ->
            MonthlyStat(m, list.size, list.count { it.isFiveStar })
        }.sortedBy { it.month }

        return GachaSummary(
            total = asc.size,
            fiveCount = fiveCount,
            fourCount = fourCount,
            fiveRate = if (asc.isNotEmpty()) fiveCount * 100.0 / asc.size else 0.0,
            currentPity = maxPity,
            lastFiveName = lastFive?.itemName,
            pools = poolStats,
            monthly = monthly,
            uid = uid,
            upCount = totalUp,
            standardCount = totalStandard,
            otherCount = otherCount,
            notLoseRate = notLoseRate,
            avgPullsPerUpChar = if (charUp > 0) charTotal.toDouble() / charUp else null,
            avgPullsPerUpCone = if (coneUp > 0) coneTotal.toDouble() / coneUp else null,
        )
    }
}
