# GameWIKIS

崩坏：星穹铁道 / 原神 / 绝区零 离线速查与配装计算工具（Android，Kotlin + Jetpack Compose）。

仅用于离线速查、面板计算、行动轴排轴与抽卡统计分析，**不读取、不修改任何游戏数据，也不提供任何自动操作**。

## 功能

- **数据包**：Wiki 数据以独立 SQLite 数据包提供，可在应用内切换、导入、导出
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

## 公告与更新

应用没有后端接口：公告与更新检查读取 Cloudflare Worker 上的静态文件（`AppLinks.SITE_BASE`，当前为 `https://gamewikis.us.ci/`）。

```
site/
  announcement_zh.md   中文公告
  announcement_en.md   英文公告
  update.md            更新清单（主源，手动维护）
  update.json          由 scripts/update_manifest.py 从 update.md 生成
worker/
  index.js             scripts/build_worker.py 生成，勿手改
scripts/
  build_worker.py      把 site/ 打包成 Worker 脚本
  deploy_worker.py     上传 Worker 并回读校验
  update_manifest.py   update.md → update.json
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
