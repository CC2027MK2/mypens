package com.zhangxi.mypens.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zhangxi.mypens.data.GoldNib
import com.zhangxi.mypens.data.NibRules
import com.zhangxi.mypens.data.Pen
import com.zhangxi.mypens.data.sortedGoldNibs
import java.io.File

// ============================ 金尖缩略图 ============================

/** 笔尖档案缩略图：有照片显示照片，没有就画一枚笔尖占位 */
@Composable
fun NibThumb(
    nib: GoldNib,
    photoOf: (String) -> File,
    size: Dp,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(14.dp),
    modifier: Modifier = Modifier
) {
    Box(
        modifier.size(size).clip(shape).background(Brush.linearGradient(listOf(ThumbStart, ThumbEnd))),
        contentAlignment = Alignment.Center
    ) {
        val photo = nib.photo
        if (photo != null) {
            AsyncImage(
                model = photoOf(photo),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Canvas(Modifier.fillMaxSize(0.56f)) { drawNibMark(Brand.copy(alpha = 0.55f)) }
        }
    }
}

// ============================ 笔尖档案列表 ============================

@Composable
fun GoldNibCollectionSheet(
    nibs: List<GoldNib>,
    photoOf: (String) -> File,
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    onClose: () -> Unit
) {
    val sorted = remember(nibs) { sortedGoldNibs(nibs) }

    Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f)) {
        Row(
            Modifier.fillMaxWidth()
                .padding(start = 20.dp, end = 14.dp, top = 2.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("笔尖档案", style = Type.Title)
                    Row(
                        Modifier.clip(Shape.Chip).background(BrandSoft).padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("共 ${nibs.size} 枚金尖", fontSize = 10.5.sp, color = Brand, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text("金量 · 粗细 · 写感 · 照片，金尖钢笔自动带入", fontSize = 11.5.sp, color = Text3)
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
                Box(Modifier.size(12.dp)) {
                    Canvas(Modifier.fillMaxSize()) { drawGlyph(Glyph.PLUS, Color.White) }
                }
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
                    Canvas(Modifier.size(30.dp)) { drawNibMark(Brand) }
                }
                Spacer(Modifier.height(14.dp))
                Text("还没有笔尖档案", color = InkText, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    "把金尖单独建档：金量（K 金数）、粗细、写感、照片。新建或编辑金尖钢笔时，从档案里选一枚就能自动带入。",
                    fontSize = 12.5.sp,
                    color = Text2,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(16.dp))
                SheetButton(
                    text = "录入第一枚金尖",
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
                itemsIndexed(sorted, key = { _, nib -> nib.id }) { _, nib ->
                    val rowInteraction = remember { MutableInteractionSource() }
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .pressScale(rowInteraction, 0.975f)
                            .shadow(1.dp, RoundedCornerShape(18.dp))
                            .clip(RoundedCornerShape(18.dp))
                            .background(CardBg)
                            .clickable(interactionSource = rowInteraction, indication = null, role = Role.Button) { onEdit(nib.id) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        NibThumb(nib, photoOf, 54.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    nib.displayName,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = InkText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (nib.karat.isNotBlank()) {
                                    Box(Modifier.clip(Shape.Chip).background(GoldSoft).padding(horizontal = 7.dp, vertical = 2.dp)) {
                                        Text(nib.karat, fontSize = 10.5.sp, color = GoldDeep, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            Text(
                                listOf(nib.specText, nib.feel.replace('\n', ' ').trim())
                                    .filter { it.isNotBlank() }.joinToString(" · ")
                                    .ifBlank { "未填写粗细 / 写感" },
                                fontSize = 12.sp,
                                color = Text2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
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
            SheetButton("关闭", Surface3, InkText, Modifier.fillMaxWidth(), height = 44, onClick = onClose)
        }
    }
}

// ============================ 金尖档案表单 ============================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoldNibFormContent(
    initial: GoldNib?,
    allPens: List<Pen>,
    photoOf: (String) -> File,
    onCancel: () -> Unit,
    onSave: (GoldNib, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    onImportPhoto: (Uri, (String?) -> Unit) -> Unit,
    onDiscardPhotos: (List<String>) -> Unit,
    showToast: (String) -> Unit,
    fromPen: Boolean = false
) {
    val key = initial?.id ?: "new"
    val nibId = remember(key) { initial?.id ?: java.util.UUID.randomUUID().toString() }
    var name by remember(key) { mutableStateOf(initial?.name ?: "") }
    var karat by remember(key) { mutableStateOf(initial?.karat ?: "") }
    var size by remember(key) { mutableStateOf(initial?.size ?: "") }
    var feel by remember(key) { mutableStateOf(initial?.feel ?: "") }
    var photo by remember(key) { mutableStateOf(initial?.photo) }
    var showKaratMenu by remember { mutableStateOf(false) }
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
            onImportPhoto(uri) { name2 ->
                if (name2 != null) {
                    photo = name2
                    createdPhotos.add(name2)
                    showToast("笔尖照片已就绪，点「保存」生效")
                }
            }
        }
    }

    // 粗细快捷选项：常用 EF/F/M/B… + 钢笔里实际用过的粗细
    val sizeSuggestions = remember(allPens) {
        val counts = LinkedHashMap<String, Int>()
        allPens.forEach { p ->
            val s = p.nib.trim()
            if (s.isNotEmpty()) counts[s] = (counts[s] ?: 0) + 1
        }
        val common = listOf("EF", "F", "FM", "MF", "M", "B", "BB", "1.0")
        (common + counts.entries.sortedByDescending { it.value }.map { it.key })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.uppercase() }
            .take(12)
    }

    fun commit() {
        if (karat.isBlank()) {
            showToast("请选择金量（K 金数）")
            return
        }
        val nib = GoldNib(
            id = nibId,
            name = name.trim(),
            karat = karat,
            size = size.trim(),
            feel = feel.trim(),
            photo = photo
        )
        saved.value = true
        onSave(nib, initial == null)
    }

    Column(Modifier.fillMaxWidth().fillMaxHeight(0.94f)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    when {
                        initial != null -> "编辑金尖档案"
                        fromPen -> "录入金尖档案"
                        else -> "新增金尖档案"
                    },
                    style = Type.Title
                )
                Text(
                    when {
                        initial != null -> "更新这枚金尖的资料"
                        fromPen -> "第一步：先录笔尖，再录钢笔"
                        else -> "把一枚金尖单独建档"
                    },
                    fontSize = 11.5.sp, color = Text3
                )
            }
            CloseCircle(onClick = onCancel)
        }
        HorizontalDivider(color = LineSoft)

        Column(
            Modifier.fillMaxWidth().weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            FormSection("金尖信息")
            FieldLabel("名称 / 型号（可选）")
            AppTextField(name, { name = it }, "如：写乐 21K 大型尖")

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    FieldLabel("金量（K 金数）*")
                    Box {
                        AppTextField(
                            value = karat,
                            onValueChange = {},
                            placeholder = "请选择",
                            onClick = { showKaratMenu = true },
                            trailing = "▾"
                        )
                        DropdownMenu(
                            expanded = showKaratMenu,
                            onDismissRequest = { showKaratMenu = false },
                            containerColor = MenuBg,
                            border = BorderStroke(1.dp, GoldLine),
                            shadowElevation = 18.dp,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            NibRules.GOLD_OPTIONS.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option, fontSize = 14.sp) },
                                    onClick = {
                                        showKaratMenu = false
                                        karat = option
                                    }
                                )
                            }
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    FieldLabel("粗细")
                    AppTextField(size, { size = it }, "如 EF / F / M")
                }
            }
            FlowRow(
                Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                sizeSuggestions.forEach { s ->
                    val selected = size.trim().equals(s, ignoreCase = true)
                    Text(
                        s,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) Brand else Text2,
                        modifier = Modifier.clip(Shape.Chip)
                            .background(if (selected) BrandSoft else Surface3)
                            .border(1.dp, if (selected) Brand.copy(alpha = 0.5f) else Line, Shape.Chip)
                            .clickable(role = Role.Button) { size = if (selected) "" else s }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            FieldLabel("写感")
            AppTextField(feel, { feel = it }, "如：软弹、下水偏湿、略带沙沙反馈…", singleLine = false, minHeight = 64)

            Spacer(Modifier.height(18.dp))
            FormSection("笔尖照片")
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
                        contentDescription = "笔尖照片",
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
                            Canvas(Modifier.size(20.dp)) { drawNibMark(Text3) }
                        }
                        Text("未选择笔尖照片", fontSize = 11.5.sp, color = Text3)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetButton(
                    text = "选择照片",
                    background = Surface3,
                    contentColor = InkText,
                    modifier = Modifier.weight(1f),
                    height = 40,
                    onClick = { photoLauncher.launch("image/*") }
                )
                SheetButton(
                    text = "移除照片",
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
                        showToast("已移除笔尖照片，点「保存」生效")
                    }
                )
            }

            if (initial != null) {
                Spacer(Modifier.height(18.dp))
                SheetButton(
                    text = "删除这枚金尖档案",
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
        Row(
            Modifier.fillMaxWidth().background(SheetBg)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SheetButton("取消", Surface3, InkText, Modifier.weight(1f), onClick = onCancel)
            SheetButton(
                text = if (fromPen && initial == null) "保存并带入钢笔" else "保存",
                background = Brand2,
                contentColor = Color.White,
                modifier = Modifier.weight(1f),
                primary = true,
                onClick = { commit() }
            )
        }
    }

    if (confirmDelete && initial != null) {
        ConfirmDialog(
            title = "删除金尖档案",
            text = "「${initial.displayName}」会从笔尖档案里删除，已经用它建档的金尖钢笔不受影响。",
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
