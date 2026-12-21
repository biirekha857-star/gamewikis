package com.gameshelper.app.hsr

import android.content.Context
import com.gameshelper.app.pack.PackAssets
import org.json.JSONObject

/**
 * 高难关卡速查：补足 EnemyDb 没保留的「关卡机制文本」（enemy_stages.json 里的 turbulence），
 * 楼层 / 敌人 / 弱点仍由 EnemyDb 提供。
 */
object EndgameData {
    @Volatile
    private var loaded = false
    private val turbulence = HashMap<String, String>()

    @Synchronized
    fun ensure(ctx: Context) {
        if (loaded) return
        val raw = PackAssets.readText(ctx, "hsr/enemy_stages.json") ?: return
        runCatching {
            val modes = JSONObject(raw).optJSONObject("modes") ?: return@runCatching
            val mk = modes.keys()
            while (mk.hasNext()) {
                val mode = mk.next()
                val arr = modes.optJSONArray(mode) ?: continue
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    turbulence["$mode|$id"] = o.optString("turbulence")
                }
            }
            loaded = true
        }
    }

    fun isLoaded(): Boolean = loaded

    fun turbulence(modeKey: String, stageId: String): String =
        turbulence["$modeKey|$stageId"].orEmpty()

    fun elementName(code: String): String = when (code) {
        "Physical" -> "物理"
        "Fire" -> "火"
        "Ice" -> "冰"
        "Thunder" -> "雷"
        "Wind" -> "风"
        "Quantum" -> "量子"
        "Imaginary" -> "虚数"
        else -> code
    }
}
