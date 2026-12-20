package com.gameshelper.app.wiki

/**
 * 功能开关。
 * BWIKI 的「角色攻略」频道尚未完工（大量空白模板、条目内容不完整），
 * 暂时隐藏所有「攻略」入口；数据仍保留在数据包内，完工后把 SHOW_GUIDES 改回 true 即可恢复。
 */
object WikiFeatures {
    const val SHOW_GUIDES = false
}
