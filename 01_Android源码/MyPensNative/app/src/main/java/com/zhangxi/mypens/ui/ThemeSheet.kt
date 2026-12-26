package com.zhangxi.mypens.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.Brush

/**
 * 主题配色面板：
 * 上面是成套的预设主题，下面可以自己挑主色、纸张底色和深浅模式。
 * 任何一项改动都会立刻套用到整个界面，并自动记住。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeSheet(onClose: () -> Unit) {
    val context = LocalContext.current
    val current = ThemeStore.palette
    val isPreset = Palettes.byId(current.id) != null

    // 自定义栏的初值：记住上次自定义的那套（预设主题也保留）
    var accent by remember { mutableStateOf(ThemeStore.customAccent) }
    var tone by remember { mutableStateOf(ThemeStore.customTone) }
    var dark by remember { mutableStateOf(ThemeStore.customDark) }

    // 根节点给确定高度（和其他面板一致），中间内容区再滚动；
    // 否则无界高度下 weight(fill=false) 会让布局与实际点击区域错位
    Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("主题配色", style = Type.Title)
                Text("换一套颜色，界面立刻跟着变", fontSize = 11.5.sp, color = Text3, fontFamily = Fonts.Sans)
            }
            CloseCircle(onClick = onClose)
        }
        HorizontalDivider(color = LineSoft)

        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("墨色主题")
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val columns = if (maxWidth >= 560.dp) 4 else 2
                    val gap = 10.dp
                    val cardWidth = (maxWidth - gap * (columns - 1)) / columns
                    FlowRow(
                        modifier = Modifier.selectableGroup(),
                        maxItemsInEachRow = columns,
                        horizontalArrangement = Arrangement.spacedBy(gap),
                        verticalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        Palettes.inkPresets.forEach { preset ->
                            PresetCard(
                                preset = preset,
                                selected = current.id == preset.id,
                                modifier = Modifier.width(cardWidth),
                                onClick = { ThemeStore.apply(context, preset) }
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("经典主题")
                FlowRow(
                    modifier = Modifier.selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Palettes.classicPresets.forEach { preset ->
                        PresetCard(
                            preset = preset,
                            selected = current.id == preset.id,
                            onClick = { ThemeStore.apply(context, preset) }
                        )
                    }
                }
            }

            // ── 自定义主色 ──
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("主色")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Accents.all.forEach { (name, color) ->
                        ColorDot(
                            color = color,
                            selected = !isPreset && accent == color,
                            label = name,
                            onClick = {
                                accent = color
                                ThemeStore.applyCustom(context, accent, tone, dark)
                            }
                        )
                    }
                }
            }

            // ── 纸张底色 ──
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("纸张底色")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Tones.all.forEach { item ->
                        ToneChip(
                            item = item,
                            dark = dark,
                            selected = !isPreset && tone.key == item.key,
                            onClick = {
                                tone = item
                                ThemeStore.applyCustom(context, accent, tone, dark)
                            }
                        )
                    }
                }
            }

            // ── 深浅模式 ──
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("深浅模式")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ModeChip("浅色", selected = !dark, modifier = Modifier.weight(1f)) {
                        dark = false
                        ThemeStore.applyCustom(context, accent, tone, false)
                    }
                    ModeChip("深色", selected = dark, modifier = Modifier.weight(1f)) {
                        dark = true
                        ThemeStore.applyCustom(context, accent, tone, true)
                    }
                }
            }

            // ── 首页背景动效 ──
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("首页背景动效")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ModeChip("水滴涟漪", selected = HomeFx.mode == HomeFx.RIPPLE, modifier = Modifier.weight(1f)) {
                        HomeFx.apply(context, HomeFx.RIPPLE)
                    }
                    ModeChip("墨染流体", selected = HomeFx.mode == HomeFx.INK, modifier = Modifier.weight(1f)) {
                        HomeFx.apply(context, HomeFx.INK)
                    }
                }
                if (HomeFx.mode == HomeFx.INK) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ModeChip("清空墨痕", selected = false, modifier = Modifier.weight(1f)) {
                            HomeFx.requestClear()
                        }
                    }
                    Text(
                        "没有自动落墨：手指在页面上滑动时，指尖才会带墨，并顺着滑动方向晕开",
                        fontSize = 11.sp,
                        color = Text3,
                        fontFamily = Fonts.Sans
                    )
                } else {
                    Text(
                        "右上角水滴落下，涟漪一圈圈散开",
                        fontSize = 11.sp,
                        color = Text3,
                        fontFamily = Fonts.Sans
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        Row(
            Modifier.fillMaxWidth().background(SheetBg).padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SheetButton("恢复默认", Surface3, InkText, Modifier.weight(1f), height = 46) {
                ThemeStore.apply(context, Palettes.Default)
            }
            SheetButton("完成", Brand, Color.White, Modifier.weight(1f), primary = true, height = 46, onClick = onClose)
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Row(
        modifier = Modifier.semantics { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.width(3.dp).height(13.dp).clip(RoundedCornerShape(2.dp)).background(Brand))
        Text(text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = InkText, fontFamily = Fonts.Sans, letterSpacing = 0.6.sp)
    }
}

/** 预设主题卡：迷你界面预览 + 名称 */
@Composable
private fun PresetCard(
    preset: Palette,
    selected: Boolean,
    modifier: Modifier = Modifier.width(92.dp),
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, Motion.springSnappy(), label = "presetPress")
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(if (selected) BrandSoft else Color.Transparent)
            .border(
                if (selected) 1.5.dp else 1.dp,
                if (selected) Gold else Line,
                shape
            )
            .selectable(
                selected = selected, interactionSource = interaction, indication = null,
                role = Role.RadioButton, onClick = onClick
            )
            .padding(7.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        MiniPreview(preset)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                preset.name,
                modifier = Modifier.weight(1f),
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = InkText,
                fontFamily = Fonts.Sans
            )
            if (selected) Canvas(Modifier.size(11.dp)) { drawGlyph(Glyph.CHECK, IconInk) }
        }
    }
}

/** 迷你界面：纸面 + 卡片 + 主色点 + 墨色标题条 */
@Composable
private fun MiniPreview(palette: Palette) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(Brush.linearGradient(listOf(palette.cardHi, palette.paper, palette.paperDeep)))
            .border(1.dp, palette.line, RoundedCornerShape(9.dp))
    ) {
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(5.dp)
                .fillMaxWidth()
                .height(16.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(palette.cardBg)
        )
        Box(
            Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
                .size(9.dp)
                .clip(CircleShape)
                .background(palette.brand)
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = 8.dp, end = 6.dp)
                .width(20.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(palette.inkText.copy(alpha = 0.7f))
        )
        // 图标色小圆点：换主题时图标颜色也跟着变
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp)
                .size(7.dp)
                .clip(CircleShape)
                .background(palette.icon)
        )
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 9.dp, bottom = 10.dp)
                .width(14.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(palette.gold)
        )
    }
}

@Composable
private fun ColorDot(color: Color, selected: Boolean, label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, Motion.springSnappy(), label = "dotPress")
    Box(
        Modifier
            .size(40.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(32.dp)) {
            drawCircle(color)
            if (selected) {
                drawCircle(Color.White, radius = size.minDimension / 2 - 4.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            }
        }
        if (selected) {
            Canvas(Modifier.size(13.dp)) { drawGlyph(Glyph.CHECK, Color.White) }
        }
    }
}

@Composable
private fun ToneChip(item: PaperTone, dark: Boolean, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, Motion.springSnappy(), label = "tonePress")
    val shape = RoundedCornerShape(12.dp)
    val tone = item.tone(dark)
    Row(
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(if (selected) BrandSoft else Color.Transparent)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) Gold else Line, shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(tone.paper)
                .border(1.dp, tone.line, CircleShape)
        )
        Text(
            item.name,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = InkText,
            fontFamily = Fonts.Sans
        )
    }
}

@Composable
private fun ModeChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, Motion.springSnappy(), label = "modePress")
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .height(44.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(if (selected) BrandSoft else Surface2)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) Gold else Line, shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) InkText else Text2,
            fontFamily = Fonts.Sans
        )
    }
}
