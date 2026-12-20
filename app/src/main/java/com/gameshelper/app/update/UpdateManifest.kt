package com.gameshelper.app.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 更新清单（站点上的 update.md / update.json）。
 *
 * update.md 格式：
 * ```
 * ---
 * versionCode: 4
 * versionName: 0.3.1
 * apkUrl: https://.../GameWIKIS-0.3.1.apk
 * forceUpdate: false
 * minSupportedVersionCode: 3
 * publishedAt: 2026-12-20
 * ---
 *
 * 更新要点正文（Markdown）
 * ```
 */
@Serializable
data class UpdateManifest(
    @SerialName("versionCode") val versionCode: Int,
    @SerialName("versionName") val versionName: String,
    @SerialName("apkUrl") val apkUrl: String,
    @SerialName("changelog") val changelog: String = "",
    @SerialName("forceUpdate") val forceUpdate: Boolean = false,
    @SerialName("minSupportedVersionCode") val minSupportedVersionCode: Int = 0,
    @SerialName("publishedAt") val publishedAt: String = "",
)

/** 解析 update.md 的 front matter（只认朴素 key: value，不引入 YAML 库）。 */
object UpdateManifestParser {

    private const val FENCE = "---"

    fun parseMarkdown(raw: String): UpdateManifest? {
        val text = raw.removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        val lines = text.lines()

        val start = lines.indexOfFirst { it.isNotBlank() }
        if (start < 0 || lines[start].trim() != FENCE) return null

        val end = (start + 1 until lines.size).firstOrNull { lines[it].trim() == FENCE }
            ?: return null

        val meta = HashMap<String, String>()
        for (i in start + 1 until end) {
            val line = lines[i].trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val key = line.substring(0, colon).trim().lowercase()
            val value = line.substring(colon + 1).trim().removeSurrounding("\"")
            if (value.isNotEmpty()) meta[key] = value
        }

        val versionCode = meta["versioncode"]?.toIntOrNull() ?: return null
        val versionName = meta["versionname"]?.takeIf { it.isNotBlank() } ?: return null

        return UpdateManifest(
            versionCode = versionCode,
            versionName = versionName,
            apkUrl = meta["apkurl"].orEmpty(),
            changelog = lines.drop(end + 1).joinToString("\n").trim(),
            forceUpdate = meta["forceupdate"].toBooleanLoose(),
            minSupportedVersionCode = meta["minsupportedversioncode"]?.toIntOrNull() ?: 0,
            publishedAt = meta["publishedat"].orEmpty(),
        )
    }

    private fun String?.toBooleanLoose(): Boolean = when (this?.trim()?.lowercase()) {
        "true", "yes", "y", "1", "on" -> true
        else -> false
    }
}
