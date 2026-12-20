package com.zhangxi.mypens.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zhangxi.mypens.data.Ink
import com.zhangxi.mypens.data.InkRules
import com.zhangxi.mypens.data.NibRules
import com.zhangxi.mypens.data.Pen
import com.zhangxi.mypens.data.formatPrice
import com.zhangxi.mypens.data.normalizedPenDate
import com.zhangxi.mypens.data.priceNum
import java.io.File
import java.util.Locale

private enum class FormDateField { PURCHASE, INKED }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormContent(
    initial: Pen?,
    allPens: List<Pen>,
    inks: List<Ink>,
    photoOf: (String) -> File,
    onCancel: () -> Unit,
    onSave: (Pen, Boolean) -> Unit,
    onImportPhoto: (Uri, (String?) -> Unit) -> Unit,
    onDiscardPhotos: (List<String>) -> Unit,
    showToast: (String) -> Unit
) {
    val key = initial?.id ?: "new"
    var brand by remember(key) { mutableStateOf(initial?.brand ?: "") }
    var model by remember(key) { mutableStateOf(initial?.model ?: "") }
    var nib by remember(key) { mutableStateOf(initial?.nib ?: "") }
    var nibCat by remember(key) {
        mutableStateOf(
            if (initial == null) "" else initial.nibCat.ifBlank { NibRules.catOf(initial.nibMat) }
        )
    }
    var nibNote by remember(key) {
        mutableStateOf(
            initial?.let { NibRules.noteLabel(it.nibMat, it.nibCat.ifBlank { NibRules.catOf(it.nibMat) }) } ?: ""
        )
    }
    var inkBrand by remember(key) { mutableStateOf(initial?.inkBrand ?: "") }
    var inkModel by remember(key) { mutableStateOf(initial?.inkModel ?: "") }
    var inkColor by remember(key) { mutableStateOf(initial?.inkColor ?: "") }
    var status by remember(key) { mutableStateOf(initial?.status?.ifBlank { "使用中" } ?: "使用中") }
    var date by remember(key) { mutableStateOf(initial?.date ?: "") }
    var inkedDate by remember(key) { mutableStateOf(initial?.inkedDate.orEmpty()) }
    var manufactureDate by remember(key) { mutableStateOf(initial?.manufactureDate.orEmpty()) }
    var dateError by remember(key) { mutableStateOf<String?>(null) }
    var price by remember(key) {
        mutableStateOf(
            initial?.price?.let { if (it.isBlank()) "" else String.format(Locale.CHINA, "%.2f", priceNum(it)) } ?: ""
        )
    }
    var feel by remember(key) { mutableStateOf(initial?.feel ?: "") }
    var note by remember(key) { mutableStateOf(initial?.note ?: "") }
    var photo by remember(key) { mutableStateOf(initial?.photo) }

    var pickerKind by remember { mutableStateOf<String?>(null) }
    var inkPickerOpen by remember { mutableStateOf(false) }
    var datePickerField by remember(key) { mutableStateOf<FormDateField?>(null) }
    var showStatusMenu by remember { mutableStateOf(false) }
    var showCatMenu by remember { mutableStateOf(false) }
    var showGoldMenu by remember { mutableStateOf(false) }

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
        val m = model.trim()
        if (b.isEmpty() && m.isEmpty()) {
            showToast("品牌和型号至少填一项")
            return
        }
        val inkedDateValue = normalizedPenDate(inkedDate, allowPartial = false) ?: run {
            dateError = "上墨时间无效，请重新选择"
            return
        }
        val manufactureDateValue = normalizedPenDate(manufactureDate, allowPartial = true) ?: run {
            dateError = "生产日期无效，请填写 YYYY、YYYY-MM 或 YYYY-MM-DD 格式的有效日期"
            return
        }
        var inkBrandValue = inkBrand.trim()
        var inkModelValue = inkModel.trim()
        var colorValue = inkColor.trim()
        if (status == "已落灰" || status == "已损坏") {
            inkBrandValue = InkRules.NO_INK
            inkModelValue = ""
            colorValue = InkRules.NO_COLOR
        }
        val mat = NibRules.normalizeInput(nibCat, nibNote, allPens)
        val pen = Pen(
            id = initial?.id ?: java.util.UUID.randomUUID().toString(),
            brand = b,
            model = m,
            nib = nib.trim(),
            nibMat = mat,
            nibCat = nibCat.trim().ifBlank { NibRules.catOf(mat) },
            inkBrand = inkBrandValue,
            inkModel = inkModelValue,
            inkColor = colorValue,
            status = status,
            date = date,
            inkedDate = inkedDateValue,
            manufactureDate = manufactureDateValue,
            price = if (price.isBlank()) "" else formatPrice(price),
            feel = feel.trim(),
            note = note.trim(),
            photo = photo,
            favorite = initial?.favorite ?: false,
            inkCount = initial?.inkCount ?: 0
        )
        saved.value = true
        onSave(pen, initial == null)
    }

    Column(Modifier.fillMaxWidth().fillMaxHeight(0.94f)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (initial == null) "添加钢笔" else "编辑钢笔", style = Type.Title)
                Text(if (initial == null) "记下它的模样与脾气" else "更新这支笔的资料", fontSize = 11.5.sp, color = Text3)
            }
            CloseCircle(onClick = onCancel)
        }
        HorizontalDivider(color = LineSoft)

        Column(
            Modifier.fillMaxWidth().weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            FormSection("基本信息")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    FieldLabel("品牌 *")
                    AppTextField(brand, { brand = it }, "如：金豪")
                }
                Column(Modifier.weight(1f)) {
                    FieldLabel("型号 *")
                    AppTextField(model, { model = it }, "如：59")
                }
            }

            Spacer(Modifier.height(18.dp))
            FormSection("笔尖与墨水")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    FieldLabel("笔尖粗细")
                    AppTextField(
                        value = nib,
                        onValueChange = {},
                        placeholder = "点击选择",
                        onClick = { pickerKind = "nib" },
                        trailing = "▾"
                    )
                }
                Column(Modifier.weight(1f)) {
                    FieldLabel("笔尖")
                    Box {
                        AppTextField(
                            value = nibCat,
                            onValueChange = {},
                            placeholder = "请选择",
                            onClick = { showCatMenu = true },
                            trailing = "▾"
                        )
                        DropdownMenu(
                            expanded = showCatMenu,
                            onDismissRequest = { showCatMenu = false },
                            containerColor = MenuBg,
                    border = BorderStroke(1.dp, GoldLine),
                    shadowElevation = 18.dp,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            listOf("", "金尖", "钢尖").forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(if (option.isEmpty()) "请选择" else option, fontSize = 14.sp) },
                                    onClick = {
                                        showCatMenu = false
                                        if (option != nibCat) {
                                            nibCat = option
                                            nibNote = ""
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = nibCat.isNotBlank(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(Modifier.padding(top = 9.dp)) {
                    Text(
                        "备注",
                        fontSize = 11.sp,
                        color = Text3,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 2.dp, bottom = 5.dp)
                    )
                    if (nibCat == "金尖") {
                        // 金尖只从固定菜单里选，不再手填；历史遗留的非标准值也列出来，避免编辑时被改掉
                        val goldOptions = remember(nibNote) {
                            if (nibNote.isNotBlank() && nibNote !in NibRules.GOLD_OPTIONS) {
                                listOf(nibNote) + NibRules.GOLD_OPTIONS
                            } else {
                                NibRules.GOLD_OPTIONS
                            }
                        }
                        Box {
                            AppTextField(
                                value = nibNote,
                                onValueChange = {},
                                placeholder = "点击选择",
                                onClick = { showGoldMenu = true },
                                trailing = "▾"
                            )
                            DropdownMenu(
                                expanded = showGoldMenu,
                                onDismissRequest = { showGoldMenu = false },
                                containerColor = MenuBg,
                    border = BorderStroke(1.dp, GoldLine),
                    shadowElevation = 18.dp,
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                goldOptions.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option, fontSize = 14.sp) },
                                        onClick = {
                                            showGoldMenu = false
                                            nibNote = option
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        AppTextField(nibNote, { nibNote = it }, "可选，如 半句 / 钛尖")
                    }
                }
            }

            Spacer(Modifier.height(11.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1.25f)) {
                    FieldLabel("墨水")
                    AppTextField(
                        value = if (inkBrand == InkRules.NO_INK) {
                            InkRules.NO_INK
                        } else {
                            listOf(
                                InkRules.join(inkBrand, inkModel),
                                inkColor.takeUnless { it == InkRules.NO_COLOR }.orEmpty()
                            ).filter { it.isNotBlank() }.joinToString(" · ")
                        },
                        onValueChange = {},
                        placeholder = "点击选择",
                        onClick = { inkPickerOpen = true },
                        trailing = "▾"
                    )
                }
                Column(Modifier.weight(1f)) {
                    FieldLabel("上墨时间")
                    AppTextField(
                        value = inkedDate,
                        onValueChange = {},
                        placeholder = "点击选择",
                        onClick = { datePickerField = FormDateField.INKED },
                        trailing = "▾"
                    )
                }
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (inkBrand.isNotBlank() && inkBrand != InkRules.NO_INK) {
                    OutlineChip("清空墨水") {
                        inkBrand = ""
                        inkModel = ""
                        inkColor = ""
                    }
                }
                if (inkedDate.isNotBlank()) {
                    OutlineChip("清空上墨时间") {
                        inkedDate = ""
                        dateError = null
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            FormSection("状态与购入")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    FieldLabel("状态")
                    Box {
                        AppTextField(
                            value = status,
                            onValueChange = {},
                            placeholder = "使用中",
                            onClick = { showStatusMenu = true },
                            trailing = "▾"
                        )
                        DropdownMenu(
                            expanded = showStatusMenu,
                            onDismissRequest = { showStatusMenu = false },
                            containerColor = MenuBg,
                    border = BorderStroke(1.dp, GoldLine),
                    shadowElevation = 18.dp,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            listOf("使用中", "已落灰", "已损坏").forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option, fontSize = 14.sp) },
                                    onClick = {
                                        showStatusMenu = false
                                        status = option
                                        if (option == "已落灰" || option == "已损坏") {
                                            // 落灰 / 损坏必然是未上墨
                                            inkBrand = InkRules.NO_INK
                                            inkModel = ""
                                            inkColor = InkRules.NO_COLOR
                                        } else {
                                            if (inkBrand == InkRules.NO_INK) inkBrand = ""
                                            if (inkColor == InkRules.NO_COLOR) inkColor = ""
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    FieldLabel("购入时间")
                    AppTextField(
                        value = date,
                        onValueChange = {},
                        placeholder = "点击选择",
                        onClick = { datePickerField = FormDateField.PURCHASE },
                        trailing = "▾"
                    )
                }
            }

            FieldLabel("价格（元）")
            AppTextField(price, { price = it }, "0.00", keyboardType = KeyboardType.Decimal)

            FieldLabel("生产日期")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTextField(
                    value = manufactureDate,
                    onValueChange = {
                        manufactureDate = it
                        dateError = null
                    },
                    placeholder = "YYYY / YYYY-MM / YYYY-MM-DD",
                    modifier = Modifier.weight(1f)
                )
                if (manufactureDate.isNotEmpty()) {
                    OutlineChip("清空") {
                        manufactureDate = ""
                        dateError = null
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            FormSection("使用记录")
            FieldLabel("使用感受")
            AppTextField(feel, { feel = it }, "写点什么…", singleLine = false, minHeight = 64)

            FieldLabel("备注")
            AppTextField(note, { note = it }, "如：和另一支互换笔尖、购买渠道…", singleLine = false, minHeight = 56)

            FieldLabel("图片")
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
                            Text("＋", fontSize = 18.sp, color = Text3)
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
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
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

    val activeDateField = datePickerField
    if (activeDateField != null) {
        val isInkedDate = activeDateField == FormDateField.INKED
        val pickerDate = if (isInkedDate) {
            normalizedPenDate(inkedDate, allowPartial = false).orEmpty()
        } else {
            date
        }
        val defaultYears = DatePickerDefaults.YearRange
        val inkedYear = if (isInkedDate) pickerDate.take(4).toIntOrNull() else null
        val pickerYears = if (inkedYear == null) defaultYears else {
            minOf(inkedYear, defaultYears.first)..maxOf(inkedYear, defaultYears.last)
        }
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = dateToMillis(pickerDate),
            yearRange = pickerYears
        )
        DatePickerDialog(
            onDismissRequest = { datePickerField = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        if (isInkedDate) {
                            inkedDate = millisToDate(it)
                            dateError = null
                        } else {
                            date = millisToDate(it)
                        }
                    }
                    datePickerField = null
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { datePickerField = null }) { Text("取消") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (inkPickerOpen) {
        InkPickerDialog(
            inks = inks,
            currentBrand = inkBrand,
            currentModel = inkModel,
            currentColor = inkColor,
            onPick = { ink ->
                inkBrand = ink.brand
                inkModel = ink.model
                inkColor = ink.color
                inkPickerOpen = false
            },
            onClear = {
                inkBrand = ""
                inkModel = ""
                inkColor = ""
                inkPickerOpen = false
            },
            onDismiss = { inkPickerOpen = false }
        )
    }

    val kind = pickerKind
    if (kind != null) {
        PickerSheet(
            kind = kind,
            allPens = allPens,
            current = nib,
            onPick = { value, _ ->
                nib = value
                pickerKind = null
            },
            onDismiss = { pickerKind = null }
        )
    }
}
