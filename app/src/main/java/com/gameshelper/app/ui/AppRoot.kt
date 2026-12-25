package com.gameshelper.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.gameshelper.app.ui.components.AlertDialog
import com.gameshelper.app.ui.components.ChangelogDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.gameshelper.app.hsr.HsrData
import com.gameshelper.app.hsr.MysSession
import com.gameshelper.app.hsr.RosterStore
import com.gameshelper.app.hsr.AxisSaveStore
import com.gameshelper.app.hsr.TeamStore
import com.gameshelper.app.data.AppSettings
import com.gameshelper.app.data.HomeToolsStore
import com.gameshelper.app.overlay.OverlayNav
import com.gameshelper.app.overlay.OverlayService
import com.gameshelper.app.overlay.OverlayState
import com.gameshelper.app.ui.screens.CharactersScreen
import com.gameshelper.app.ui.screens.CharacterDetailScreen
import com.gameshelper.app.ui.screens.CodexScreen
import com.gameshelper.app.ui.screens.CodexDetail
import com.gameshelper.app.ui.screens.EquipmentDetailScreen
import com.gameshelper.app.ui.screens.EquipmentScreen
import com.gameshelper.app.ui.screens.GuidesScreen
import com.gameshelper.app.ui.screens.HomeScreen
import com.gameshelper.app.ui.screens.MaterialDetailScreen
import com.gameshelper.app.ui.screens.MaterialsScreen
import com.gameshelper.app.ui.components.ScreenTopBar
import com.gameshelper.app.ui.screens.PacksScreen
import com.gameshelper.app.ui.screens.PackSetupScreen
import com.gameshelper.app.ui.screens.AxisScreen
import com.gameshelper.app.ui.screens.BackupScreen
import com.gameshelper.app.ui.screens.MysImportScreen
import com.gameshelper.app.ui.screens.OdysseyScreen
import com.gameshelper.app.ui.screens.RecordsScreen
import com.gameshelper.app.ui.screens.RelicLibraryScreen
import com.gameshelper.app.ui.screens.ScoreVideosScreen
import com.gameshelper.app.ui.screens.VideoPlayerScreen
import com.gameshelper.app.ui.screens.RosterDetailScreen
import com.gameshelper.app.ui.screens.RosterListScreen
import com.gameshelper.app.ui.screens.SearchScreen
import com.gameshelper.app.ui.screens.SEARCH_CATEGORY_ALL
import com.gameshelper.app.ui.screens.SetDetailScreen
import com.gameshelper.app.ui.screens.SetsScreen
import com.gameshelper.app.ui.screens.SettingsScreen
import com.gameshelper.app.ui.screens.PanelCalcScreen
import com.gameshelper.app.ui.screens.TeamBuilderScreen
import com.gameshelper.app.ui.screens.ToolHubScreen
import com.gameshelper.app.ui.screens.TrainPlanScreen
import com.gameshelper.app.ui.screens.RelicScoreScreen
import com.gameshelper.app.ui.screens.GachaPlanScreen
import com.gameshelper.app.ui.screens.EndgameGuideScreen
import com.gameshelper.app.ui.screens.BuildCompareScreen
import com.gameshelper.app.ui.theme.Accent
import com.gameshelper.app.ui.theme.AccentSoft
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.AppBorder
import com.gameshelper.app.ui.theme.AppSurface
import com.gameshelper.app.ui.theme.Danger
import com.gameshelper.app.ui.theme.TextPrimary
import com.gameshelper.app.ui.theme.TextSecondary
import com.gameshelper.app.wiki.WikiMeta
import com.gameshelper.app.wiki.WikiPackEntry
import com.gameshelper.app.wiki.WikiPackManager
import com.gameshelper.app.wiki.WikiRepository
import com.gameshelper.app.wiki.WikiTypes

sealed interface Route {
    data object Home : Route
    data object Search : Route
    data object Settings : Route
    data object Characters : Route
    data object Equipment : Route
    data object Sets : Route
    data object Materials : Route
    data object Guides : Route
    data object Packs : Route
    data object Tools : Route
    data object ToolPanel : Route
    data object RosterList : Route
    data class RosterDetail(val id: String) : Route
    data object RelicLib : Route
    data object TeamBuilder : Route
    data class Axis(
        val initialTeamId: String? = null,
        val initialMemberIds: List<String> = emptyList(),
        val openManualPick: Boolean = false
    ) : Route
    data object Backup : Route
    data object MysImport : Route
    data object GachaLinks : Route
    data object Odyssey : Route
    data object Videos : Route
    data class VideoPlayer(val bvid: String, val title: String) : Route
    data object Records : Route
    data object TrainPlan : Route
    data object RelicScore : Route
    data object GachaPlan : Route
    data object EndgameGuide : Route
    data object BuildCompare : Route
    data class CharacterDetail(val id: String) : Route
    data class EquipmentDetail(val id: String) : Route
    data class SetDetail(val id: String) : Route
    data class MaterialDetail(val id: String) : Route
    // ---- 通用图鉴（多游戏聚合） ----
    data object Codex : Route
    data class CodexType(val type: String) : Route
    data class CodexDetail(val type: String, val id: String) : Route
}

@Composable
fun AppRoot() {
    val vm: AppViewModel = viewModel()
    val meta by vm.meta.collectAsState()
    val repo by vm.repository.collectAsState()
    val packs by vm.packs.collectAsState()
    val error by vm.loadError.collectAsState()
    val notice by vm.notice.collectAsState()
    val settings by vm.settings.collectAsState()
    val announcement by vm.announcement.collectAsState()
    val updatePrompt by vm.updatePrompt.collectAsState()
    val packCenter by vm.packCenter.collectAsState()
    val initialLoadDone by vm.initialLoadDone.collectAsState()

    val context = LocalContext.current
    // 全局预载 HSR 数据：米游社导入/行动轴等入口可能不经过角色列表页
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { HsrData.ensure(context) }
    }
    // 启动时自动检查公告与更新（失败静默），并检测已安装游戏 / 自动下载缺失资源包
    LaunchedEffect(Unit) {
        vm.checkAnnouncementOnLaunch()
        vm.checkUpdate(auto = true)
        vm.refreshPackCenter(autoInstall = true)
    }
    val uriHandler = LocalUriHandler.current
    val overlayRunning by OverlayState.running.collectAsState()
    var pendingOverlayStart by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val rosterStore = remember { RosterStore(context.applicationContext).also { it.load() } }
    val teamStore = remember { TeamStore(context.applicationContext).also { it.load() } }
    val axisSaveStore = remember { AxisSaveStore(context.applicationContext).also { it.load() } }
    val mysSession = remember { MysSession(context.applicationContext).also { it.load() } }
    val homeToolsStore = remember { HomeToolsStore(context.applicationContext) }
    var homeToolIds by remember(meta?.gameId) {
        mutableStateOf(homeToolsStore.load(meta?.gameId ?: WikiPackManager.DEFAULT_GAME_ID))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (pendingOverlayStart) {
                    pendingOverlayStart = false
                    if (Settings.canDrawOverlays(context)) {
                        OverlayService.start(context)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val toggleOverlay: () -> Unit = {
        when {
            overlayRunning -> OverlayService.stop(context)
            Settings.canDrawOverlays(context) -> OverlayService.start(context)
            else -> {
                pendingOverlayStart = true
                runCatching {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                    )
                }
            }
        }
    }

    val stack = remember { mutableStateListOf<Route>(Route.Home) }
    val current = stack.last()
    val isTop = current is Route.Home || current is Route.Search ||
        current is Route.Tools || current is Route.Settings
    var searchCategory by remember { mutableStateOf(SEARCH_CATEGORY_ALL) }

    // 转场方向：进入二级页 → 从右向左推入；返回 → 从左侧滑回
    var navForward by remember { mutableStateOf(true) }

    fun go(route: Route) {
        navForward = true
        stack.add(route)
    }

    fun back() {
        navForward = false
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    fun switchTab(route: Route) {
        navForward = true
        stack.clear()
        stack.add(route)
    }

    BackHandler(enabled = stack.size > 1) { back() }

    // 悬浮窗发起的应用内跳转（如攻略视频直接在应用内播放）
    val overlayVideoReq = OverlayNav.pendingVideo
    LaunchedEffect(overlayVideoReq) {
        val req = overlayVideoReq ?: return@LaunchedEffect
        OverlayNav.consumeVideo(req)
        go(Route.VideoPlayer(req.bvid, req.title))
    }

    // 切换游戏后回到首页（详情 / 列表属于旧游戏）
    val gameKey = meta?.gameId
    LaunchedEffect(gameKey) {
        if (gameKey != null && stack.size > 1) {
            stack.clear()
            stack.add(Route.Home)
        }
    }

    val m = meta
    val r = repo
    if (m == null || r == null) {
        Box(Modifier.fillMaxSize().background(AppBg), contentAlignment = Alignment.Center) {
            if (!initialLoadDone) {
                CircularProgressIndicator(color = Accent, strokeWidth = 2.dp)
            } else {
                // 空壳首次启动：还没有可用资源包，显示检测 + 下载安装页
                PackSetupScreen(
                    state = packCenter,
                    onRetry = { vm.refreshPackCenter(autoInstall = true) },
                    onDownload = { vm.installPack(it) },
                    onImportUri = vm::importPack
                )
            }
        }
    } else {
        Scaffold(
            containerColor = AppBg,
            bottomBar = { if (isTop) AppBottomBar(current) { switchTab(it) } }
        ) { inner ->
            Box(Modifier.fillMaxSize().padding(inner).imePadding()) {
                val renderRoute: @Composable (Route) -> Unit = { route ->
                    AppRouteContent(
                        route = route,
                        meta = m,
                        repo = r,
                        packs = packs,
                        packCenter = packCenter,
                        settings = settings,
                        overlayRunning = overlayRunning,
                        vm = vm,
                        rosterStore = rosterStore,
                        teamStore = teamStore,
                        axisSaveStore = axisSaveStore,
                        mysSession = mysSession,
                        searchCategory = searchCategory,
                        onSearchCategoryChange = { searchCategory = it },
                        homeToolIds = homeToolIds,
                        onSaveHomeTools = { ids ->
                            homeToolIds = ids
                            homeToolsStore.save(ids, meta?.gameId ?: WikiPackManager.DEFAULT_GAME_ID)
                        },
                        go = ::go,
                        back = ::back,
                        switchTab = ::switchTab,
                        onToggleOverlay = toggleOverlay,
                        onOpenUrl = { url -> runCatching { uriHandler.openUri(url) } }
                    )
                }
                if (settings.animationsEnabled) {
                    AnimatedContent(
                        targetState = current,
                        transitionSpec = {
                            val topRoutes = setOf<Route>(Route.Home, Route.Search, Route.Tools, Route.Settings)
                            val tabSwitch = initialState in topRoutes && targetState in topRoutes
                            val transform = if (tabSwitch) {
                                // 底部四栏之间切换：只做柔和淡入淡出，避免方向错乱和上下位移
                                fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                            } else {
                                // 二级页进出：统一水平滑动，进入从右向左、返回从左向右
                                val dir = if (navForward) 1 else -1
                                val enter = fadeIn(tween(200)) +
                                    slideInHorizontally(tween(240)) { full -> dir * full / 6 }
                                val exit = fadeOut(tween(150)) +
                                    slideOutHorizontally(tween(210)) { full -> -dir * full / 9 }
                                enter togetherWith exit
                            }
                            // 关闭默认的尺寸动画，否则两页高度不同会产生「从上往下」的错觉
                            transform.using(
                                SizeTransform(clip = false, sizeAnimationSpec = { _, _ -> snap() })
                            )
                        },
                        label = "route"
                    ) { route -> renderRoute(route) }
                } else {
                    renderRoute(current)
                }
            }
        }
    }

    if (notice != null) {
        AlertDialog(
            onDismissRequest = vm::clearNotice,
            containerColor = AppSurface,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("数据包", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = { Text(notice ?: "", fontSize = 14.sp, lineHeight = 21.sp) },
            confirmButton = {
                TextButton(onClick = vm::clearNotice) {
                    Text("知道了", color = Accent)
                }
            }
        )
    }

    announcement?.let { text ->
        ChangelogDialog(
            title = "公告",
            content = text,
            confirmText = "知道了",
            onConfirm = vm::dismissAnnouncement,
            onDismissRequest = vm::dismissAnnouncement,
        )
    }

    updatePrompt?.let { prompt ->
        val m = prompt.manifest
        ChangelogDialog(
            title = if (prompt.forced) "需要更新 v${m.versionName}" else "发现新版本 v${m.versionName}",
            content = m.changelog.ifBlank { "新版本 v${m.versionName} 已发布。" },
            confirmText = "立即更新",
            onConfirm = {
                runCatching { uriHandler.openUri(m.apkUrl) }
                if (!prompt.forced) vm.dismissUpdate()
            },
            onDismissRequest = if (prompt.forced) null else vm::dismissUpdate,
            dismissText = if (prompt.forced) null else "稍后",
            onDismiss = if (prompt.forced) null else vm::dismissUpdate,
        )
    }
}

@Composable
private fun AppRouteContent(
    route: Route,
    meta: WikiMeta,
    repo: WikiRepository,
    packs: List<WikiPackEntry>,
    packCenter: PackCenterState,
    settings: AppSettings,
    overlayRunning: Boolean,
    vm: AppViewModel,
    rosterStore: RosterStore,
    teamStore: TeamStore,
    axisSaveStore: AxisSaveStore,
    mysSession: MysSession,
    searchCategory: String,
    onSearchCategoryChange: (String) -> Unit,
    homeToolIds: List<String>,
    onSaveHomeTools: (List<String>) -> Unit,
    go: (Route) -> Unit,
    back: () -> Unit,
    switchTab: (Route) -> Unit,
    onToggleOverlay: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    when (route) {
        Route.Home -> HomeScreen(
            meta = meta,
            overlayRunning = overlayRunning,
            onToggleOverlay = onToggleOverlay,
            onOpenSearch = {
                onSearchCategoryChange(SEARCH_CATEGORY_ALL)
                switchTab(Route.Search)
            },
            onOpenCategory = { type ->
                // 通用图鉴包：资料目录分类直达图鉴列表；HSR 走搜索页
                if (meta.entryTypes.any { it.type == type }) {
                    go(Route.CodexType(type))
                } else {
                    onSearchCategoryChange(type)
                    switchTab(Route.Search)
                }
            },
            onOpenTool = { key ->
                when (key) {
                    "panel" -> go(Route.ToolPanel)
                    "roster" -> go(Route.RosterList)
                    "train" -> go(Route.TrainPlan)
                    "relic" -> go(Route.RelicLib)
                    "relicscore" -> go(Route.RelicScore)
                    "compare" -> go(Route.BuildCompare)
                    "axis" -> go(Route.Axis())
                    "odyssey" -> go(Route.Odyssey)
                    "endgame" -> go(Route.EndgameGuide)
                    "videos" -> go(Route.Videos)
                    "records" -> go(Route.Records)
                    "gacha" -> go(Route.GachaLinks)
                    "gachaplan" -> go(Route.GachaPlan)
                    "backup" -> go(Route.Backup)
                    "codex" -> go(Route.Codex)
                    "pools" -> go(Route.CodexType("pool"))
                }
            },
            onOpenTools = { switchTab(Route.Tools) },
            onOpenPacks = { go(Route.Packs) },
            homeToolIds = homeToolIds,
            onSaveHomeTools = onSaveHomeTools
        )
        Route.Search -> SearchScreen(
            repo = repo,
            meta = meta,
            category = searchCategory,
            onCategoryChange = onSearchCategoryChange,
            onOpenHit = { hit ->
                when (hit.entityType) {
                    WikiTypes.CHARACTER -> go(Route.CharacterDetail(hit.entityId))
                    WikiTypes.EQUIPMENT -> go(Route.EquipmentDetail(hit.entityId))
                    WikiTypes.SET -> go(Route.SetDetail(hit.entityId))
                    WikiTypes.MATERIAL -> go(Route.MaterialDetail(hit.entityId))
                    WikiTypes.GUIDE -> repo.getGuide(hit.entityId)?.url?.let(onOpenUrl)
                    // 通用图鉴包的任意实体类型（endfield 等）：统一进图鉴详情
                    else -> go(Route.CodexDetail(hit.entityType, hit.entityId))
                }
            },
            onOpenList = { type ->
                when (type) {
                    WikiTypes.CHARACTER -> go(Route.Characters)
                    WikiTypes.EQUIPMENT -> go(Route.Equipment)
                    WikiTypes.SET -> go(Route.Sets)
                    WikiTypes.MATERIAL -> go(Route.Materials)
                    WikiTypes.GUIDE -> go(Route.Guides)
                    else -> go(Route.CodexType(type))
                }
            }
        )
        Route.Settings -> SettingsScreen(
            settings = settings,
            meta = meta,
            overlayRunning = overlayRunning,
            onToggleOverlay = onToggleOverlay,
            onBlur = vm::setBlur,
            onAnimations = vm::setAnimations,
            onPanelOpacity = vm::setPanelOpacity,
            onOpenPacks = { go(Route.Packs) },
            onOpenAnnouncement = vm::openAnnouncementManually,
            onCheckUpdate = { vm.checkUpdate(auto = false) }
        )
        Route.Characters -> CharactersScreen(repo, meta, onBack = back, onOpen = { go(Route.CharacterDetail(it)) })
        Route.Equipment -> EquipmentScreen(repo, meta, onBack = back, onOpen = { go(Route.EquipmentDetail(it)) })
        Route.Sets -> SetsScreen(repo, meta, onBack = back, onOpen = { go(Route.SetDetail(it)) })
        Route.Materials -> MaterialsScreen(repo, meta, onBack = back, onOpen = { go(Route.MaterialDetail(it)) })
        Route.Guides -> GuidesScreen(repo, meta, onBack = back, onOpenUrl = onOpenUrl)
        Route.Tools -> if (meta.isCodexPack) {
            // 通用图鉴游戏：工具箱即图鉴总览
            CodexScreen(repo, meta.entryTypes)
        } else ToolHubScreen(
            meta, onBack = null,
            onOpenRoster = { go(Route.RosterList) },
            onOpenRelicLib = { go(Route.RelicLib) },
            onOpenAxis = { go(Route.Axis()) },
            onOpenOdyssey = { go(Route.Odyssey) },
            onOpenVideos = { go(Route.Videos) },
            onOpenRecords = { go(Route.Records) },
            onOpenBackup = { go(Route.Backup) },
            onOpenGachaLinks = { go(Route.GachaLinks) },
            onOpenTrainPlan = { go(Route.TrainPlan) },
            onOpenRelicScore = { go(Route.RelicScore) },
            onOpenGachaPlan = { go(Route.GachaPlan) },
            onOpenEndgameGuide = { go(Route.EndgameGuide) },
            onOpenBuildCompare = { go(Route.BuildCompare) },
            onOpenPanel = { go(Route.ToolPanel) }
        )
        Route.ToolPanel -> PanelCalcScreen(repo, meta, onBack = back)
        Route.RosterList -> RosterListScreen(
            repo, meta, rosterStore,
            onBack = back,
            onOpen = { go(Route.RosterDetail(it)) },
            onOpenMysImport = { go(Route.MysImport) }
        )
        is Route.RosterDetail -> RosterDetailScreen(repo, meta, rosterStore, route.id, onBack = back)
        Route.RelicLib -> RelicLibraryScreen(rosterStore, onBack = back)
        Route.TeamBuilder -> TeamBuilderScreen(
            repo = repo,
            rosterStore = rosterStore,
            teamStore = teamStore,
            onBack = back,
            onOpenAxis = { id -> go(Route.Axis(initialTeamId = id)) }
        )
        is Route.Axis -> AxisScreen(
            repo = repo,
            rosterStore = rosterStore,
            teamStore = teamStore,
            axisSaveStore = axisSaveStore,
            initialTeamId = route.initialTeamId,
            initialMemberIds = route.initialMemberIds,
            openManualPick = route.openManualPick,
            onBack = back
        )
        Route.Backup -> BackupScreen(rosterStore, teamStore, axisSaveStore, onBack = back)
        Route.MysImport -> MysImportScreen(rosterStore, mysSession, onBack = back)
        Route.GachaLinks -> com.gameshelper.app.gacha.GachaLinkScreen(onBack = back)
        Route.Odyssey -> OdysseyScreen(
            repo = repo,
            rosterStore = rosterStore,
            onOpenAxis = { ids -> go(Route.Axis(initialMemberIds = ids)) },
            onBack = back
        )
        Route.Videos -> ScoreVideosScreen(
            rosterStore = rosterStore,
            teamStore = teamStore,
            onBack = back,
            onPlay = { v -> go(Route.VideoPlayer(v.bvid, v.title)) }
        )
        is Route.VideoPlayer -> VideoPlayerScreen(
            bvid = (route as Route.VideoPlayer).bvid,
            title = (route as Route.VideoPlayer).title,
            onBack = back
        )
        Route.Records -> RecordsScreen(rosterStore, teamStore, onBack = back)
        Route.TrainPlan -> TrainPlanScreen(onBack = back, rosterStore = rosterStore)
        Route.RelicScore -> RelicScoreScreen(onBack = back, repo = repo, rosterStore = rosterStore)
        Route.GachaPlan -> GachaPlanScreen(onBack = back)
        Route.EndgameGuide -> EndgameGuideScreen(
            onBack = back,
            onOpenAxis = { go(Route.Axis()) },
            onOpenOdyssey = { go(Route.Odyssey) }
        )
        Route.BuildCompare -> BuildCompareScreen(onBack = back, rosterStore = rosterStore)
        Route.Packs -> PacksScreen(
            packs = packs,
            currentId = meta.gameId,
            center = packCenter,
            onSelect = vm::selectGame,
            onDownload = { vm.installPack(it) },
            onRefreshCatalog = { vm.refreshPackCenter(autoInstall = false) },
            onRemove = vm::removePack,
            onImportUri = vm::importPack,
            onExportUri = vm::exportPack,
            onBack = back
        )
        is Route.CharacterDetail -> CharacterDetailScreen(
            repo, route.id, meta,
            onBack = back,
            onOpenEquipment = { go(Route.EquipmentDetail(it)) }
        )
        is Route.EquipmentDetail -> EquipmentDetailScreen(repo, route.id, meta, onBack = back)
        is Route.SetDetail -> SetDetailScreen(repo, route.id, meta, onBack = back)
        is Route.MaterialDetail -> MaterialDetailScreen(repo, route.id, meta, onBack = back)
        // ---- 通用图鉴（多游戏聚合） ----
        Route.Codex -> CodexScreen(repo, meta.entryTypes, onBack = back)
        is Route.CodexType -> CodexScreen(repo, listOf(
            meta.entryTypes.firstOrNull { it.type == route.type }
                ?: com.gameshelper.app.wiki.EntryTypeSpec(route.type, route.type, 0)
        ), onBack = back)
        is Route.CodexDetail -> {
            val entry = repo.getEntry(route.type, route.id)
            if (entry == null) {
                Column(Modifier.fillMaxSize().background(com.gameshelper.app.ui.theme.AppBg)) {
                    ScreenTopBar("图鉴", onBack = back)
                    Text(
                        "条目不存在或数据包版本过旧。",
                        color = com.gameshelper.app.ui.theme.TextSecondary,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            } else {
                // 从搜索命中进入：点关联条目继续在堆栈里跳（用 repo 解析出完整条目）
                var trail by remember { mutableStateOf(listOf(entry)) }
                val top = trail.last()
                com.gameshelper.app.ui.screens.CodexDetail(
                    entry = top,
                    onBack = { if (trail.size > 1) trail = trail.dropLast(1) else back() },
                    onOpenEntry = { ref ->
                        val full = repo.getEntry(ref.type, ref.id) ?: ref
                        trail = trail + full
                    }
                )
            }
        }
    }
}

@Composable
private fun AppBottomBar(current: Route, onSelect: (Route) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color(0xF7FBFCF9))) {
        HorizontalDivider(color = AppBorder, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(62.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomItem("首页", AppIcons.Home, current is Route.Home) { onSelect(Route.Home) }
            BottomItem("搜索", AppIcons.Search, current is Route.Search) { onSelect(Route.Search) }
            BottomItem("工具箱", AppIcons.Tools, current is Route.Tools) { onSelect(Route.Tools) }
            BottomItem("设置", AppIcons.Tune, current is Route.Settings) { onSelect(Route.Settings) }
        }
    }
}

@Composable
private fun RowScope.BottomItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val pillBg by animateColorAsState(if (selected) AccentSoft else Color.Transparent, tween(180), label = "navBg")
    val tint by animateColorAsState(if (selected) Accent else TextSecondary, tween(180), label = "navTint")
    val iconScale by animateFloatAsState(if (selected) 1f else 0.9f, tween(180), label = "navScale")
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
                .clip(RoundedCornerShape(10.dp))
                .background(pillBg)
                .padding(horizontal = 18.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            color = tint,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}
