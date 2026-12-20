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

    /** 资源包清单，由 scripts/build_pack.py 生成、scripts/deploy_pack.py 部署。 */
    const val PACK_CATALOG = "${SITE_BASE}packs.json"

    /** 站点不可用时的资源包清单兜底（GitHub 仓库里的同一份文件）。 */
    const val PACK_CATALOG_FALLBACK =
        "https://raw.githubusercontent.com/biirekha857-star/gamewikis/main/site/packs.json"

    /** 国内镜像：Gitee 仓库里的同一份清单。 */
    const val PACK_CATALOG_FALLBACK_GITEE =
        "https://gitee.com/miguan443/gamewikis/raw/main/site/packs.json"

    /** 清单里 apkUrl 为空时的兜底下载页（Gitee 镜像优先）。 */
    const val DOWNLOAD_FALLBACK_URL = "https://gitee.com/miguan443/gamewikis/releases"

    /** GitHub 主仓下载页。 */
    const val DOWNLOAD_FALLBACK_URL_GITHUB = "https://github.com/biirekha857-star/gamewikis/releases"

    const val FEEDBACK_EMAIL = "miguan443@outlook.com"
    const val QQ_GROUP_NUMBER = "1076860738"
}
