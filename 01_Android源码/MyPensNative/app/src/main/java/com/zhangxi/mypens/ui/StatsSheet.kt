package com.zhangxi.mypens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhangxi.mypens.data.Pen
import com.zhangxi.mypens.data.PenStats
import com.zhangxi.mypens.data.priceBucketRows

/**
 * 首页顶部的总览卡：总支数 / 总价 / 均价 / 中位数。
 * 统计口径固定为「全部未删除记录」，不随筛选变化，避免数字跳动误导。
 */
@Composable
fun OverviewCard(stats: PenStats, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(top = 12.dp)
            .shadow(4.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF23584A), Color(0xFF16382F))))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "收藏总览",
                color = Color(0xE8FFFFFF),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp,
                modifier = Modifier.weight(1f)
            )
            Text("统计 ›", color = Gold, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            Metric("总支数", "${stats.count}", "支", Modifier.weight(1f))
            MetricDivider()
            Metric("总价", stats.totalText, "", Modifier.weight(1.2f))
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            Metric("均价", stats.avgText, "", Modifier.weight(1f))
            MetricDivider()
            Metric("中位数", stats.medianText, "", Modifier.weight(1f))
        }
    }
}

@Composable
private fun Metric(label: String, value: String, unit: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, color = Color(0x9EFFFFFF), fontSize = 10.5.sp)
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            if (unit.isNotEmpty()) {
                Spacer(Modifier.width(2.dp))
                Text(unit, color = Color(0xB3FFFFFF), fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun MetricDivider() {
    Box(
        Modifier.width(1.dp).height(30.dp)
            .background(Color(0x26FFFFFF))
            .padding(horizontal = 0.dp)
    )
}

/**
 * 统计面板。纯本地计算，不依赖网络与同步状态。
 */
@Composable
fun StatsSheet(pens: List<Pen>, onClose: () -> Unit) {
    val stats = androidx.compose.runtime.remember(pens) { PenStats.of(pens) }
    val priceRows = androidx.compose.runtime.remember(pens) { priceBucketRows(pens) }

    Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
        Row(
            Modifier.fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "统计",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = InkText,
                modifier = Modifier.weight(1f)
            )
            Box(
                Modifier.size(28.dp).clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFFF2F1EC))
                    .clickable { onClose() },
                contentAlignment = Alignment.Center
            ) {
                Text("✕", fontSize = 14.sp, color = Text2)
            }
        }
        HorizontalDivider(color = Line)

        Column(
            Modifier.fillMaxWidth().weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Text(
                "统计基于全部 ${stats.count} 支（不含已删除），与列表筛选无关",
                fontSize = 11.sp,
                color = Text3
            )
            Spacer(Modifier.height(14.dp))

            StatBlock("金额") {
                StatRow("总价", stats.totalText)
                StatRow("均价", stats.avgText)
                StatRow("中位数", stats.medianText)
            }

            StatBlock("价格区间") {
                val max = priceRows.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
                priceRows.forEach { (label, count) ->
                    BarRow(label, count, max, "支")
                }
            }

            StatBlock("笔尖分类") {
                BucketRows(stats.nibCatRows)
            }

            StatBlock("状态") {
                BucketRows(stats.statusRows)
            }

            StatBlock("品牌（前 10）") {
                BucketRows(stats.brandRows.take(10))
            }

            StatBlock("墨水品牌 · 型号（前 10）") {
                BucketRows(stats.inkRows.take(10))
            }

            StatBlock("价格 TOP 10") {
                if (stats.topPrice.isEmpty()) {
                    Text("暂无数据", fontSize = 12.sp, color = Text3)
                }
                val max = stats.topPrice.maxOfOrNull { it.priceCents }?.coerceAtLeast(1) ?: 1
                stats.topPrice.forEachIndexed { index, p ->
                    BarRow(
                        "${index + 1}. ${p.displayName}",
                        p.priceCents,
                        max,
                        p.price.ifBlank { "—" },
                        rawLabel = true
                    )
                }
            }

            Spacer(Modifier.height(26.dp))
        }
    }
}

@Composable
private fun StatBlock(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(3.dp).height(13.dp).background(Gold, RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(7.dp))
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = InkText)
        }
        Spacer(Modifier.height(9.dp))
        content()
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.5.sp, color = Text2, modifier = Modifier.weight(1f))
        Text(value, fontSize = 13.5.sp, color = InkText, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun BucketRows(rows: List<PenStats.Bucket>) {
    if (rows.isEmpty()) {
        Text("暂无数据", fontSize = 12.sp, color = Text3)
        return
    }
    val max = rows.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
    rows.forEach { row ->
        BarRow(row.name, row.count, max, "${row.count} 支 · ${row.amountText}")
    }
}

/**
 * 通用横向条形：左侧名称、右侧数值，条形宽度按 [value] / [max] 比例。
 */
@Composable
private fun BarRow(
    label: String,
    value: Int,
    max: Int,
    valueText: String,
    rawLabel: Boolean = false
) {
    val ratio = (value.toFloat() / max).coerceIn(0.04f, 1f)
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                fontSize = 12.sp,
                color = InkText,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (rawLabel) valueText else valueText,
                fontSize = 11.5.sp,
                color = Text2,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.fillMaxWidth().height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFFEDEAE1))
        ) {
            Box(
                Modifier.fillMaxWidth(ratio).fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(Brush.horizontalGradient(listOf(Brand, BrandLight)))
            )
        }
    }
}