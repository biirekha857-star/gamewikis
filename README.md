# GameWIKIS · 游戏速查工具箱

面向《崩坏：星穹铁道》《原神》《绝区零》的 Android 离线速查与配装计算工具，使用 Kotlin + Jetpack Compose 编写。

> **边界**：仅用于离线速查、面板计算、行动轴排轴、抽卡统计与规划。**不读取、不修改任何游戏数据，不提供读屏、模拟点击等自动化能力**。

## 下载

- **Gitee（国内推荐）**：https://gitee.com/miguan443/gamewikis/releases
- **GitHub（镜像）**：https://github.com/biirekha857-star/gamewikis/releases
- **官网 / 在线清单**：https://gamewikis.us.ci/
- 当前版本：**v0.5.5-beta**（`versionCode 5`），安装包约 16 MB

首次启动会自动检测手机中已安装的游戏，并下载对应的资源包；资源包也可在应用内「数据包」页管理，或手动导入 `.db` 文件。

## 主要功能

### 主应用

- **首页 / 搜索 / 工具箱 / 设置** 四栏导航，全新 Editorial Minimal 界面与轻量过渡动画
- **图鉴速查**：角色、光锥、遗器、材料与攻略条目，支持分类筛选与关键词搜索
- **角色详情**：属性、行迹、星魂、配装推荐与相关攻略
- **我的角色**：本地角色档案，支持米游社导入（展柜角色 / 读取全部角色）
- **数据包**：在线资源包的检测、下载、更新、移除与本地 `.db` 导入导出
- **公告与更新**：启动时从站点检查新版本与公告

### 工具箱（14 项）

| 分组 | 工具 | 说明 |
| --- | --- | --- |
| 角色与装备 | 角色面板计算 | 组合等级、行迹、光锥与遗器，实时计算完整面板并查看属性来源 |
| | 我的角色 | 管理已拥有角色、配装与多套培养方案，支持米游社导入 |
| | 养成规划 | 按目标等级与行迹估算经验书、信用点与突破/行迹材料缺口 |
| | 遗器 | 五星遗器库：按等级校验词条，录入、穿脱并查看套装效果 |
| | 遗器评分 | 按角色配装推荐计算有效词条，给出评级、强化建议与刷取建议 |
| | 配装对比 | 对比光锥、叠影提升与两套已保存配装方案的属性差异 |
| 队伍与攻略 | 行动轴 | 编队、自动轴与手动排轴同页：敌人配置、伤害报表与配速求解 |
| | 我见奇旅 | 选出战池并逐幕安排四人队伍，支持一键配队并带到行动轴 |
| | 高难关卡 | 混沌回忆 / 虚构叙事 / 末日幻影等当期机制、敌人弱点与配队入口 |
| | 攻略视频 | 按类型、模式与期数筛选攻略视频，点击跳转 B 站播放 |
| | 角色顶分 | 浏览角色顶分阵容快照，查看配装与命座并一键存入编队 |
| 数据与工具 | 抽卡分析 | 获取米哈游三款游戏的抽卡记录，分析出金率、UP 花费与五星历史；支持扫码、网页登录与 Cookie |
| | 抽卡规划 | 查看当前垫抽与大保底状态，估算到目标卡池保底还差多少抽 / 星琼 / 天 |
| | 存档管理 | 把角色、遗器、光锥、编队与行动轴导出 JSON 备份，换机一键恢复 |

### 悬浮窗

- 全局常驻悬浮球，游戏中无需切出即可逐层展开速查面板
- 支持贴边吸附、透明度调节与毛玻璃质感
- 悬浮窗内可直接使用部分工具：面板计算、配速 / 行动轴、我的角色、遗器库、光锥库、我见奇旅、攻略视频、角色顶分

### 账号与验证

- 抽卡分析的「网页登录」在应用内打开米哈游官方 H5 登录页，用户自行完成登录与人机验证，应用只读取 Cookie
- 米游社导入遇到战绩风控（`10035 / 1034`）时，在应用内弹出官方验证页，通过后自动带 `x-rpc-challenge` 重试
- 不破解、不绕过任何官方验证；账号级限制（如 `10041`）需等待官方解除

## 技术架构

- **平台**：Android，`minSdk 26` / `targetSdk 36` / `compileSdk 37.1`，Kotlin + Jetpack Compose（Material 3）
- **空壳 + 资源包**：APK 只包含界面与逻辑，不内置游戏数据；图鉴、图标、行动轴数据打包成每个游戏一个 zip 独立发布、独立更新
- **双源下载**：资源包主源为 Gitee，失败时自动切换 GitHub 镜像；下载后校验文件大小与 sha256
- **无后端**：公告、更新清单与资源包索引均为 Cloudflare Worker 上的静态文件，Worker 首页同时托管官网
- **本地存储**：抽卡记录、角色、遗器、配装方案、抽卡规划与设置均保存在本机
- **权限最小化**：已移除无障碍服务；仅保留悬浮窗、网络与检测已安装游戏所需权限

## 构建

环境要求：JDK 17+、Android SDK（Platform 37.1）。

```bash
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

## 项目结构

```
app/                       Android 应用
  src/main/java/com/gameshelper/app/
    overlay/               悬浮窗服务与悬浮界面
    hsr/                   星铁数据、面板计算、养成规划、遗器评分、高难关卡
    gacha/                 抽卡链接获取、网页登录、分析与归档
    wiki/                  图鉴数据模型与仓库
    pack/                  资源包目录、下载、校验与安装
    update/                更新检查、公告与站点地址
    data/                  设置与本地存储
    ui/                    主题、公共组件、导航与各页面
  src/main/assets/         公告兜底文本
packs_src/                 资源包源文件（星铁）
  hsr/                     图鉴 JSON、模块数据、图标与 hsr_wiki.db
site/                      Worker 托管的静态站点
  index.html               官网首页
  update.md                更新清单（手写维护）
  update.json              由 update.md 生成的官方更新数据
  packs.json               资源包索引
  announcement_*.md        中英文公告
worker/index.js            由 scripts/build_worker.py 生成的 Worker 脚本
scripts/                   打包、发布与站点脚本
pipeline/build_hsr_wiki.py 重建星铁图鉴数据库
```

## 数据包与发布流程

资源包发布在 GitHub 与 Gitee 的 Release 中，索引 `packs.json` 由脚本生成并部署到 Worker；软件本体 APK 与资源包在同一次 Release 中上传。

```bash
# 1. 更新数据（如需重建星铁图鉴数据库）
python pipeline/build_hsr_wiki.py

# 2. 修改 site/update.md 的版本号、更新说明（apkUrl 无需手改，脚本会写入）

# 3. 一键发布：构建 APK + 资源包，上传 GitHub / Gitee，更新清单并部署 Worker
python scripts/deploy_release.py --tag v0.5.5-beta
```

常用参数：`--skip-build`（直接使用现有 APK）、`--skip-github` / `--skip-gitee`、`--skip-worker`、`--force-upload`、`--packs-only`（仅发资源包，等价于 `deploy_pack.py`）。

单独操作站点：

```bash
python scripts/update_manifest.py   # update.md → update.json
python scripts/build_pack.py        # 打包资源包 zip 并更新 site/packs.json
python scripts/build_worker.py      # 生成 worker/index.js
python scripts/deploy_worker.py     # 上传 Worker 并回读校验
```

凭据读取顺序：环境变量（`GITHUB_TOKEN` / `GITEE_TOKEN`）→ `local.properties` 的 `gamewikis.githubToken` / `gamewikis.giteeToken` → `E:/work/m7a/API凭证.md`；Cloudflare 使用 `local.properties` 的 `gamewikis.cfApiToken` / `gamewikis.cfAccountId`。

### 客户端资源包行为

1. 启动时拉取 `packs.json`，通过 `PackageManager` 检测已安装的游戏包名
2. 对已安装但缺少资源包的游戏自动下载并显示进度，主源失败时回退镜像源
3. 校验大小与 sha256 后解压到 `filesDir/packs/<gameId>/`，并将包内 `.db` 导入为 `filesDir/wikipacks/<gameId>.db`
4. 未检测到游戏或下载失败时进入资源包安装页，可重试、手动选择资源包或导入 `.db`

## 镜像仓库

- GitHub：https://github.com/biirekha857-star/gamewikis
- Gitee：https://gitee.com/miguan443/gamewikis

两个仓库保持相同的 `main` 分支、标签与 Release 资产（APK + 资源包）。

## 反馈与交流

- 反馈邮箱：miguan443@outlook.com
- QQ 群：1076860738（崩坏：星穹铁道交流群）

## 数据来源与版权

- 配装 / 星魂 / 图标来自米游社 开拓者笔记
- 基础图鉴来自 BWIKI 崩坏：星穹铁道 WIKI
- 抽卡分析思路来源于 HOYOGET-NEXT
- 排轴及我见奇旅参考自绯绯狐工具箱
- 仅保存结构化文本与图标用于离线速查；原文、图片与版权归原作者及米游社、BWIKI 所有
