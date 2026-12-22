package com.gameshelper.app.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.gameshelper.app.hsr.AxisEngine
import com.gameshelper.app.hsr.AxisEvent
import com.gameshelper.app.hsr.AxisMember
import com.gameshelper.app.hsr.HsrData
import com.gameshelper.app.ui.components.WikiIcon
import com.gameshelper.app.ui.theme.GamesHelperTheme
import com.gameshelper.app.ui.theme.Navy
import com.gameshelper.app.ui.theme.NavyMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 排轴的一步操作：角色 + 动作 + 时间点。 */
data class AxisStep(
    val name: String,
    val charId: String,
    val action: String,
    val av: String,
    val cycle: Int
)

/** 从行动轴事件中提取「我方操作步骤」（过滤敌方行动与异常事件）。 */
fun buildAxisSteps(events: List<AxisEvent>, members: List<AxisMember>): List<AxisStep> {
    return events.asSequence()
        .filter { it.enemyIdx < 0 && it.memberIdx in members.indices }
        .map { ev ->
            val m = members[ev.memberIdx]
            AxisStep(
                name = m.name,
                charId = m.charId,
                action = ev.kind.label,
                av = AxisEngine.fmtAv(ev.av),
                cycle = ev.cycle
            )
        }
        .toList()
}

/**
 * 排轴步骤悬浮球：独立的小悬浮窗，显示当前一步的角色与动作，
 * 左侧按钮上一步、右侧按钮下一步，可拖动、可关闭。
 */
class AxisStepOverlayService : Service() {

    companion object {
        private const val CHANNEL_ID = "axis_step_channel"
        private const val NOTIFICATION_ID = 1002
        private const val EXTRA_NAMES = "step_names"
        private const val EXTRA_CHARS = "step_chars"
        private const val EXTRA_ACTIONS = "step_actions"
        private const val EXTRA_AVS = "step_avs"
        private const val EXTRA_CYCLES = "step_cycles"

        fun start(context: Context, steps: List<AxisStep>) {
            if (steps.isEmpty()) return
            val i = Intent(context, AxisStepOverlayService::class.java).apply {
                putStringArrayListExtra(EXTRA_NAMES, ArrayList(steps.map { it.name }))
                putStringArrayListExtra(EXTRA_CHARS, ArrayList(steps.map { it.charId }))
                putStringArrayListExtra(EXTRA_ACTIONS, ArrayList(steps.map { it.action }))
                putStringArrayListExtra(EXTRA_AVS, ArrayList(steps.map { it.av }))
                putIntegerArrayListExtra(EXTRA_CYCLES, ArrayList(steps.map { it.cycle }))
            }
            ContextCompat.startForegroundService(context, i)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AxisStepOverlayService::class.java))
        }
    }

    private val stepsState = mutableStateOf<List<AxisStep>>(emptyList())
    private val indexState = mutableIntStateOf(0)

    private var wm: WindowManager? = null
    private var rootView: FrameLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var owner: StepLifecycleOwner? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForegroundCompat()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") {
            stopSelf()
            return START_NOT_STICKY
        }
        val names = intent?.getStringArrayListExtra(EXTRA_NAMES)
        if (names != null) {
            val chars = intent.getStringArrayListExtra(EXTRA_CHARS).orEmpty()
            val actions = intent.getStringArrayListExtra(EXTRA_ACTIONS).orEmpty()
            val avs = intent.getStringArrayListExtra(EXTRA_AVS).orEmpty()
            val cycles = intent.getIntegerArrayListExtra(EXTRA_CYCLES).orEmpty()
            stepsState.value = names.mapIndexed { i, name ->
                AxisStep(
                    name = name,
                    charId = chars.getOrElse(i) { "" },
                    action = actions.getOrElse(i) { "" },
                    av = avs.getOrElse(i) { "" },
                    cycle = cycles.getOrElse(i) { 0 }
                )
            }
            indexState.intValue = 0
            if (rootView == null && Settings.canDrawOverlays(this)) attachWindow()
        }
        if (stepsState.value.isEmpty()) stopSelf()
        return START_NOT_STICKY
    }

    private fun attachWindow() {
        val manager = getSystemService(WindowManager::class.java)
        wm = manager
        val dm = resources.displayMetrics
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (dm.widthPixels * 0.06f).toInt()
            y = (dm.heightPixels * 0.38f).toInt()
        }
        params = p

        val own = StepLifecycleOwner().also {
            it.create(); it.start(); it.resume()
        }
        owner = own

        val move = { dx: Float, dy: Float ->
            val par = params
            if (par != null) {
                val viewW = rootView?.width?.takeIf { it > 0 } ?: (dm.widthPixels * 0.55f).toInt()
                val viewH = rootView?.height?.takeIf { it > 0 } ?: (dm.heightPixels * 0.15f).toInt()
                par.x = (par.x + dx.toInt()).coerceIn(0, (dm.widthPixels - viewW).coerceAtLeast(0))
                par.y = (par.y + dy.toInt()).coerceIn(0, (dm.heightPixels - viewH).coerceAtLeast(0))
                runCatching { wm?.updateViewLayout(rootView, par) }
            }
        }

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(own)
            setViewTreeViewModelStoreOwner(own)
            setViewTreeSavedStateRegistryOwner(own)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                GamesHelperTheme {
                    AxisStepBubble(
                        steps = stepsState.value,
                        index = indexState.intValue,
                        onIndex = { indexState.intValue = it.coerceIn(0, (stepsState.value.size - 1).coerceAtLeast(0)) },
                        onMove = move,
                        onClose = { stopSelf() }
                    )
                }
            }
        }
        val root = FrameLayout(this).apply {
            setViewTreeLifecycleOwner(own)
            setViewTreeViewModelStoreOwner(own)
            setViewTreeSavedStateRegistryOwner(own)
            addView(composeView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        }
        rootView = root
        runCatching { manager.addView(root, p) }
    }

    override fun onDestroy() {
        rootView?.let { v -> runCatching { wm?.removeView(v) } }
        rootView = null
        owner?.destroy()
        owner = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "行动轴步骤悬浮球", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun startForegroundCompat() {
        val openIntent = PendingIntent.getActivity(
            this, 2,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 3,
            Intent(this, AxisStepOverlayService::class.java).setAction("stop"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_overlay)
            .setContentTitle("行动轴步骤悬浮球")
            .setContentText("正在显示排轴步骤，可用左右按钮切换")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "关闭", stopIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }
}

@Composable
private fun AxisStepBubble(
    steps: List<AxisStep>,
    index: Int,
    onIndex: (Int) -> Unit,
    onMove: (Float, Float) -> Unit,
    onClose: () -> Unit
) {
    val ctx = LocalContext.current.applicationContext
    var dataReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { runCatching { HsrData.ensure(ctx) } }
        dataReady = true
    }
    if (steps.isEmpty()) return
    val safe = index.coerceIn(0, steps.lastIndex)
    val step = steps[safe]

    Column(Modifier.padding(4.dp)) {
        Column(
            Modifier
                .width(248.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Navy)
                .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(24.dp))
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        onMove(drag.x, drag.y)
                    }
                }
                .padding(horizontal = 10.dp, vertical = 9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "步骤 ${safe + 1}/${steps.size}",
                    color = NavyMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "关闭", color = NavyMuted, fontSize = 10.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onClose)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepNavButton("‹", enabled = safe > 0) { onIndex(safe - 1) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val iconPath = if (dataReady) runCatching { HsrData.characterIconPath(step.charId) }.getOrDefault("") else ""
                    WikiIcon(
                        path = iconPath,
                        width = 44.dp, height = 44.dp,
                        placeholderText = step.name.take(1),
                        shape = RoundedCornerShape(12.dp),
                        contentDescription = step.name
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        step.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        "${step.action} · 第 ${step.cycle + 1} 轮",
                        color = NavyMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text("AV ${step.av}", color = NavyMuted, fontSize = 10.sp)
                }
                StepNavButton("›", enabled = safe < steps.lastIndex) { onIndex(safe + 1) }
            }
        }
    }
}

@Composable
private fun StepNavButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (enabled) Color(0x33FFFFFF) else Color(0x14FFFFFF))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (enabled) Color.White else Color(0x55FFFFFF),
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private class StepLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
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
