package com.gameshelper.app.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.gameshelper.app.MainActivity
import com.gameshelper.app.R
import com.gameshelper.app.data.GameStateStore
import com.gameshelper.app.data.SettingsStore
import com.gameshelper.app.pack.PackAssets
import com.gameshelper.app.ui.theme.GamesHelperTheme
import com.gameshelper.app.wiki.WikiMeta
import com.gameshelper.app.wiki.WikiPackManager
import com.gameshelper.app.wiki.WikiRepository

/**
 * 悬浮窗前台服务：常驻通知保活，承载 Compose 悬浮界面。
 * 只打开"当前游戏"的一个只读 SQLite 数据包；切换游戏时重新打开、稍后关闭旧库。
 */
class OverlayService : Service() {

    companion object {
        private const val CHANNEL_ID = "overlay_channel"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_STOP = "com.gameshelper.app.action.STOP_OVERLAY"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, OverlayService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlayService::class.java))
        }
    }

    private var controller: OverlayController? = null
    private var overlayView: OverlayRootView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var settingsListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private var gameListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private var packManager: WikiPackManager? = null

    private val metaState = mutableStateOf<WikiMeta?>(null)
    private val repoState = mutableStateOf<WikiRepository?>(null)
    private val gamesState = mutableStateOf<List<WikiMeta>>(emptyList())
    private val blurEnabled = mutableStateOf(false)
    private val animationsEnabled = mutableStateOf(false)
    private val panelOpacity = mutableStateOf(1f)

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        createChannel()
        startForegroundCompat()
        OverlayState.running.value = true

        PackAssets.refresh(this)
        val manager = WikiPackManager(this)
        packManager = manager
        val opened = openCurrentPack(manager)
        if (opened == null) {
            stopSelf()
            return
        }
        repoState.value = opened
        metaState.value = opened.meta
        gamesState.value = runCatching { manager.availablePacks().map { it.meta } }.getOrDefault(listOf(opened.meta))

        val store = SettingsStore(this)
        val initial = store.load()
        blurEnabled.value = initial.blurEnabled
        animationsEnabled.value = initial.animationsEnabled
        panelOpacity.value = initial.panelOpacity

        val settingsPrefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            val s = store.load()
            blurEnabled.value = s.blurEnabled
            animationsEnabled.value = s.animationsEnabled
            panelOpacity.value = s.panelOpacity
        }
        settingsListener = settingsPrefsListener
        getSharedPreferences("settings", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(settingsPrefsListener)

        val gamePrefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == GameStateStore.KEY_CURRENT) {
                val newRepo = openCurrentPack(manager) ?: return@OnSharedPreferenceChangeListener
                val old = repoState.value
                repoState.value = newRepo
                metaState.value = newRepo.meta
                gamesState.value = runCatching { manager.availablePacks().map { it.meta } }
                    .getOrDefault(listOf(newRepo.meta))
                if (old != null && old !== newRepo) {
                    Handler(Looper.getMainLooper()).postDelayed({ runCatching { old.close() } }, 800)
                }
            }
        }
        gameListener = gamePrefsListener
        getSharedPreferences(GameStateStore.PREFS, MODE_PRIVATE).registerOnSharedPreferenceChangeListener(gamePrefsListener)

        val owner = OverlayLifecycleOwner().also {
            it.create()
            it.start()
            it.resume()
        }
        lifecycleOwner = owner

        val ctrl = OverlayController(this)
        controller = ctrl

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                GamesHelperTheme {
                    val mt = metaState.value
                    val rp = repoState.value
                    if (mt != null && rp != null) {
                        key(mt.gameId) {
                            FloatingOverlay(
                                controller = ctrl,
                                repo = rp,
                                meta = mt,
                                games = gamesState.value,
                                blurEnabled = blurEnabled.value,
                                animationsEnabled = animationsEnabled.value,
                                panelOpacity = panelOpacity.value,
                                onSelectGame = { id -> GameStateStore(this@OverlayService).setCurrentGameId(id) }
                            )
                        }
                    }
                }
            }
        }
        val rootView = OverlayRootView(this).apply {
            onBackPressed = { ctrl.handleBack() }
            bubbleTouchHandler = { ev -> ctrl.handleBubbleTouch(ev) }
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            addView(composeView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        }
        overlayView = rootView
        ctrl.attach(rootView)
    }

    private fun openCurrentPack(manager: WikiPackManager): WikiRepository? {
        val entries = runCatching { manager.availablePacks() }.getOrNull().orEmpty()
        val wanted = GameStateStore(this).currentGameId()
        val target = entries.firstOrNull { it.meta.gameId == wanted } ?: entries.firstOrNull() ?: return null
        return runCatching { WikiRepository.open(target.file) }.getOrNull()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        controller?.onConfigurationChanged()
    }

    override fun onDestroy() {
        controller?.detach()
        controller = null
        overlayView = null
        settingsListener?.let { l ->
            getSharedPreferences("settings", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(l)
        }
        settingsListener = null
        gameListener?.let { l ->
            getSharedPreferences(GameStateStore.PREFS, MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(l)
        }
        gameListener = null
        lifecycleOwner?.destroy()
        lifecycleOwner = null
        runCatching { repoState.value?.close() }
        repoState.value = null
        metaState.value = null
        OverlayState.running.value = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.overlay_channel_name),
            NotificationManager.IMPORTANCE_LOW
        )
        nm.createNotificationChannel(channel)
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, OverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_overlay)
            .setContentTitle(getString(R.string.overlay_notif_title))
            .setContentText(getString(R.string.overlay_notif_text))
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.overlay_notif_stop), stopIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }
}

private class OverlayLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    fun create() {
        savedStateController.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    fun start() {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
    }

    fun resume() {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun destroy() {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }
}

private class OverlayRootView(context: Context) : FrameLayout(context) {
    var onBackPressed: (() -> Boolean)? = null
    var bubbleTouchHandler: ((MotionEvent) -> Boolean)? = null

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            if (onBackPressed?.invoke() == true) return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val handler = bubbleTouchHandler
        if (handler != null && handler(ev)) return true
        return super.dispatchTouchEvent(ev)
    }
}
