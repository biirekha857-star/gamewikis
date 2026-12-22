package com.gameshelper.app.ui.components

import androidx.compose.material3.AlertDialog as M3AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.gameshelper.app.ui.theme.AppBg
import com.gameshelper.app.ui.theme.AppSurface
import com.gameshelper.app.ui.theme.Ink
import com.gameshelper.app.ui.theme.InkMuted
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * material3 AlertDialog 的安全包装：仅当 Activity 处于 RESUMED 时才真正把对话框挂到窗口。
 *
 * Activity 退到后台、正在暂停/销毁时，窗口 token 可能无效（BadTokenException: token null），
 * 而 Compose 重组仍可能在这期间触发对话框显示（例如切桌面时数据更新设置提示弹窗）。
 * 非 RESUMED 时先不显示，等回到前台再正常弹出，状态仍保留在调用方的 remember 里。
 */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    containerColor: Color = AppSurface,
    titleContentColor: Color = Ink,
    textContentColor: Color = InkMuted,
    shape: Shape = RoundedCornerShape(20.dp),
    properties: DialogProperties = DialogProperties()
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycle = lifecycleOwner.lifecycle
    var resumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> resumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> resumed = false
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    if (resumed) {
        M3AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            modifier = modifier,
            dismissButton = dismissButton,
            title = title,
            text = text,
            containerColor = containerColor,
            titleContentColor = titleContentColor,
            textContentColor = textContentColor,
            shape = shape,
            properties = properties
        )
    }
}
