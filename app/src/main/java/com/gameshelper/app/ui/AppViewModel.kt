package com.gameshelper.app.ui

import android.app.Application
import android.content.SharedPreferences
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gameshelper.app.BuildConfig
import com.gameshelper.app.data.AppSettings
import com.gameshelper.app.data.GameStateStore
import com.gameshelper.app.data.SettingsStore
import com.gameshelper.app.hsr.EnemyDb
import com.gameshelper.app.hsr.HsrCommunityData
import com.gameshelper.app.hsr.HsrData
import com.gameshelper.app.pack.InstalledGameDetector
import com.gameshelper.app.pack.PackAssets
import com.gameshelper.app.pack.PackCatalog
import com.gameshelper.app.pack.PackCatalogFetcher
import com.gameshelper.app.pack.PackInstaller
import com.gameshelper.app.pack.RemotePack
import com.gameshelper.app.update.AnnouncementService
import com.gameshelper.app.update.AnnouncementStateStore
import com.gameshelper.app.update.UpdateChecker
import com.gameshelper.app.update.UpdateManifest
import com.gameshelper.app.wiki.WikiMeta
import com.gameshelper.app.wiki.WikiPackEntry
import com.gameshelper.app.wiki.WikiPackManager
import com.gameshelper.app.wiki.WikiRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 单个资源包的下载 / 安装进度。 */
data class PackDownloadState(
    val active: Boolean = false,
    val progress: Float? = null,
    val installing: Boolean = false,
)

/** 在线资源包中心状态（首次安装页与「数据包」管理页共用）。 */
data class PackCenterState(
    val loadingCatalog: Boolean = false,
    val catalog: PackCatalog? = null,
    val catalogError: String? = null,
    val deviceGameIds: Set<String> = emptySet(),
    val downloads: Map<String, PackDownloadState> = emptyMap(),
    val errors: Map<String, String> = emptyMap(),
)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val appContext: Application = app
    private val packManager = WikiPackManager(app)
    private val packInstaller = PackInstaller(app)
    private val settingsStore = SettingsStore(app)
    private val gameState = GameStateStore(app)
    private val announcementService = AnnouncementService(app)
    private val announcementState = AnnouncementStateStore(app)
    private val updateChecker = UpdateChecker()

    data class UpdatePrompt(val manifest: UpdateManifest, val forced: Boolean)

    private var gameId: String = gameState.currentGameId()
    @Volatile
    private var repo: WikiRepository? = null

    private val _packs = MutableStateFlow<List<WikiPackEntry>>(emptyList())
    val packs: StateFlow<List<WikiPackEntry>> = _packs.asStateFlow()

    private val _packCenter = MutableStateFlow(PackCenterState())
    val packCenter: StateFlow<PackCenterState> = _packCenter.asStateFlow()

    private val _meta = MutableStateFlow<WikiMeta?>(null)
    val meta: StateFlow<WikiMeta?> = _meta.asStateFlow()

    private val _repository = MutableStateFlow<WikiRepository?>(null)
    val repository: StateFlow<WikiRepository?> = _repository.asStateFlow()

    private val _loadError = MutableStateFlow<String?>(null)
    val loadError: StateFlow<String?> = _loadError.asStateFlow()

    /** 首次打开本地数据包（或确认没有数据包）后才显示安装页 / 主界面，避免启动时闪一下安装页。 */
    private val _initialLoadDone = MutableStateFlow(false)
    val initialLoadDone: StateFlow<Boolean> = _initialLoadDone.asStateFlow()

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    private val _settings = MutableStateFlow(settingsStore.load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _announcement = MutableStateFlow<String?>(null)
    val announcement: StateFlow<String?> = _announcement.asStateFlow()

    private val _updatePrompt = MutableStateFlow<UpdatePrompt?>(null)
    val updatePrompt: StateFlow<UpdatePrompt?> = _updatePrompt.asStateFlow()

    private val gameStateListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == GameStateStore.KEY_CURRENT) {
            val id = gameState.currentGameId()
            if (id != gameId) applyGame(id)
        }
    }

    init {
        // 进程重启后先登记已下载资源包目录，再打开数据包
        PackAssets.refresh(app)
        gameState.registerListener(gameStateListener)
        applyGame(gameId)
    }

    override fun onCleared() {
        gameState.unregisterListener(gameStateListener)
        runCatching { repo?.close() }
        repo = null
        super.onCleared()
    }

    /**
     * 切换/加载当前游戏数据包：只打开这一个 SQLite 文件（只读），
     * 切换后延迟一小会关闭旧库，避免旧组合还在读时立刻失效。
     */
    private fun applyGame(requestedId: String) {
        viewModelScope.launch {
            try {
                val entries = withContext(Dispatchers.IO) { packManager.availablePacks() }
                _packs.value = entries
                val target = entries.firstOrNull { it.meta.gameId == requestedId } ?: entries.firstOrNull()
                if (target == null) {
                    // 空壳：还没有任何资源包，AppRoot 会显示资源包安装页
                    val old = repo
                    repo = null
                    _repository.value = null
                    _meta.value = null
                    _loadError.value = null
                    if (old != null) {
                        viewModelScope.launch {
                            delay(900)
                            runCatching { old.close() }
                        }
                    }
                    return@launch
                }
                val opened = withContext(Dispatchers.IO) { runCatching { WikiRepository.open(target.file) } }
                val old = repo
                opened.onSuccess { r ->
                    repo = r
                    gameId = r.meta.gameId
                    _repository.value = r
                    _meta.value = r.meta
                    _loadError.value = null
                    if (gameState.currentGameId() != gameId) gameState.setCurrentGameId(gameId)
                }.onFailure { e ->
                    _loadError.value = e.message ?: "数据包打开失败"
                    if (old == null) {
                        _repository.value = null
                        _meta.value = null
                    }
                }
                if (old != null && old !== repo) {
                    viewModelScope.launch {
                        delay(900)
                        runCatching { old.close() }
                    }
                }
            } finally {
                _initialLoadDone.value = true
            }
        }
    }

    private fun refreshPacksOnly() {
        viewModelScope.launch {
            _packs.value = withContext(Dispatchers.IO) { packManager.availablePacks() }
        }
    }

    private fun closeCurrentRepo() {
        val old = repo
        repo = null
        _repository.value = null
        _meta.value = null
        _packs.value = emptyList()
        _loadError.value = null
        if (old != null) {
            viewModelScope.launch {
                delay(200)
                runCatching { old.close() }
            }
        }
    }

    fun selectGame(id: String) {
        if (id != gameId) applyGame(id)
    }

    fun clearNotice() {
        _notice.value = null
    }

    // ---------------- 资源包中心（空壳 + 自动下载） ----------------

    /**
     * 拉取远程资源包清单并检测本机已安装的游戏。
     * autoInstall=true 时，对检测到但本机还没有资源包的游戏自动下载安装。
     */
    fun refreshPackCenter(autoInstall: Boolean = false) {
        if (_packCenter.value.loadingCatalog) return
        viewModelScope.launch {
            _packCenter.update { it.copy(loadingCatalog = true, catalogError = null) }
            val catalog = PackCatalogFetcher.fetch()
            if (catalog == null) {
                _packCenter.update {
                    it.copy(loadingCatalog = false, catalogError = "无法获取资源包列表，请检查网络后重试")
                }
                return@launch
            }
            val deviceGames = withContext(Dispatchers.IO) {
                InstalledGameDetector.installedGameIds(appContext, catalog)
            }
            _packCenter.update {
                it.copy(
                    loadingCatalog = false,
                    catalog = catalog,
                    catalogError = null,
                    deviceGameIds = deviceGames,
                )
            }
            if (autoInstall) {
                val missing = withContext(Dispatchers.IO) {
                    val localIds = packManager.availablePacks().map { it.meta.gameId }.toSet()
                    catalog.packs.filter { pack ->
                        if (pack.gameId !in deviceGames) return@filter false
                        if (pack.gameId !in localIds) return@filter true
                        // 旧版手动导入的 .db 没有资源包文件，补下完整资源包
                        pack.gameId == "hsr" && PackAssets.resolve("hsr/characters.json") == null
                    }
                }
                for (pack in missing) {
                    installPack(pack, fromSetup = true)
                }
            }
        }
    }

    /** 下载并安装（或更新）指定资源包：下载 zip → 校验 → 解压 → 导入数据包。 */
    fun installPack(pack: RemotePack, fromSetup: Boolean = false) {
        if (_packCenter.value.downloads[pack.gameId]?.active == true) return
        if (!pack.url.startsWith("http")) {
            _packCenter.update { it.copy(errors = it.errors + (pack.gameId to "资源包下载地址无效")) }
            return
        }
        _packCenter.update {
            it.copy(
                downloads = it.downloads + (pack.gameId to PackDownloadState(active = true, progress = 0f)),
                errors = it.errors - pack.gameId,
            )
        }
        viewModelScope.launch {
            val hadCurrent = _meta.value != null
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    packInstaller.install(pack) { fraction, done, total ->
                        val progress = fraction
                            ?: if (total > 0 && done > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
                        _packCenter.update { st ->
                            st.copy(
                                downloads = st.downloads + (pack.gameId to PackDownloadState(
                                    active = true,
                                    progress = progress,
                                    installing = fraction == null,
                                ))
                            )
                        }
                    }
                }
            }
            val meta = result.getOrNull()
            if (meta == null) {
                val msg = result.exceptionOrNull()?.message ?: "未知错误"
                _packCenter.update {
                    it.copy(
                        downloads = it.downloads - pack.gameId,
                        errors = it.errors + (pack.gameId to msg),
                    )
                }
                if (hadCurrent) _notice.value = "「${pack.gameName}」资源包下载失败：$msg"
                return@launch
            }
            _packCenter.update {
                it.copy(downloads = it.downloads - pack.gameId, errors = it.errors - pack.gameId)
            }
            if (meta.gameId == "hsr") {
                withContext(Dispatchers.IO) {
                    HsrData.reload(appContext)
                    EnemyDb.reload(appContext)
                    HsrCommunityData.reload(appContext)
                }
            }
            val currentId = _meta.value?.gameId
            if (currentId == null || currentId == meta.gameId) {
                applyGame(meta.gameId)
                if (hadCurrent) {
                    _notice.value = "已更新「${meta.gameName}」资源包 v${meta.packVersion}"
                }
            } else {
                refreshPacksOnly()
                _notice.value = "已安装「${meta.gameName}」资源包 v${meta.packVersion}"
            }
        }
    }

    /** 移除本机已安装/导入的数据包（同时删掉该资源包的解压文件）。 */
    fun removePack(gameId: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val removed = packManager.deleteImported(gameId)
                    packInstaller.removePackFiles(gameId)
                    removed
                }
            }
            val removed = result.getOrNull() == true
            if (result.isFailure) {
                _notice.value = "移除失败：${result.exceptionOrNull()?.message ?: "未知错误"}"
                return@launch
            }
            if (!removed) {
                _notice.value = "找不到该数据包"
                return@launch
            }
            val entries = withContext(Dispatchers.IO) { packManager.availablePacks() }
            _packs.value = entries
            if (gameId == "hsr") {
                withContext(Dispatchers.IO) {
                    HsrData.reload(appContext)
                    EnemyDb.reload(appContext)
                    HsrCommunityData.reload(appContext)
                }
            }
            val currentId = _meta.value?.gameId
            if (currentId == gameId) {
                val next = entries.firstOrNull()
                if (next != null) {
                    applyGame(next.meta.gameId)
                    _notice.value = "已移除数据包，并切换到「${next.meta.gameName}」"
                } else {
                    closeCurrentRepo()
                }
            } else {
                _notice.value = "已移除数据包"
            }
        }
    }

    /** 导入外部 Wiki 数据包（*.db）：校验后保存并切换过去。 */
    fun importPack(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { packManager.importPack(uri) } }
            result.onSuccess { meta ->
                _notice.value = "已导入「${meta.gameName}」数据包 v${meta.packVersion}，并切换为当前游戏"
                applyGame(meta.gameId)
            }.onFailure { e ->
                _notice.value = "导入失败：${e.message ?: "未知错误"}"
            }
        }
    }

    /** 导出当前生效的数据包（*.db）到 SAF 选中的文件。 */
    fun exportPack(uri: Uri) {
        val meta = _meta.value ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { packManager.exportPack(meta.gameId, uri) }
            }
            _notice.value = result.fold(
                onSuccess = { "已导出「${meta.gameName}」数据包（v${meta.packVersion}）" },
                onFailure = { "导出失败：${it.message ?: "未知错误"}" }
            )
        }
    }

    // ---------------- 公告 / 更新 ----------------

    /** 启动时自动检查公告：首次或公告内容变化时弹窗（按内容哈希判断）。 */
    fun checkAnnouncementOnLaunch() {
        viewModelScope.launch {
            val text = announcementService.load()
            if (text.isNotBlank()) {
                val hash = text.hashCode().toString()
                if (announcementState.isUnseen(hash)) _announcement.value = text
            }
        }
    }

    /** 设置页手动查看公告：跳过缓存强制拉远程，失败退回缓存 / 内置资源。 */
    fun openAnnouncementManually() {
        viewModelScope.launch {
            val text = announcementService.load(forceRefresh = true)
            _announcement.value = text.ifBlank { "暂无公告" }
        }
    }

    fun dismissAnnouncement() {
        val text = _announcement.value ?: return
        _announcement.value = null
        viewModelScope.launch(Dispatchers.IO) {
            announcementState.markSeen(text.hashCode().toString())
        }
    }

    /** 检查更新。auto=true 时静默失败；手动检查会把结果告诉用户。 */
    fun checkUpdate(auto: Boolean = false) {
        viewModelScope.launch {
            val result = updateChecker.check()
            when {
                result.hasUpdate && result.manifest != null -> {
                    _updatePrompt.value = UpdatePrompt(result.manifest, result.forced)
                }
                result.failed -> if (!auto) _notice.value = "检查更新失败，请检查网络后重试"
                else -> if (!auto) _notice.value = "当前已是最新版本（v${BuildConfig.VERSION_NAME}）"
            }
        }
    }

    fun dismissUpdate() {
        val prompt = _updatePrompt.value ?: return
        if (!prompt.forced) _updatePrompt.value = null
    }

    fun setBlur(enabled: Boolean) = updateSettings { it.copy(blurEnabled = enabled) }

    fun setAnimations(enabled: Boolean) = updateSettings { it.copy(animationsEnabled = enabled) }

    fun setPanelOpacity(value: Float) = updateSettings { it.copy(panelOpacity = value.coerceIn(0.5f, 1f)) }

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        settingsStore.save(next)
    }
}
