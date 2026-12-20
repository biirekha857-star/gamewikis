package com.gameshelper.app.update

/**
 * 网络地址常量。
 *
 * 应用没有后端接口：更新检查和公告展示都直接 GET Cloudflare Pages 上的静态文件。
 * 站点目录见仓库根目录 site/。
 */
object AppLinks {

    /**
     * 静态站根地址（Cloudflare Worker `gamewikis`，绑定自定义域名）；末尾保留 `/`。
     *
     * 不用 `*.workers.dev`：国内网络不互通。Worker 源码与部署脚本见仓库的
     * worker/ 与 scripts/：改 site/ 下的文件后运行 `python scripts/deploy_worker.py` 即可上线。
     */
    const val SITE_BASE = "https://gamewikis.us.ci/"

    const val ANNOUNCEMENT_ZH = "${SITE_BASE}announcement_zh.md"
    const val ANNOUNCEMENT_EN = "${SITE_BASE}announcement_en.md"

    /** 更新清单主源（人手写），格式见 UpdateManifestParser。 */
    const val UPDATE_MANIFEST_MD = "${SITE_BASE}update.md"

    /** 更新清单 JSON 回退，由 scripts/update_manifest.py 从 update.md 生成。 */
    const val UPDATE_MANIFEST_JSON = "${SITE_BASE}update.json"

    /** 清单里 apkUrl 为空时的兜底下载页。 */
    const val DOWNLOAD_FALLBACK_URL = "https://github.com/biirekha857-star/gamewikis/releases"

    const val FEEDBACK_EMAIL = "miguan443@outlook.com"
    const val QQ_GROUP_NUMBER = "1076860738"
}
