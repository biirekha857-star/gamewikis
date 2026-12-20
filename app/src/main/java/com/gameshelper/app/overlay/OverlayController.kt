package com.gameshelper.app.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import kotlin.math.hypot

/**
 * 悬浮窗窗口管理：气泡/面板的窗口位置、吸附、聚焦、手势与毛玻璃开关。
 * 省电档：不加 FLAG_BLUR_BEHIND，不参与任何动画循环；仅在状态切换时更新一次窗口。
 *
 * 气泡手势用根视图上的 MotionEvent.rawX/rawY 处理：窗口跟手移动时局部坐标会漂，
 * 屏幕绝对坐标不会，所以拖动、点击、长按都稳定。
 */
class OverlayController(private val context: Context) {

    private val wm: WindowManager = context.getSystemService(WindowManager::class.java)
    private val density: Float = context.resources.displayMetrics.density
    private val touchSlop: Int = ViewConfiguration.get(context).scaledTouchSlop

    private var root: View? = null
    private var params: WindowManager.LayoutParams? = null

    private val bubblePx: Int = dp(48f).toInt()
    private val panelPx: Int = dp(296f).toInt()
    private val edgePx: Int = dp(6f).toInt()
    private val gapPx: Int = dp(10f).toInt()

    private var bubbleX = 0
    private var bubbleY = 0
    private var expanded = false
    private var anchoredLeft = false
    private var contentW = 0
    private var contentH = 0

    var backHandler: (() -> Boolean)? = null

    // 气泡手势
    var bubbleInteractionEnabled: Boolean = false
    var onBubbleTap: (() -> Unit)? = null
    var onBubbleLongPress: (() -> Unit)? = null

    private var dragging = false
    private var downRawX = 0f
    private var downRawY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                onBubbleTap?.invoke()
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                onBubbleLongPress?.invoke()
            }
        }
    )

    private fun dp(v: Float): Float = v * density

    private fun screenSize(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            return bounds.width() to bounds.height()
        }
        val dm = context.resources.displayMetrics
        return dm.widthPixels to dm.heightPixels
    }

    private fun statusBarHeight(): Int {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) context.resources.getDimensionPixelSize(id) else dp(24f).toInt()
    }

    private fun topLimit(): Int = statusBarHeight() + gapPx

    private fun bottomLimit(screenH: Int, viewH: Int): Int =
        (screenH - viewH - dp(20f).toInt()).coerceAtLeast(topLimit())

    fun attach(view: View) {
        root = view
        val (sw, sh) = screenSize()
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
        }
        val prefs = context.getSharedPreferences("overlay", Context.MODE_PRIVATE)
        val left = prefs.getBoolean("bubble_left", false)
        val yFrac = prefs.getFloat("bubble_y", 0.42f).coerceIn(0f, 1f)
        bubbleX = if (left) edgePx else (sw - bubblePx - edgePx).coerceAtLeast(edgePx)
        bubbleY = (sh * yFrac).toInt().coerceIn(topLimit(), bottomLimit(sh, bubblePx))
        p.x = bubbleX
        p.y = bubbleY
        params = p
        wm.addView(view, p)
    }

    fun detach() {
        val v = root ?: return
        runCatching { wm.removeView(v) }
        root = null
        params = null
    }

    fun onContentSizeChanged(w: Int, h: Int) {
        contentW = w
        contentH = h
        if (!expanded) return
        val p = params ?: return
        val (sw, sh) = screenSize()
        val x = if (anchoredLeft) edgePx else (sw - w - edgePx).coerceAtLeast(edgePx)
        val y = p.y.coerceIn(topLimit(), bottomLimit(sh, h))
        if (p.x != x || p.y != y) {
            p.x = x
            p.y = y
            wm.updateViewLayout(root, p)
        }
    }

    fun setExpanded(targetExpanded: Boolean) {
        if (expanded == targetExpanded) return
        expanded = targetExpanded
        val p = params ?: return
        val v = root ?: return
        val (sw, sh) = screenSize()
        if (targetExpanded) {
            anchoredLeft = bubbleX + bubblePx / 2 < sw / 2
            val x = if (anchoredLeft) edgePx else (sw - panelPx - edgePx).coerceAtLeast(edgePx)
            val estH = (sh * 0.55f).toInt()
            val y = (bubbleY - dp(70f).toInt()).coerceIn(topLimit(), (sh - estH).coerceAtLeast(topLimit()))
            p.x = x
            p.y = y
            wm.updateViewLayout(v, p)
            setFocusable(true)
        } else {
            setFocusable(false)
            p.x = bubbleX
            p.y = bubbleY
            wm.updateViewLayout(v, p)
        }
    }

    /**
     * 展开时窗口可聚焦，让返回键能逐层收起；但不主动抢焦点，
     * 只有用户点到搜索框时才由 Compose 申请焦点并弹出输入法。
     */
    fun setFocusable(focusable: Boolean) {
        val p = params ?: return
        val v = root ?: return
        val flag = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        val flags = if (focusable) p.flags and flag.inv() else p.flags or flag
        if (p.flags == flags) return
        p.flags = flags
        wm.updateViewLayout(v, p)
        if (!focusable) hideKeyboard()
    }

    fun hideKeyboard() {
        val v = root ?: return
        val imm = context.getSystemService(InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(v.windowToken, 0)
        v.clearFocus()
    }

    // ---------- 气泡手势（根视图 rawX/rawY） ----------

    fun handleBubbleTouch(ev: MotionEvent): Boolean {
        if (!bubbleInteractionEnabled) return false
        if (ev.pointerCount > 1) return true
        gestureDetector.onTouchEvent(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = false
                downRawX = ev.rawX
                downRawY = ev.rawY
                lastRawX = ev.rawX
                lastRawY = ev.rawY
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging) {
                    val dist = hypot((ev.rawX - downRawX).toDouble(), (ev.rawY - downRawY).toDouble())
                    if (dist > touchSlop) dragging = true
                }
                if (dragging) {
                    moveBubbleBy(ev.rawX - lastRawX, ev.rawY - lastRawY)
                }
                lastRawX = ev.rawX
                lastRawY = ev.rawY
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) snapBubble()
                dragging = false
            }
        }
        return true
    }

    private fun moveBubbleBy(dx: Float, dy: Float) {
        if (expanded) return
        val p = params ?: return
        val v = root ?: return
        val (sw, sh) = screenSize()
        p.x = (p.x + dx.toInt()).coerceIn(0, (sw - bubblePx).coerceAtLeast(0))
        p.y = (p.y + dy.toInt()).coerceIn(topLimit(), bottomLimit(sh, bubblePx))
        wm.updateViewLayout(v, p)
    }

    private fun snapBubble() {
        if (expanded) return
        val p = params ?: return
        val v = root ?: return
        val (sw, sh) = screenSize()
        val center = p.x + bubblePx / 2
        val left = center < sw / 2
        p.x = if (left) edgePx else (sw - bubblePx - edgePx).coerceAtLeast(edgePx)
        bubbleX = p.x
        bubbleY = p.y
        wm.updateViewLayout(v, p)
        context.getSharedPreferences("overlay", Context.MODE_PRIVATE).edit()
            .putBoolean("bubble_left", left)
            .putFloat("bubble_y", (p.y.toFloat() / sh.coerceAtLeast(1)).coerceIn(0f, 1f))
            .apply()
    }

    fun handleBack(): Boolean = backHandler?.invoke() ?: false

    /** 横竖屏切换（进入游戏常见）时重新贴边，避免气泡跑到屏幕外。 */
    fun onConfigurationChanged() {
        val p = params ?: return
        val v = root ?: return
        val (sw, sh) = screenSize()
        if (!expanded) {
            bubbleX = bubbleX.coerceIn(0, (sw - bubblePx).coerceAtLeast(0))
            bubbleY = bubbleY.coerceIn(topLimit(), bottomLimit(sh, bubblePx))
            p.x = bubbleX
            p.y = bubbleY
        } else {
            val w = if (contentW > 0) contentW else panelPx
            val h = if (contentH > 0) contentH else (sh * 0.55f).toInt()
            p.x = if (anchoredLeft) edgePx else (sw - w - edgePx).coerceAtLeast(edgePx)
            p.y = p.y.coerceIn(topLimit(), bottomLimit(sh, h))
        }
        wm.updateViewLayout(v, p)
    }
}
