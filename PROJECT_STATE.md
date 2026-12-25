# 项目状态

## 目标
GameWIKIS Android 应用（E:\gameshelper，Kotlin + Jetpack Compose，"Editorial Minimal" 设计系统）：
1. HSR 工具箱持续可用（schema 7，HSR 专属表）
2. 多游戏聚合架构：内置原生工具 + 每游戏 GameSpec 注册表 + 通用 Codex 数据层（schema 101），无动态代码加载（商店合规）
3. 终末地（Endfield）资源包全量整合并发布（fz.wiki + yuanaruru 双源）
4. 交付 debug APK；代码统一 commit/push gitee（主）+ GitHub（镜像）

## 已完成
- [2026-12-25 13:00] 终末地三源数据整合：yuanaruru（229 页 md，数值权威）+ fz.wiki（api.fz.wiki 逆向，TipTap 卡片带游戏数据表）→ merged.json 6.6MB；交叉校验 0 争议；fz 物品 1420 条补抓并入（1452 meta/1443 revision）
- [2026-12-25 20:00] 多游戏架构落地：`data/GameSpec.kt`（HSR 14 工具 / ENDFIELD ["codex","pools"]，DataMode.HsrTables/Codex）；WikiRepository 双 schema（7/101）+ `hsrOnly` 守卫全部 HSR 查询 + `listEntries/getEntry/entryCategories`；`ui/screens/CodexScreen.kt` 三屏（总览 entryTypes 驱动 / 列表 分类+搜索 / 详情）；AppRoot 路由 Codex/CodexType/CodexDetail；HomeToolsStore 按 gameId 存键（hsr 用旧键 "ids" 兼容）
- [2026-12-25 21:00] `pipeline/build_endfield_wiki.py`：merged → endfield.db（schema 101）+ 图标下载（assets.fz.wiki，Referer fz.wiki，Chrome/142 UA，0.05-0.2s 抖动）；2152 条目（干员36/武器87/装备291/敌人102/物品1392/卡池46/副本56/百科142）+ 514 图标（1 个 404 可接受）
- [2026-12-25 22:00] 资源包 v1.0.0 发布：commit acddefb push gitee；`scripts/deploy_release.py --packs-only --game endfield` 双发 GitHub+Gitee release；site/packs.json 含 2 包；GitHub main 经 E:\Temp\sync_github_main.py 同步（commit 272e101）
- [2026-12-25 22:30] 修复手动导入三连 bug（详见决策记录 #2）：zip 魔术头识别 + importZip 暂存流程；`contains("..")` 误伤多点文件名 J.E.T..png → 改按路径段判断（WikiPackManager/PackInstaller/PackAssets 三处）；validate() 删除 schema 判断前过早执行的 HSR 专属表检查（commit 4be1a38）
- [2026-12-25 23:45] 终末地 v1.1.0（用户反馈"乱码+要跨实体关联"后重做）：contentJson 改块结构（kv/text/rows/links）；修复 {poise:0} 等 192 种模板占位符乱码；跨实体关联全链路：干员→推荐武器(技能/属性适配)+培养材料、武器→适配干员（反向索引）、装备→同套组、卡池→UP 干员、材料→物品；技能参数表同值合并、异值压缩 Lv 序列；基础数值 Lv1→满级两列；CodexDetail 导航栈（关联可点，back 逐级返回），搜索命中入口同样支持（commit 3d26b07）；deploy 发布 pack-endfield-1.1.0（Gitee HTTP 200），packs.json 指向 1.1.0；GitHub main 同步 5c48eb1
- [2026-12-25 23:50] 交付：GameWIKIS-debug-multigame-endfield.apk（23MB）+ endfield-pack-1.1.0.zip（8.08MB）到 WorkBuddy 会话目录
- [2026-12-25 23:55] 收尾：PROJECT_STATE.md 建立（交接唯一事实源）+ 入库；.gitignore 加 dist/；endfield_merge_report.md 交付到 WorkBuddy 目录；commit bb1a717 push gitee，GitHub main 同步 9a1c3bf

- [2026-12-26 00:50] 终末地 v1.2.0（修用户反馈：首页分类图标全是书签 + 关联区空白/跳转异常）：
  - HomeScreen `codexTypeIcon(type)` 按类型映射图标（干员 Char / 武器 LightCone / 装备 Relic / 物品 Material / 敌人 Build / 卡池 Chest / 副本 Quest / 百科 Guide）
  - CodexScreen：types.size==1 且有 onBack（Route.CodexType 首页分类直达）直接展示 CodexTypeScreen，不再先弹总览页
  - pipeline clean_rich：去 `<@ba.key>`/`<#ba.return>` 富文本标签；占位符用 fz.values 填真值（含 `x+1`/`x-1`/`1-x` 表达式、`%`/小数格式）
  - 干员：技能描述改 yuanaruru 纯文本（skillsText，数值已填）；天赋改用 fz.talentsRaw+values（每精英化一行）；潜能 fz.potentialsRaw+values；后勤技能 logisticsTable 行表；档案简介 fz.bio；全局残留标记 0
  - PACK_VERSION 1.2.0；deploy pack-endfield-1.2.0 双发（Gitee/GitHub HTTP 200），packs.json 指向 1.2.0，Worker 重新部署
  - APK：GameWIKIS-debug-multigame-endfield-v1.2.apk（23MB）+ endfield-pack-1.2.0.zip 交付 WorkBuddy 目录

## 进行中
- 等待用户实测 v1.2.0：装新 APK → 导入 zip 或在线更新 → 检查首页分类图标是否区分、干员页关联区是否显示并可跳转、文本无残留标记

## 待办
- 用户确认 v1.2.0 实测结果（分类图标 / 关联区显示与跳转 / 无残留标记）；若再报错要错误原文
- 若用户再报 UI 问题：截图模型看不了，需文字描述现象/页面名

## 决策记录
- [2026-12-25] 方案 A 多游戏架构：工具全部原生编译进 APK（无 VM/沙箱/动态加载），GameSpec 注册表只控制菜单可见性 + 数据层隔离（hsrOnly 守卫）；未注册游戏回退仅 codex GameSpec。原因：Play/中国商店合规 + 用户确认
- [2026-12-25] 数据源取舍：yuanaruru = 数值权威，fz.wiki = 广度+结构化卡片，跳过 skland（签名 API，爬虫伪装原则：最大伪装不暴露、延迟抖动、浏览器 UA）
- [2026-12-25] 导入错误链修复顺序：①SQLITE_NOTADB（手动导入只认裸 db）→ ②"资源包内容非法 J.E.T..png（contains("..") 误判多点文件名，改按路径段 `split('/','\\').any { it == ".." }`）→ ③"缺少表 characters…"（validate() 里旧 HSR 表检查在 schema 分支之前执行，schema 101 必炸；删掉旧检查，按 schema 分支校验）
- [2026-12-25] GitHub push 走凭据管理器会卡死 → gitee 为主远程；GitHub main 用 E:\Temp\sync_github_main.py <base-local-ref> 走 API 逐 blob 同步（参数 = GitHub main 对应的本地提交，不是 HEAD；需 `-c core.quotepath=false` 处理中文路径）；remote tree hash 与本地有差（CRLF 归一化）内容一致可接受
- [2026-12-25] packs.json 必须由 scripts/build_pack.py / deploy_release.py 生成，不手改（会被覆盖）
- [2026-12-25] 终末地 v1.1 块结构：contentJson = [{title, kv:[[k,v]]|{}, rows:[[..]], text, links:[{type,id,name,sub}]}]；关联点击由 App 端 CodexDetail 解析 links 跳转，跨类型跳转用 repo.getEntry 补全条目；占位符 {:0} 是格式声明非数值，直接删除（真实值在 paramTable 行）
- [2026-12-25] PowerShell 内联 python -c / 多行 commit message 引号易错 → 复杂脚本写文件执行，commit message 用 `git commit -F 文件`

## 阻塞/风险
- 用户尚未确认 v1.1.0 实测结果（唯一待验证项）
- GitHub release 上传偶发 HEAD 校验 HTTP 0（超时），上传本身成功；Gitee 校验 200 正常
- fz.wiki 1 个图标 404（物品），可接受
- Python 必须用 C:\Users\Administrator\.workbuddy\binaries\python\versions\3.13.12\python.exe -X utf8（系统 python 缺 requests）

## 下一步
1. 等用户反馈 v1.1.0：若导入/界面再报错，按错误原文定位（导入错误链已修三处：zip 识别 / 路径段判断 / schema 分支校验）
2. 反馈通过后本轮闭环；后续版本迭代方向（用户未提，勿主动做）：HSR 包也迁移块结构、更多游戏接入只需 GameSpec 注册 + 包数据
