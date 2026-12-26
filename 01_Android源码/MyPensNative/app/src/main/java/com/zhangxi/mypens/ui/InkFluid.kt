package com.zhangxi.mypens.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.random.Random

// ============================================================
//  墨入水中 —— 从参考页（Stable Fluids + 染料浓度场）移植
//  低分辨率网格计算，渲染成带透明通道的位图后由 Compose 放大，
//  得到柔和的水墨晕染边缘；作为整页动态背景铺在宣纸底色之上。
// ============================================================

/**
 * 稳定流体模拟：u/v 速度场 + d 墨浓度场，半拉格朗日平流、
 * 高斯-赛德尔压力投影，逻辑与参考 HTML 中的实现逐项对应。
 */
class InkFluidSim(private val nx: Int, private val ny: Int) {

    private val stride = nx + 2
    private val total = stride * (ny + 2)

    private val u = FloatArray(total)
    private val v = FloatArray(total)
    private val u0 = FloatArray(total)
    private val v0 = FloatArray(total)
    private val d = FloatArray(total)
    private val d0 = FloatArray(total)
    private val p = FloatArray(total)
    private val div = FloatArray(total)

    private val iterations = 8
    private val velDamp = 0.990f
    private val dyeFade = 0.9993f
    private val dyeDiff = 0.00002f
    private val dyeGain = 0.045f

    private fun ix(i: Int, j: Int): Int = i + stride * j

    /** b=0 浓度/压力（复制边界）；b=1 水平速度（左右反向）；b=2 垂直速度（上下反向） */
    private fun setBnd(b: Int, x: FloatArray) {
        for (i in 1..nx) {
            x[ix(i, 0)] = if (b == 2) -x[ix(i, 1)] else x[ix(i, 1)]
            x[ix(i, ny + 1)] = if (b == 2) -x[ix(i, ny)] else x[ix(i, ny)]
        }
        for (j in 1..ny) {
            x[ix(0, j)] = if (b == 1) -x[ix(1, j)] else x[ix(1, j)]
            x[ix(nx + 1, j)] = if (b == 1) -x[ix(nx, j)] else x[ix(nx, j)]
        }
        x[ix(0, 0)] = 0.5f * (x[ix(1, 0)] + x[ix(0, 1)])
        x[ix(nx + 1, 0)] = 0.5f * (x[ix(nx, 0)] + x[ix(nx + 1, 1)])
        x[ix(0, ny + 1)] = 0.5f * (x[ix(1, ny + 1)] + x[ix(0, ny)])
        x[ix(nx + 1, ny + 1)] = 0.5f * (x[ix(nx, ny + 1)] + x[ix(nx + 1, ny)])
    }

    /** 高斯-赛德尔迭代：out[q] = (rhs[q] + a·四邻均值) / c */
    private fun linSolve(out: FloatArray, rhs: FloatArray, a: Float, c: Float, b: Int) {
        repeat(iterations) {
            for (j in 1..ny) {
                val row = j * stride
                for (i in 1..nx) {
                    val q = row + i
                    out[q] = (rhs[q] + a * (
                        out[q - 1] + out[q + 1] +
                            out[q - stride] + out[q + stride]
                        )) / c
                }
            }
            setBnd(b, out)
        }
    }

    private fun diffuse(out: FloatArray, input: FloatArray, diff: Float, dt: Float, b: Int) {
        val a = dt * diff * nx * nx
        System.arraycopy(input, 0, out, 0, total)
        linSolve(out, input, a, 1f + 4f * a, b)
    }

    /** 投影：令速度场无散（质量守恒），产生水体涡旋 */
    private fun project(velX: FloatArray, velY: FloatArray, pressure: FloatArray, divergence: FloatArray) {
        val h = 1f / nx
        for (j in 1..ny) {
            val row = j * stride
            for (i in 1..nx) {
                val q = row + i
                divergence[q] = -0.5f * h * (
                    (velX[q + 1] - velX[q - 1]) +
                        (velY[q + stride] - velY[q - stride])
                    )
                pressure[q] = 0f
            }
        }
        setBnd(0, divergence)
        setBnd(0, pressure)
        linSolve(pressure, divergence, 1f, 4f, 0)
        for (j in 1..ny) {
            val row = j * stride
            for (i in 1..nx) {
                val q = row + i
                velX[q] -= 0.5f * (pressure[q + 1] - pressure[q - 1]) / h
                velY[q] -= 0.5f * (pressure[q + stride] - pressure[q - stride]) / h
            }
        }
        setBnd(1, velX)
        setBnd(2, velY)
    }

    /** 半拉格朗日平流：沿速度场回溯采样 */
    private fun advect(out: FloatArray, input: FloatArray, velX: FloatArray, velY: FloatArray, dt: Float, b: Int) {
        val dt0 = dt * nx
        for (j in 1..ny) {
            val row = j * stride
            for (i in 1..nx) {
                val q = row + i
                var x = i - dt0 * velX[q]
                var y = j - dt0 * velY[q]
                if (x < 0.5f) x = 0.5f
                if (x > nx + 0.5f) x = nx + 0.5f
                if (y < 0.5f) y = 0.5f
                if (y > ny + 0.5f) y = ny + 0.5f
                val i0 = x.toInt()
                val i1 = i0 + 1
                val j0 = y.toInt()
                val j1 = j0 + 1
                val s1 = x - i0
                val s0 = 1f - s1
                val t1 = y - j0
                val t0 = 1f - t1
                out[q] =
                    s0 * (t0 * input[i0 + j0 * stride] + t1 * input[i0 + j1 * stride]) +
                        s1 * (t0 * input[i1 + j0 * stride] + t1 * input[i1 + j1 * stride])
            }
        }
        setBnd(b, out)
    }

    private fun velocityStep(dt: Float) {
        // 水的粘性极低，跳过速度扩散，直接投影 -> 平流 -> 再投影
        project(u, v, u0, v0)
        advect(u0, u, u, v, dt, 1)
        advect(v0, v, u, v, dt, 2)
        swapU()
        project(u, v, u0, v0)
    }

    private fun swapU() {
        System.arraycopy(u0, 0, u, 0, total)
        System.arraycopy(v0, 0, v, 0, total)
    }

    private fun densityStep(dt: Float) {
        if (dyeDiff > 0f) {
            diffuse(d0, d, dyeDiff, dt, 0)
            System.arraycopy(d0, 0, d, 0, total)
        }
        advect(d0, d, u, v, dt, 0)
        System.arraycopy(d0, 0, d, 0, total)
    }

    private fun decay() {
        for (q in 0 until total) {
            u[q] *= velDamp
            v[q] *= velDamp
            d[q] *= dyeFade
        }
    }

    fun step(dt: Float) {
        val h = dt.coerceAtMost(1f / 30f)
        velocityStep(h)
        densityStep(h)
        decay()
        updateJets(h)
    }

    // ---------------- 注入：墨色、速度、扰动 ----------------

    private inline fun forEachInRadius(gx: Float, gy: Float, radius: Float, cb: (Int, Float) -> Unit) {
        val x0 = maxOf(1, kotlin.math.floor(gx - radius).toInt())
        val x1 = minOf(nx, kotlin.math.ceil(gx + radius).toInt())
        val y0 = maxOf(1, kotlin.math.floor(gy - radius).toInt())
        val y1 = minOf(ny, kotlin.math.ceil(gy + radius).toInt())
        val r2 = radius * radius
        for (y in y0..y1) {
            val row = y * stride
            for (x in x0..x1) {
                val dx = x - gx
                val dy = y - gy
                val d2 = dx * dx + dy * dy
                if (d2 <= r2) {
                    val falloff = 1f - d2 / r2
                    cb(row + x, falloff)
                }
            }
        }
    }

    private fun addDye(gx: Float, gy: Float, radius: Float, amount: Float) {
        forEachInRadius(gx, gy, radius) { q, w -> d[q] += amount * (0.35f + 0.65f * w) }
    }

    private fun blendVelocity(gx: Float, gy: Float, radius: Float, tx: Float, ty: Float, mix: Float) {
        forEachInRadius(gx, gy, radius) { q, w ->
            val k = mix * w
            u[q] += (tx - u[q]) * k
            v[q] += (ty - v[q]) * k
        }
    }

    private fun addTurbulence(gx: Float, gy: Float, radius: Float, amount: Float) {
        forEachInRadius(gx, gy, radius) { q, w ->
            u[q] += (Random.nextFloat() * 2f - 1f) * amount * w
            v[q] += (Random.nextFloat() * 2f - 1f) * amount * 0.6f * w
        }
    }

    // 手指滑动的上一个注入点（网格坐标），用于在两次触摸采样之间补点，
    // 快速滑动时墨痕也是连续的一条线
    private var lastTouchX = -1f
    private var lastTouchY = -1f
    private val touchBuf = ArrayList<InkTouchState.Sample>()

    /** 消费主线程采集到的触摸采样：指尖落墨，并把墨沿滑动方向推出去 */
    fun applyTouch(state: InkTouchState) {
        touchBuf.clear()
        state.drainInto(touchBuf)
        for (s in touchBuf) {
            val gx = s.x * nx
            val gy = s.y * ny
            if (s.down) {
                // 按下：一小团淡墨 + 轻微扰动（普通点击也不会留下浓重墨点）
                addDye(gx, gy, 2.6f, 120f)
                addTurbulence(gx, gy, 3.6f, 0.035f)
                lastTouchX = gx
                lastTouchY = gy
                continue
            }

            // 与上一采样点之间按约 1.5 格步长补点，快速滑动时墨痕也是连续线
            val px = if (lastTouchX >= 0f) lastTouchX else gx
            val py = if (lastTouchY >= 0f) lastTouchY else gy
            val dist = hypot(gx - px, gy - py)
            val steps = ceil(dist / 1.5f).toInt().coerceIn(1, 24)
            for (k in 1..steps) {
                val t = k.toFloat() / steps
                addDye(px + (gx - px) * t, py + (gy - py) * t, 2.0f, 12f)
            }
            lastTouchX = gx
            lastTouchY = gy

            // 方向与滑动一致：把局部速度平滑拉向指尖速度（混合而非累加，
            // 一帧内多个采样也不会把速度叠爆），墨丝顺手指方向拖出
            if (abs(s.vx) > 0.02f || abs(s.vy) > 0.02f) {
                blendVelocity(gx, gy, 3.2f, s.vx * 1.9f, s.vy * 1.9f, 0.45f)
            }
        }
    }

    fun endTouch() {
        lastTouchX = -1f
        lastTouchY = -1f
    }

    private class Jet(var gx: Float, var gy: Float, var power: Float, var life: Float)

    private val jets = ArrayList<Jet>()

    /** 一滴墨：小而浓的墨核 + 一小段连续墨柱，随后自行下沉翻卷 */
    fun drop(fx: Float, fy: Float, power: Float) {
        val gx = fx * nx
        val gy = fy * ny
        addDye(gx, gy, 2.4f + 1.8f * power, 180f + 120f * power)
        addTurbulence(gx, gy, 5.5f + 2.5f * power, 0.07f + 0.05f * power)
        synchronized(jets) { jets.add(Jet(gx, gy, power, 0.45f + 0.18f * power)) }
    }

    private fun updateJets(dt: Float) {
        synchronized(jets) {
            var k = jets.size - 1
            while (k >= 0) {
                val jet = jets[k]
                jet.life -= dt
                if (jet.life <= 0f) {
                    jets.removeAt(k)
                    k--
                    continue
                }
                val tail = minOf(1f, jet.life / 0.15f)
                val power = jet.power * (0.5f + 0.5f * tail)
                addDye(jet.gx, jet.gy, 2.1f + 1.5f * jet.power, 460f * power * dt)
                blendVelocity(jet.gx, jet.gy, 3f + 2f * jet.power, 0f, 0.20f + 0.10f * jet.power, 0.28f)
                k--
            }
        }
    }

    fun clear() {
        u.fill(0f); v.fill(0f); u0.fill(0f); v0.fill(0f)
        d.fill(0f); d0.fill(0f); p.fill(0f); div.fill(0f)
        synchronized(jets) { jets.clear() }
    }

    /** 浓度 -> 主题墨色的透明像素（指数收敛：淡墨柔和、浓墨沉实） */
    fun render(pixels: IntArray, color: Color, maxAlpha: Float) {
        val r = (color.red * 255f + 0.5f).toInt().coerceIn(0, 255)
        val g = (color.green * 255f + 0.5f).toInt().coerceIn(0, 255)
        val b = (color.blue * 255f + 0.5f).toInt().coerceIn(0, 255)
        var idx = 0
        for (j in 1..ny) {
            val row = j * stride
            for (i in 1..nx) {
                val density = d[row + i]
                var ink = 1f - exp(-maxOf(0f, density) * dyeGain)
                if (ink > 1f) ink = 1f
                val a = (ink * maxAlpha * 255f + 0.5f).toInt().coerceIn(0, 255)
                pixels[idx++] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
    }
}

/**
 * 手指轨迹的跨线程通道：UI 线程在 PointerEventPass.Initial 里采集
 * （只监听、不消费，列表滚动/点击完全不受影响），流体线程每帧取走。
 * 坐标是相对整页的归一化值，速度单位是「屏宽/屏高 每秒」，
 * 与参考网页里指针注入的量纲保持一致。
 */
class InkTouchState {
    class Sample(
        val x: Float,
        val y: Float,
        val vx: Float,
        val vy: Float,
        val down: Boolean
    )

    private val queue = ArrayDeque<Sample>()

    fun offer(sample: Sample) {
        synchronized(queue) {
            // 极端积压时丢最旧的，避免流体线程卡顿后队列无限增长
            while (queue.size >= 96) queue.removeFirst()
            queue.addLast(sample)
        }
    }

    fun drainInto(out: MutableList<Sample>) {
        synchronized(queue) {
            while (queue.isNotEmpty()) out.add(queue.removeFirst())
        }
    }
}

/** 在父级根布局上挂一道「只旁听」的触摸监听，把滑动轨迹送给墨水模拟 */
fun Modifier.inkTouchObserver(state: InkTouchState): Modifier = this.pointerInput(Unit) {
    awaitPointerEventScope {
        var lastX = 0f
        var lastY = 0f
        var lastT = 0L
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull() ?: continue
            if (HomeFx.mode != HomeFx.INK) continue
            val w = size.width.toFloat().coerceAtLeast(1f)
            val h = size.height.toFloat().coerceAtLeast(1f)
            val pos = change.position

            when {
                change.changedToDownIgnoreConsumed() -> {
                    lastX = pos.x
                    lastY = pos.y
                    lastT = change.uptimeMillis
                    state.offer(InkTouchState.Sample(pos.x / w, pos.y / h, 0f, 0f, true))
                }

                change.pressed -> {
                    val dt = ((change.uptimeMillis - lastT).coerceAtLeast(1L)) / 1000f
                    // 量纲：归一化位移 / 秒；限制极值，避免偶发采样间隔造成速度爆炸
                    val vx = ((pos.x - lastX) / w / dt).coerceIn(-4f, 4f)
                    val vy = ((pos.y - lastY) / h / dt).coerceIn(-4f, 4f)
                    state.offer(InkTouchState.Sample(pos.x / w, pos.y / h, vx, vy, false))
                    lastX = pos.x
                    lastY = pos.y
                    lastT = change.uptimeMillis
                }

                change.changedToUpIgnoreConsumed() -> {
                    state.offer(InkTouchState.Sample(pos.x / w, pos.y / h, 0f, 0f, false))
                }
            }
        }
    }
}

/**
 * 整页「墨染流体」背景：后台线程按 30fps 推进模拟并生成位图，
 * Canvas 只负责把低分辨率位图双线性放大铺满，开销很小。
 */
@Composable
fun InkFluidBackground(
    modifier: Modifier = Modifier,
    touch: InkTouchState = remember { InkTouchState() }
) {
    var layerSize by remember { mutableStateOf(IntSize.Zero) }
    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged { layerSize = it }
    ) {
        if (layerSize.width > 0 && layerSize.height > 0) {
            FluidLayer(layerSize, touch)
        }
    }
}

@Composable
private fun FluidLayer(size: IntSize, touch: InkTouchState) {
    // 约 10 物理像素一个模拟格，丝缕更细；和参考页手机上的网格密度接近
    val nx = (size.width / 10f).toInt().coerceIn(84, 160)
    val ny = (nx * size.height.toFloat() / size.width).toInt().coerceAtLeast(48)

    val sim = remember(nx, ny) { InkFluidSim(nx, ny) }
    val pixels = remember(nx, ny) { IntArray(nx * ny) }
    val bitmap = remember(nx, ny) { Bitmap.createBitmap(nx, ny, Bitmap.Config.ARGB_8888) }
    val frameState = remember { mutableIntStateOf(0) }

    // 墨色随主题：浅色主题以沉墨为主、只透一点主题主色；深色主题用提亮的暖主色
    val dark = ThemeStore.palette.dark
    val inkColor = if (dark) {
        lerp(Brand, Color(0xFFF2E9D8), 0.35f)
    } else {
        lerp(InkText, Brand, 0.25f)
    }
    val colorState = rememberUpdatedState(inkColor)
    val alphaState = rememberUpdatedState(if (dark) 0.66f else 0.62f)

    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(sim, lifecycleOwner) {
        var alive = true
        var paused = false
        val observer = LifecycleEventObserver { _, event ->
            paused = event != Lifecycle.Event.ON_RESUME
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        val thread = Thread {
            var last = System.nanoTime()
            var lastClearSignal = HomeFx.clearSignal

            while (alive) {
                val now = System.nanoTime()
                var dt = (now - last) / 1_000_000_000f
                last = now
                if (dt > 1 / 30f) dt = 1 / 30f

                if (!paused) {
                    // 「清空墨痕」
                    if (HomeFx.clearSignal != lastClearSignal) {
                        lastClearSignal = HomeFx.clearSignal
                        sim.clear()
                        sim.endTouch()
                    }

                    // 墨迹只来自手指滑动：指尖落墨并沿滑动方向推墨
                    sim.applyTouch(touch)

                    sim.step(dt)
                    sim.render(pixels, colorState.value, alphaState.value)
                    bitmap.setPixels(pixels, 0, nx, 0, 0, nx, ny)
                    frameState.intValue++
                }

                try {
                    Thread.sleep(33L)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }.apply {
            name = "ink-fluid"
            isDaemon = true
            start()
        }

        onDispose {
            alive = false
            lifecycleOwner.lifecycle.removeObserver(observer)
            thread.interrupt()
        }
    }

    Canvas(Modifier.fillMaxSize()) {
        // 订阅帧号：后台线程每生成一帧就重绘
        val tick = frameState.intValue
        if (tick >= 0) {
            drawImage(
                image = bitmap.asImageBitmap(),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width, size.height),
                filterQuality = FilterQuality.Low
            )
        }
    }
}
