package com.zhangxi.mypens.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.zhangxi.mypens.data.Ink
import com.zhangxi.mypens.data.InkRules
import com.zhangxi.mypens.data.Pen
import kotlin.math.cos
import kotlin.math.sin

/** 统一圆角：卡片 20、内嵌元素 14、小控件 12、胶囊 999 */
object Shape {
    val Card = RoundedCornerShape(20.dp)
    val CardSm = RoundedCornerShape(14.dp)
    val Field = RoundedCornerShape(12.dp)
    val Chip = RoundedCornerShape(999.dp)
    val Sheet = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
}

/** 按下缩放的小工具，所有可点元素共用，形成一致的「按下去有回应」手感 */
@Composable
fun Modifier.pressScale(
    interaction: MutableInteractionSource,
    pressedScale: Float = 0.96f
): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = Motion.springSnappy(),
        label = "pressScale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * 宣纸卡片：白净的受光面 + 暖色柔和投影 + 左上鎏金渐变细边。
 * 卡片靠投影浮起来，描边只留一道极淡的金线。
 */
fun Modifier.inkCard(
    shape: androidx.compose.ui.graphics.Shape = Shape.Card,
    elevation: Dp = 10.dp,
    glow: Color = ShadowWarm,
    goldEdge: Float = 0.42f
): Modifier = this
    .shadow(
        elevation,
        shape,
        ambientColor = glow.copy(alpha = 0.16f),
        spotColor = glow.copy(alpha = 0.24f)
    )
    .clip(shape)
    .background(Brush.verticalGradient(listOf(CardHi, CardBg)))
    .border(
        1.dp,
        Brush.linearGradient(
            listOf(
                Gold.copy(alpha = goldEdge * 0.7f),
                Line,
                Color.Transparent
            )
        ),
        shape
    )

/** 玻璃质感小面：用于胶囊、图标底、悬浮条 */
fun Modifier.glassSurface(
    shape: androidx.compose.ui.graphics.Shape,
    alpha: Float = 1f,
    goldEdge: Float = 0.22f
): Modifier = this
    .shadow(5.dp, shape, ambientColor = ShadowWarm.copy(alpha = 0.10f), spotColor = ShadowWarm.copy(alpha = 0.16f))
    .clip(shape)
    .background(
        Brush.verticalGradient(
            listOf(
                GlassBg.copy(alpha = GlassBg.alpha * alpha),
                CardBg.copy(alpha = CardBg.alpha * alpha)
            )
        )
    )
    .border(
        1.dp,
        Brush.linearGradient(listOf(Gold.copy(alpha = goldEdge * 0.7f), Line, Color.Transparent)),
        shape
    )

// ============================ 自绘图标 ============================

/**
 * 自绘图标集合：统一 24 网格。
 * 主体用实心块面保证分量感，点缀用第二个颜色（鎏金）提亮，替代单薄的纯线稿。
 */
enum class Glyph {
    STATS, INK, SYNC, MORE, AGENT, SHARE, CSV, IMPORT, SEARCH, CLOSE, PLUS, CHECK, CHEVRON,
    PALETTE, DROP, TRASH, HISTORY, HEART, HEART_LINE, FILTER, EDIT, CAMERA, STAR, NIB
}

/** 圆角矩形路径：Compose 的 RoundRect 只接受 Rect，这里包一层 */
private fun rrect(offset: Offset, size: Size, radius: Float): RoundRect =
    RoundRect(Rect(offset, size), CornerRadius(radius, radius))

/** 以 center 为圆心、r 为半径的圆（Path 没有 addCircle，用椭圆画） */
private fun Path.circleAt(center: Offset, r: Float) {
    addOval(Rect(Offset(center.x - r, center.y - r), Size(r * 2, r * 2)))
}

private fun DrawScope.u(v: Float): Float = v / 24f * size.minDimension
private fun DrawScope.p(x: Float, y: Float): Offset = Offset(u(x), u(y))
private fun DrawScope.pen(w: Float = 2f): Stroke =
    Stroke(u(w), cap = StrokeCap.Round, join = StrokeJoin.Round)

/** 弧线末端的实心箭头：deg 为箭头所在的圆周角，沿顺时针方向前进 */
private fun DrawScope.arrowHead(ctr: Offset, r: Float, deg: Float, c: Color) {
    val rad = Math.toRadians(deg.toDouble())
    val px = ctr.x + r * cos(rad).toFloat()
    val py = ctr.y + r * sin(rad).toFloat()
    val tx = -sin(rad).toFloat()
    val ty = cos(rad).toFloat()
    val nx = cos(rad).toFloat()
    val ny = sin(rad).toFloat()
    val tip = Offset(px + tx * u(3.6f), py + ty * u(3.6f))
    val b1 = Offset(px + nx * u(3f), py + ny * u(3f))
    val b2 = Offset(px - nx * u(3f), py - ny * u(3f))
    val path = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(b1.x, b1.y)
        lineTo(b2.x, b2.y)
        close()
    }
    drawPath(path, c)
    drawPath(path, c, style = pen(1.2f))
}

fun DrawScope.drawGlyph(glyph: Glyph, c: Color, accent: Color = c) {
    val s = pen()
    when (glyph) {
        Glyph.STATS -> {
            // 三根实心圆头柱，逐级升高，底下一条鎏金基线
            listOf(3.4f to 7.5f, 9.8f to 13f, 16.2f to 18.5f).forEach { (x, h) ->
                drawRoundRect(c, Offset(u(x), u(20f - h)), Size(u(4.4f), u(h)), CornerRadius(u(2f), u(2f)))
            }
            drawLine(accent, p(2.4f, 21.8f), p(21.6f, 21.8f), u(1.6f), StrokeCap.Round)
        }

        Glyph.INK -> {
            // 墨水瓶：实心瓶身，瓶身中间镂空一枚水滴，瓶盖用鎏金
            val bottle = Path().apply {
                addRoundRect(rrect(Offset(u(4.4f), u(9.4f)), Size(u(15.2f), u(11.6f)), u(3.8f)))
                moveTo(u(12f), u(12.2f))
                cubicTo(u(12f), u(12.2f), u(9.7f), u(14.8f), u(9.7f), u(16f))
                cubicTo(u(9.7f), u(17.4f), u(10.7f), u(18.3f), u(12f), u(18.3f))
                cubicTo(u(13.3f), u(18.3f), u(14.3f), u(17.4f), u(14.3f), u(16f))
                cubicTo(u(14.3f), u(14.8f), u(12f), u(12.2f), u(12f), u(12.2f))
                close()
            }
            bottle.fillType = PathFillType.EvenOdd
            drawPath(bottle, c)
            drawRoundRect(c, Offset(u(8.6f), u(6.2f)), Size(u(6.8f), u(4.4f)), CornerRadius(u(1.2f), u(1.2f)))
            drawRoundRect(accent, Offset(u(7f), u(3.2f)), Size(u(10f), u(3.4f)), CornerRadius(u(1.7f), u(1.7f)))
        }

        Glyph.SYNC -> {
            // 两道粗弧 + 实心箭头，围成一个循环
            val r = u(7.8f)
            val ctr = p(12f, 12f)
            val box = Offset(ctr.x - r, ctr.y - r)
            val boxSize = Size(r * 2, r * 2)
            drawArc(c, 200f, 120f, false, box, boxSize, style = pen(2.2f))
            drawArc(c, 20f, 120f, false, box, boxSize, style = pen(2.2f))
            arrowHead(ctr, r, 320f, c)
            arrowHead(ctr, r, 140f, c)
        }

        Glyph.MORE -> {
            listOf(5.4f, 12f, 18.6f).forEach { x -> drawCircle(c, u(2.1f), p(x, 12f)) }
        }

        Glyph.AGENT -> {
            // 机器人：实心脑袋 + 镂空的眼睛和嘴，天线上挂一颗鎏金信号点
            val head = Path().apply {
                addRoundRect(rrect(Offset(u(4.4f), u(7.6f)), Size(u(15.2f), u(12f)), u(4.2f)))
                circleAt(p(9.3f, 12.4f), u(1.5f))
                circleAt(p(14.7f, 12.4f), u(1.5f))
                addRoundRect(rrect(Offset(u(9.6f), u(15.6f)), Size(u(4.8f), u(1.4f)), u(0.7f)))
            }
            head.fillType = PathFillType.EvenOdd
            drawPath(head, c)
            drawLine(c, p(12f, 7.6f), p(12f, 4.8f), u(2f), StrokeCap.Round)
            drawCircle(accent, u(1.8f), p(12f, 3.6f))
        }

        Glyph.SHARE -> {
            val a = p(6.4f, 12f)
            val b = p(17.2f, 6.4f)
            val d = p(17.2f, 17.6f)
            drawLine(c, a, b, u(2f), StrokeCap.Round)
            drawLine(c, a, d, u(2f), StrokeCap.Round)
            listOf(a, b, d).forEach { drawCircle(c, u(3.1f), it) }
        }

        Glyph.CSV -> {
            // 表格：实心底板 + 镂空的横竖格线
            val table = Path().apply {
                addRoundRect(rrect(Offset(u(3.4f), u(4.4f)), Size(u(17.2f), u(15.2f)), u(3.4f)))
                addRect(Rect(Offset(u(3.4f), u(9f)), Size(u(17.2f), u(1.4f))))
                addRect(Rect(Offset(u(3.4f), u(14f)), Size(u(17.2f), u(1.4f))))
                addRect(Rect(Offset(u(9.4f), u(4.4f)), Size(u(1.4f), u(15.2f))))
            }
            table.fillType = PathFillType.EvenOdd
            drawPath(table, c)
        }

        Glyph.IMPORT -> {
            drawLine(c, p(12f, 3.4f), p(12f, 12.4f), u(2.3f), StrokeCap.Round)
            val head = Path().apply {
                moveTo(u(12f), u(16.6f))
                lineTo(u(7f), u(10.6f))
                lineTo(u(17f), u(10.6f))
                close()
            }
            drawPath(head, c)
            drawPath(head, c, style = pen(1.2f))
            val tray = Path().apply {
                moveTo(u(4.2f), u(15.4f))
                lineTo(u(4.2f), u(20.2f))
                lineTo(u(19.8f), u(20.2f))
                lineTo(u(19.8f), u(15.4f))
            }
            drawPath(tray, c, style = s)
        }

        Glyph.SEARCH -> {
            drawCircle(c, u(5.8f), p(10.4f, 10.4f), style = pen(2.2f))
            drawLine(c, p(14.9f, 14.9f), p(19.8f, 19.8f), u(2.4f), StrokeCap.Round)
        }

        Glyph.CLOSE -> {
            drawLine(c, p(6.6f, 6.6f), p(17.4f, 17.4f), u(2.3f), StrokeCap.Round)
            drawLine(c, p(17.4f, 6.6f), p(6.6f, 17.4f), u(2.3f), StrokeCap.Round)
        }

        Glyph.PLUS -> {
            drawLine(c, p(12f, 5.2f), p(12f, 18.8f), u(2.4f), StrokeCap.Round)
            drawLine(c, p(5.2f, 12f), p(18.8f, 12f), u(2.4f), StrokeCap.Round)
        }

        Glyph.CHECK -> {
            drawLine(c, p(5f, 12.8f), p(10f, 17.6f), u(2.4f), StrokeCap.Round)
            drawLine(c, p(10f, 17.6f), p(19f, 7.2f), u(2.4f), StrokeCap.Round)
        }

        Glyph.CHEVRON -> {
            drawLine(c, p(6.2f, 9.4f), p(12f, 15.2f), u(2.2f), StrokeCap.Round)
            drawLine(c, p(12f, 15.2f), p(17.8f, 9.4f), u(2.2f), StrokeCap.Round)
        }

        Glyph.PALETTE -> {
            // 调色盘：实心圆盘 + 四个镂空色点
            val pal = Path().apply {
                circleAt(p(12f, 12f), u(8.8f))
                circleAt(p(12f, 7.2f), u(1.5f))
                circleAt(p(16.6f, 11f), u(1.5f))
                circleAt(p(14.6f, 16.2f), u(1.5f))
                circleAt(p(8.8f, 15.6f), u(1.5f))
            }
            pal.fillType = PathFillType.EvenOdd
            drawPath(pal, c)
        }

        Glyph.DROP -> {
            // 墨滴：实心水滴 + 一颗鎏金高光
            val drop = Path().apply {
                moveTo(u(12f), u(3.2f))
                cubicTo(u(12f), u(3.2f), u(5.2f), u(11f), u(5.2f), u(15.2f))
                cubicTo(u(5.2f), u(19f), u(8.2f), u(21.2f), u(12f), u(21.2f))
                cubicTo(u(15.8f), u(21.2f), u(18.8f), u(19f), u(18.8f), u(15.2f))
                cubicTo(u(18.8f), u(11f), u(12f), u(3.2f), u(12f), u(3.2f))
                close()
            }
            drawPath(drop, c)
            drawCircle(accent, u(1.7f), p(9.4f, 15.2f))
        }

        Glyph.TRASH -> {
            // 废纸篓：实心桶身 + 两条镂空竖缝 + 盖子与提手
            val body = Path().apply {
                addRoundRect(rrect(Offset(u(6f), u(7.6f)), Size(u(12f), u(13.2f)), u(2.4f)))
                addRoundRect(rrect(Offset(u(9.5f), u(10.8f)), Size(u(1.6f), u(6.8f)), u(0.8f)))
                addRoundRect(rrect(Offset(u(12.9f), u(10.8f)), Size(u(1.6f), u(6.8f)), u(0.8f)))
            }
            body.fillType = PathFillType.EvenOdd
            drawPath(body, c)
            drawRoundRect(c, Offset(u(4.2f), u(5f)), Size(u(15.6f), u(2.4f)), CornerRadius(u(1.2f), u(1.2f)))
            drawRoundRect(c, Offset(u(9.6f), u(2.6f)), Size(u(4.8f), u(2.8f)), CornerRadius(u(1.1f), u(1.1f)))
        }

        Glyph.HISTORY -> {
            // 回溯：开口的圆弧 + 箭头 + 钟面指针
            val r = u(7.6f)
            val ctr = p(12f, 12f)
            drawArc(c, 30f, 290f, false, Offset(ctr.x - r, ctr.y - r), Size(r * 2, r * 2), style = pen(2.1f))
            arrowHead(ctr, r, 320f, c)
            drawLine(c, p(12f, 7.6f), p(12f, 12.2f), u(2.1f), StrokeCap.Round)
            drawLine(c, p(12f, 12.2f), p(15.4f, 14.4f), u(2.1f), StrokeCap.Round)
        }

        Glyph.HEART -> {
            drawPath(heartPath { v -> u(v) }, c)
        }

        Glyph.HEART_LINE -> {
            drawPath(heartPath { v -> u(v) }, c, style = pen(2f))
        }

        Glyph.FILTER -> {
            val f = Path().apply {
                moveTo(u(4f), u(5.6f))
                lineTo(u(20f), u(5.6f))
                lineTo(u(13.8f), u(12.6f))
                lineTo(u(13.8f), u(19.6f))
                lineTo(u(10.2f), u(17.8f))
                lineTo(u(10.2f), u(12.6f))
                close()
            }
            drawPath(f, c)
            drawPath(f, c, style = pen(1.2f))
        }

        Glyph.EDIT -> {
            // 铅笔：实心笔杆 + 鎏金笔箍
            val body = Path().apply {
                moveTo(u(4.6f), u(19.4f))
                lineTo(u(5.4f), u(15.2f))
                lineTo(u(15.4f), u(5.2f))
                lineTo(u(18.8f), u(8.6f))
                lineTo(u(8.8f), u(18.6f))
                close()
            }
            drawPath(body, c)
            drawPath(body, c, style = pen(1.2f))
            drawLine(accent, p(13.2f, 7.4f), p(16.6f, 10.8f), u(1.8f), StrokeCap.Round)
        }

        Glyph.CAMERA -> {
            val cam = Path().apply {
                addRoundRect(rrect(Offset(u(3.4f), u(7.2f)), Size(u(17.2f), u(12.4f)), u(3.2f)))
                circleAt(p(12f, 13.4f), u(3.4f))
            }
            cam.fillType = PathFillType.EvenOdd
            drawPath(cam, c)
            val top = Path().apply {
                moveTo(u(8.4f), u(7.4f))
                lineTo(u(9.8f), u(4.8f))
                lineTo(u(14.2f), u(4.8f))
                lineTo(u(15.6f), u(7.4f))
            }
            drawPath(top, c, style = pen(1.9f))
        }

        Glyph.NIB -> {
            // 笔尖：与空图占位同一枚实心笔尖（镂空墨缝与气孔）
            drawNibMark(c)
        }

        Glyph.STAR -> {
            val star = Path().apply {
                moveTo(u(12f), u(3.6f))
                lineTo(u(14.6f), u(9.2f))
                lineTo(u(20.6f), u(10f))
                lineTo(u(16.1f), u(14.1f))
                lineTo(u(17.4f), u(20f))
                lineTo(u(12f), u(16.9f))
                lineTo(u(6.6f), u(20f))
                lineTo(u(7.9f), u(14.1f))
                lineTo(u(3.4f), u(10f))
                lineTo(u(9.4f), u(9.2f))
                close()
            }
            drawPath(star, c)
            drawPath(star, c, style = pen(1.2f))
        }
    }
}

/** 经典心形轮廓（24 网格），爱心徽标 / 最爱动效共用 */
internal fun heartPath(u: (Float) -> Float): Path = Path().apply {
    moveTo(u(12f), u(20.6f))
    cubicTo(u(12f), u(20.6f), u(3.4f), u(14.9f), u(3.4f), u(9f))
    cubicTo(u(3.4f), u(6f), u(5.8f), u(3.8f), u(8.5f), u(3.8f))
    cubicTo(u(10.2f), u(3.8f), u(11.4f), u(4.6f), u(12f), u(5.9f))
    cubicTo(u(12.6f), u(4.6f), u(13.8f), u(3.8f), u(15.5f), u(3.8f))
    cubicTo(u(18.2f), u(3.8f), u(20.6f), u(6f), u(20.6f), u(9f))
    cubicTo(u(20.6f), u(14.9f), u(12f), u(20.6f), u(12f), u(20.6f))
    close()
}

/** 钢笔笔尖图形：实心笔尖 + 镂空墨缝与气孔，空图片时的占位 */
fun DrawScope.drawNibMark(color: Color) {
    val u = { v: Float -> v / 24f * size.minDimension }
    val body = Path().apply {
        moveTo(u(12f), u(21.8f))
        quadraticTo(u(8.2f), u(16.2f), u(4.2f), u(9.8f))
        quadraticTo(u(6.2f), u(5.2f), u(8.8f), u(2.6f))
        lineTo(u(15.2f), u(2.6f))
        quadraticTo(u(17.8f), u(5.2f), u(19.8f), u(9.8f))
        quadraticTo(u(15.8f), u(16.2f), u(12f), u(21.8f))
        close()
        addRect(Rect(Offset(u(11.3f), u(13f)), Size(u(1.4f), u(9.2f))))
        circleAt(Offset(u(12f), u(11.4f)), u(2f))
    }
    body.fillType = PathFillType.EvenOdd
    drawPath(body, color)
}

// ============================ 最爱 · 爱心 ============================

/**
 * 爱心：固定红色渐变填充 + 左上高光 + 外发光（红色不随主题变化）。
 * 点亮瞬间会「噗」地弹一下并溅出几点金砂，熄灭时安静收缩。
 */
@Composable
fun FavoriteHeart(
    filled: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    onToggle: (() -> Unit)? = null
) {
    val burst = remember { Animatable(1f) }
    var wasFilled by remember { mutableStateOf(filled) }
    LaunchedEffect(filled) {
        if (filled && !wasFilled) {
            burst.snapTo(0f)
            burst.animateTo(1f, tween(620, easing = Motion.Decelerate))
        }
        wasFilled = filled
    }
    val scale by animateFloatAsState(
        targetValue = if (filled) 1f else 0.86f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMedium),
        label = "heartScale"
    )
    val beat = if (burst.value < 1f) {
        val t = burst.value
        1f + 0.28f * sin(t * 3.14159f) * (1f - t * 0.4f)
    } else 1f
    val interaction = remember { MutableInteractionSource() }
    val clickable = if (onToggle != null) {
        Modifier.clickable(
            interactionSource = interaction,
            indication = null,
            role = Role.Switch,
            onClick = onToggle
        )
    } else Modifier
    Canvas(
        modifier
            .size(size)
            .graphicsLayer {
                val s = scale * beat
                scaleX = s
                scaleY = s
            }
            .semantics { contentDescription = if (filled) "最爱" else "未标记最爱" }
            .then(clickable)
    ) {
        val u = { v: Float -> v / 24f * this.size.minDimension }
        val path = heartPath(u)
        if (filled) {
            // 外发光：红色径向渐变（爱心固定红色，不跟主题走）
            drawCircle(
                Brush.radialGradient(
                    listOf(HeartRed.copy(alpha = 0.34f), HeartRed.copy(alpha = 0.10f), Color.Transparent),
                    center = center,
                    radius = this.size.minDimension * 0.78f
                ),
                radius = this.size.minDimension * 0.78f
            )
            drawPath(
                path,
                Brush.linearGradient(
                    listOf(HeartRedLight, HeartRed, HeartRedDeep),
                    start = Offset(0f, u(3f)),
                    end = Offset(u(18f), u(21f))
                )
            )
            // 左上高光
            drawCircle(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.6f), Color.Transparent),
                    center = Offset(u(8.6f), u(7.6f)),
                    radius = u(4.2f)
                ),
                radius = u(4.2f),
                center = Offset(u(8.6f), u(7.6f))
            )
            // 描一圈暗边，让心形在亮图上也立得住
            drawPath(path, Color(0x66FFFFFF), style = Stroke(u(0.7f)))
        } else {
            drawPath(path, Text3.copy(alpha = 0.9f), style = Stroke(u(1.8f)))
        }
        // 点亮瞬间的碎金粒子
        if (burst.value < 1f) {
            val t = burst.value
            val alpha = (1f - t).coerceIn(0f, 1f)
            repeat(8) { i ->
                val ang = (i / 8f) * 6.2832f + 0.35f
                val dist = u(6f) + u(13f) * t
                val r = u(1.05f) * (1f - t * 0.6f)
                drawCircle(
                    if (i % 2 == 0) Gold.copy(alpha = alpha) else HeartRedLight.copy(alpha = alpha),
                    radius = r,
                    center = Offset(center.x + cos(ang) * dist, center.y + sin(ang) * dist)
                )
            }
            drawCircle(
                HeartRed.copy(alpha = alpha * 0.45f),
                radius = u(9f) * (0.6f + t),
                center = center,
                style = Stroke(u(0.9f))
            )
        }
    }
}

/**
 * 品牌徽标：墨底 + 鎏金笔尖 + 朱砂墨滴，和应用图标是同一套图形。
 * 首页左上角、启动页等位置用。
 */
@Composable
fun NibEmblem(modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val shape = RoundedCornerShape(size * 0.3f)
    Box(
        modifier
            .size(size)
            .shadow(
                10.dp,
                shape,
                ambientColor = Color.Black.copy(alpha = 0.30f),
                spotColor = Color.Black.copy(alpha = 0.42f)
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF302B27), Color(0xFF12100E))))
            .border(
                1.dp,
                Brush.linearGradient(listOf(Color(0xFFDFB871).copy(alpha = 0.6f), Color.Transparent, Color(0x33FFFFFF))),
                shape
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.matchParentSize()) {
            val u = { v: Float -> v / 24f * this.size.minDimension }
            // 笔尖背后一圈暖光
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFFE8C88A).copy(alpha = 0.20f), Color.Transparent),
                    center = Offset(u(12f), u(11.5f)),
                    radius = u(11f)
                ),
                radius = u(11f),
                center = Offset(u(12f), u(11.5f))
            )
            // 笔箍
            drawRoundRect(
                Brush.verticalGradient(
                    listOf(Color(0xFFDCB563), Color(0xFF8A6218)),
                    startY = u(4f),
                    endY = u(6f)
                ),
                Offset(u(9.78f), u(3.98f)),
                Size(u(4.44f), u(2.07f)),
                CornerRadius(u(0.42f), u(0.42f))
            )
            // 笔尖：根部平直、肩部折角、收成尖
            val nib = Path().apply {
                moveTo(u(10.42f), u(5.99f))
                lineTo(u(7.89f), u(9.89f))
                quadraticTo(u(8.73f), u(13.90f), u(12f), u(17.70f))
                quadraticTo(u(15.27f), u(13.90f), u(16.11f), u(9.89f))
                lineTo(u(13.58f), u(5.99f))
                close()
            }
            drawPath(
                nib,
                Brush.verticalGradient(
                    listOf(Color(0xFFF7E6B8), Color(0xFFDCB563), Color(0xFFA67920)),
                    startY = u(6f),
                    endY = u(18f)
                )
            )
            // 墨缝与气孔
            val ink = Color(0xFF1B1815)
            drawLine(ink, Offset(u(12f), u(17.70f)), Offset(u(12f), u(10.63f)), u(0.30f), StrokeCap.Round)
            drawCircle(ink, u(0.72f), Offset(u(12f), u(10.63f)))
            // 朱砂墨滴
            drawCircle(
                Brush.verticalGradient(
                    listOf(Color(0xFFF06E50), Color(0xFFB8361F)),
                    startY = u(18.7f),
                    endY = u(20f)
                ),
                u(0.63f),
                Offset(u(12f), u(19.34f))
            )
        }
    }
}

/** 墨水颜色名 → 墨滴颜色：没有精确色值时按色系给一个接近的颜色 */
fun inkSwatchColor(name: String): Color {
    val n = name.trim()
    return when {
        n.isEmpty() -> Text3
        n.contains("蓝黑") -> Color(0xFF1F3A5F)
        n.contains("黑") -> Color(0xFF2A2623)
        n.contains("蓝") -> Color(0xFF2C6CB0)
        n.contains("青") -> Color(0xFF2F8A8A)
        n.contains("绿") -> Color(0xFF3C8A5E)
        n.contains("紫") -> Color(0xFF7A5AA8)
        n.contains("红") -> Color(0xFFB83A2E)
        n.contains("粉") -> Color(0xFFD4708F)
        n.contains("橙") || n.contains("橘") -> Color(0xFFD9772B)
        n.contains("黄") || n.contains("金") -> Color(0xFFC79A2B)
        n.contains("棕") || n.contains("褐") || n.contains("咖啡") -> Color(0xFF7A4A2B)
        n.contains("灰") -> Color(0xFF8A8A8A)
        else -> Color(0xFF6E675C)
    }
}

/** 墨水色卡：手动挑一个最接近墨水颜色的，卡片上的小墨滴就显示它 */
val INK_SWATCH_PALETTE: List<Pair<String, Color>> = listOf(
    "黑" to Color(0xFF1E1B18),
    "蓝黑" to Color(0xFF1F3A5F),
    "藏青" to Color(0xFF1B2A4A),
    "皇家蓝" to Color(0xFF2C6CB0),
    "天蓝" to Color(0xFF5B9BD5),
    "青" to Color(0xFF2F8A8A),
    "松石" to Color(0xFF3FA7A0),
    "墨绿" to Color(0xFF2F5D46),
    "绿" to Color(0xFF3C8A5E),
    "橄榄" to Color(0xFF7A7A3A),
    "紫" to Color(0xFF6B4E9B),
    "紫罗兰" to Color(0xFF8E6BBF),
    "酒红" to Color(0xFF8C2F39),
    "红" to Color(0xFFB83A2E),
    "橙" to Color(0xFFD9772B),
    "琥珀" to Color(0xFFC2791E),
    "金" to Color(0xFFC79A2B),
    "黄" to Color(0xFFE0B93B),
    "粉" to Color(0xFFD4708F),
    "桃" to Color(0xFFE39A8C),
    "棕" to Color(0xFF7A4A2B),
    "咖啡" to Color(0xFF5A3A28),
    "灰" to Color(0xFF8A8A8A),
    "银" to Color(0xFFB8BCC0)
)

/**
 * 墨水色卡颜色，存在本地偏好里（按墨水 id 记）。
 * 钢笔卡片上的小墨滴，显示它所用墨水在色卡里选定的颜色。
 */
object InkColorStore {
    private const val KEY = "ink_colors"
    private val colors = androidx.compose.runtime.mutableStateMapOf<String, Int>()
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val raw = context.getSharedPreferences(METRIC_PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return
        runCatching {
            val o = org.json.JSONObject(raw)
            o.keys().forEach { k -> colors[k] = o.getInt(k) }
        }
    }

    fun colorOf(inkId: String): Color? = colors[inkId]?.let { Color(it) }

    fun set(context: Context, inkId: String, color: Color?) {
        if (color == null) colors.remove(inkId) else colors[inkId] = color.toArgb()
        val o = org.json.JSONObject()
        colors.forEach { (k, v) -> o.put(k, v) }
        context.getSharedPreferences(METRIC_PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, o.toString()).apply()
    }

    /** 这支笔上的墨水对应收藏里的哪一瓶：先按品牌 + 型号 + 颜色精确对，再按品牌 + 型号对 */
    private fun inkOf(pen: Pen, inks: List<Ink>): Ink? {
        if (pen.inkBrand.isBlank() || pen.inkBrand == InkRules.NO_INK) return null
        val exact = inks.firstOrNull {
            Ink.contentKey(it.brand, it.model, it.color) ==
                Ink.contentKey(pen.inkBrand, pen.inkModel, pen.inkColor)
        }
        return exact ?: inks.firstOrNull {
            it.brand.trim().equals(pen.inkBrand.trim(), true) &&
                it.model.trim().equals(pen.inkModel.trim(), true)
        }
    }

    /** 钢笔卡片墨滴的颜色：优先用墨水色卡里选的颜色，没有再按颜色名推断（返回 null） */
    fun swatchOf(pen: Pen, inks: List<Ink>): Color? = inkOf(pen, inks)?.let { colorOf(it.id) }
}

/** 小墨滴图形：实心带一点高光；filled=false 时只描边（未上墨） */
fun DrawScope.drawInkDrop(color: Color, filled: Boolean = true) {
    val u = { v: Float -> v / 24f * size.minDimension }
    val drop = Path().apply {
        moveTo(u(12f), u(3.2f))
        cubicTo(u(12f), u(3.2f), u(5.2f), u(11f), u(5.2f), u(15.2f))
        cubicTo(u(5.2f), u(19f), u(8.2f), u(21.2f), u(12f), u(21.2f))
        cubicTo(u(15.8f), u(21.2f), u(18.8f), u(19f), u(18.8f), u(15.2f))
        cubicTo(u(18.8f), u(11f), u(12f), u(3.2f), u(12f), u(3.2f))
        close()
    }
    if (filled) {
        drawPath(drop, color)
        drawCircle(lerp(color, Color.White, 0.5f), u(1.7f), Offset(u(9.4f), u(15.2f)))
    } else {
        drawPath(drop, color, style = Stroke(u(1.9f), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** 小墨滴：直接用给定颜色画（墨水列表、选择器里用） */
@Composable
fun InkDrop(color: Color, size: Dp = 14.dp, filled: Boolean = true) {
    Canvas(Modifier.size(size)) { drawInkDrop(color, filled) }
}

/**
 * 墨水情况一行：墨滴 + 墨水名（带颜色）；没上墨时是空心墨滴 + 「未上墨」。
 * 大图标 / 小图标卡片共用。卡片里空间窄，withColorName=false 时只写墨水名（颜色由墨滴表达）。
 * swatchOverride 是色卡里手动选的颜色，优先于按颜色名推断。
 */
@Composable
fun InkStatusLine(
    inkName: String,
    inkColor: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    withColorName: Boolean = true,
    preferColor: Boolean = false,
    swatchOverride: Color? = null
) {
    val hasInk = inkName.isNotBlank() || inkColor.isNotBlank()
    val swatch = swatchOverride ?: if (hasInk) inkSwatchColor(inkColor) else Text3
    val dropSize = if (compact) 11.dp else 13.dp
    val text = when {
        !hasInk -> "未上墨"
        preferColor && inkColor.isNotBlank() -> inkColor
        inkName.isBlank() -> inkColor
        withColorName && inkColor.isNotBlank() -> "$inkName · $inkColor"
        else -> inkName
    }
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Canvas(Modifier.size(dropSize)) { drawInkDrop(swatch, hasInk) }
        Text(
            text,
            fontSize = if (compact) 10.5.sp else 12.sp,
            lineHeight = if (compact) 14.sp else 16.sp,
            color = if (hasInk) Text2 else Text3,
            fontFamily = Fonts.Sans,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 卡片角上的爱心徽标：白瓷圆 + 鎏金细环 + 朱砂心 */
@Composable
fun HeartBadge(badgeSize: Dp = 28.dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(badgeSize)
            .shadow(6.dp, CircleShape, ambientColor = ShadowWarm.copy(alpha = 0.18f), spotColor = ShadowWarm.copy(alpha = 0.28f)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                Brush.radialGradient(
                    listOf(Color.White, Color(0xFFFBF7EF)),
                    center = Offset(center.x, center.y - size.minDimension * 0.2f)
                )
            )
            drawCircle(Gold.copy(alpha = 0.7f), radius = size.minDimension / 2 - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
        }
        FavoriteHeart(filled = true, size = badgeSize * 0.62f)
    }
}

// ============================ 通用小部件 ============================

@Composable
fun SheetHandle() {
    Box(Modifier.fillMaxWidth().padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .width(42.dp)
                .height(4.dp)
                .background(
                    Brush.horizontalGradient(listOf(Gold.copy(alpha = 0.25f), Gold.copy(alpha = 0.7f), Gold.copy(alpha = 0.25f))),
                    RoundedCornerShape(999.dp)
                )
        )
    }
}

@Composable
fun BoxScope.ToastBar(message: String) {
    Box(
        Modifier.align(Alignment.BottomCenter)
            .padding(start = 24.dp, end = 24.dp, bottom = 108.dp)
            .shadow(16.dp, RoundedCornerShape(999.dp), ambientColor = Color.Black, spotColor = Color.Black.copy(alpha = 0.35f))
            .clip(RoundedCornerShape(999.dp))
            .background(Brush.verticalGradient(listOf(Color(0xF22A2623), Color(0xF21B1917))))
            .border(1.dp, Gold.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
            .padding(horizontal = 20.dp, vertical = 11.dp)
    ) {
        Text(message, color = Color(0xFFF7F2E8), fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = Fonts.Sans)
    }
}

@Composable
fun FormSection(title: String) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 朱砂小印：竖向短印泥块 + 宋体标题 + 鎏金细线
        Box(Modifier.width(3.dp).height(15.dp).clip(RoundedCornerShape(2.dp)).background(Brand))
        Text(title, style = Type.Section)
        Box(
            Modifier
                .weight(1f)
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(listOf(Gold.copy(alpha = 0.5f), Color.Transparent))
                )
        )
    }
}

@Composable
fun FieldLabel(text: String) {
    Text(
        text,
        fontSize = 11.5.sp,
        color = Text2,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.6.sp,
        modifier = Modifier.padding(bottom = 7.dp, top = 11.dp, start = 1.dp)
    )
}

/** 输入框：获得焦点时边框过渡到鎏金，底色提亮到纯白 */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minHeight: Int = 46,
    keyboardType: KeyboardType = KeyboardType.Text,
    onClick: (() -> Unit)? = null,
    trailing: String? = null,
    suffix: String? = null
) {
    val clickAction = onClick
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val borderColor by animateColorAsStateSafe(if (focused) Gold else Line, "fieldBorder")
    val bgColor by animateColorAsStateSafe(if (focused) CardHi else Surface2, "fieldBg")
    val clickableModifier: Modifier
    val pressModifier: Modifier
    if (clickAction != null) {
        val press by interaction.collectIsPressedAsState()
        val scale by animateFloatAsState(if (press) 0.985f else 1f, Motion.springSnappy(), label = "fieldPress")
        clickableModifier = Modifier.clickable(interactionSource = interaction, indication = null) { clickAction() }
        pressModifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
    } else {
        clickableModifier = Modifier
        pressModifier = Modifier
    }
    Box(
        modifier.fillMaxWidth().then(pressModifier).heightIn(min = minHeight.dp)
            .clip(Shape.Field)
            .background(bgColor)
            .border(1.dp, borderColor, Shape.Field)
            .then(clickableModifier)
            .padding(
                start = 13.dp,
                end = when {
                    trailing != null -> 30.dp
                    suffix != null -> 46.dp
                    else -> 13.dp
                },
                top = 11.dp,
                bottom = 11.dp
            )
    ) {
        if (clickAction != null) {
            Text(
                value.ifEmpty { placeholder },
                fontSize = 14.5.sp,
                color = if (value.isEmpty()) Text3 else InkText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            if (value.isEmpty() && placeholder.isNotEmpty()) {
                Text(placeholder, fontSize = 14.5.sp, color = Text3, maxLines = if (singleLine) 1 else 3, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                textStyle = TextStyle(fontSize = 14.5.sp, color = InkText, fontFamily = Fonts.Sans, lineHeight = 20.sp),
                cursorBrush = SolidColor(Brand),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                interactionSource = if (clickAction == null) interaction else null,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (trailing != null) {
            Text(trailing, fontSize = 11.sp, color = Text3, modifier = Modifier.align(Alignment.CenterEnd))
        }
        if (suffix != null) {
            Text(suffix, fontSize = 14.sp, color = Text2, modifier = Modifier.align(Alignment.CenterEnd))
        }
    }
}

/**
 * 面板底部按钮。
 * primary=true 时走朱砂渐变 + 外发光；否则用浅色面 + 细描边。
 */
@Composable
fun SheetButton(
    text: String,
    background: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    height: Int = 48,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .height(height.dp)
            .pressScale(interaction, if (primary) 0.965f else 0.975f)
            .then(
                if (primary) Modifier.shadow(
                    12.dp,
                    shape,
                    ambientColor = Brand.copy(alpha = 0.35f),
                    spotColor = Brand.copy(alpha = 0.5f)
                ) else Modifier.shadow(
                    4.dp,
                    shape,
                    ambientColor = ShadowWarm.copy(alpha = 0.10f),
                    spotColor = ShadowWarm.copy(alpha = 0.16f)
                )
            )
            .clip(shape)
            .background(
                if (primary) Brush.verticalGradient(PrimaryGradient)
                else Brush.verticalGradient(listOf(CardBg, background))
            )
            .border(
                1.dp,
                if (primary) Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.4f), Color.Transparent))
                else Brush.linearGradient(listOf(Gold.copy(alpha = 0.35f), Line, Color.Transparent)),
                shape
            )
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (primary) Color.White else contentColor,
            fontFamily = Fonts.Sans,
            letterSpacing = 1.sp
        )
    }
}

/** 描边小胶囊按钮 */
@Composable
fun OutlineChip(text: String, onClick: () -> Unit) {
    val shape = Shape.Chip
    val interaction = remember { MutableInteractionSource() }
    val press by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (press) 0.94f else 1f, Motion.springSnappy(), label = "chipPress")
    Text(
        text,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = Gold,
        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(if (press) GoldSoft else CardBg)
            .border(1.dp, GoldLine, shape)
            .clickable(interactionSource = interaction, indication = null) { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

@Composable
fun CloseCircle(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.size(34.dp).pressScale(interaction, 0.9f).glassSurface(CircleShape, goldEdge = 0.3f)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "关闭" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(13.dp)) { drawGlyph(Glyph.CLOSE, Text2) }
    }
}

// ===== 通用小工具 =====

@Composable
fun animateColorAsStateSafe(target: Color, label: String): androidx.compose.runtime.State<Color> =
    androidx.compose.animation.animateColorAsState(targetValue = target, animationSpec = tween(Motion.NORMAL, easing = Motion.Standard), label = label)

fun hasNotificationPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
}

fun isIgnoringBattery(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return c as? Activity
}

fun openBatterySettings(context: Context) {
    val request = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
    if (runCatching { context.startActivity(request) }.isSuccess) return
    runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
}
