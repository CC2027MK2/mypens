package com.zhangxi.mypens.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zhangxi.mypens.data.GoldNib
import com.zhangxi.mypens.data.Ink
import com.zhangxi.mypens.data.Pen
import com.zhangxi.mypens.data.PenChange
import com.zhangxi.mypens.data.daysSince
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ============================ 详情面板 ============================

@Composable
fun DetailContent(
    pen: Pen,
    photo: File?,
    nib: GoldNib? = null,
    nibPhoto: File? = null,
    history: List<PenChange>,
    onToggleFav: () -> Unit,
    onUndo: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCleanNoInkChange: () -> Unit,
    onCleanNoReink: () -> Unit,
    onInkCount: () -> Unit,
    onPhotoClick: () -> Unit,
    onClose: () -> Unit,
    inks: List<Ink> = emptyList(),
    onReplaceInk: (Ink) -> Unit = {}
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmClean by remember { mutableStateOf(false) }
    var askReink by remember { mutableStateOf(false) }
    var askInkChange by remember { mutableStateOf(false) }
    var replaceInkPickerOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }

    // 入场：内容淡入上浮
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(40)
        entered = true
    }
    val enterAlpha by animateFloatAsState(if (entered) 1f else 0f, tween(340, easing = Motion.Decelerate), label = "detailAlpha")
    val enterShift by animateFloatAsState(if (entered) 0f else 18f, Motion.springSoft(), label = "detailShift")

    // 最爱按钮的弹跳
    val favScale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pen.favorite) {
        if (entered) {
            favScale.animateTo(1.34f, tween(110))
            favScale.animateTo(1f, Motion.springBouncy())
        }
    }

    // 「上墨 +1」计数跳动
    val countScale = remember { Animatable(1f) }
    LaunchedEffect(pen.inkCount) {
        if (entered && pen.inkCount > 0) {
            countScale.animateTo(1.22f, tween(100))
            countScale.animateTo(1f, Motion.springBouncy())
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .graphicsLayer { alpha = enterAlpha; translationY = enterShift.dp.toPx() }
        ) {
            // ── 顶部主图 ──
            if (photo != null) {
                val photoInteraction = remember { MutableInteractionSource() }
                Box(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(256.dp)
                        .pressScale(photoInteraction, 0.985f)
                        .shadow(8.dp, RoundedCornerShape(22.dp))
                        .clip(RoundedCornerShape(22.dp)).background(CardBg)
                        .clickable(interactionSource = photoInteraction, indication = null, role = Role.Button, onClick = onPhotoClick),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(photo, "查看钢笔照片", Modifier.fillMaxWidth(), contentScale = ContentScale.Crop)
                    Row(
                        Modifier.align(Alignment.BottomEnd).padding(10.dp)
                            .clip(Shape.Chip).background(Color(0xCC1E1B18)).padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Canvas(Modifier.size(11.dp)) { drawGlyph(Glyph.SEARCH, Color.White) }
                        Text("查看原图", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            } else {
                Box(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(132.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.linearGradient(CardGradient))
                        .drawBehind {
                            val c = Offset(size.width * 0.84f, size.height * 0.28f)
                            listOf(44f, 80f, 116f).forEachIndexed { i, r ->
                                drawCircle(Color.White.copy(alpha = 0.06f - i * 0.015f), r.dp.toPx(), c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.2.dp.toPx()))
                            }
                            drawCircle(Gold.copy(alpha = 0.22f), 4.dp.toPx(), Offset(size.width * 0.70f, size.height * 0.72f))
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(Modifier.size(56.dp)) { drawNibMark(GoldSoft) }
                }
            }

            // ── 标题区 ──
            Row(
                Modifier.fillMaxWidth().padding(start = 22.dp, end = 10.dp, top = 16.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (pen.brand.isNotBlank()) {
                        Text(pen.brand, style = Type.Eyebrow, color = Brand, letterSpacing = 0.8.sp)
                    }
                    Text(
                        pen.model.ifBlank { "未命名" },
                        style = Type.Display
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusBadge(pen.status)
                        val days = daysSince(pen.date)
                        if (days != null) {
                            Text(
                                if (days == 0) "今天入手" else "已陪伴 ${days} 天",
                                fontSize = 11.5.sp, color = Text2
                            )
                        }
                    }
                }
                Box(
                    Modifier.size(54.dp)
                        .glassSurface(CircleShape, goldEdge = if (pen.favorite) 0.75f else 0.28f),
                    contentAlignment = Alignment.Center
                ) {
                    FavoriteHeart(
                        filled = pen.favorite,
                        size = 30.dp,
                        onToggle = { onToggleFav() }
                    )
                }
            }

            // ── 参数卡 ──
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    .shadow(1.5.dp, RoundedCornerShape(20.dp))
                    .clip(RoundedCornerShape(20.dp)).background(CardBg)
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("钢笔档案", style = Type.Section)
                    Spacer(Modifier.weight(1f))
                    if (history.isNotEmpty()) {
                        Row(
                            Modifier.clip(Shape.Chip).background(Surface3)
                                .clickable(role = Role.Button) { historyOpen = true }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Canvas(Modifier.size(11.dp)) { drawGlyph(Glyph.HISTORY, Text2) }
                            Text("${history.size} 条记录", fontSize = 10.5.sp, color = Text2, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    InfoCell("笔尖", pen.nibText, Modifier.weight(1f))
                    InfoCell("墨水品牌", pen.inkBrand, Modifier.weight(1f))
                }
                HorizontalDivider(color = LineSoft)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    InfoCell("墨水型号", pen.inkModel, Modifier.weight(1f))
                    InfoCell("墨水颜色", pen.inkColor, Modifier.weight(1f))
                }
                HorizontalDivider(color = LineSoft)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    val days = daysSince(pen.date)
                    val purchase = when (days) {
                        null -> pen.date
                        0 -> "${pen.date} · 今天"
                        else -> "${pen.date} · ${days}天"
                    }
                    InfoCell("购入时间", purchase, Modifier.weight(1f))
                    InfoCell("购入价格", pen.price, Modifier.weight(1f), valueColor = Brand)
                }
                if (pen.inkedDate.isNotBlank() || pen.manufactureDate.isNotBlank()) {
                    HorizontalDivider(color = LineSoft)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (pen.inkedDate.isNotBlank()) {
                            val inkedDays = daysSince(pen.inkedDate)
                            val inkedValue = when (inkedDays) {
                                null -> pen.inkedDate
                                0 -> "${pen.inkedDate} · 今天"
                                else -> "${pen.inkedDate} · ${inkedDays}天前"
                            }
                            InfoCell("上墨时间", inkedValue, Modifier.weight(1f))
                        }
                        if (pen.manufactureDate.isNotBlank()) {
                            InfoCell("生产日期", pen.manufactureDate, Modifier.weight(1f))
                        }
                    }
                }
                HorizontalDivider(color = LineSoft)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("上墨次数", fontSize = 12.sp, color = Text2)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "${pen.inkCount}",
                                fontSize = 21.sp, fontWeight = FontWeight.Bold, color = InkText,
                                modifier = Modifier.graphicsLayer { scaleX = countScale.value; scaleY = countScale.value }
                            )
                            Spacer(Modifier.width(3.dp))
                            Text("次", fontSize = 12.sp, color = Text2, modifier = Modifier.padding(bottom = 3.dp))
                        }
                    }
                    val inkInteraction = remember { MutableInteractionSource() }
                    Box(
                        Modifier.height(38.dp).pressScale(inkInteraction, 0.94f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(BrandSoft)
                            .clickable(interactionSource = inkInteraction, indication = null, role = Role.Button, onClick = onInkCount)
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Canvas(Modifier.size(12.dp)) { drawGlyph(Glyph.PLUS, Brand) }
                            Text("上墨 +1", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Brand)
                        }
                    }
                }
            }

            // ── 金尖档案：金尖钢笔对应的那枚笔尖（金量 / 粗细 / 写感 / 照片） ──
            if (nib != null) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp)
                        .shadow(1.5.dp, RoundedCornerShape(20.dp))
                        .clip(RoundedCornerShape(20.dp)).background(CardBg)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("金尖档案", style = Type.Section)
                        if (nib.karat.isNotBlank()) {
                            Box(
                                Modifier.clip(Shape.Chip).background(GoldSoft)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(nib.karat, fontSize = 10.5.sp, color = GoldDeep, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Text("来自笔尖档案", fontSize = 10.5.sp, color = Text3)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            Modifier.size(64.dp).clip(RoundedCornerShape(14.dp))
                                .background(Brush.linearGradient(listOf(ThumbStart, ThumbEnd))),
                            contentAlignment = Alignment.Center
                        ) {
                            if (nibPhoto != null) {
                                AsyncImage(
                                    model = nibPhoto,
                                    contentDescription = "笔尖照片",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Canvas(Modifier.size(34.dp)) { drawNibMark(Brand.copy(alpha = 0.55f)) }
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                nib.displayName,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = InkText
                            )
                            if (nib.specText.isNotBlank()) {
                                Text(nib.specText, fontSize = 12.5.sp, color = Brand, fontWeight = FontWeight.Medium)
                            }
                            if (nib.feel.isNotBlank()) {
                                Text(nib.feel, fontSize = 13.sp, color = Text2, lineHeight = 20.sp)
                            } else if (nib.specText.isBlank()) {
                                Text("未填写金量 / 粗细 / 写感", fontSize = 12.sp, color = Text3)
                            }
                        }
                    }
                }
            }

            // ── 感受与备注 ──
            if (pen.feel.isNotBlank() || pen.note.isNotBlank()) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp)
                        .clip(RoundedCornerShape(20.dp)).background(CardBg)
                        .drawBehind {
                            // 左侧书本装订线
                            drawRoundRect(Gold.copy(alpha = 0.55f), Offset(0f, 16.dp.toPx()), Size(3.dp.toPx(), size.height - 32.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx()))
                        }
                        .padding(start = 18.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (pen.feel.isNotBlank()) NoteBlock("使用感受", pen.feel)
                    if (pen.note.isNotBlank()) {
                        if (pen.feel.isNotBlank()) HorizontalDivider(color = LineSoft)
                        NoteBlock("备注", pen.note)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }

        // ── 底部操作栏 ──
        HorizontalDivider(color = Line)
        Row(
            Modifier.fillMaxWidth().background(SheetBg).padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                val moreInteraction = remember { MutableInteractionSource() }
                Box(
                    Modifier.height(46.dp).pressScale(moreInteraction, 0.93f).clip(RoundedCornerShape(14.dp))
                        .background(Surface3)
                        .clickable(interactionSource = moreInteraction, indication = null, role = Role.Button) { moreOpen = true }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Canvas(Modifier.size(16.dp)) { drawGlyph(Glyph.MORE, Text2) }
                        Text("更多", fontSize = 13.sp, color = Text2, fontWeight = FontWeight.Medium)
                    }
                }
                DropdownMenu(
                    expanded = moreOpen,
                    onDismissRequest = { moreOpen = false },
                    containerColor = MenuBg,
                    border = BorderStroke(1.dp, GoldLine),
                    shadowElevation = 18.dp,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    DropdownMenuItem(
                        text = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Canvas(Modifier.size(14.dp)) { drawGlyph(Glyph.HISTORY, Text2) }; Text(if (history.isEmpty()) "修改历史" else "修改历史（${history.size}）", fontSize = 14.sp) } },
                        onClick = { moreOpen = false; historyOpen = true }
                    )
                    DropdownMenuItem(
                        text = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Canvas(Modifier.size(14.dp)) { drawGlyph(Glyph.TRASH, Danger) }; Text("删除钢笔", color = Danger, fontSize = 14.sp) } },
                        onClick = { moreOpen = false; confirmDelete = true }
                    )
                }
            }
            Box(
                Modifier.height(46.dp).pressScale(remember { MutableInteractionSource() }.also { }, 0.93f),
                contentAlignment = Alignment.Center
            ) {}
            Spacer(Modifier.weight(1f))
            val closeInteraction = remember { MutableInteractionSource() }
            Box(
                Modifier.height(46.dp).pressScale(closeInteraction, 0.93f).clip(RoundedCornerShape(14.dp))
                    .clickable(interactionSource = closeInteraction, indication = null, role = Role.Button, onClick = onClose)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("关闭", color = Text2, fontSize = 14.sp)
            }
            val cleanInteraction = remember { MutableInteractionSource() }
            Box(
                Modifier.height(46.dp).pressScale(cleanInteraction, 0.94f).clip(RoundedCornerShape(14.dp))
                    .background(BrandSoft)
                    .clickable(interactionSource = cleanInteraction, indication = null, role = Role.Button) { confirmClean = true }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("清洗", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = Brand)
            }
            SheetButton("编辑", Brand, Color.White, Modifier.width(98.dp), primary = true, height = 46, onClick = onEdit)
        }
    }

    // ── 清洗：二级确认 → 先问是否上墨 → 上墨才问是否更换墨水 ──
    if (confirmClean) {
        ConfirmDialog(
            title = "清洗钢笔",
            text = "确定清洗「${pen.brand} ${pen.model}」吗？",
            confirmText = "确定",
            onConfirm = { confirmClean = false; askReink = true },
            onDismiss = { confirmClean = false }
        )
    }
    if (askReink) {
        ConfirmDialog(
            title = "清洗后是否上墨",
            text = "不上墨会把这支笔标记为「已落灰」；上墨则继续选择是否更换墨水。",
            confirmText = "不上墨",
            dismissText = "上墨",
            onConfirm = { askReink = false; onCleanNoReink() },
            onDismiss = { askReink = false; askInkChange = true },
            onDismissRequest = { askReink = false }
        )
    }
    if (askInkChange) {
        ConfirmDialog(
            title = "是否更换墨水",
            text = "未更换墨水时，上墨时间会重置为今天；更换墨水时直接选择新墨水。",
            confirmText = "未更换墨水",
            dismissText = "更换墨水",
            onConfirm = { askInkChange = false; onCleanNoInkChange() },
            onDismiss = { askInkChange = false; replaceInkPickerOpen = true },
            onDismissRequest = { askInkChange = false }
        )
    }
    if (replaceInkPickerOpen) {
        InkPickerDialog(
            inks = inks,
            currentBrand = pen.inkBrand,
            currentModel = pen.inkModel,
            currentColor = pen.inkColor,
            onPick = { ink ->
                replaceInkPickerOpen = false
                onReplaceInk(ink)
            },
            onClear = {},
            onDismiss = { replaceInkPickerOpen = false },
            allowClear = false
        )
    }

    // ── 二级面板：修改历史 ──
    if (historyOpen) {
        AppSheet(onDismiss = { historyOpen = false }, containerColor = SheetBg) { close ->
            HistorySheet(history, onUndo, onClose = close)
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "删除钢笔",
            text = "确定删除「${pen.brand} ${pen.model}」吗？此操作不可恢复。",
            confirmText = "删除",
            confirmColor = Danger,
            onConfirm = { confirmDelete = false; onDelete() },
            onDismiss = { confirmDelete = false }
        )
    }
}

/** 统一确认对话框：与整体一致的圆角与按钮触感 */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissText: String = "取消",
    confirmColor: Color = Brand,
    onDismissRequest: (() -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismissRequest ?: onDismiss,
        title = { Text(title, style = Type.Title.copy(fontSize = 18.sp, lineHeight = 24.sp)) },
        text = { Text(text, style = Type.BodySm, color = Text2) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmText, color = confirmColor, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(dismissText, color = Text2) }
        },
        containerColor = SheetBg,
        shape = RoundedCornerShape(24.dp)
    )
}

@Composable
private fun InfoCell(
    label: String,
    value: String,
    modifier: Modifier,
    valueColor: Color = InkText
) {
    Column(modifier.padding(vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, fontSize = 11.5.sp, color = Text3, letterSpacing = 0.3.sp)
        Text(
            value.ifBlank { "未记录" },
            fontSize = 15.sp,
            lineHeight = 20.sp,
            color = if (value.isBlank()) Text3 else valueColor,
            fontWeight = if (value.isBlank()) FontWeight.Normal else FontWeight.SemiBold
        )
    }
}

@Composable
private fun NoteBlock(label: String, text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(5.dp).clip(CircleShape).background(Gold))
            Text(label, fontSize = 12.sp, color = Brand, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp)
        }
        Text(text, fontSize = 14.sp, color = InkText, lineHeight = 22.sp)
    }
}

/** 二级面板：修改历史 + 撤销 */
@Composable
private fun HistorySheet(
    history: List<PenChange>,
    onUndo: () -> Unit,
    onClose: () -> Unit
) {
    val displayed = history.take(20)
    Column(Modifier.fillMaxWidth().fillMaxHeight(0.88f)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("修改历史", style = Type.Title)
                Text(
                    when {
                        history.isEmpty() -> "这支笔还没有修改记录"
                        history.size > displayed.size -> "共 ${history.size} 条 · 显示最近 ${displayed.size} 条"
                        else -> "共 ${history.size} 条"
                    },
                    fontSize = 11.5.sp, color = Text3
                )
            }
            if (history.isNotEmpty()) {
                val interaction = remember { MutableInteractionSource() }
                val press by androidx.compose.runtime.remember { mutableStateOf(false) }
                Box(
                    Modifier.pressScale(interaction, 0.94f)
                        .clip(Shape.Chip).background(BrandSoft)
                        .clickable(interactionSource = interaction, indication = null, role = Role.Button) { onUndo() }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Canvas(Modifier.size(12.dp)) { drawGlyph(Glyph.HISTORY, Brand) }
                        Text("撤销上一次", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Brand)
                    }
                }
            }
        }
        HorizontalDivider(color = LineSoft)
        Column(
            Modifier.fillMaxWidth().weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            if (history.isEmpty()) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Canvas(Modifier.size(34.dp)) { drawGlyph(Glyph.HISTORY, Text3) }
                    Text("暂无修改记录", fontSize = 13.sp, color = Text3)
                }
            }
            displayed.forEachIndexed { i, change ->
                HistoryRow(change, i == 0)
            }
            Spacer(Modifier.height(20.dp))
        }
        HorizontalDivider(color = LineSoft)
        Box(
            Modifier.fillMaxWidth().background(SheetBg)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            SheetButton("关闭", Surface3, InkText, Modifier.fillMaxWidth(), height = 44, onClick = onClose)
        }
    }
}

@Composable
private fun HistoryRow(change: PenChange, latest: Boolean) {
    val timeFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }
    val sourceLabel = when (change.source) {
        PenChange.SOURCE_UNDO -> "撤销"
        PenChange.SOURCE_SYNC -> "同步"
        PenChange.SOURCE_AGENT -> "接口"
        else -> "手动"
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // 时间线节点
        Column(Modifier.padding(top = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (latest) Brand else Line))
            Box(Modifier.width(1.5.dp).height(40.dp).background(LineSoft))
        }
        Column(Modifier.weight(1f).padding(bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    change.fieldLabel,
                    fontSize = 12.5.sp,
                    color = InkText,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Text("$sourceLabel · ${timeFmt.format(Date(change.at))}", fontSize = 10.5.sp, color = Text3)
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    change.before.ifBlank { "（空）" },
                    fontSize = 12.5.sp, color = Text3,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(" → ", fontSize = 12.sp, color = Gold)
                Text(
                    change.after.ifBlank { "（空）" },
                    fontSize = 12.5.sp, color = Brand, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }
    }
}
