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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val packManager = WikiPackManager(app)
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

    private val _meta = MutableStateFlow<WikiMeta?>(null)
    val meta: StateFlow<WikiMeta?> = _meta.asStateFlow()

    private val _repository = MutableStateFlow<WikiRepository?>(null)
    val repository: StateFlow<WikiRepository?> = _repository.asStateFlow()

    private val _loadError = MutableStateFlow<String?>(null)
    val loadError: StateFlow<String?> = _loadError.asStateFlow()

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
            val entries = withContext(Dispatchers.IO) { packManager.availablePacks() }
            _packs.value = entries
            val target = entries.firstOrNull { it.meta.gameId == requestedId } ?: entries.firstOrNull()
            if (target == null) {
                _loadError.value = "没有可用的 Wiki 数据包"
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
        }
    }

    fun selectGame(id: String) {
        if (id != gameId) applyGame(id)
    }

    fun refreshPacks() = applyGame(gameId)

    fun clearNotice() {
        _notice.value = null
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

    /** 移除导入的数据包（内置包不可删），若删的是当前游戏则切回内置版本。 */
    fun deleteImportedPack(gameId: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val ok = packManager.deleteImported(gameId)
                    val entries = packManager.availablePacks()
                    ok to entries
                }
            }
            result.onSuccess { (ok, entries) ->
                if (!ok) {
                    _notice.value = "内置数据包不可移除"
                    return@onSuccess
                }
                _packs.value = entries
                _notice.value = "已移除导入的数据包，恢复内置版本"
                applyGame(gameId)
            }.onFailure { e ->
                _notice.value = "移除失败：${e.message ?: "未知错误"}"
            }
        }
    }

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

    fun setAutoDetect(enabled: Boolean) = updateSettings { it.copy(autoDetect = enabled) }

    fun setPanelOpacity(value: Float) = updateSettings { it.copy(panelOpacity = value.coerceIn(0.5f, 1f)) }

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        settingsStore.save(next)
    }
}
