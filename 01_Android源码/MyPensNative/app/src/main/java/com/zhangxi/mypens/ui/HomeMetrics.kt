package com.zhangxi.mypens.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhangxi.mypens.data.Ink
import com.zhangxi.mypens.data.InkRules
import com.zhangxi.mypens.data.Pen
import com.zhangxi.mypens.data.PenStats
import java.util.Locale

// ============================ 首页顶部指标条 ============================
// 价格类指标全部移除，改为「使用习惯 / 收藏结构」类指标，并支持用户自行勾选与排序。

const val METRIC_PREFS = "ui"
const val KEY_METRICS = "home_metrics"

enum class HomeMetric(val key: String, val label: String, val hint: String) {
    IN_USE("inuse", "在用", "状态为「使用中」的钢笔"),
    FAV("fav", "最爱", "标为最爱的钢笔"),
    IDLE("idle", "已落灰", "闲置中的钢笔"),
    BRANDS("brands", "品牌", "收藏覆盖的钢笔品牌数"),
    NIB_CAT("nibcat", "金尖", "金尖钢笔数量"),
    INK_BRANDS("inkbrands", "在用墨品牌", "正在使用的墨水品牌数"),
    TOTAL_INK("totalink", "上墨次数", "所有钢笔累计上墨次数"),
    LAST_INK("lastink", "距上次上墨", "最近一次上墨距今天数"),
    SPAN("span", "陪伴天数", "最早一支钢笔入手至今"),
    INK_COLLECTION("inks", "墨水收藏", "墨水收藏总瓶数"),
    INK_COLORS("inkcolors", "墨水颜色", "墨水收藏的不同颜色数"),
    PHOTO("photo", "有照片", "已拍摄照片的钢笔");

    companion object {
        fun of(key: String?): HomeMetric? = entries.firstOrNull { it.key == key }
    }
}

val DEFAULT_HOME_METRICS: List<String> = listOf("inuse", "fav", "brands", "lastink", "inks")

fun parseHomeMetrics(raw: String?): List<HomeMetric> {
    if (raw == null) return DEFAULT_HOME_METRICS.mapNotNull { HomeMetric.of(it) }
    val keys = raw.split(",").map { it.trim() }.filter { HomeMetric.of(it) != null }.distinct()
    if (keys.isEmpty()) return DEFAULT_HOME_METRICS.mapNotNull { HomeMetric.of(it) }
    return keys.mapNotNull { HomeMetric.of(it) }
}

fun metricDisplay(metric: HomeMetric, pens: List<Pen>, inks: List<Ink>, stats: PenStats): Pair<String, String> =
    when (metric) {
        HomeMetric.IN_USE -> stats.inUse.toString() to "支"
        HomeMetric.FAV -> stats.fav.toString() to "支"
        HomeMetric.IDLE -> stats.idle.toString() to "支"
        HomeMetric.BRANDS -> stats.brandCount.toString() to "个"
        HomeMetric.NIB_CAT -> (stats.nibCatRows.firstOrNull { it.name == "金尖" }?.count ?: 0).toString() to "支"
        HomeMetric.INK_BRANDS -> pens.mapNotNull { p ->
            p.inkBrand.trim().lowercase(Locale.CHINA).takeIf { it.isNotEmpty() && it != InkRules.NO_INK.lowercase(Locale.CHINA) }
        }.distinct().size.toString() to "种"
        HomeMetric.TOTAL_INK -> stats.totalInkCount.toString() to "次"
        HomeMetric.LAST_INK -> {
            val d = stats.daysSinceLastInk
            when {
                d == null -> "—" to ""
                d <= 0 -> "今天" to "上墨"
                else -> d.toString() to "天前"
            }
        }
        HomeMetric.SPAN -> stats.spanDays?.let { it.toString() to "天" } ?: ("—" to "")
        HomeMetric.INK_COLLECTION -> stats.inkTotal.toString() to "瓶"
        HomeMetric.INK_COLORS -> inks.mapNotNull { ink ->
            ink.color.trim().takeIf { it.isNotEmpty() && it != InkRules.NO_COLOR }
        }.distinct().size.toString() to "种"
        HomeMetric.PHOTO -> stats.withPhoto.toString() to "张"
    }

/**
 * 点指标卡片后跳到哪里：返回一个排序模式；返回 null 表示打开墨水收藏面板。
 * 「在用」对应「已上墨优先」——在用与上墨合并后统一走这个口径。
 */
fun metricSortMode(metric: HomeMetric): String? = when (metric) {
    HomeMetric.IN_USE -> "inked"
    HomeMetric.FAV -> "fav"
    HomeMetric.IDLE -> "idle"
    HomeMetric.BRANDS -> "brand"
    HomeMetric.NIB_CAT -> "nibmat"
    HomeMetric.INK_BRANDS -> "ink"
    HomeMetric.TOTAL_INK -> "inkcount"
    HomeMetric.LAST_INK -> "inkedDate"
    HomeMetric.SPAN -> "time"
    HomeMetric.PHOTO -> "photo"
    HomeMetric.INK_COLLECTION, HomeMetric.INK_COLORS -> null
}

/** 顶部横滑指标条：墨滴涟漪打底，卡片是半透明液态玻璃，点一下跳到对应排序 */
@Composable
fun HomeMetricStrip(
    pens: List<Pen>,
    inks: List<Ink>,
    stats: PenStats,
    selected: List<HomeMetric>,
    onCustomize: () -> Unit,
    onMetricClick: (HomeMetric) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxWidth()) {
        LazyRow(
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(selected, key = { _, m -> m.key }) { index, metric ->
                val (value, unit) = metricDisplay(metric, pens, inks, stats)
                MetricTile(
                    value = value,
                    unit = unit,
                    label = metric.label,
                    onClick = { onMetricClick(metric) },
                    modifier = Modifier.staggerEnter(index)
                )
            }
            item(key = "customize") {
                CustomizeMetricTile(onCustomize, Modifier.staggerEnter(selected.size))
            }
        }
    }
}

@Composable
private fun MetricTile(value: String, unit: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .height(72.dp)
            .pressScale(interaction, 0.93f)
            .clip(shape)
            // 液态玻璃：上半更透亮，下半更通透，底下的墨滴涟漪能透出来（玻璃色跟着主题走）
            .background(
                Brush.verticalGradient(
                    listOf(CardHi.copy(alpha = 0.70f), CardBg.copy(alpha = 0.36f))
                )
            )
            // 玻璃边：左上受光最亮，中间几乎透明，右下一道回光
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        CardHi.copy(alpha = 0.95f),
                        CardHi.copy(alpha = 0.10f),
                        CardHi.copy(alpha = 0.62f)
                    )
                ),
                shape
            )
            .drawWithCache {
                val top = 1.dp.toPx()
                onDrawWithContent {
                    drawContent()
                    drawRect(
                        Brush.horizontalGradient(listOf(CardHi.copy(alpha = 0.55f), Color.Transparent)),
                        size = Size(size.width, top)
                    )
                }
            }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "按$label 排序" }
            .padding(horizontal = 15.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value,
                fontFamily = Fonts.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 24.sp,
                lineHeight = 28.sp,
                color = InkText,
                maxLines = 1,
                softWrap = false
            )
            if (unit.isNotEmpty()) {
                Spacer(Modifier.width(4.dp))
                Text(
                    unit,
                    fontSize = 10.5.sp,
                    color = Gold,
                    fontFamily = Fonts.Sans,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(4.dp).clip(CircleShape).background(Gold))
            Text(label, fontSize = 11.sp, color = Text2, letterSpacing = 0.5.sp, maxLines = 1, softWrap = false, fontFamily = Fonts.Sans)
        }
    }
}

@Composable
private fun CustomizeMetricTile(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .height(72.dp)
            .pressScale(interaction, 0.94f)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(CardHi.copy(alpha = 0.55f), CardBg.copy(alpha = 0.26f))
                )
            )
            .border(
                1.dp,
                Brush.linearGradient(listOf(Gold.copy(alpha = 0.7f), GoldLine, CardHi.copy(alpha = 0.5f))),
                shape
            )
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "自定义首页指标" }
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(Modifier.size(15.dp)) { drawGlyph(Glyph.PLUS, Gold) }
        Spacer(Modifier.height(5.dp))
        Text("自定义", fontSize = 11.5.sp, color = Gold, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, fontFamily = Fonts.Sans)
    }
}

// ============================ 自定义指标面板 ============================

@Composable
fun HomeMetricsSheet(
    pens: List<Pen>,
    inks: List<Ink>,
    stats: PenStats,
    selected: List<HomeMetric>,
    onChange: (List<HomeMetric>) -> Unit,
    onClose: () -> Unit
) {
    val selectedKeys = selected.map { it.key }.toSet()
    val unselected = HomeMetric.entries.filter { it.key !in selectedKeys }

    Column(Modifier.fillMaxWidth().fillMaxHeight(0.86f)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("自定义首页指标", style = Type.Title)
                Text("顶部显示哪些数据、按什么顺序，由你决定", fontSize = 11.5.sp, color = Text3)
            }
            CloseCircle(onClick = onClose)
        }
        HorizontalDivider(color = LineSoft)

        LazyColumn(
            Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "sec_selected") {
                Row(
                    Modifier.fillMaxWidth().padding(start = 2.dp, top = 2.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(Modifier.width(3.dp).height(12.dp).clip(RoundedCornerShape(2.dp)).background(Brand))
                    Text("已显示 · ${selected.size}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Brand2)
                    Text("用右侧按钮调整顺序或移除", fontSize = 10.5.sp, color = Text3)
                }
            }
            itemsIndexed(selected, key = { _, m -> "sel_" + m.key }) { index, metric ->
                val (value, unit) = metricDisplay(metric, pens, inks, stats)
                SelectedMetricRow(
                    order = index + 1,
                    metric = metric,
                    preview = if (unit.isEmpty()) value else "$value $unit",
                    canUp = index > 0,
                    canDown = index < selected.lastIndex,
                    canRemove = selected.size > 1,
                    onUp = { onChange(selected.toMutableList().apply { add(index - 1, removeAt(index)) }) },
                    onDown = { onChange(selected.toMutableList().apply { add(index + 1, removeAt(index)) }) },
                    onRemove = { onChange(selected.filter { it.key != metric.key }) }
                )
            }
            if (unselected.isNotEmpty()) {
                item(key = "sec_more") {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 2.dp, top = 16.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(Modifier.width(3.dp).height(12.dp).clip(RoundedCornerShape(2.dp)).background(Text3))
                        Text("可添加", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Text2)
                    }
                }
                items(unselected, key = { "add_" + it.key }) { metric ->
                    val (value, unit) = metricDisplay(metric, pens, inks, stats)
                    UnselectedMetricRow(
                        metric = metric,
                        preview = if (unit.isEmpty()) value else "$value $unit",
                        onAdd = { onChange(selected + metric) }
                    )
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().background(SheetBg).padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TextButtonPill("恢复默认", Surface3, InkText, Modifier.weight(1f), 44) {
                onChange(DEFAULT_HOME_METRICS.mapNotNull { HomeMetric.of(it) })
            }
            SheetButton("完成", Brand, Color.White, Modifier.weight(1f), primary = true, height = 44, onClick = onClose)
        }
    }
}

@Composable
private fun SelectedMetricRow(
    order: Int,
    metric: HomeMetric,
    preview: String,
    canUp: Boolean,
    canDown: Boolean,
    canRemove: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onRemove: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Surface2)
            .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(Gold),
            contentAlignment = Alignment.Center
        ) {
            Text(order.toString(), color = Color(0xFF171513), fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = Fonts.Sans)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(metric.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkText, maxLines = 1)
                Text(preview, fontSize = 11.5.sp, color = Brand, fontWeight = FontWeight.Medium, maxLines = 1)
            }
            Text(metric.hint, fontSize = 10.5.sp, color = Text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        OrderButton(up = true, enabled = canUp, onClick = onUp)
        OrderButton(up = false, enabled = canDown, onClick = onDown)
        RemoveButton(enabled = canRemove, onClick = onRemove)
    }
}

@Composable
private fun UnselectedMetricRow(metric: HomeMetric, preview: String, onAdd: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp)
            .pressScale(interaction, 0.985f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onAdd)
            .padding(start = 10.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(metric.label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = InkText, maxLines = 1)
                Text(preview, fontSize = 11.5.sp, color = Text3, maxLines = 1)
            }
            Text(metric.hint, fontSize = 10.5.sp, color = Text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(
            Modifier.clip(RoundedCornerShape(999.dp)).background(BrandSoft)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Canvas(Modifier.size(10.dp)) { drawGlyph(Glyph.PLUS, Brand) }
            Text("添加", fontSize = 11.5.sp, color = Brand, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun OrderButton(up: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.size(30.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.3f }
            .pressScale(interaction, 0.88f)
            .clip(RoundedCornerShape(8.dp))
            .background(Surface3)
            .border(1.dp, Line, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (up) "上移" else "下移" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(11.dp).graphicsLayer { rotationZ = if (up) 180f else 0f }) {
            drawGlyph(Glyph.CHEVRON, if (enabled) InkText else Text3)
        }
    }
}

@Composable
private fun RemoveButton(enabled: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.size(30.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.3f }
            .pressScale(interaction, 0.88f)
            .clip(RoundedCornerShape(8.dp))
            .background(DangerSoft)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "移除" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(10.dp)) { drawGlyph(Glyph.CLOSE, Danger) }
    }
}

/** 面板内通用按钮（与 SheetButton 同形，但可独立指定高度） */
@Composable
private fun TextButtonPill(
    text: String,
    background: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    height: Int = 44,
    onClick: () -> Unit
) {
    SheetButton(text, background, contentColor, modifier, height = height, onClick = onClick)
}
