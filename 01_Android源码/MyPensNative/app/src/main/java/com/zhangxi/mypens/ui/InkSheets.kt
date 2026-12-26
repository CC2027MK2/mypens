package com.zhangxi.mypens.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zhangxi.mypens.data.Ink
import com.zhangxi.mypens.data.InkPurchase
import com.zhangxi.mypens.data.InkRules
import com.zhangxi.mypens.data.NibRules
import com.zhangxi.mypens.data.Pen
import com.zhangxi.mypens.data.formatPrice
import com.zhangxi.mypens.data.normalizedPenDate
import kotlinx.coroutines.delay
import java.io.File

/** 墨水列表行的紧凑副标题：省略日期、多瓶时只写「N 瓶」，避免在窄行里被截断 */
private fun inkRowMeta(ink: Ink): String = listOf(
    ink.color.trim(),
    ink.capacityText,
    if (ink.bottleCount > 1) "${ink.bottleCount} 瓶" else "",
    ink.latestPrice.trim()
).filter { it.isNotBlank() }.joinToString(" · ")

// ============================ 墨水收藏列表 ============================

@Composable
fun InkCollectionSheet(
    inks: List<Ink>,
    photoOf: (String) -> File,
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    onClose: () -> Unit
) {
    val sorted = remember(inks) { sortedInks(inks) }
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(30)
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("墨水收藏", style = Type.Title)
                    Row(
                        Modifier.clip(Shape.Chip).background(BrandSoft).padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("共 ${inks.size} 瓶", fontSize = 10.5.sp, color = Brand, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text("按品牌 · 型号 · 颜色排列", fontSize = 11.5.sp, color = Text3)
            }
            val addInteraction = remember { MutableInteractionSource() }
            Row(
                Modifier.pressScale(addInteraction, 0.93f)
                    .shadow(10.dp, Shape.Chip, ambientColor = Brand.copy(alpha = 0.4f), spotColor = Brand.copy(alpha = 0.55f))
                    .clip(Shape.Chip)
                    .background(Brush.verticalGradient(PrimaryGradient))
                    .clickable(interactionSource = addInteraction, indication = null, role = Role.Button, onClick = onAdd)
                    .padding(horizontal = 13.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(Modifier.size(12.dp).drawBehind { drawGlyph(Glyph.PLUS, Color.White) })
                Text("新增", fontSize = 12.5.sp, color = Color.White, fontWeight = FontWeight.SemiBold, fontFamily = Fonts.Sans)
            }
            CloseCircle(onClick = onClose)
        }
        HorizontalDivider(color = LineSoft)

        if (sorted.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().weight(1f).padding(horizontal = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    Modifier.size(64.dp).clip(CircleShape).background(BrandSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.size(28.dp).drawBehind { drawGlyph(Glyph.DROP, Brand) })
                }
                Spacer(Modifier.height(14.dp))
                Text("还没有墨水", color = InkText, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    "把常用墨水加进来，编辑钢笔时就能直接选，不用每次手填。",
                    fontSize = 12.5.sp,
                    color = Text2,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(16.dp))
                SheetButton(
                    text = "添加第一瓶墨水",
                    background = Brand2,
                    contentColor = Color.White,
                    primary = true,
                    height = 44,
                    onClick = onAdd
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp)
            ) {
                itemsIndexed(sorted, key = { _, ink -> ink.id }) { index, ink ->
                    // 错峰入场
                    var rowShown by remember(ink.id) { mutableStateOf(false) }
                    LaunchedEffect(ink.id) {
                        delay((index.coerceAtMost(8) * Motion.STAGGER_MS).toLong())
                        rowShown = true
                    }
                    val rowAlpha by androidx.compose.animation.core.animateFloatAsState(
                        if (rowShown) 1f else 0f, tween(Motion.NORMAL, easing = Motion.Decelerate), label = "inkRowAlpha"
                    )
                    val rowShift by androidx.compose.animation.core.animateFloatAsState(
                        if (rowShown) 0f else 16f, Motion.springSoft(), label = "inkRowShift"
                    )
                    val rowInteraction = remember { MutableInteractionSource() }
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .graphicsLayer {
                                alpha = rowAlpha
                                translationY = rowShift.dp.toPx()
                            }
                            .pressScale(rowInteraction, 0.975f)
                            .shadow(1.dp, RoundedCornerShape(18.dp))
                            .clip(RoundedCornerShape(18.dp))
                            .background(CardBg)
                            .clickable(interactionSource = rowInteraction, indication = null, role = Role.Button) { onEdit(ink.id) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            Modifier.size(54.dp).clip(RoundedCornerShape(14.dp))
                                .background(Brush.linearGradient(listOf(ThumbStart, ThumbEnd))),
                            contentAlignment = Alignment.Center
                        ) {
                            val photo = ink.photo
                            if (photo != null) {
                                AsyncImage(
                                    model = photoOf(photo),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text("墨", fontSize = 20.sp, color = Brand.copy(alpha = 0.55f), fontFamily = Fonts.Serif)
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                ink.displayName,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = InkText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                inkRowMeta(ink).ifBlank { "未补充颜色 / 价格 / 购入时间" },
                                fontSize = 12.sp,
                                color = Text2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        // 小墨滴：色卡里选的颜色优先，没有就按颜色名推断
                        InkDrop(InkColorStore.colorOf(ink.id) ?: inkSwatchColor(ink.color), 18.dp)
                        Row(
                            Modifier.clip(Shape.Chip).background(Surface3).padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("编辑", fontSize = 11.5.sp, color = Brand, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = LineSoft)
        Box(
            Modifier.fillMaxWidth().background(SheetBg)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            SheetButton(
                "关闭", Surface3, InkText,
                Modifier.fillMaxWidth(), height = 44, onClick = onClose
            )
        }
    }
}

// ============================ 墨水表单 ============================

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InkFormContent(
    initial: Ink?,
    photoOf: (String) -> File,
    onCancel: () -> Unit,
    onSave: (Ink, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    onImportPhoto: (Uri, (String?) -> Unit) -> Unit,
    onDiscardPhotos: (List<String>) -> Unit,
    showToast: (String) -> Unit
) {
    val key = initial?.id ?: "new"
    val context = LocalContext.current
    // 提前定好这瓶墨水的 id，色卡颜色才能在保存时按 id 记下来
    val inkId = remember(key) { initial?.id ?: java.util.UUID.randomUUID().toString() }
    var swatch by remember(key) { mutableStateOf(InkColorStore.colorOf(inkId)) }
    var brand by remember(key) { mutableStateOf(initial?.brand ?: "") }
    var model by remember(key) { mutableStateOf(initial?.model ?: "") }
    var color by remember(key) { mutableStateOf(initial?.color ?: "") }
    var capacity by remember(key) { mutableStateOf(initial?.capacityNumber ?: "") }
    // 每一瓶的购入时间与价格；第一条固定是首瓶
    val bottles = remember(key) {
        mutableStateListOf<InkPurchase>().apply {
            val existing = initial?.allPurchases.orEmpty()
            addAll(existing.ifEmpty { listOf(InkPurchase()) })
        }
    }
    var bottleDatePicker by remember { mutableStateOf<Int?>(null) }
    var photo by remember(key) { mutableStateOf(initial?.photo) }
    var dateError by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    val createdPhotos = remember(key) { mutableStateListOf<String>() }
    val saved = remember(key) { mutableStateOf(false) }

    DisposableEffect(key) {
        onDispose {
            if (!saved.value && createdPhotos.isNotEmpty()) {
                onDiscardPhotos(createdPhotos.toList())
            }
        }
    }

    val photoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            onImportPhoto(uri) { name ->
                if (name != null) {
                    photo = name
                    createdPhotos.add(name)
                    showToast("图片已就绪，点「保存」生效")
                }
            }
        }
    }

    fun commit() {
        val b = brand.trim()
        if (b.isEmpty()) {
            showToast("请填写墨水品牌")
            return
        }
        // 校验每一瓶的日期并统一价格格式
        val normalized = ArrayList<InkPurchase>(bottles.size)
        for ((index, bottle) in bottles.withIndex()) {
            val dateValue = normalizedPenDate(bottle.date, allowPartial = false) ?: run {
                dateError = "第 ${index + 1} 瓶的购入时间无效，请重新选择"
                return
            }
            normalized.add(
                InkPurchase(
                    date = dateValue,
                    price = if (bottle.price.isBlank()) "" else formatPrice(bottle.price)
                )
            )
        }
        val ink = Ink(
            id = inkId,
            brand = b,
            model = model.trim(),
            color = color.trim(),
            capacity = capacity.trim().let { if (it.isEmpty()) "" else "${it}ml" },
            photo = photo,
            date = normalized.first().date,
            price = normalized.first().price,
            purchases = normalized
        )
        saved.value = true
        InkColorStore.set(context, inkId, swatch)
        onSave(ink, initial == null)
    }

    Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
        Row(
            Modifier.fillMaxWidth()
                .padding(start = 20.dp, end = 14.dp, top = 2.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (initial == null) "添加墨水" else "编辑墨水", style = Type.Title)
                Text(if (initial == null) "记下这瓶墨水的来历" else "修改这瓶墨水的资料", fontSize = 11.5.sp, color = Text3)
            }
            CloseCircle(onClick = onCancel)
        }
        HorizontalDivider(color = LineSoft)

        Column(
            Modifier.fillMaxWidth().weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            FormSection("墨水信息")
            FieldLabel("品牌 *")
            AppTextField(brand, { brand = it }, "如：鸵鸟")

            FieldLabel("型号")
            AppTextField(model, { model = it }, "如：905")

            FieldLabel("颜色")
            AppTextField(color, { color = it }, "如：黑")

            // 墨水色卡：手动挑一个最接近这瓶墨水颜色的；用这瓶墨水的钢笔，卡片上的小墨滴就显示它。再点一次取消
            FieldLabel("墨水色卡（钢笔卡片上小墨滴的颜色）")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                INK_SWATCH_PALETTE.forEach { (name, swatchColor) ->
                    val selected = swatch == swatchColor
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(if (selected) 2.dp else 1.dp, if (selected) Gold else Line, CircleShape)
                            .clickable(role = Role.Button) { swatch = if (selected) null else swatchColor }
                            .semantics { contentDescription = "墨水色卡：$name" },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) Canvas(Modifier.size(13.dp)) { drawGlyph(Glyph.CHECK, Color.White) }
                    }
                }
            }

            FieldLabel("容量")
            AppTextField(
                value = capacity,
                onValueChange = { input ->
                    // 单位固定为 ml，这里只允许数字和一个小数点
                    capacity = input.filter { it.isDigit() || it == '.' }
                },
                placeholder = "如：50",
                keyboardType = KeyboardType.Decimal,
                suffix = "ml"
            )

            Spacer(Modifier.height(18.dp))
            FormSection("购入记录")
            bottles.forEachIndexed { index, bottle ->
                Column(
                    Modifier.fillMaxWidth().padding(top = 8.dp)
                        .clip(RoundedCornerShape(16.dp)).background(Surface2)
                        .drawBehind {
                            // 左侧序号色条
                            drawRoundRect(
                                if (index == 0) Brand else Gold.copy(alpha = 0.75f),
                                Offset(0f, 14.dp.toPx()),
                                androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height - 28.dp.toPx()),
                                androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx())
                            )
                        }
                        .padding(start = 14.dp, end = 10.dp, top = 4.dp, bottom = 10.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "第 ${index + 1} 瓶",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (index == 0) Brand else GoldDeep,
                            modifier = Modifier.weight(1f).padding(top = 8.dp)
                        )
                        if (index > 0) {
                            val delInteraction = remember { MutableInteractionSource() }
                            Box(
                                Modifier.pressScale(delInteraction, 0.92f).clip(RoundedCornerShape(8.dp))
                                    .clickable(interactionSource = delInteraction, indication = null, role = Role.Button) {
                                        bottles.removeAt(index)
                                        dateError = null
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Box(Modifier.size(12.dp).drawBehind { drawGlyph(Glyph.TRASH, Danger) })
                                    Text("删除", fontSize = 11.5.sp, color = Danger)
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            AppTextField(
                                value = bottle.date,
                                onValueChange = {},
                                placeholder = "购入时间",
                                onClick = { bottleDatePicker = index },
                                trailing = "▾"
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            AppTextField(
                                value = bottle.price,
                                onValueChange = { input ->
                                    bottles[index] = bottle.copy(price = input)
                                },
                                placeholder = "价格（元）",
                                keyboardType = KeyboardType.Decimal
                            )
                        }
                    }
                    if (bottle.date.isNotBlank()) {
                        OutlineChip("清空第 ${index + 1} 瓶的购入时间") {
                            bottles[index] = bottle.copy(date = "")
                            dateError = null
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            val addBottleInteraction = remember { MutableInteractionSource() }
            Row(
                Modifier.fillMaxWidth().pressScale(addBottleInteraction, 0.98f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(BrandSoft.copy(alpha = 0.6f))
                    .border(1.dp, Brand.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                    .clickable(interactionSource = addBottleInteraction, indication = null, role = Role.Button) {
                        bottles.add(InkPurchase())
                    }
                    .padding(vertical = 11.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(12.dp).drawBehind { drawGlyph(Glyph.PLUS, Brand) })
                Spacer(Modifier.width(6.dp))
                Text("再买一瓶（追加购入记录）", color = Brand, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }

            Spacer(Modifier.height(18.dp))
            FormSection("图片")
            val currentPhoto = photo
            if (currentPhoto != null) {
                Box(
                    Modifier.size(144.dp).shadow(3.dp, RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .background(ThumbStart),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = photoOf(currentPhoto),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                Box(
                    Modifier.size(144.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Surface2)
                        .border(1.dp, Line, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Surface3),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(Modifier.size(18.dp).drawBehind { drawGlyph(Glyph.INK, Text3) })
                        }
                        Text("未选择图片", fontSize = 11.5.sp, color = Text3)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetButton(
                    text = "选择图片",
                    background = Surface3,
                    contentColor = InkText,
                    modifier = Modifier.weight(1f),
                    height = 40,
                    onClick = { photoLauncher.launch("image/*") }
                )
                SheetButton(
                    text = "移除图片",
                    background = Surface3,
                    contentColor = InkText,
                    modifier = Modifier.weight(1f),
                    height = 40,
                    onClick = {
                        val removed = photo
                        photo = null
                        if (removed != null && createdPhotos.remove(removed)) {
                            onDiscardPhotos(listOf(removed))
                        }
                        showToast("已移除图片，点「保存」生效")
                    }
                )
            }
            if (initial != null) {
                Spacer(Modifier.height(18.dp))
                SheetButton(
                    text = "删除这瓶墨水",
                    background = DangerSoft,
                    contentColor = Danger,
                    modifier = Modifier.fillMaxWidth(),
                    height = 42,
                    onClick = { confirmDelete = true }
                )
            }
            Spacer(Modifier.height(16.dp))
        }

        HorizontalDivider(color = LineSoft)
        AnimatedVisibility(
            visible = dateError != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Text(
                dateError.orEmpty(),
                color = Danger,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp)
            )
        }
        Row(
            Modifier.fillMaxWidth().background(SheetBg)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SheetButton("取消", Surface3, InkText, Modifier.weight(1f), onClick = onCancel)
            SheetButton(
                text = "保存",
                background = Brand2,
                contentColor = Color.White,
                modifier = Modifier.weight(1f),
                primary = true,
                onClick = { commit() }
            )
        }
    }

    val pickingBottle = bottleDatePicker
    if (pickingBottle != null && pickingBottle in bottles.indices) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = dateToMillis(bottles[pickingBottle].date),
            yearRange = DatePickerDefaults.YearRange
        )
        DatePickerDialog(
            onDismissRequest = { bottleDatePicker = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        val idx = bottleDatePicker
                        if (idx != null && idx in bottles.indices) {
                            bottles[idx] = bottles[idx].copy(date = millisToDate(it))
                            dateError = null
                        }
                    }
                    bottleDatePicker = null
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { bottleDatePicker = null }) { Text("取消") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (confirmDelete && initial != null) {
        ConfirmDialog(
            title = "删除墨水",
            text = "「${initial.displayName}」会从墨水收藏里删除，已使用它的钢笔不受影响。",
            confirmText = "删除",
            confirmColor = Danger,
            onConfirm = {
                confirmDelete = false
                saved.value = true
                onDelete(initial.id)
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

// ============================ 墨水选择对话框 ============================

@Composable
fun InkPickerDialog(
    inks: List<Ink>,
    currentBrand: String,
    currentModel: String,
    currentColor: String,
    onPick: (Ink) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    allowClear: Boolean = true
) {
    val sorted = remember(inks) { sortedInks(inks) }
    val currentKey = Ink.contentKey(currentBrand, currentModel, currentColor)

    AppSheet(onDismiss = onDismiss, containerColor = SheetBg) { close ->
                Row(
                    Modifier.fillMaxWidth()
                        .padding(start = 20.dp, end = 14.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "选择墨水",
                        style = Type.Title,
                        modifier = Modifier.weight(1f)
                    )
                    CloseCircle(onClick = close)
                }
                HorizontalDivider(color = LineSoft)

                if (sorted.isEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 34.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            Modifier.size(56.dp).clip(CircleShape).background(BrandSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(Modifier.size(24.dp).drawBehind { drawGlyph(Glyph.DROP, Brand) })
                        }
                        Text(
                            "墨水收藏是空的。先回首页点「墨水」，把常用墨水加进来。",
                            fontSize = 13.sp,
                            color = Text3,
                            lineHeight = 19.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        Modifier.fillMaxWidth().heightIn(max = 400.dp).padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        itemsIndexed(sorted, key = { _, ink -> ink.id }) { _, ink ->
                            val selected = Ink.contentKey(ink.brand, ink.model, ink.color) == currentKey
                            val rowInteraction = remember { MutableInteractionSource() }
                            Row(
                                Modifier.fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .pressScale(rowInteraction, 0.98f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) BrandSoft else Color.Transparent)
                                    .clickable(interactionSource = rowInteraction, indication = null, role = Role.Button) { onPick(ink) }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) PrimaryFill else Surface3),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        ink.color.firstOrNull()?.toString()?.takeIf { it.isNotBlank() && ink.color != InkRules.NO_COLOR } ?: "墨",
                                        fontSize = 14.sp,
                                        color = if (selected) Color.White else Text2,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        ink.displayName,
                                        fontSize = 14.5.sp,
                                        color = if (selected) Brand else InkText,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (ink.detailText.isNotBlank()) {
                                        Text(
                                            ink.detailText,
                                            fontSize = 11.5.sp,
                                            color = if (selected) InkText else Text3,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (selected) {
                                    Box(Modifier.size(14.dp).drawBehind { drawGlyph(Glyph.CHECK, Brand) })
                                }
                            }
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 26.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (allowClear) {
                        SheetButton("不使用墨水", Surface3, Text2, Modifier.weight(1f), height = 44, onClick = onClear)
                    }
                    SheetButton("取消", BrandSoft, Brand, Modifier.weight(1f), height = 44, onClick = close)
                }
    }
}

// ============================ 笔尖粗细选择 ============================

data class PickEntry(
    val canon: String,
    val count: Int,
    val meta: String,
    val usualColor: String = ""
)

@Composable
fun PickerSheet(
    kind: String,
    allPens: List<Pen>,
    current: String,
    onPick: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val entries = remember(kind, allPens) { buildEntries(kind, allPens) }
    var newValue by remember { mutableStateOf("") }
    val currentKey = NibRules.normKey(current)
    val maxCount = remember(entries) { entries.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1 }

    AppSheet(onDismiss = onDismiss, containerColor = SheetBg) { close ->
                Row(
                    Modifier.fillMaxWidth()
                        .padding(start = 20.dp, end = 14.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        when (kind) {
                            "inkBrand" -> "选择墨水品牌"
                            else -> "笔尖粗细"
                        },
                        style = Type.Title,
                        modifier = Modifier.weight(1f)
                    )
                    CloseCircle(onClick = close)
                }
                HorizontalDivider(color = LineSoft)

                if (entries.isEmpty()) {
                    Text(
                        "还没有记录，直接在下面新增",
                        fontSize = 13.sp,
                        color = Text3,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                        textAlign = TextAlign.Center
                    )
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp).padding(horizontal = 12.dp, vertical = 6.dp)) {
                        itemsIndexed(entries, key = { _, it -> it.canon }) { index, entry ->
                            val selected = NibRules.normKey(entry.canon) == currentKey
                            // 条形宽度随条目依次展开
                            var barShown by remember(entry.canon) { mutableStateOf(false) }
                            LaunchedEffect(entry.canon) {
                                delay((index.coerceAtMost(8) * Motion.STAGGER_MS).toLong())
                                barShown = true
                            }
                            val barFraction by androidx.compose.animation.core.animateFloatAsState(
                                if (barShown) entry.count.toFloat() / maxCount else 0f,
                                tween(Motion.SLOW, easing = Motion.Emphasized), label = "pickBar"
                            )
                            val rowInteraction = remember { MutableInteractionSource() }
                            Row(
                                Modifier.fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .pressScale(rowInteraction, 0.98f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) BrandSoft else Color.Transparent)
                                    .clickable(interactionSource = rowInteraction, indication = null, role = Role.Button) { onPick(entry.canon, entry.usualColor) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            entry.canon,
                                            fontSize = 14.5.sp,
                                            color = if (selected) Brand else InkText,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            entry.meta,
                                            fontSize = 11.5.sp,
                                            color = if (selected) Brand.copy(alpha = 0.7f) else Text3
                                        )
                                    }
                                    // 流行度条：一眼看出哪个用得最多
                                    Box(
                                        Modifier.fillMaxWidth().height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(if (selected) Brand.copy(alpha = 0.14f) else Surface3)
                                    ) {
                                        Box(
                                            Modifier.fillMaxWidth(barFraction.coerceIn(0.04f, 1f)).height(4.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(if (selected) Brand else Brand.copy(alpha = 0.45f))
                                        )
                                    }
                                }
                                if (selected) {
                                    Box(Modifier.size(14.dp).drawBehind { drawGlyph(Glyph.CHECK, Brand) })
                                }
                            }
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 26.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppTextField(
                        value = newValue,
                        onValueChange = { newValue = it },
                        placeholder = if (kind == "inkBrand") "新增墨水品牌" else "新增粗细，如 XXF",
                        modifier = Modifier.weight(1f),
                        minHeight = 42
                    )
                    val addInteraction = remember { MutableInteractionSource() }
                    Box(
                        Modifier.height(42.dp).pressScale(addInteraction, 0.93f)
                            .clip(RoundedCornerShape(12.dp)).background(PrimaryFill)
                            .clickable(interactionSource = addInteraction, indication = null, role = Role.Button) {
                                val v = newValue.trim()
                                if (v.isEmpty()) return@clickable
                                onPick(v, "")
                                newValue = ""
                            }
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("添加", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
    }
}

fun buildEntries(kind: String, pens: List<Pen>): List<PickEntry> {
    val groups = LinkedHashMap<String, MutableList<Pen>>()
    val isInk = kind == "inkBrand"
    pens.forEach { pen ->
        val raw = (if (isInk) pen.inkBrand else pen.nib).trim()
        if (raw.isEmpty()) return@forEach
        if (isInk && raw == InkRules.NO_INK) return@forEach
        groups.getOrPut(NibRules.normKey(raw)) { mutableListOf() }.add(pen)
    }
    return groups.values.map { group ->
        val canon = (if (isInk) group.first().inkBrand else group.first().nib).trim()
        val color = if (isInk) usualColor(group) else ""
        val meta = if (isInk) {
            listOf(color, "${group.size} 支").filter { it.isNotBlank() }.joinToString(" · ")
        } else {
            "${group.size} 支"
        }
        PickEntry(canon = canon, count = group.size, meta = meta, usualColor = color)
    }.sortedWith(
        compareByDescending<PickEntry> { it.count }.thenBy { it.canon }
    )
}

fun usualColor(group: List<Pen>): String {
    val counts = LinkedHashMap<String, Int>()
    group.forEach { pen ->
        val c = pen.inkColor.trim()
        if (c.isNotEmpty() && c != InkRules.NO_COLOR) counts[c] = (counts[c] ?: 0) + 1
    }
    return counts.maxByOrNull { it.value }?.key ?: ""
}
