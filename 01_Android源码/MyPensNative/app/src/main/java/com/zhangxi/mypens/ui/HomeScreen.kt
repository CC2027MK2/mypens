package com.zhangxi.mypens.ui

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zhangxi.mypens.data.Ink
import com.zhangxi.mypens.data.Pen
import com.zhangxi.mypens.data.PenStats
import com.zhangxi.mypens.data.daysSince
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

// ============================ 首页 ============================

/** 页面打开后的入场时间戳：只有打开后短时间内的新条目做错峰入场，之后滚动出来的卡片直接显示，不再重播动画 */
private object EnterClock {
    var startedAt = 0L
    fun reset() { startedAt = System.nanoTime() }
    fun fresh(): Boolean = System.nanoTime() - startedAt < 280_000_000L
}

/** 列表入场错峰动画：首屏条目依次淡入、上滑并微微放大（最多 11 档）；滚动途中新出现的条目直接显示 */
@Composable
internal fun Modifier.staggerEnter(order: Int): Modifier {
    if (!remember { EnterClock.fresh() }) return this
    val shown = remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val slot = order.coerceIn(0, 11)
        if (slot > 0) delay((slot * Motion.STAGGER_MS).toLong())
        shown.value = true
    }
    val alpha by animateFloatAsState(if (shown.value) 1f else 0f, tween(320, easing = Motion.Decelerate), label = "enterAlpha")
    val ty by animateFloatAsState(if (shown.value) 0f else 26f, spring(dampingRatio = 0.86f, stiffness = 320f), label = "enterY")
    val sc by animateFloatAsState(if (shown.value) 1f else 0.94f, spring(dampingRatio = 0.9f, stiffness = 300f), label = "enterScale")
    return this.graphicsLayer {
        this.alpha = alpha
        translationY = ty.dp.toPx()
        scaleX = sc
        scaleY = sc
    }
}

/**
 * 素宣底：宣纸暖白渐变 + 极淡的墨晕/金晕/朱砂晕 + 纸纤维 + 同心金环 + 暖色暗角。
 * 全部静态绘制并缓存，滚动时零开销。
 */
@Composable
private fun InkBackdrop(modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxSize().drawWithCache {
            val w = size.width
            val h = size.height
            val dark = ThemeStore.palette.dark
            // 纸纤维、暗角、墨晕都从当前主题的纸色 / 墨色 / 主色里取，换主题时整张底跟着变
            val fiber = lerp(Paper, InkText, 0.35f)
            val rnd = java.util.Random(20261219L)
            val fibers = List(170) {
                val x = rnd.nextFloat() * w
                val y = rnd.nextFloat() * h
                val len = (rnd.nextFloat() * 26f + 8f) * density
                val ang = rnd.nextFloat() * 6.2832f
                val a = 0.03f + rnd.nextFloat() * 0.05f
                floatArrayOf(x, y, x + cos(ang) * len, y + sin(ang) * len, a)
            }
            val dust = List(40) {
                val x = rnd.nextFloat() * w
                val y = rnd.nextFloat() * h
                floatArrayOf(x, y, (rnd.nextFloat() * 1.3f + 0.5f) * density, 0.10f + rnd.nextFloat() * 0.25f)
            }
            val base = Brush.verticalGradient(
                if (dark) listOf(Paper, Paper, PaperDeep)
                else listOf(lerp(Paper, Color.White, 0.45f), Paper, PaperDeep),
                endY = h
            )
            val goldGlow = Brush.radialGradient(
                listOf(Gold.copy(alpha = 0.13f), Gold.copy(alpha = 0.04f), Color.Transparent),
                center = Offset(w * 0.95f, h * 0.02f),
                radius = w * 0.95f
            )
            val brandGlow = Brush.radialGradient(
                listOf(Brand.copy(alpha = 0.07f), Color.Transparent),
                center = Offset(w * 0.0f, h * 0.60f),
                radius = w * 0.85f
            )
            val inkGlow = Brush.radialGradient(
                listOf(lerp(Brand, InkText, 0.5f).copy(alpha = 0.07f), Color.Transparent),
                center = Offset(w * 0.55f, h * 0.32f),
                radius = w * 1.05f
            )
            val vignette = Brush.radialGradient(
                listOf(
                    Color.Transparent,
                    Color.Transparent,
                    if (dark) Color.Black.copy(alpha = 0.30f) else lerp(Paper, InkText, 0.55f).copy(alpha = 0.16f)
                ),
                center = Offset(w * 0.5f, h * 0.45f),
                radius = max(w, h) * 0.80f
            )
            val thin = 1.dp.toPx()
            val lowerRing = Offset(w * 0.06f, h * 0.94f)
            onDrawBehind {
                drawRect(base)
                drawRect(inkGlow)
                drawRect(goldGlow)
                drawRect(brandGlow)
                fibers.forEach { f ->
                    drawLine(fiber.copy(alpha = f[4]), Offset(f[0], f[1]), Offset(f[2], f[3]), 1f * density, StrokeCap.Round)
                }
                dust.forEach { d ->
                    drawCircle(Gold.copy(alpha = d[3] * 0.45f), radius = d[2], center = Offset(d[0], d[1]))
                }
                // 右下角保留两圈静态细环做呼应；右上角的大水波纹改由 BigRipple 实时绘制
                drawCircle(Gold.copy(alpha = 0.14f), radius = 120.dp.toPx(), center = lowerRing, style = Stroke(thin))
                drawCircle(InkText.copy(alpha = 0.05f), radius = 176.dp.toPx(), center = lowerRing, style = Stroke(thin))
                drawRect(vignette)
            }
        }
    )
}

/**
 * 右上角（搜索按钮下方）的大水波纹：一滴水落下，砸出一圈圈向外扩散、逐渐淡出的涟漪。
 * 单独一个小画布实时重绘，不影响整屏性能。
 */
@Composable
private fun BigRipple(modifier: Modifier = Modifier) {
    val phase by rememberInfiniteTransition(label = "bigRipple").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4400, easing = LinearEasing), RepeatMode.Restart),
        label = "bigRipplePhase"
    )
    Canvas(modifier) {
        val cx = size.width * 0.90f
        val cy = 62.dp.toPx()
        val maxR = 236.dp.toPx()
        val ring = 1.3.dp.toPx()
        val hit = 0.13f
        // 下落的水滴：加速落到水面
        if (phase < hit) {
            val t = phase / hit
            val start = -36.dp.toPx()
            val y = start + (cy - start) * t * t
            drawOval(
                InkText.copy(alpha = 0.42f),
                topLeft = Offset(cx - 2.2.dp.toPx(), y - 4.5.dp.toPx()),
                size = Size(4.4.dp.toPx(), 9.dp.toPx())
            )
        }
        // 涟漪：三圈依次扩散，越大越淡
        repeat(3) { k ->
            val delay = hit + k * 0.17f
            if (phase >= delay) {
                val p = ((phase - delay) / (1f - delay)).coerceIn(0f, 1f)
                if (p < 1f) {
                    val eased = 1f - (1f - p) * (1f - p)
                    drawCircle(
                        InkText.copy(alpha = (1f - p) * 0.20f),
                        radius = maxR * eased,
                        center = Offset(cx, cy),
                        style = Stroke(ring)
                    )
                }
            }
        }
    }
}

@Composable
fun HomeScreen(
    pens: List<Pen>,
    inks: List<Ink>,
    collection: List<Pen>,
    filterKey: String,
    onFilterChange: (String) -> Unit,
    query: String,
    searchOpen: Boolean,
    keyboardVisible: Boolean,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSortChange: (String) -> Unit,
    onSortReverse: (Boolean) -> Unit,
    sortMode: String,
    sortReversed: Boolean,
    photoOf: (String) -> File,
    onAdd: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onInks: () -> Unit,
    onNibs: () -> Unit,
    onStats: () -> Unit,
    onSettings: () -> Unit
) {
    val shown = remember(collection, query, sortMode, sortReversed) { sortAndFilter(collection, query, sortMode, sortReversed) }
    remember { EnterClock.reset() }
    val groups = remember(shown, sortMode) { buildGroups(shown, sortMode) }
    val stats = remember(pens, inks) { PenStats.of(pens, inks) }
    val inUseCount = remember(pens) { pens.count { it.status == "使用中" } }
    val tokens = remember(query) { query.trim().lowercase(Locale.CHINA).split(Regex("\\s+")).filter { it.isNotBlank() } }
    val listState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    // 左侧快速索引：分组排序时，每个分组对应一个短标签和它在网格中的起始条目下标
    val indexEntries = remember(groups, sortMode) {
        if (sortMode !in GROUPED_SORTS || groups.size < 2) {
            emptyList()
        } else {
            var itemIndex = 0
            groups.map { g ->
                val entry = IndexEntry(indexLabel(sortMode, g.title), g.title, g.pens.size, itemIndex)
                itemIndex += 1 + g.pens.size
                entry
            }
        }
    }
    val currentGroupIndex by remember(indexEntries) {
        derivedStateOf {
            if (indexEntries.isEmpty()) 0
            else indexEntries.indexOfLast { it.itemIndex <= listState.firstVisibleItemIndex }.coerceAtLeast(0)
        }
    }
    // 滚动后头部收缩，为列表让出空间
    val collapsed by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 60 }
    }
    val headerPadV by animateDpAsState(
        targetValue = if (collapsed && !searchOpen) 10.dp else 18.dp,
        animationSpec = tween(Motion.NORMAL, easing = Motion.Standard),
        label = "headerPad"
    )

    var lastQuery by remember { mutableStateOf(query) }
    var lastSort by remember { mutableStateOf(sortMode) }
    var lastReversed by remember { mutableStateOf(sortReversed) }
    var lastFilter by remember { mutableStateOf(filterKey) }
    val context = LocalContext.current
    val uiPrefs = remember { context.getSharedPreferences(METRIC_PREFS, Context.MODE_PRIVATE) }
    var viewKey by rememberSaveable {
        mutableStateOf(uiPrefs.getString("home_view", HomeView.LARGE_ICON.key) ?: HomeView.LARGE_ICON.key)
    }
    var cardScale by rememberSaveable { mutableStateOf(uiPrefs.getFloat("card_scale", 1f)) }
    val view = HomeView.of(viewKey)
    val saveView: (HomeView) -> Unit = {
        viewKey = it.key
        uiPrefs.edit().putString("home_view", it.key).apply()
    }
    val saveScale: (Float) -> Unit = {
        val v = (Math.round(it / CARD_SCALE_STEP) * CARD_SCALE_STEP).coerceIn(CARD_SCALE_MIN, CARD_SCALE_MAX)
        cardScale = v
        uiPrefs.edit().putFloat("card_scale", v).apply()
    }

    // 顶部指标：用户自定义，存在 ui 偏好里
    var metricsRaw by rememberSaveable {
        mutableStateOf(uiPrefs.getString(KEY_METRICS, null) ?: DEFAULT_HOME_METRICS.joinToString(","))
    }
    val metrics = remember(metricsRaw) { parseHomeMetrics(metricsRaw) }
    var metricsOpen by remember { mutableStateOf(false) }
    val saveMetrics: (List<HomeMetric>) -> Unit = { list ->
        val raw = list.joinToString(",") { it.key }
        metricsRaw = raw
        uiPrefs.edit().putString(KEY_METRICS, raw).apply()
    }

    var focusSearch by remember { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }
    var viewOpen by remember { mutableStateOf(false) }
    val cycleSort by rememberUpdatedState<(Int) -> Unit> { step ->
        val index = SORT_ITEMS.indexOfFirst { it.first == sortMode }.coerceAtLeast(0)
        val next = (index + step + SORT_ITEMS.size) % SORT_ITEMS.size
        onSortChange(SORT_ITEMS[next].first)
    }

    LaunchedEffect(query, sortMode, sortReversed, filterKey) {
        if (query != lastQuery || sortMode != lastSort || sortReversed != lastReversed || filterKey != lastFilter) {
            lastQuery = query
            lastSort = sortMode
            lastReversed = sortReversed
            lastFilter = filterKey
            listState.scrollToItem(0)
        }
    }

    // 切换列数后原滚动位置会错位，回到顶部更自然
    var lastView by remember { mutableStateOf(view) }
    LaunchedEffect(view) {
        if (view != lastView) {
            lastView = view
            listState.scrollToItem(0)
        }
    }

    // 手指滑动页面时驱动墨水的轨迹通道（只旁听触摸，不影响列表滚动）
    val inkTouch = remember { InkTouchState() }

    Box(
        Modifier
            .fillMaxSize()
            .inkTouchObserver(inkTouch)
    ) {
        InkBackdrop()
        // 整页实时背景：墨染流体（Stable Fluids）/ 右上角水滴涟漪
        if (HomeFx.mode == HomeFx.INK) {
            InkFluidBackground(Modifier.fillMaxSize(), inkTouch)
        } else {
            BigRipple(Modifier.fillMaxWidth().height(300.dp))
        }
        Column(Modifier.fillMaxSize()) {
            // ── 头部：朱砂印 + 宋体标题 + 搜索 ──
            Box(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = headerPadV, bottom = 12.dp)) {
                    AnimatedContent(
                        targetState = searchOpen,
                        transitionSpec = {
                            (fadeIn(tween(220)) + slideInVertically(tween(260)) { -it / 4 })
                                .togetherWith(fadeOut(tween(140)) + slideOutVertically(tween(180)) { -it / 4 })
                        },
                        label = "headerMode"
                    ) { searching ->
                        if (searching) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                HomeSearchField(
                                    query = query,
                                    onQueryChange = onQueryChange,
                                    requestFocus = focusSearch,
                                    onFocusHandled = { focusSearch = false },
                                    modifier = Modifier.weight(1f)
                                )
                                AnimatedVisibility(
                                    visible = query.isNotEmpty(),
                                    enter = fadeIn(tween(140)) + scaleIn(tween(180), initialScale = 0.6f),
                                    exit = fadeOut(tween(120)) + scaleOut(tween(150), targetScale = 0.6f)
                                ) {
                                    Box(
                                        Modifier.size(34.dp).glassSurface(CircleShape)
                                            .clickable(role = Role.Button) { onQueryChange("") }
                                            .semantics { contentDescription = "清空搜索" },
                                        contentAlignment = Alignment.Center
                                    ) { Canvas(Modifier.size(12.dp)) { drawGlyph(Glyph.CLOSE, Text2) } }
                                }
                                Text(
                                    "完成", color = Gold, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, fontFamily = Fonts.Sans,
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                                        .clickable(role = Role.Button, onClick = onCloseSearch)
                                        .padding(horizontal = 10.dp, vertical = 10.dp)
                                )
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                                SealMark()
                                Column(Modifier.weight(1f)) {
                                    Text("笔墨之家", style = Type.Display)
                                    Spacer(Modifier.height(3.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(Modifier.size(4.dp).clip(CircleShape).background(Gold))
                                        Text(
                                            "${pens.size} 支收藏 · $inUseCount 支在用",
                                            color = Text2, fontSize = 12.sp, letterSpacing = 0.4.sp, fontFamily = Fonts.Sans
                                        )
                                    }
                                }
                                HeaderIconButton("搜索钢笔", onClick = { focusSearch = true; onOpenSearch() }) { drawGlyph(Glyph.SEARCH, IconInk) }
                            }
                        }
                    }
                }
            }

            // ── 顶部指标条：可自定义 ──
            AnimatedVisibility(
                visible = !searchOpen,
                enter = fadeIn(tween(260)) + slideInVertically(tween(300)) { -it / 5 },
                exit = fadeOut(tween(120)) + slideOutVertically(tween(160)) { -it / 5 }
            ) {
                HomeMetricStrip(
                    pens = pens,
                    inks = inks,
                    stats = stats,
                    selected = metrics,
                    onCustomize = { metricsOpen = true },
                    onMetricClick = { metric ->
                        val mode = metricSortMode(metric)
                        if (mode != null) onSortChange(mode) else onInks()
                    },
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            // ── 筛选页签 + 数量 ──
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterTabs(filterKey, pens, onFilterChange, Modifier.weight(1f))
                AnimatedContent(
                    targetState = shown.size != pens.size,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "countBadge"
                ) { filtering ->
                    if (filtering || query.isNotEmpty() || filterKey != "all") {
                        Text(
                            "${shown.size} 支",
                            color = Gold, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, fontFamily = Fonts.Sans,
                            modifier = Modifier.clip(RoundedCornerShape(999.dp))
                                .background(GoldSoft)
                                .border(1.dp, GoldLine, RoundedCornerShape(999.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    } else Spacer(Modifier.width(0.dp))
                }
            }

            // ── 排序 + 视图 ──
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(Modifier.weight(1f)) {
                    val currentLabel = SORT_ITEMS.firstOrNull { it.first == sortMode }?.second.orEmpty()
                    val direction = if (sortReversed) "倒序" else "正序"
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val bg by animateColorAsState(if (pressed) GoldSoft else Color.Transparent, tween(140), label = "sortBg")
                    Row(
                        Modifier.fillMaxWidth().height(44.dp).pressScale(interaction, 0.975f)
                            .glassSurface(RoundedCornerShape(999.dp), goldEdge = 0.34f)
                            .background(bg)
                            .clickable(interactionSource = interaction, indication = null, role = Role.Button) { sortOpen = true }
                            .padding(start = 14.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(Gold))
                        Spacer(Modifier.width(9.dp))
                        Text(currentLabel, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = InkText, maxLines = 1, fontFamily = Fonts.Sans)
                        Spacer(Modifier.width(6.dp))
                        Text(direction, fontSize = 11.5.sp, color = Text3, fontFamily = Fonts.Sans)
                        Spacer(Modifier.weight(1f))
                        Canvas(Modifier.size(11.dp)) { drawGlyph(Glyph.CHEVRON, Text2) }
                    }
                    DropdownMenu(
                        expanded = sortOpen,
                        onDismissRequest = { sortOpen = false },
                        containerColor = MenuBg,
                        border = BorderStroke(1.dp, GoldLine),
                        shadowElevation = 18.dp
                    ) {
                        SORT_ITEMS.forEach { (key, label) ->
                            val selected = sortMode == key
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        SORT_LABEL[key] ?: label,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) Gold else InkText,
                                        fontFamily = Fonts.Sans
                                    )
                                },
                                leadingIcon = {
                                    Box(
                                        Modifier.size(20.dp).clip(CircleShape)
                                            .background(if (selected) Gold else Surface3),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) Canvas(Modifier.size(11.dp)) { drawGlyph(Glyph.CHECK, Color.White) }
                                        else if (key == "smart") Canvas(Modifier.size(10.dp)) { drawGlyph(Glyph.STAR, Gold) }
                                    }
                                },
                                trailingIcon = if (selected) ({
                                    Text(if (sortReversed) "倒序" else "正序", color = Gold, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                }) else null,
                                onClick = {
                                    sortOpen = false
                                    if (selected) onSortReverse(!sortReversed) else onSortChange(key)
                                }
                            )
                        }
                    }
                }
                // 正序 / 倒序切换：箭头整体旋转 180°
                val interaction2 = remember { MutableInteractionSource() }
                val rot by animateFloatAsState(if (sortReversed) 180f else 0f, Motion.springSoft(), label = "reverseRot")
                Box(
                    Modifier.size(44.dp).pressScale(interaction2, 0.9f)
                        .glassSurface(CircleShape, goldEdge = if (sortReversed) 0.6f else 0.22f)
                        .clickable(interactionSource = interaction2, indication = null, role = Role.Button) { onSortReverse(!sortReversed) }
                        .semantics { contentDescription = if (sortReversed) "切换为正序" else "切换为倒序" },
                    contentAlignment = Alignment.Center
                ) {
                    val arrowColor = if (sortReversed) Gold else InkText
                    Canvas(Modifier.size(16.dp).graphicsLayer { rotationZ = rot }) {
                        val sw = 1.7.dp.toPx()
                        val w = size.width
                        val h = size.height
                        drawLine(arrowColor, Offset(w * .5f, h * .12f), Offset(w * .5f, h * .88f), sw, StrokeCap.Round)
                        drawLine(arrowColor, Offset(w * .5f, h * .12f), Offset(w * .22f, h * .40f), sw, StrokeCap.Round)
                        drawLine(arrowColor, Offset(w * .5f, h * .12f), Offset(w * .78f, h * .40f), sw, StrokeCap.Round)
                    }
                }
                // 视图 + 卡片大小
                Box {
                    val interaction3 = remember { MutableInteractionSource() }
                    Row(
                        Modifier.height(44.dp).pressScale(interaction3, 0.96f)
                            .glassSurface(RoundedCornerShape(999.dp))
                            .clickable(interactionSource = interaction3, indication = null, role = Role.Button) { viewOpen = true }
                            .padding(horizontal = 13.dp)
                            .semantics { contentDescription = "视图：${view.label}" },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Canvas(Modifier.size(16.dp)) { drawViewIcon(view, Gold) }
                        Text(view.label, fontSize = 12.5.sp, color = InkText, fontWeight = FontWeight.Medium, maxLines = 1, fontFamily = Fonts.Sans)
                        Canvas(Modifier.size(10.dp)) { drawGlyph(Glyph.CHEVRON, Text3) }
                    }
                    DropdownMenu(
                        expanded = viewOpen,
                        onDismissRequest = { viewOpen = false },
                        containerColor = MenuBg,
                        border = BorderStroke(1.dp, GoldLine),
                        shadowElevation = 18.dp
                    ) {
                        HomeView.entries.forEach { item ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        item.label,
                                        fontWeight = if (view == item) FontWeight.Bold else FontWeight.Normal,
                                        color = if (view == item) Gold else InkText,
                                        fontFamily = Fonts.Sans
                                    )
                                },
                                leadingIcon = { Canvas(Modifier.size(18.dp)) { drawViewIcon(item, if (view == item) Gold else Text2) } },
                                trailingIcon = if (view == item) ({ Canvas(Modifier.size(12.dp)) { drawGlyph(Glyph.CHECK, Gold) } }) else null,
                                onClick = { viewOpen = false; saveView(item) }
                            )
                        }
                        if (view == HomeView.LARGE_ICON || view == HomeView.SMALL_ICON) {
                            HorizontalDivider(color = Line)
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("卡片大小", fontSize = 13.sp, color = InkText, modifier = Modifier.weight(1f), fontFamily = Fonts.Sans)
                                ScaleStepButton("−", enabled = cardScale > CARD_SCALE_MIN + 0.001f) { saveScale(cardScale - CARD_SCALE_STEP) }
                                Text(
                                    "${Math.round(cardScale * 100)}%",
                                    fontSize = 13.sp, color = Gold, fontWeight = FontWeight.SemiBold, fontFamily = Fonts.Sans,
                                    modifier = Modifier.width(46.dp), textAlign = TextAlign.Center
                                )
                                ScaleStepButton("+", enabled = cardScale < CARD_SCALE_MAX - 0.001f) { saveScale(cardScale + CARD_SCALE_STEP) }
                            }
                        }
                    }
                }
            }

            // ── 网格 ──
            Box(Modifier.fillMaxWidth().weight(1f)) {
                LazyVerticalGrid(
                    columns = when (view) {
                        HomeView.LARGE_ICON -> GridCells.Fixed(2)
                        HomeView.SMALL_ICON -> GridCells.Fixed(3)
                        HomeView.DETAILS, HomeView.LIST -> GridCells.Fixed(1)
                    },
                    state = listState,
                    modifier = Modifier.fillMaxSize().pointerInput(keyboardVisible) {
                        if (keyboardVisible) return@pointerInput
                        val threshold = 56.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (down.position.x < size.width * .20f || down.position.x > size.width * .80f) {
                                return@awaitEachGesture
                            }
                            var horizontal = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.singleOrNull { it.id == down.id }
                                if (event.changes.size != 1 || change == null || change.isConsumed) break
                                val delta = change.position - down.position
                                if (!change.pressed) {
                                    if (horizontal && abs(delta.x) >= threshold && abs(delta.x) > abs(delta.y)) {
                                        cycleSort(if (delta.x < 0f) 1 else -1)
                                    }
                                    break
                                }
                                if (!horizontal) {
                                    val slop = viewConfiguration.touchSlop
                                    if (abs(delta.y) >= slop && abs(delta.y) >= abs(delta.x)) break
                                    horizontal = abs(delta.x) >= slop && abs(delta.x) > abs(delta.y)
                                }
                                if (horizontal) change.consume()
                            }
                        }
                    },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(
                        start = if (indexEntries.isNotEmpty()) 40.dp else 16.dp,
                        end = 16.dp,
                        top = 2.dp,
                        bottom = 18.dp
                    )
                ) {
                    if (shown.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            if (filterKey == "fav" && pens.isNotEmpty()) {
                                EmptyHint(
                                    title = "还没有最爱",
                                    hint = "在钢笔详情里点亮 ♥，常看的笔就会出现在这里",
                                    actionText = "查看全部钢笔",
                                    onAction = { onFilterChange("all") }
                                )
                            } else if (filterKey == "inuse" && pens.isNotEmpty()) {
                                EmptyHint(
                                    title = "还没有正在使用的钢笔",
                                    hint = "把状态设为「使用中」并上墨后会出现在这里",
                                    actionText = "查看全部钢笔",
                                    onAction = { onFilterChange("all") }
                                )
                            } else {
                                EmptyState(pens.isEmpty(), tokens.isNotEmpty(), onAdd = onAdd)
                            }
                        }
                    } else if (sortMode in GROUPED_SORTS) {
                        groups.forEachIndexed { index, group ->
                            item(key = "group_${sortMode}_${index}_${group.title}", span = { GridItemSpan(maxLineSpan) }) {
                                GroupHeader(group.title, group.pens.size)
                            }
                            penItems(group.pens, inks, photoOf, onOpenDetail, view, cardScale, tokens)
                        }
                    } else {
                        penItems(shown, inks, photoOf, onOpenDetail, view, cardScale, tokens)
                    }
                }

                if (indexEntries.isNotEmpty() && !keyboardVisible) {
                    GroupIndexBar(
                        entries = indexEntries,
                        currentIndex = currentGroupIndex,
                        onSelect = { entry -> scope.launch { listState.animateScrollToItem(entry.itemIndex) } },
                        modifier = Modifier.align(Alignment.CenterStart).padding(start = 6.dp, top = 10.dp, bottom = 10.dp)
                    )
                }
            }

            // ── 底部操作栏：墨色玻璃悬浮条 + 朱砂「新增」 ──
            AnimatedVisibility(
                visible = !keyboardVisible,
                enter = fadeIn(tween(200)) + slideInVertically(tween(260)) { it / 2 },
                exit = fadeOut(tween(140)) + slideOutVertically(tween(180)) { it / 2 }
            ) {
                Box(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
                    Row(
                        Modifier.fillMaxWidth()
                            .shadow(
                                20.dp,
                                RoundedCornerShape(28.dp),
                                ambientColor = ShadowWarm.copy(alpha = 0.22f),
                                spotColor = ShadowWarm.copy(alpha = 0.32f)
                            )
                            .clip(RoundedCornerShape(28.dp))
                            .background(Brush.verticalGradient(listOf(GlassBg, CardBg.copy(alpha = 0.95f))))
                            .border(
                                1.dp,
                                Brush.linearGradient(listOf(Gold.copy(alpha = 0.45f), Line, Color.Transparent)),
                                RoundedCornerShape(28.dp)
                            )
                            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        DockTool("统计", Glyph.STATS, onStats, Modifier.weight(1f))
                        DockTool("墨水", Glyph.INK, onInks, Modifier.weight(1f))
                        DockTool("笔尖", Glyph.NIB, onNibs, Modifier.weight(1f))
                        DockSettingsTool("设置", onSettings, Modifier.weight(1f))
                        Spacer(Modifier.width(4.dp))
                        AddButton(onAdd)
                    }
                }
            }
        }
    }

    if (metricsOpen) {
        AppSheet(onDismiss = { metricsOpen = false }, containerColor = SheetBg) { close ->
            HomeMetricsSheet(
                pens = pens,
                inks = inks,
                stats = stats,
                selected = metrics,
                onChange = saveMetrics,
                onClose = close
            )
        }
    }
}

/** 首页左上角的品牌徽标：墨底 + 鎏金笔尖 + 朱砂墨滴（与应用图标同一套图形） */
@Composable
private fun SealMark() {
    NibEmblem()
}

/** 朱砂「新增」按钮：渐变 + 外发光 + 顶部高光 + 周期性扫光 */
@Composable
private fun AddButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(17.dp)
    val shift by rememberInfiniteTransition(label = "fabShimmer").animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Restart),
        label = "fabShimmerShift"
    )
    Row(
        Modifier
            .height(48.dp)
            .pressScale(interaction, 0.93f)
            .shadow(14.dp, shape, ambientColor = Brand.copy(alpha = 0.5f), spotColor = Brand.copy(alpha = 0.7f))
            .clip(shape)
            .background(Brush.verticalGradient(PrimaryGradient))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent)), shape)
            .drawWithCache {
                val band = size.width * 0.32f
                onDrawWithContent {
                    drawContent()
                    val x = shift * (size.width + band) - band
                    drawRect(
                        Brush.linearGradient(
                            listOf(Color.Transparent, Color.White.copy(alpha = PrimarySheenAlpha), Color.Transparent),
                            start = Offset(x, 0f),
                            end = Offset(x + band, size.height)
                        )
                    )
                }
            }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp)
            .semantics { contentDescription = "新增钢笔" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Canvas(Modifier.size(15.dp)) { drawGlyph(Glyph.PLUS, Color.White) }
        Text("新增", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, fontFamily = Fonts.Sans, letterSpacing = 0.8.sp)
    }
}

@Composable
private fun HeaderIconButton(desc: String, onClick: () -> Unit, icon: DrawScope.() -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.size(44.dp).pressScale(interaction, 0.88f).glassSurface(CircleShape, goldEdge = 0.32f)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(18.dp), onDraw = icon)
    }
}

/** 筛选文字页签：全部 / 最爱 / 在用，选中项下方滑出一条鎏金短线 */
@Composable
private fun FilterTabs(filterKey: String, pens: List<Pen>, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val favCount = remember(pens) { pens.count { it.favorite } }
    val inUseCount = remember(pens) { pens.count { it.status == "使用中" } }
    val items = listOf(
        Triple("all", "全部", pens.size),
        Triple("fav", "最爱", favCount),
        Triple("inuse", "在用", inUseCount)
    )
    Row(
        modifier.height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        items.forEach { (key, label, count) ->
            val selected = filterKey == key
            val fg by animateColorAsState(if (selected) InkText else Text2, tween(Motion.NORMAL, easing = Motion.Standard), label = "tabFg")
            val bar by animateFloatAsState(if (selected) 1f else 0f, Motion.springSoft(), label = "tabBar")
            val interaction = remember { MutableInteractionSource() }
            Column(
                Modifier.fillMaxHeight()
                    .clickable(interactionSource = interaction, indication = null, role = Role.Tab) { onChange(key) }
                    .padding(horizontal = 1.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (key == "fav") {
                        Canvas(Modifier.size(13.dp)) { drawGlyph(if (selected) Glyph.HEART else Glyph.HEART_LINE, if (selected) HeartRed else Text3) }
                    }
                    Text(
                        label, color = fg, fontSize = 16.sp, fontFamily = Fonts.Serif,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1
                    )
                    Text(
                        "$count", color = if (selected) Gold else Text3, fontSize = 11.5.sp, fontFamily = Fonts.Sans,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1
                    )
                }
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier.width(26.dp).height(2.5.dp)
                        .graphicsLayer { alpha = bar; scaleX = 0.4f + 0.6f * bar }
                        .clip(RoundedCornerShape(2.dp))
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, Gold, Color.Transparent)))
                )
            }
        }
    }
}

/** 设置入口：与原 DockTool 完全一致的布局/动效规格，图标换成自绘齿轮（不改 Widgets.kt） */
@Composable
private fun DockSettingsTool(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.90f else 1f, Motion.springSnappy(), label = "dockGearScale")
    val tint by animateColorAsState(if (pressed) Gold else IconInk, tween(120), label = "dockGearTint")
    val bg by animateColorAsState(if (pressed) GoldSoft else Color.Transparent, tween(140), label = "dockGearBg")
    Column(
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .heightIn(min = 54.dp)
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Canvas(Modifier.size(22.dp).clearAndSetSemantics {}) { drawSettingsGear(tint) }
        Spacer(Modifier.height(4.dp))
        Text(label, color = tint, fontSize = 10.5.sp, maxLines = 1, fontWeight = FontWeight.Medium, fontFamily = Fonts.Sans, letterSpacing = 0.4.sp)
    }
}

/** 齿轮外轮廓：24 坐标网格，8 齿 + EvenOdd 中心圆孔，实心剪影风格与 drawGlyph 一致 */
private fun DrawScope.drawSettingsGear(color: Color) {
    val u = size.minDimension / 24f
    val cx = size.width / 2f
    val cy = size.height / 2f
    val rOuter = 10.6f * u
    val rRoot = 8.0f * u
    val rHole = 3.5f * u
    val step = (Math.PI * 2.0 / 8.0).toFloat()
    val rootHalf = step * 0.20f
    val tipHalf = step * 0.115f
    fun pt(r: Float, a: Float) = Offset(cx + r * kotlin.math.cos(a), cy + r * kotlin.math.sin(a))
    val outer = Path()
    for (i in 0 until 8) {
        val a = -Math.PI.toFloat() / 2f + i * step
        val a0 = a - rootHalf * 1.45f
        val p0 = pt(rRoot, a0)
        if (i == 0) outer.moveTo(p0.x, p0.y) else outer.lineTo(p0.x, p0.y)
        val p1 = pt(rOuter, a - tipHalf)
        val p2 = pt(rOuter, a + tipHalf)
        val p3 = pt(rRoot, a + rootHalf * 1.45f)
        outer.lineTo(p1.x, p1.y)
        outer.lineTo(p2.x, p2.y)
        outer.lineTo(p3.x, p3.y)
        val gapStart = a + rootHalf * 1.45f
        val gapEnd = a + step - rootHalf * 1.45f
        for (k in 1..4) {
            val pk = pt(rRoot, gapStart + (gapEnd - gapStart) * (k / 4f))
            outer.lineTo(pk.x, pk.y)
        }
    }
    outer.close()
    outer.addOval(Rect(cx - rHole, cy - rHole, cx + rHole, cy + rHole))
    outer.fillType = PathFillType.EvenOdd
    drawPath(outer, color)
}

@Composable
private fun DockTool(label: String, glyph: Glyph, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, Motion.springSnappy(), label = "toolPress")
    val tint by animateColorAsState(if (pressed) Gold else IconInk, tween(120), label = "toolTint")
    val bg by animateColorAsState(if (pressed) GoldSoft else Color.Transparent, tween(140), label = "toolBg")
    Column(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .heightIn(min = 54.dp).padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Canvas(Modifier.size(22.dp)) { drawGlyph(glyph, tint, Gold) }
        Spacer(Modifier.height(4.dp))
        Text(label, color = tint, fontSize = 10.5.sp, maxLines = 1, fontWeight = FontWeight.Medium, fontFamily = Fonts.Sans, letterSpacing = 0.4.sp)
    }
}

private fun LazyGridScope.penItems(
    pens: List<Pen>,
    inks: List<Ink>,
    photoOf: (String) -> File,
    onOpenDetail: (String) -> Unit,
    view: HomeView,
    cardScale: Float,
    tokens: List<String>
) {
    itemsIndexed(pens, key = { _, pen -> pen.id }) { index, pen ->
        val photo = pen.photo?.let(photoOf)?.takeIf { it.exists() }
        val open = { onOpenDetail(pen.id) }
        val enter = Modifier.staggerEnter(index)
        // 卡片墨滴的颜色：来自墨水收藏里那瓶墨水的色卡
        val swatch = InkColorStore.swatchOf(pen, inks)
        when (view) {
            HomeView.LARGE_ICON -> CollectionCard(pen, photo, cardScale, tokens, enter, open, swatch)
            HomeView.SMALL_ICON -> SmallIconCard(pen, photo, cardScale, tokens, enter, open, swatch)
            HomeView.DETAILS -> DetailRow(pen, tokens, enter, open)
            HomeView.LIST -> PenCard(pen, photo, tokens, enter, open)
        }
    }
}

/** 把搜索命中的关键词标成鎏金色 */
private fun highlight(text: String, tokens: List<String>): AnnotatedString {
    val ranges = highlightRanges(text, tokens)
    if (ranges.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        ranges.forEach { r ->
            addStyle(SpanStyle(color = Gold, fontWeight = FontWeight.Bold, background = GoldSoft), r.first, r.last + 1)
        }
    }
}

/** 照片上的光影：底部压暗 + 左上一道斜向高光 */
private fun photoOverlay(): Brush = Brush.verticalGradient(
    listOf(Color.Transparent, Color.Transparent, Color(0x4D000000))
)

private fun photoSheen(): Brush = Brush.linearGradient(
    listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
    start = Offset(0f, 0f),
    end = Offset(220f, 220f)
)

/** 无图占位：鎏金笔尖 + 同心细环 */
@Composable
private fun NibPlaceholder(size: Dp) {
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension * .5f
        drawCircle(Gold.copy(alpha = 0.06f), radius = r * .82f, center = center)
        drawCircle(Gold.copy(alpha = 0.22f), radius = r * .92f, center = center, style = Stroke(1.dp.toPx()))
        drawCircle(Color.White.copy(alpha = 0.08f), radius = r * .66f, center = center, style = Stroke(1.dp.toPx()))
    }
    Canvas(Modifier.size(size * 0.42f)) { drawNibMark(Gold.copy(alpha = 0.85f)) }
}

@Composable
private fun CollectionCard(pen: Pen, photo: File?, scale: Float, tokens: List<String>, modifier: Modifier = Modifier, onOpen: () -> Unit, swatch: Color? = null) {
    val ts = 1f + (scale - 1f) * 0.5f
    val pad = (13 * ts).dp
    val shape = Shape.Card
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier.fillMaxWidth().pressScale(interaction, 0.955f)
            .inkCard(shape, elevation = 12.dp, goldEdge = if (pen.favorite) 0.62f else 0.36f)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onOpen)
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1.18f / scale).background(Brush.linearGradient(listOf(ThumbStart, ThumbEnd))),
            contentAlignment = Alignment.Center
        ) {
            if (photo != null) {
                AsyncImage(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.matchParentSize().background(photoOverlay()))
                Box(Modifier.matchParentSize().background(photoSheen()))
            } else {
                NibPlaceholder((120 * scale).dp)
            }
            if (pen.favorite) {
                HeartBadge(28.dp, Modifier.align(Alignment.TopEnd).padding(9.dp))
            }
            if (pen.status != "使用中" && pen.status.isNotBlank()) {
                Box(Modifier.align(Alignment.BottomStart).padding(9.dp)) { StatusBadge(pen.status, onDark = true) }
            }
        }
        Column(Modifier.padding(pad), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // 第一行：品牌在左，墨水情况贴右；卡片高度不变
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    pen.brand.ifBlank { "未填写品牌" },
                    color = Gold, fontSize = (10.5 * ts).sp, lineHeight = (14 * ts).sp, fontFamily = Fonts.Sans,
                    letterSpacing = 1.4.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(Modifier.weight(1.2f), contentAlignment = Alignment.CenterEnd) {
                    InkStatusLine(
                        pen.inkName, pen.inkColor,
                        compact = true, withColorName = false,
                        swatchOverride = swatch
                    )
                }
            }
            Text(
                highlight(pen.model.ifBlank { "未命名" }, tokens),
                color = InkText, fontFamily = Fonts.Serif, fontSize = (19 * ts).sp, lineHeight = (25 * ts).sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            val sub = pen.nibText.ifBlank { pen.status }
            Text(
                sub, color = Text2, fontSize = (12 * ts).sp, lineHeight = (16 * ts).sp, fontFamily = Fonts.Sans,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 小图标：三列方块 + 极简文字 */
@Composable
private fun SmallIconCard(pen: Pen, photo: File?, scale: Float, tokens: List<String>, modifier: Modifier = Modifier, onOpen: () -> Unit, swatch: Color? = null) {
    val ts = 1f + (scale - 1f) * 0.5f
    val shape = Shape.CardSm
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier.fillMaxWidth().pressScale(interaction, 0.94f)
            .inkCard(shape, elevation = 8.dp, goldEdge = if (pen.favorite) 0.6f else 0.3f)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onOpen)
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f / scale).background(Brush.linearGradient(listOf(ThumbStart, ThumbEnd))),
            contentAlignment = Alignment.Center
        ) {
            if (photo != null) {
                AsyncImage(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.matchParentSize().background(photoSheen()))
            } else {
                NibPlaceholder((52 * scale).dp)
            }
            if (pen.favorite) {
                HeartBadge(20.dp, Modifier.align(Alignment.TopEnd).padding(5.dp))
            }
        }
        // 左：型号 + 品牌；右：墨水品牌 / 型号两行小字 + 墨色一行，三行贴右
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = (8 * ts).dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    highlight(pen.model.ifBlank { pen.brand.ifBlank { "未命名" } }, tokens),
                    color = InkText, fontSize = (12.5 * ts).sp, lineHeight = (16 * ts).sp, fontFamily = Fonts.Serif,
                    fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    pen.brand.ifBlank { pen.status },
                    color = if (pen.status == "已损坏") Danger else Text3,
                    fontSize = (10.5 * ts).sp, lineHeight = (14 * ts).sp, fontFamily = Fonts.Sans,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(6.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                if (pen.inkBrand.isNotBlank()) {
                    Text(
                        pen.inkBrand,
                        color = Text3, fontSize = (9 * ts).sp, lineHeight = (11 * ts).sp, fontFamily = Fonts.Sans,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (pen.inkModel.isNotBlank()) {
                    Text(
                        pen.inkModel,
                        color = Text2, fontSize = (9 * ts).sp, lineHeight = (11 * ts).sp, fontFamily = Fonts.Sans,
                        fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                InkStatusLine(
                    pen.inkName, pen.inkColor,
                    compact = true, withColorName = false, preferColor = true,
                    swatchOverride = swatch
                )
            }
        }
    }
}

/** 详细信息：只有文字，没有图片；左侧状态色条一眼区分 */
@Composable
private fun DetailRow(pen: Pen, tokens: List<String>, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val shape = Shape.CardSm
    val ink = listOf(pen.inkName, pen.inkColor).filter { it.isNotBlank() }.joinToString(" ")
    val nibAndInk = listOf(pen.nibText, ink).filter { it.isNotBlank() }.joinToString(" · ")
    val days = daysSince(pen.date)
    val accent = when (pen.status) {
        "已落灰" -> GrayBadge
        "已损坏" -> Danger
        else -> Gold
    }
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier.fillMaxWidth().pressScale(interaction, 0.985f)
            .inkCard(shape, elevation = 6.dp)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onOpen)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.width(3.dp).height(36.dp).clip(RoundedCornerShape(2.dp)).background(accent))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    highlight(pen.displayName, tokens),
                    fontFamily = Fonts.Serif, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = InkText,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                if (pen.favorite) Canvas(Modifier.size(13.dp)) { drawGlyph(Glyph.HEART, HeartRed) }
            }
            if (nibAndInk.isNotEmpty()) {
                Text(nibAndInk, fontSize = 12.5.sp, color = Text2, maxLines = 1, overflow = TextOverflow.Ellipsis, fontFamily = Fonts.Sans)
            }
            val meta = listOf(
                pen.date,
                when {
                    days == null -> ""
                    days == 0 -> "今天"
                    else -> "${days}天"
                }
            ).filter { it.isNotBlank() }.joinToString(" · ")
            if (meta.isNotBlank()) Text(meta, fontSize = 11.sp, color = Text3, maxLines = 1, fontFamily = Fonts.Sans)
        }
        StatusBadge(pen.status)
        Canvas(Modifier.size(11.dp).graphicsLayer { rotationZ = -90f }) { drawGlyph(Glyph.CHEVRON, Text3) }
    }
}

/** 卡片大小加减按钮 */
@Composable
private fun ScaleStepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, Motion.springSnappy(), label = "stepPress")
    Box(
        Modifier.size(34.dp).graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(if (enabled) Surface3 else Surface2)
            .border(1.dp, if (enabled) GoldLine else Line, CircleShape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 16.sp, color = if (enabled) Gold else Text3)
    }
}

/** 视图菜单里的示意图标：实心块面，和其他图标同一套语言 */
private fun DrawScope.drawViewIcon(view: HomeView, c: Color) {
    val w = size.width
    val h = size.height
    val r = w * .07f
    when (view) {
        HomeView.LARGE_ICON -> {
            listOf(w * .05f, w * .53f).forEach { x ->
                drawRoundRect(c, Offset(x, h * .12f), Size(w * .42f, h * .52f), CornerRadius(r, r))
                drawLine(c, Offset(x + w * .06f, h * .78f), Offset(x + w * .30f, h * .78f), w * .09f, cap = StrokeCap.Round)
            }
        }

        HomeView.SMALL_ICON -> {
            val s = w * .27f
            listOf(w * .05f, w * .365f, w * .68f).forEach { x ->
                drawRoundRect(c, Offset(x, h * .14f), Size(s, s), CornerRadius(r, r))
            }
            drawLine(c, Offset(w * .10f, h * .60f), Offset(w * .90f, h * .60f), w * .09f, cap = StrokeCap.Round)
            drawLine(c, Offset(w * .10f, h * .80f), Offset(w * .58f, h * .80f), w * .09f, cap = StrokeCap.Round)
        }

        HomeView.DETAILS -> {
            listOf(h * .16f, h * .42f, h * .68f).forEach { y ->
                drawLine(c, Offset(w * .10f, y), Offset(w * .90f, y), w * .09f, cap = StrokeCap.Round)
            }
            drawLine(c, Offset(w * .10f, h * .88f), Offset(w * .52f, h * .88f), w * .09f, cap = StrokeCap.Round)
        }

        HomeView.LIST -> {
            listOf(h * .20f, h * .50f, h * .80f).forEach { y ->
                drawRoundRect(c, Offset(w * .05f, y - h * .11f), Size(w * .20f, h * .22f), CornerRadius(r * .6f, r * .6f))
                drawLine(c, Offset(w * .34f, y - h * .04f), Offset(w * .92f, y - h * .04f), w * .09f, cap = StrokeCap.Round)
                drawLine(c, Offset(w * .34f, y + h * .07f), Offset(w * .68f, y + h * .07f), w * .09f, cap = StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun HomeSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    requestFocus: Boolean,
    onFocusHandled: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(requestFocus) {
        if (requestFocus) {
            focusRequester.requestFocus()
            keyboard?.show()
            onFocusHandled()
        }
    }
    val shape = RoundedCornerShape(14.dp)
    val interaction = remember { MutableInteractionSource() }
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = TextStyle(color = InkText, fontSize = 14.5.sp, fontFamily = Fonts.Sans),
        cursorBrush = SolidColor(Gold),
        interactionSource = interaction,
        modifier = modifier.focusRequester(focusRequester),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp)
                    .glassSurface(shape, goldEdge = 0.45f)
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Canvas(Modifier.size(15.dp)) { drawGlyph(Glyph.SEARCH, Gold) }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text("搜索品牌 / 型号 / 墨水 / 备注…", color = Text3, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontFamily = Fonts.Sans)
                    }
                    inner()
                }
            }
        }
    )
}

@Composable
private fun GroupHeader(title: String, count: Int) {
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp).padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(3.dp).height(15.dp).clip(RoundedCornerShape(2.dp)).background(Brand))
        Spacer(Modifier.width(9.dp))
        Text(
            title,
            fontFamily = Fonts.Serif,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = InkText,
            letterSpacing = 0.6.sp,
            modifier = Modifier.weight(1f)
        )
        Text(
            "$count 支",
            fontSize = 11.sp,
            color = Gold,
            fontWeight = FontWeight.SemiBold,
            fontFamily = Fonts.Sans,
            modifier = Modifier.clip(RoundedCornerShape(999.dp))
                .background(GoldSoft)
                .border(1.dp, GoldLine, RoundedCornerShape(999.dp))
                .padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PenCard(pen: Pen, photo: File?, tokens: List<String>, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = Shape.Card
    val ink = listOf(pen.inkName, pen.inkColor).filter { it.isNotBlank() }.joinToString(" ")
    val nibAndInk = listOf(pen.nibText, ink).filter { it.isNotBlank() }.joinToString(" · ")
    val days = daysSince(pen.date)
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier.fillMaxWidth().pressScale(interaction, 0.98f)
            .inkCard(shape, elevation = 8.dp, goldEdge = if (pen.favorite) 0.6f else 0.32f)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(11.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(76.dp).clip(RoundedCornerShape(15.dp)).background(Brush.linearGradient(listOf(ThumbStart, ThumbEnd))),
            contentAlignment = Alignment.Center
        ) {
            if (photo != null) {
                AsyncImage(model = photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.matchParentSize().background(photoSheen()))
            } else {
                Text(
                    pen.displayName.take(1),
                    fontFamily = Fonts.Serif, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = Gold
                )
            }
            if (pen.favorite) {
                HeartBadge(20.dp, Modifier.align(Alignment.TopEnd).padding(4.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                highlight(pen.displayName, tokens),
                fontFamily = Fonts.Serif, fontSize = 16.5.sp, fontWeight = FontWeight.Medium, color = InkText,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (nibAndInk.isNotEmpty()) {
                Text(nibAndInk, fontSize = 12.5.sp, color = Text2, maxLines = 1, overflow = TextOverflow.Ellipsis, fontFamily = Fonts.Sans)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusBadge(pen.status)
                if (pen.date.isNotBlank()) {
                    Text(pen.date, fontSize = 11.sp, color = Text2, fontFamily = Fonts.Sans, modifier = Modifier.align(Alignment.CenterVertically))
                }
                if (days != null) {
                    Text(if (days == 0) "今天" else "${days}天", fontSize = 11.sp, color = Text3, fontFamily = Fonts.Sans, modifier = Modifier.align(Alignment.CenterVertically))
                }
            }
        }
        Canvas(Modifier.size(12.dp).graphicsLayer { rotationZ = -90f }) { drawGlyph(Glyph.CHEVRON, Text3) }
    }
}

@Composable
fun StatusBadge(status: String, onDark: Boolean = false) {
    val bg = when {
        onDark -> Color(0xE61A1816)
        status == "已落灰" -> GraySoft
        status == "已损坏" -> DangerSoft
        else -> GreenSoft
    }
    val fg = when (status) {
        "已落灰" -> GrayBadge
        "已损坏" -> Danger
        else -> GreenInk
    }
    Row(
        Modifier
            .background(bg, RoundedCornerShape(999.dp))
            .border(1.dp, fg.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 3.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(5.dp).background(fg, CircleShape))
        Spacer(Modifier.width(5.dp))
        Text(status.ifBlank { "—" }, fontSize = 11.sp, color = fg, fontWeight = FontWeight.SemiBold, fontFamily = Fonts.Sans)
    }
}

@Composable
private fun EmptyHint(title: String, hint: String, actionText: String, onAction: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = InkText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFamily = Fonts.Serif)
        Spacer(Modifier.height(7.dp))
        Text(hint, color = Text2, fontSize = 12.5.sp, textAlign = TextAlign.Center, lineHeight = 20.sp, fontFamily = Fonts.Sans)
        Spacer(Modifier.height(14.dp))
        val interaction = remember { MutableInteractionSource() }
        Text(
            actionText, color = Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = Fonts.Sans,
            modifier = Modifier.pressScale(interaction, 0.95f).clip(RoundedCornerShape(999.dp))
                .background(GoldSoft)
                .border(1.dp, GoldLine, RoundedCornerShape(999.dp))
                .clickable(interactionSource = interaction, indication = null, onClick = onAction)
                .padding(horizontal = 18.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun EmptyState(isEmpty: Boolean, searching: Boolean, onAdd: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 44.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(88.dp).clip(RoundedCornerShape(24.dp))
                .background(Brush.verticalGradient(listOf(Surface3, Surface2)))
                .border(1.dp, GoldLine, RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(40.dp)) { drawNibMark(Gold) }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            when {
                isEmpty -> "收藏夹还是空的"
                searching -> "没有找到匹配的钢笔"
                else -> "这里暂时没有钢笔"
            },
            fontSize = 16.sp, color = InkText, fontWeight = FontWeight.SemiBold, fontFamily = Fonts.Serif
        )
        Spacer(Modifier.height(7.dp))
        Text(
            when {
                isEmpty -> "添加第一支钢笔，记录它的笔尖、墨水与手感"
                searching -> "换个关键词试试，支持品牌、型号、墨水、备注模糊匹配"
                else -> "调整筛选条件或切换排序试试"
            },
            fontSize = 12.5.sp, color = Text2, textAlign = TextAlign.Center, lineHeight = 20.sp, fontFamily = Fonts.Sans
        )
        if (isEmpty) {
            Spacer(Modifier.height(18.dp))
            AddButton(onAdd)
        }
    }
}

// ============================ 左侧快速索引 ============================

data class IndexEntry(
    val label: String,
    val title: String,
    val count: Int,
    val itemIndex: Int
)

private val INDEX_RAIL_WIDTH = 28.dp

/** 压成索引条能放下的短标签：一个汉字算 2 个单位，最多 4 个单位 */
private fun compactLabel(raw: String): String {
    val t = raw.trim()
    if (t.isEmpty()) return "·"
    val sb = StringBuilder()
    var units = 0
    for (ch in t) {
        if (ch.isWhitespace()) continue
        val w = if (ch.code > 0x7F) 2 else 1
        if (units + w > 4) break
        sb.append(ch)
        units += w
    }
    return if (sb.isEmpty()) t.take(1) else sb.toString()
}

/** 把分组名压成索引条能放下的短标签，完整名称放在拖动时的气泡里 */
fun indexLabel(sortMode: String, title: String): String {
    val t = title.trim()
    if (t.isEmpty()) return "·"
    return when (sortMode) {
        "nibmat" -> compactLabel(t.substringAfter("·", t).trim())
        "ink" -> if (t == com.zhangxi.mypens.data.InkRules.NO_INK) {
            "无"
        } else {
            val tail = t.substringAfter(" ", "").trim()
            compactLabel(if (tail.isNotEmpty()) tail else t)
        }
        "price" -> {
            if (t == "未标价") {
                "未"
            } else {
                val digits = t.removePrefix("¥").takeWhile { it.isDigit() }
                when (digits) {
                    "" -> "¥"
                    "1000" -> "1k"
                    else -> digits
                }
            }
        }
        else -> compactLabel(t)
    }
}

/**
 * 左侧垂直快速索引条：
 * 每个分组一格短标签，当前所在分组用一个会平滑滑动的朱砂胶囊高亮；
 * 点击或上下拖动跳到对应分组，按住时右侧浮出完整分组名。
 */
@Composable
private fun GroupIndexBar(
    entries: List<IndexEntry>,
    currentIndex: Int,
    onSelect: (IndexEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    var touchIndex by remember { mutableStateOf<Int?>(null) }
    val activeIndex = (touchIndex ?: currentIndex).coerceIn(0, entries.lastIndex)
    var pressedScale by remember { mutableStateOf(1f) }
    val scale by animateFloatAsState(pressedScale, Motion.springSnappy(), label = "railScale")

    BoxWithConstraints(modifier.width(INDEX_RAIL_WIDTH).graphicsLayer { scaleX = scale; scaleY = scale }) {
        val n = entries.size
        val maxRow = 24.dp
        val fit = maxHeight / n
        val rowHeight = if (fit < maxRow) fit else maxRow
        val totalHeight = rowHeight * n
        val showLabels = rowHeight >= 12.dp
        val pillY by animateDpAsState(targetValue = rowHeight * activeIndex, animationSpec = Motion.springSoft(), label = "railPill")

        Box(
            Modifier.width(INDEX_RAIL_WIDTH).height(totalHeight)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xF7FFFFFF))
                .border(1.dp, GoldLine, RoundedCornerShape(14.dp))
                .pointerInput(entries, rowHeight) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        pressedScale = 0.97f
                        val slot = rowHeight.toPx()
                        fun idxAt(y: Float): Int = (y / slot).toInt().coerceIn(0, entries.lastIndex)
                        var active = idxAt(down.position.y)
                        touchIndex = active
                        onSelect(entries[active])
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val idx = idxAt(change.position.y)
                            if (idx != active) {
                                active = idx
                                touchIndex = idx
                                onSelect(entries[idx])
                            }
                            change.consume()
                        }
                        touchIndex = null
                        pressedScale = 1f
                    }
                }
        ) {
            // 滑动的选中胶囊
            Box(
                Modifier.offset(y = pillY).padding(horizontal = 2.dp)
                    .width(INDEX_RAIL_WIDTH - 4.dp)
                    .height((rowHeight - 2.dp).coerceAtLeast(2.dp))
                    .clip(RoundedCornerShape(999.dp))
                    .background(Brush.verticalGradient(PrimaryGradient.take(2)))
            )
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                entries.forEachIndexed { i, entry ->
                    val active = i == activeIndex
                    Box(Modifier.fillMaxWidth().height(rowHeight), contentAlignment = Alignment.Center) {
                        if (showLabels) {
                            val color by animateColorAsState(if (active) Color.White else Text2, tween(140), label = "railText")
                            Text(entry.label, fontSize = 9.5.sp, color = color, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, maxLines = 1, softWrap = false, fontFamily = Fonts.Sans)
                        } else if (!active) {
                            Box(Modifier.size(3.dp).clip(CircleShape).background(Color(0xFF5A554C)))
                        }
                    }
                }
            }
        }

        // 按住索引条时在右侧浮出完整分组名与支数
        AnimatedVisibility(
            visible = touchIndex != null,
            enter = fadeIn(tween(120)) + slideInHorizontally(tween(180)) { -it / 3 },
            exit = fadeOut(tween(100)),
            modifier = Modifier
        ) {
            val bubbleHeight = 28.dp
            val rawY = rowHeight * activeIndex + (rowHeight - bubbleHeight) / 2
            val maxY = totalHeight - bubbleHeight
            val y = rawY.coerceIn(0.dp, if (maxY > 0.dp) maxY else 0.dp)
            Box(
                Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                    .offset(x = INDEX_RAIL_WIDTH + 6.dp, y = y)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xF7FFFFFF))
                    .border(1.dp, GoldLine, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    "${entries[activeIndex].title} · ${entries[activeIndex].count} 支",
                    color = InkText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, fontFamily = Fonts.Sans
                )
            }
        }
    }
}
