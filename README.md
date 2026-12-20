# GameWIKIS

崩坏：星穹铁道 / 原神 / 绝区零 离线速查与配装计算工具（Android，Kotlin + Jetpack Compose）。

仅用于离线速查、面板计算、行动轴排轴与抽卡统计分析，**不读取、不修改任何游戏数据，也不提供任何自动操作**。

## 功能

- **空壳 + 资源包**：应用本体不内置游戏数据；首次启动检测手机已安装的游戏，自动从 GitHub 下载对应资源包并导入，也可在应用内切换、更新、移除、手动导入/导出
- **百科 / 角色**：角色、光锥、遗器、配装与星魂速查
- **面板计算**：按角色、光锥、遗器、星魂计算面板与伤害
- **行动轴**：配速、手动排轴
- **抽卡分析**：抓取抽卡记录并按 UID 本地归档、去重合并后统计
- **我的角色**：本地角色档案与米游社导入
- **悬浮窗**：全局悬浮面板，可调透明度与毛玻璃

## 构建

需要 JDK 21、Android SDK（compileSdk 37.1，minSdk 26，targetSdk 36）。

```bash
./gradlew assembleDebug
```

APK 输出在 `app/build/outputs/apk/debug/app-debug.apk`。

## 空壳与资源包

应用本体只保留界面与逻辑，不内置游戏数据（仅内置公告兜底文本）。游戏数据以资源包 zip 的形式发布在 GitHub Releases，索引文件 `packs.json` 放在 Cloudflare Worker 站点上。

```
packs_src/<gameId>/        资源包源目录（目前 hsr：hsr/*.json、modules/、wiki_icons/、hsr_wiki.db）
site/packs.json            在线资源包索引（scripts/build_pack.py 生成）
scripts/
  build_pack.py            打包 build/packs/GameWIKIS-<gameId>-<version>.zip 并更新 site/packs.json
  deploy_pack.py           创建 GitHub Release（tag: pack-<gameId>-<version>）、上传 zip，并重新部署 Worker
pipeline/build_hsr_wiki.py 生成 packs_src/hsr/hsr_wiki.db
```

资源包发布步骤：

1. 更新 `packs_src/<gameId>/` 下的数据文件（或运行 `pipeline/build_hsr_wiki.py` 重建星铁数据包）
2. `python scripts/build_pack.py`（可加 `--game hsr` 只构建指定游戏）
3. `python scripts/deploy_pack.py --game hsr`（读取 `GITHUB_TOKEN` / `local.properties` 的 `gamewikis.githubToken` / `E:/work/m7a/API凭证.md` 里的 PAT；会自动上传 GitHub Release 并部署 Worker）

客户端行为：

1. 启动时拉取 `packs.json`，通过 `PackageManager` 枚举桌面启动项检测已安装的游戏包名（manifest 中已声明 `<queries>` LAUNCHER intent）
2. 对检测到但本机还没有资源包的游戏，自动从 GitHub 下载 zip 并显示进度
3. 校验文件大小与 sha256 后解压到 `filesDir/packs/<gameId>/`，把包内 `*.db` 校验并导入为 `filesDir/wikipacks/<gameId>.db`
4. 未检测到游戏、离线或下载失败时显示资源包安装页，可重试、手动选择资源包或手动导入 `.db`
5. 「设置 → 管理数据包」可查看在线资源包版本、下载更新、移除、重新检测本机游戏与手动导入/导出

`packs_src/` 下的原始游戏数据仍保留在仓库中作为资源包构建源，但不会打进 APK。

## 公告与更新

应用没有后端接口：公告与更新检查读取 Cloudflare Worker 上的静态文件（`AppLinks.SITE_BASE`，当前为 `https://gamewikis.us.ci/`）。

```
site/
  announcement_zh.md   中文公告
  announcement_en.md   英文公告
  update.md            更新清单（主源，手动维护）
  update.json          由 scripts/update_manifest.py 从 update.md 生成
  packs.json           资源包索引，由 scripts/build_pack.py 生成
worker/
  index.js             scripts/build_worker.py 生成，勿手改
scripts/
  build_worker.py      把 site/ 打包成 Worker 脚本
  deploy_worker.py     上传 Worker 并回读校验
  update_manifest.py   update.md → update.json
  build_pack.py        资源包 zip + packs.json
  deploy_pack.py       发布资源包到 GitHub Releases 并部署 Worker
```

发版步骤：

1. 修改 `site/update.md`（`versionCode` 需大于当前版本，填 `apkUrl`），按需更新公告
2. `python scripts/update_manifest.py`
3. `python scripts/deploy_worker.py`（读取 `local.properties` 的 `gamewikis.cfApiToken` / `gamewikis.cfAccountId`）

客户端行为：启动时静默检查更新与公告；更新失败静默，公告失败退回本地缓存 / APK 内置公告；公告按内容哈希判断是否弹窗。

## 反馈与交流

- 反馈邮箱：miguan443@outlook.com
- QQ 群：1076860738（崩坏：星穹铁道交流群）

## 数据来源与版权

- 配装 / 星魂 / 图标来自米游社 开拓者笔记
- 基础图鉴来自 BWIKI 崩坏：星穹铁道 WIKI
- 抽卡分析来源于 HOYOGET-NEXT
- 排轴及我见奇旅来自绯绯狐工具箱
- 仅保存结构化文本与图标用于离线速查
- 原文、图片与版权归原作者及米游社、BWIKI 所有
