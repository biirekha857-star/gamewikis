package com.gameshelper.app.hsr

import android.content.Context
import com.gameshelper.app.pack.PackAssets
import org.json.JSONObject

data class VideoLineupChar(
    val id: String,
    val name: String,
    val eidolon: Int,
    val superimposition: Int
)

data class ScoreVideo(
    val kind: String,
    val bvid: String,
    val title: String,
    val upName: String,
    val date: String,
    val mode: String,
    val stage: String,
    val gold: String,
    val cycles: Int?,
    val av: Int?,
    val period: String,
    val lineup: List<VideoLineupChar>
)

data class ArchiveChar(
    val name: String,
    val eidolon: Int,
    val lightcone: String,
    val superimposition: Int
)

data class ArchiveRecord(
    val group: String,
    val runsInGroup: Int,
    val lineup: List<ArchiveChar>,
    val tag: String,
    val ltd: Int,
    val std: Int,
    val date: String,
    val cycle: String
)

data class ArchiveTarget(
    val mode: String,
    val season: String,
    val stage: String,
    val category: String,
    val totalRuns: Int,
    val archivedAt: String,
    val records: List<ArchiveRecord>
)

/** 原版「攻略视频 / 角色顶分」随资料包发布的快照数据（离线可用） */
object HsrCommunityData {
    @Volatile
    private var loaded = false
    val videos = ArrayList<ScoreVideo>()
    val targets = ArrayList<ArchiveTarget>()

    @Synchronized
    fun ensure(ctx: Context) {
        if (loaded) return
        val videosRaw = PackAssets.readText(ctx, "hsr/score_videos.json") ?: return
        val archiveRaw = PackAssets.readText(ctx, "hsr/records_archive.json") ?: "{}"

        runCatching {
            val arr = org.json.JSONArray(videosRaw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val line = ArrayList<VideoLineupChar>()
                o.optJSONArray("lineup")?.let { la ->
                    for (j in 0 until la.length()) {
                        val lo = la.optJSONObject(j) ?: continue
                        line += VideoLineupChar(
                            id = lo.optString("id"),
                            name = lo.optString("name"),
                            eidolon = lo.optInt("eidolon", 0),
                            superimposition = lo.optInt("superimposition", 0)
                        )
                    }
                }
                videos += ScoreVideo(
                    kind = o.optString("kind"),
                    bvid = o.optString("bvid"),
                    title = o.optString("title"),
                    upName = o.optString("upName"),
                    date = o.optString("date"),
                    mode = o.optString("mode"),
                    stage = o.optString("stage"),
                    gold = o.optString("gold"),
                    cycles = if (o.has("cycles") && !o.isNull("cycles")) o.optInt("cycles") else null,
                    av = if (o.has("av") && !o.isNull("av")) o.optInt("av") else null,
                    period = o.optString("period"),
                    lineup = line
                )
            }
        }

        runCatching {
            val root = JSONObject(archiveRaw)
            val arr = root.optJSONArray("targets") ?: org.json.JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val recs = ArrayList<ArchiveRecord>()
                o.optJSONArray("records")?.let { ra ->
                    for (j in 0 until ra.length()) {
                        val ro = ra.optJSONObject(j) ?: continue
                        val line = ArrayList<ArchiveChar>()
                        ro.optJSONArray("lineup")?.let { la ->
                            for (k in 0 until la.length()) {
                                val lo = la.optJSONObject(k) ?: continue
                                line += ArchiveChar(
                                    name = lo.optString("name"),
                                    eidolon = lo.optInt("eidolon", 0),
                                    lightcone = lo.optString("lightcone"),
                                    superimposition = lo.optInt("superimposition", 0)
                                )
                            }
                        }
                        recs += ArchiveRecord(
                            group = ro.optString("group"),
                            runsInGroup = ro.optInt("runs_in_group", 0),
                            lineup = line,
                            tag = ro.optString("tag"),
                            ltd = ro.optInt("ltd", 0),
                            std = ro.optInt("std", 0),
                            date = ro.optString("date"),
                            cycle = ro.optString("cycle")
                        )
                    }
                }
                targets += ArchiveTarget(
                    mode = o.optString("mode"),
                    season = o.optString("season"),
                    stage = o.optString("stage"),
                    category = o.optString("category"),
                    totalRuns = o.optInt("total_runs", 0),
                    archivedAt = o.optString("archived_at"),
                    records = recs
                )
            }
        }
        loaded = true
    }

    /** 资源包安装 / 更新后强制重新加载。 */
    @Synchronized
    fun reload(ctx: Context) {
        loaded = false
        videos.clear()
        targets.clear()
        ensure(ctx)
    }
}
