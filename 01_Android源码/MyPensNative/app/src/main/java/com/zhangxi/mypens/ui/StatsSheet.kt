package com.zhangxi.mypens.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhangxi.mypens.data.CountRow
import com.zhangxi.mypens.data.Ink
import com.zhangxi.mypens.data.Pen
import com.zhangxi.mypens.data.PenStats
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 分类色板：固定顺序使用，不循环生成新色。
 * 已用 dataviz 校验脚本验证（浅色底）：CVD 最差相邻对 11.9，正常视觉 20.8；
 * 其中 #D9A01E 对比度偏低，所以所有色块都配直接数值标签，不单靠颜色表意。
 */
private val ChartHues = listOf(
    Color(0xFFD24B2E),
    Color(0xFF2C7FB8),
    Color(0xFFD9A01E),
    Color(0xFF3C9A75),
    Color(0xFF8A63C9)
)
private val OtherHue = Color(0xFF9A958C)
private val BarTrack = Color(0xFFEFE8DA)

/** 状态色跟随实体，切换筛选或数量变化都不重新配色 */
private fun statusHue(name: String): Color = when (name) {
    "使用中" -> ChartHues[3]
    "已落灰" -> ChartHues[1]
    "已损坏" -> ChartHues[0]
    else -> ChartHues[4]
}

private fun nibCatHue(name: String): Color = when (name) {
    "金尖" -> ChartHues[2]
    "钢尖" -> ChartHues[1]
    else -> ChartHues[4]
}

/**
 * 统计面板。围绕使用习惯、笔尖结构、墨水收藏与数据完整度展开，
 * 不再以价格为中心；全部条形 / 环形 / 柱形进入时依次生长。
 */
@Composable
fun StatsSheet(pens: List<Pen>, inks: List<Ink>, onClose: () -> Unit) {
    val stats = remember(pens, inks) { PenStats.of(pens, inks) }
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(80)
        entered = true
    }

    Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f)) {
        Row(
            Modifier.fillMaxWidth()
                .padding(start = 20.dp, end = 14.dp, top = 2.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("统计", style = Type.Title)
                Text("围绕使用习惯、结构与陪伴 · 与列表筛选无关", fontSize = 11.5.sp, color = Text3)
            }
            CloseCircle(onClick = onClose)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OverviewCard(stats, entered)
            StatSection("状态分布", "${stats.count} 支") {
                SegmentedBar(stats.statusRows, "支", entered, ::statusHue)
            }
            NibCard(stats, entered)
            StatSection("品牌排行", "共 ${stats.brandCount} 个品牌") {
                BarList(stats.brandRows, "支", entered, color = ChartHues[0])
            }
            InkUsageCard(stats, entered)
            InkCountCard(stats, entered)
            YearCard(stats, entered)
            InkCollectionCard(stats, entered)
            CompletenessCard(stats)
        }
    }
}

// ============================ 卡片骨架 ============================

@Composable
private fun StatSection(title: String, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Surface2)
            .border(1.dp, LineSoft, shape).padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(3.dp).height(13.dp).clip(RoundedCornerShape(2.dp)).background(Brand))
            Text(title, fontFamily = Fonts.Serif, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, color = InkText)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle, fontSize = 11.sp, color = Text3, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }
        content()
    }
}

@Composable
private fun SubTitle(text: String) {
    Text(text, fontSize = 11.5.sp, color = Text2, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp)
}

// ============================ 使用概览 ============================

@Composable
private fun OverviewCard(stats: PenStats, entered: Boolean) {
    StatSection("使用概览", "基于全部 ${stats.count} 支钢笔") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
                DonutRing(percent = stats.inUseRate, color = ChartHues[3], entered = entered)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${stats.inUseRate}%", fontFamily = Fonts.Serif, fontSize = 25.sp,
                        fontWeight = FontWeight.SemiBold, color = InkText
                    )
                    Text("在用率", fontSize = 11.sp, color = Text2)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                MiniStat("在用 / 总数", "${stats.inUse} / ${stats.count}", "支")
                MiniStat("已上墨", "${stats.inkedRate}%", "${stats.inked} 支")
                MiniStat("累计上墨", "${stats.totalInkCount}", "次")
                MiniStat("距上次上墨", lastInkText(stats), stats.lastInked.take(10))
            }
        }
        val unlabeled = (stats.count - stats.inUse - stats.idle - stats.broken).coerceAtLeast(0)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusTile("已落灰", stats.idle, ChartHues[1], Modifier.weight(1f))
            StatusTile("已损坏", stats.broken, ChartHues[0], Modifier.weight(1f))
            StatusTile("未标注", unlabeled, ChartHues[4], Modifier.weight(1f))
        }
    }
}

private fun lastInkText(stats: PenStats): String {
    val d = stats.daysSinceLastInk ?: return "—"
    return if (d <= 0) "今天" else "距今 $d 天"
}

@Composable
private fun DonutRing(percent: Int, color: Color, entered: Boolean) {
    val grow by animateFloatAsState(
        targetValue = if (entered) (percent / 100f).coerceIn(0f, 1f) else 0f,
        animationSpec = tween(760, easing = Motion.Decelerate),
        label = "donut"
    )
    Canvas(Modifier.size(112.dp)) {
        val stroke = 11.dp.toPx()
        val inset = stroke / 2f
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawArc(
            color = BarTrack, startAngle = -90f, sweepAngle = 360f, useCenter = false,
            topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round)
        )
        if (grow > 0.004f) {
            drawArc(
                color = color, startAngle = -90f, sweepAngle = 360f * grow, useCenter = false,
                topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, suffix: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 11.5.sp, color = Text2, modifier = Modifier.width(74.dp), maxLines = 1)
        Text(value, fontFamily = Fonts.Serif, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = InkText, maxLines = 1)
        if (suffix.isNotBlank()) {
            Text(suffix, fontSize = 10.5.sp, color = Text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun StatusTile(label: String, count: Int, color: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.clip(shape).background(CardBg).border(1.dp, LineSoft, shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(label, fontSize = 11.5.sp, color = Text2, modifier = Modifier.weight(1f), maxLines = 1)
        Text("$count", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkText)
    }
}

// ============================ 条形 / 分段 / 柱形 ============================

@Composable
private fun BarRow(
    name: String,
    count: Int,
    max: Int,
    unit: String,
    color: Color,
    entered: Boolean,
    delayMs: Int,
    extra: String = ""
) {
    val frac by animateFloatAsState(
        targetValue = if (entered) (count.toFloat() / max.coerceAtLeast(1)).coerceIn(0.03f, 1f) else 0f,
        animationSpec = tween(560, delayMillis = delayMs, easing = Motion.Decelerate),
        label = "barFrac"
    )
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(name, fontSize = 13.sp, color = InkText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (extra.isNotBlank()) {
                    Text(extra, fontSize = 10.5.sp, color = Text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text("$count", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = InkText)
            if (unit.isNotBlank()) Text(unit, fontSize = 10.5.sp, color = Text3)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)).background(BarTrack)) {
            Box(
                Modifier.fillMaxWidth(frac).fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp)).background(color)
            )
        }
    }
}

@Composable
private fun BarList(
    rows: List<CountRow>,
    unit: String,
    entered: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    showExtra: Boolean = false,
    emptyText: String = "暂无数据"
) {
    if (rows.isEmpty()) {
        Text(emptyText, fontSize = 12.sp, color = Text3)
        return
    }
    val max = rows.maxOf { it.count }.coerceAtLeast(1)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        rows.forEachIndexed { i, row ->
            BarRow(
                name = row.name, count = row.count, max = max, unit = unit, color = color,
                entered = entered, delayMs = i * 28, extra = if (showExtra) row.extra else ""
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SegmentedBar(rows: List<CountRow>, unit: String, entered: Boolean, colorOf: (String) -> Color) {
    if (rows.isEmpty()) {
        Text("暂无数据", fontSize = 12.sp, color = Text3)
        return
    }
    val total = rows.sumOf { it.count }.coerceAtLeast(1)
    val grow by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(640, easing = Motion.Decelerate),
        label = "segGrow"
    )
    Row(Modifier.fillMaxWidth().height(14.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEach { row ->
            val w = (row.count * grow).coerceAtLeast(0.0005f)
            Box(Modifier.weight(w).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(colorOf(row.name)))
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(colorOf(row.name)))
                Text(row.name, fontSize = 12.sp, color = InkText)
                Text(
                    "${row.count} $unit · ${(row.count * 100f / total).roundToInt()}%",
                    fontSize = 11.sp, color = Text2
                )
            }
        }
    }
}

@Composable
private fun YearColumns(rows: List<CountRow>, entered: Boolean) {
    if (rows.isEmpty()) {
        Text("暂无购入年份", fontSize = 12.sp, color = Text3)
        return
    }
    val asc = rows.sortedBy { it.name }
    val max = asc.maxOf { it.count }.coerceAtLeast(1)
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        asc.forEachIndexed { i, row ->
            val frac by animateFloatAsState(
                targetValue = if (entered) row.count.toFloat() / max else 0f,
                animationSpec = tween(600, delayMillis = i * 30, easing = Motion.Decelerate),
                label = "yearBar"
            )
            Column(
                Modifier.width(34.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text("${row.count}", fontSize = 10.sp, color = Text2)
                Box(Modifier.height(76.dp), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier.width(16.dp).height((6f + 70f * frac).dp)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 1.dp, bottomEnd = 1.dp))
                            .background(ChartHues[0])
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
                Text(row.name, fontSize = 9.5.sp, color = Text2, maxLines = 1)
            }
        }
    }
}

// ============================ 各统计分区 ============================

@Composable
private fun NibCard(stats: PenStats, entered: Boolean) {
    val top = stats.nibCatRows.firstOrNull()
    StatSection("笔尖结构", top?.let { "最多：${it.name} ${it.count} 支" }) {
        SubTitle("金尖 / 钢尖")
        SegmentedBar(stats.nibCatRows, "支", entered, ::nibCatHue)
        SubTitle("材质细分")
        BarList(stats.nibMatRows, "支", entered, color = ChartHues[2])
        SubTitle("粗细偏好")
        BarList(stats.nibSizeRows.take(8), "支", entered, color = ChartHues[0])
    }
}

@Composable
private fun InkUsageCard(stats: PenStats, entered: Boolean) {
    StatSection("在用墨水", "${stats.inked} 支已上墨") {
        SubTitle("墨水品牌")
        BarList(stats.inkBrandRows, "支", entered, color = ChartHues[1], emptyText = "还没有钢笔上墨")
        SubTitle("墨色")
        BarList(stats.inkColorRows.take(8), "支", entered, color = ChartHues[3], emptyText = "还没有记录墨色")
    }
}

@Composable
private fun InkCountCard(stats: PenStats, entered: Boolean) {
    StatSection("上墨次数", "累计 ${stats.totalInkCount} 次") {
        if (stats.inkCountRows.isEmpty()) {
            Text("还没有钢笔记录过「上墨次数」", fontSize = 12.sp, color = Text3)
        } else {
            Text(
                if (stats.avgInkedDays != null) "有上墨日期的钢笔距上次上墨平均 ${stats.avgInkedDays} 天" else "",
                fontSize = 11.sp, color = Text3
            )
            BarList(stats.inkCountRows, "次", entered, color = ChartHues[4], showExtra = true)
        }
    }
}

@Composable
private fun YearCard(stats: PenStats, entered: Boolean) {
    val subtitle = buildString {
        append("${stats.withDate} 支有购入日期")
        stats.spanDays?.let { append(" · 陪伴 $it 天") }
    }
    StatSection("入手年份", subtitle) {
        YearColumns(stats.yearRows, entered)
        if (stats.earliestDate.isNotBlank()) {
            Text("最早入手：${stats.earliestDate}", fontSize = 11.sp, color = Text3)
        }
    }
}

private fun formatCapacity(ml: Double): String = when {
    ml <= 0.0 -> "—"
    abs(ml - Math.round(ml)) < 0.05 -> "${Math.round(ml)}"
    else -> String.format(Locale.CHINA, "%.1f", ml)
}

@Composable
private fun InkCollectionCard(stats: PenStats, entered: Boolean) {
    StatSection("墨水收藏", "${stats.inkBrandCount} 个品牌 · ${stats.inkColorCount} 种颜色") {
        if (stats.inkTotal == 0) {
            Text("还没有收藏墨水", fontSize = 12.sp, color = Text3)
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CollectionTile("总瓶数", "${stats.inkTotal}", "瓶", Modifier.weight(1f))
                CollectionTile("总容量", formatCapacity(stats.inkCapacityMl), "ml", Modifier.weight(1f))
                CollectionTile("多瓶同款", "${stats.inkMultiBottle}", "款", Modifier.weight(1f))
            }
            SubTitle("品牌分布")
            BarList(stats.inkCollectionBrandRows, "瓶", entered, color = ChartHues[1])
            SubTitle("颜色分布")
            BarList(stats.inkCollectionColorRows.take(8), "瓶", entered, color = ChartHues[3])
            if (stats.inkTopBottle.isNotEmpty()) {
                SubTitle("多瓶同款")
                BarList(stats.inkTopBottle, "瓶", entered, color = ChartHues[2], showExtra = true)
            }
        }
    }
}

@Composable
private fun CollectionTile(label: String, value: String, unit: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.clip(shape).background(CardBg).border(1.dp, LineSoft, shape)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                value, fontFamily = Fonts.Serif, fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                color = InkText, maxLines = 1
            )
            Text(unit, fontSize = 10.sp, color = Text3, modifier = Modifier.padding(bottom = 3.dp))
        }
        Text(label, fontSize = 11.sp, color = Text2, maxLines = 1)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompletenessCard(stats: PenStats) {
    if (stats.count == 0) return
    StatSection("数据完整度", if (stats.completeness.isEmpty()) "全部字段已填写完整" else "还可以继续补充的条目") {
        if (stats.completeness.isEmpty()) {
            Text("没有待补充的数据，记录很完整", fontSize = 12.5.sp, color = GreenInk, fontWeight = FontWeight.Medium)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                stats.completeness.forEach { row ->
                    Row(
                        Modifier.clip(RoundedCornerShape(999.dp)).background(CardBg)
                            .border(1.dp, LineSoft, RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(Modifier.size(5.dp).clip(CircleShape).background(Gold))
                        Text(row.name, fontSize = 12.sp, color = InkText)
                        Text("${row.count}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Brand)
                    }
                }
            }
        }
    }
}
