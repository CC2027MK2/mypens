package com.zhangxi.mypens.ui

import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import kotlinx.coroutines.launch

/**
 * 底部面板容器（自绘窗口，替代 ModalBottomSheet）：
 * - 打开时从底部向上滑入，遮罩同步淡入；
 * - 浏览内容由内部滚动容器负责上下滑动；
 * - 滑到内容底部后继续向下拖/甩，只会橡皮筋回弹，永远不会关闭面板；
 * - 只有点关闭按钮、按返回键或点遮罩才会关闭（带下滑退场动画）。
 */
private val SheetEaseIn = CubicBezierEasing(0.4f, 0f, 1f, 1f)
private val SheetScrim = Color(0x73000000)

@Composable
fun AppSheet(
    onDismiss: () -> Unit,
    containerColor: Color = SheetBg,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    var dragY by remember { mutableFloatStateOf(0f) }
    // 入场进度：1 = 整块藏在屏幕下方，0 = 完全展开。按面板自身高度取比例，无需等待测量
    val slide = remember { Animatable(1f) }
    val scrim = remember { Animatable(0f) }

    val requestClose: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                launch { scrim.animateTo(0f, tween(160)) }
                slide.animateTo(1f, tween(210, easing = SheetEaseIn))
                onDismiss()
            }
        }
    }

    val settleDrag: () -> Unit = {
        scope.launch {
            if (dragY != 0f) {
                animate(
                    initialValue = dragY,
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)
                ) { value, _ -> dragY = value }
            }
        }
    }

    Dialog(
        onDismissRequest = { requestClose() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false
        )
    ) {
        val view = LocalView.current
        DisposableEffect(Unit) {
            val window = (view.parent as? DialogWindowProvider)?.window
            if (window != null) {
                window.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
                window.decorView.setBackgroundColor(AndroidColor.TRANSPARENT)
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    window.attributes = window.attributes.apply {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                val attrs = window.attributes
                attrs.flags = attrs.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND.inv()
                attrs.dimAmount = 0f
                window.attributes = attrs
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            }
            onDispose {}
        }

        LaunchedEffect(Unit) {
            scrim.snapTo(0f)
            launch { scrim.animateTo(1f, tween(240)) }
            slide.animateTo(0f, spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessLow))
        }

        Box(Modifier.fillMaxSize()) {
            // 遮罩：点击才会关闭；内容区在它上方，不拦截面板内的滑动
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { alpha = scrim.value }
                    .background(SheetScrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { requestClose() }
                    )
            )
            Column(
                Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = slide.value * size.height + dragY
                    }
                    .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                    .background(containerColor)
                    .border(
                        1.dp,
                        Brush.verticalGradient(listOf(Gold.copy(alpha = 0.5f), Color.Transparent)),
                        RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
                    )
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                // 把手：向下拖只有橡皮筋位移，松手回弹，绝不触发关闭
                Box(
                    Modifier.fillMaxWidth().pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onVerticalDrag = { change, dragAmount ->
                                if (closing) return@detectVerticalDragGestures
                                change.consume()
                                dragY = (dragY + dragAmount * 0.30f).coerceIn(0f, 96.dp.toPx())
                            },
                            onDragEnd = { settleDrag() },
                            onDragCancel = { settleDrag() }
                        )
                    },
                    contentAlignment = Alignment.TopCenter
                ) {
                    SheetHandle()
                }
                content(requestClose)
            }
        }
    }
}
