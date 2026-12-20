---
versionCode: 4
versionName: 0.4.0
apkUrl: https://gitee.com/miguan443/gamewikis/releases/download/v0.4.0-beta/GameWIKIS-0.4.0-beta.apk
apkUrlGithub: https://github.com/biirekha857-star/gamewikis/releases/download/v0.4.0-beta/GameWIKIS-0.4.0-beta.apk
forceUpdate: false
minSupportedVersionCode: 1
publishedAt: 2026-12-20
---

**0.4.0 空壳版**：应用与资源包分离，自动检测手机游戏并下载对应资源包

**空壳与资源包**

- 应用本体不再内置游戏数据，APK 体积从约 45 MB 降到约 16 MB
- 首次启动会检测手机里已安装的游戏（支持国服 / B 服 / 国际服包名），自动从 Gitee（国内镜像）/ GitHub 下载匹配的资源包并校验导入
- 未检测到游戏或下载失败时，可在资源包页手动选择下载或导入本地 .db 数据包
- 「数据包」页面新增在线资源包列表：显示版本 / 大小 / 更新状态，支持下载、更新、移除与重新检测本机游戏
- 资源包独立更新：图鉴数据、图标与行动轴数据更新时无需重新安装 APK
- Gitee 镜像仓库：https://gitee.com/miguan443/gamewikis （与 GitHub 同步发布 APK 与资源包）

**说明**

- 首次启动需要联网下载资源包（星铁资源包约 28 MB），下载后离线可用
- 从 0.3.x 升级后旧的内置数据包会被清理，启动时会按已安装的游戏重新下载资源包
- 应用仍仅用于离线速查与配装计算，不读取、不修改任何游戏数据
