package com.zhangxi.mypens.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.IconButton
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.zhangxi.mypens.PenViewModel
import com.zhangxi.mypens.data.BleDiscovery
import com.zhangxi.mypens.data.Ink
import com.zhangxi.mypens.data.InkPurchase
import com.zhangxi.mypens.data.InkRules
import com.zhangxi.mypens.data.NfcTagWriter
import com.zhangxi.mypens.data.NibRules
import com.zhangxi.mypens.data.Pen
import com.zhangxi.mypens.data.PenChange
import com.zhangxi.mypens.data.PenRepository
import com.zhangxi.mypens.data.PenStats
import com.zhangxi.mypens.data.daysSince
import com.zhangxi.mypens.data.formatPrice
import com.zhangxi.mypens.data.normalizedPenDate
import com.zhangxi.mypens.data.priceNum
import com.zhangxi.mypens.data.todayString
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import java.io.File
import java.text.Collator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val SORT_LABEL = mapOf(
    "time" to "按购入时间 · 最新在前",
    "inkedDate" to "按上墨时间 · 最新在前",
    "manufactureDate" to "按生产日期 · 最新在前",
    "brand" to "按品牌排序",
    "ink" to "按墨水排序",
    "nibmat" to "按笔尖材质 · 金尖在前",
    "nib" to "按笔尖粗细 · 由细到粗",
    "price" to "按价格 · 由低到高",
    "fav" to "最爱优先"
)

/** 这些排序按属性分组，列表里插入小标题与分隔线 */
private val GROUPED_SORTS = setOf("brand", "ink", "nibmat", "nib", "price")

/** 首页视图模式，对应 Windows 文件夹的「查看」选项 */
private enum class HomeView(val key: String, val label: String) {
    LARGE_ICON("large", "大图标"),
    SMALL_ICON("small", "小图标"),
    DETAILS("details", "详细信息"),
    LIST("list", "列表");

    companion object {
        fun of(key: String?): HomeView = entries.firstOrNull { it.key == key } ?: LARGE_ICON
    }
}

/** 卡片大小可调范围：80% ~ 140% */
private const val CARD_SCALE_MIN = 0.8f
private const val CARD_SCALE_MAX = 1.4f
private const val CARD_SCALE_STEP = 0.1f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(vm: PenViewModel) {
    val pens by vm.pens.collectAsState()
    val inks by vm.inks.collectAsState()
    val context = LocalContext.current

    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val closeSearch: () -> Unit = {
        keyboard?.hide()
        focusManager.clearFocus()
        searchOpen = false
        query = ""
    }
    var sortMode by rememberSaveable { mutableStateOf("time") }
    // 排序方向：false 为该排序的默认方向（正序），true 为倒序
    var sortReversed by rememberSaveable { mutableStateOf(false) }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    val collection = remember(pens, favoritesOnly) {
        if (favoritesOnly) pens.filter { it.favorite } else pens
    }
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var formOpen by rememberSaveable { mutableStateOf(false) }
    var lightboxPhoto by remember { mutableStateOf<String?>(null) }
    var toastMsg by remember { mutableStateOf<String?>(null) }
    var syncOpen by remember { mutableStateOf(false) }
    var agentOpen by remember { mutableStateOf(false) }
    var statsOpen by remember { mutableStateOf(false) }
    var inksOpen by remember { mutableStateOf(false) }
    var inkFormOpen by remember { mutableStateOf(false) }
    var editingInkId by remember { mutableStateOf<String?>(null) }
    var noteMigrations by remember { mutableStateOf<List<PenRepository.NoteMigration>?>(null) }
    var lastBack by remember { mutableStateOf(0L) }

    // 首次进入检查一次：nibMat 里是否还塞着备注内容，提供一次性迁移
    LaunchedEffect(Unit) {
        val found = vm.findNoteMigrations()
        if (found.isNotEmpty()) noteMigrations = found
    }

    fun showToast(msg: String) {
        toastMsg = msg
    }

    LaunchedEffect(Unit) {
        vm.toast.collect { toastMsg = it }
    }
    // 点前台服务通知 → 直接打开 Agent 面板
    val openAgentRequest by vm.openAgentRequest.collectAsState()
    LaunchedEffect(openAgentRequest) {
        if (openAgentRequest) {
            agentOpen = true
            vm.consumeOpenAgentRequest()
        }
    }
    LaunchedEffect(toastMsg) {
        if (toastMsg != null) {
            delay(1700)
            toastMsg = null
        }
    }

    BackHandler {
        when {
            lightboxPhoto != null -> lightboxPhoto = null
            inkFormOpen -> inkFormOpen = false
            inksOpen -> inksOpen = false
            agentOpen -> agentOpen = false
            statsOpen -> statsOpen = false
            syncOpen -> syncOpen = false
            formOpen -> formOpen = false
            detailId != null -> detailId = null
            searchOpen -> {
                if (keyboardVisible) keyboard?.hide() else closeSearch()
                lastBack = 0L
            }
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBack < 2000) {
                    (context as? Activity)?.finish()
                } else {
                    lastBack = now
                    showToast("再按一次退出")
                }
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) vm.exportTo(uri) }

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> if (uri != null) vm.exportCsv(uri, sortAndFilter(collection, query, sortMode, sortReversed)) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.importFrom(uri) }

    val photoOf: (String) -> File = { name -> vm.photoFile(name) }

    Box(Modifier.fillMaxSize().background(Paper)) {
        HomeScreen(
            pens = pens,
            collection = collection,
            favoritesOnly = favoritesOnly,
            onFavoritesChange = { favoritesOnly = it },
            query = query,
            searchOpen = searchOpen,
            keyboardVisible = keyboardVisible,
            onOpenSearch = { searchOpen = true; lastBack = 0L },
            onCloseSearch = closeSearch,
            sortMode = sortMode,
            sortReversed = sortReversed,
            photoOf = photoOf,
            onQueryChange = { query = it },
            onSortChange = { sortMode = it; sortReversed = false },
            onSortReverse = { sortReversed = it },
            onAdd = {
                editingId = null
                formOpen = true
            },
            onOpenDetail = { detailId = it },
            onSync = { syncOpen = true },
            onInks = { inksOpen = true },
            onAgent = { agentOpen = true },
            onStats = { statsOpen = true },
            onExport = { exportLauncher.launch("我的钢笔收藏_${todayString()}.json") },
            onExportCsv = { csvLauncher.launch("我的钢笔_${todayString()}.csv") },
            onImport = { importLauncher.launch(arrayOf("*/*")) }
        )
        toastMsg?.let { ToastBar(it) }
    }

    val detailPen = pens.firstOrNull { it.id == detailId }
    if (detailPen != null) {
        ModalBottomSheet(
            onDismissRequest = { detailId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Paper,
            dragHandle = { SheetHandle() }
        ) {
            DetailContent(
                pen = detailPen,
                photo = detailPen.photo?.let { photoOf(it) },
                history = vm.historyOf(detailPen.id),
                onToggleFav = {
                    vm.toggleFavorite(detailPen.id)
                    showToast(if (detailPen.favorite) "已取消最爱" else "已加入最爱 ♥")
                },
                onUndo = { vm.undoLastChange(detailPen.id) },
                onEdit = {
                    editingId = detailPen.id
                    detailId = null
                    formOpen = true
                },
                onDelete = {
                    vm.delete(detailPen.id)
                    detailId = null
                },
                onCleanNoInkChange = { vm.cleanResetInkedDate(detailPen.id) },
                onCleanNoReink = { vm.cleanMarkIdle(detailPen.id) },
                onInkCount = { vm.addInkCount(detailPen.id) },
                onPhotoClick = { detailPen.photo?.let { lightboxPhoto = it } },
                onClose = { detailId = null }
            )
        }
    }

    if (formOpen) {
        ModalBottomSheet(
            onDismissRequest = { formOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color.White,
            dragHandle = { SheetHandle() }
        ) {
            FormContent(
                initial = pens.firstOrNull { it.id == editingId },
                allPens = pens,
                inks = inks,
                photoOf = photoOf,
                onCancel = { formOpen = false },
                onSave = { pen, isNew ->
                    vm.save(pen, isNew)
                    formOpen = false
                },
                onImportPhoto = { uri, callback -> vm.importPhoto(uri, callback) },
                onDiscardPhotos = { names -> vm.discardPhotos(names) },
                showToast = { showToast(it) }
            )
        }
    }

    if (syncOpen) {
        ModalBottomSheet(
            onDismissRequest = { syncOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color.White,
            dragHandle = { SheetHandle() }
        ) {
            SyncSheet(
                vm = vm,
                onClose = { syncOpen = false }
            )
        }
    }

    if (agentOpen) {
        ModalBottomSheet(
            onDismissRequest = { agentOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color.White,
            dragHandle = { SheetHandle() }
        ) {
            AgentSheet(vm = vm, onClose = { agentOpen = false })
        }
    }

    if (statsOpen) {
        ModalBottomSheet(
            onDismissRequest = { statsOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color.White,
            dragHandle = { SheetHandle() }
        ) {
            StatsSheet(pens = pens, onClose = { statsOpen = false })
        }
    }

    if (inksOpen) {
        ModalBottomSheet(
            onDismissRequest = { inksOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color.White,
            dragHandle = { SheetHandle() }
        ) {
            InkCollectionSheet(
                inks = inks,
                photoOf = photoOf,
                onAdd = {
                    inksOpen = false
                    editingInkId = null
                    inkFormOpen = true
                },
                onEdit = {
                    inksOpen = false
                    editingInkId = it
                    inkFormOpen = true
                },
                onClose = { inksOpen = false }
            )
        }
    }

    if (inkFormOpen) {
        ModalBottomSheet(
            onDismissRequest = {
                inkFormOpen = false
                inksOpen = true
            },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Paper,
            dragHandle = { SheetHandle() }
        ) {
            InkFormContent(
                initial = inks.firstOrNull { it.id == editingInkId },
                photoOf = photoOf,
                onCancel = {
                    inkFormOpen = false
                    inksOpen = true
                },
                onSave = { ink, isNew ->
                    vm.saveInk(ink, isNew)
                    inkFormOpen = false
                    inksOpen = true
                },
                onDelete = { id ->
                    vm.deleteInk(id)
                    inkFormOpen = false
                    inksOpen = true
                },
                onImportPhoto = { uri, callback -> vm.importPhoto(uri, callback) },
                onDiscardPhotos = { names -> vm.discardPhotos(names) },
                showToast = { showToast(it) }
            )
        }
    }

    noteMigrations?.let { pending ->
        AlertDialog(
            onDismissRequest = { noteMigrations = null },
            title = { Text("发现旧式备注", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        "有 ${pending.size} 条记录的「笔尖材质」里写着备注内容（如互换笔尖）。可以移到「备注」字段，材质收敛为大类：",
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    pending.take(3).forEach { m ->
                        Text(
                            "· ${m.name}：「${m.rawMat}」",
                            fontSize = 12.sp,
                            color = Text2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (pending.size > 3) {
                        Spacer(Modifier.height(4.dp))
                        Text("…等 ${pending.size} 条", fontSize = 12.sp, color = Text3)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "原文不会丢失，会并入备注。也可以先不动。",
                        fontSize = 11.5.sp,
                        color = Text3
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.applyNoteMigration(pending)
                    noteMigrations = null
                }) { Text("迁移", color = Brand) }
            },
            dismissButton = {
                TextButton(onClick = { noteMigrations = null }) { Text("暂不", color = Text2) }
            },
            containerColor = Color.White
        )
    }

    val lightbox = lightboxPhoto
    if (lightbox != null) {
        Dialog(
            onDismissRequest = { lightboxPhoto = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                Modifier.fillMaxSize().background(Color(0xF20C1814))
                    .clickable { lightboxPhoto = null },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = photoOf(lightbox),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().padding(8.dp)
                )
            }
        }
    }
}

// ============================ 首页 ============================

@Composable
private fun HomeScreen(
    pens: List<Pen>,
    collection: List<Pen>,
    favoritesOnly: Boolean,
    onFavoritesChange: (Boolean) -> Unit,
    query: String,
    searchOpen: Boolean,
    keyboardVisible: Boolean,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    sortMode: String,
    sortReversed: Boolean,
    photoOf: (String) -> File,
    onQueryChange: (String) -> Unit,
    onSortChange: (String) -> Unit,
    onSortReverse: (Boolean) -> Unit,
    onAdd: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onSync: () -> Unit,
    onInks: () -> Unit,
    onAgent: () -> Unit,
    onStats: () -> Unit,
    onExport: () -> Unit,
    onExportCsv: () -> Unit,
    onImport: () -> Unit
) {
    val shown = remember(collection, query, sortMode, sortReversed) { sortAndFilter(collection, query, sortMode, sortReversed) }
    val groups = remember(shown, sortMode) { buildGroups(shown, sortMode) }
    val listState = rememberLazyGridState()
    var lastQuery by remember { mutableStateOf(query) }
    var lastSort by remember { mutableStateOf(sortMode) }
    var lastReversed by remember { mutableStateOf(sortReversed) }
    var lastFavoritesOnly by remember { mutableStateOf(favoritesOnly) }
    val context = LocalContext.current
    val uiPrefs = remember { context.getSharedPreferences("ui", Context.MODE_PRIVATE) }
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
    var focusSearch by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }
    var viewOpen by remember { mutableStateOf(false) }
    val cycleSort by rememberUpdatedState<(Int) -> Unit> { step ->
        val index = SORT_ITEMS.indexOfFirst { it.first == sortMode }.coerceAtLeast(0)
        val next = (index + step + SORT_ITEMS.size) % SORT_ITEMS.size
        onSortChange(SORT_ITEMS[next].first)
    }

    LaunchedEffect(query, sortMode, sortReversed, favoritesOnly) {
        if (query != lastQuery || sortMode != lastSort || sortReversed != lastReversed || favoritesOnly != lastFavoritesOnly) {
            lastQuery = query
            lastSort = sortMode
            lastReversed = sortReversed
            lastFavoritesOnly = favoritesOnly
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

    Box(Modifier.fillMaxSize().background(Color(0xFFF2F4F1))) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().background(Brand2).heightIn(min = 78.dp)
                    .padding(start = 20.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (searchOpen) {
                    HomeSearchField(query, onQueryChange, focusSearch, { focusSearch = false }, Modifier.weight(1f))
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }, modifier = Modifier.semantics { contentDescription = "清空搜索" }) {
                            Text("×", fontSize = 24.sp, color = GoldSoft)
                        }
                    }
                    TextButton(onClick = onCloseSearch) { Text("完成", color = GoldSoft) }
                } else {
                    Column(Modifier.weight(1f)) {
                        Text("我的钢笔", color = Color(0xFFF9FAF5), fontFamily = FontFamily.Serif, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Medium)
                        Text("${pens.size} 支收藏", color = GoldSoft, fontSize = 12.sp)
                    }
                    IconButton(
                        onClick = { focusSearch = true; onOpenSearch() },
                        modifier = Modifier.semantics { contentDescription = "搜索钢笔" }
                    ) {
                        Canvas(Modifier.size(22.dp)) { drawSearchMark(GoldSoft) }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box {
                    TextButton(onClick = { viewOpen = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("视图 · ${view.label}", color = Brand, maxLines = 1)
                        Spacer(Modifier.width(5.dp))
                        Canvas(Modifier.size(12.dp)) {
                            val left = Offset(size.width * .15f, size.height * .36f)
                            val middle = Offset(size.width * .50f, size.height * .66f)
                            val right = Offset(size.width * .85f, size.height * .36f)
                            drawLine(Brand, left, middle, 1.5.dp.toPx(), StrokeCap.Round)
                            drawLine(Brand, middle, right, 1.5.dp.toPx(), StrokeCap.Round)
                        }
                    }
                    DropdownMenu(expanded = viewOpen, onDismissRequest = { viewOpen = false }) {
                        HomeView.entries.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(item.label, fontWeight = if (view == item) FontWeight.Bold else FontWeight.Normal) },
                                leadingIcon = { Canvas(Modifier.size(18.dp)) { drawViewIcon(item, Brand) } },
                                trailingIcon = if (view == item) ({ Text("✓", color = Brand) }) else null,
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
                                Text("卡片大小", fontSize = 13.sp, color = InkText, modifier = Modifier.weight(1f))
                                ScaleStepButton("−", enabled = cardScale > CARD_SCALE_MIN + 0.001f) {
                                    saveScale(cardScale - CARD_SCALE_STEP)
                                }
                                Text(
                                    "${Math.round(cardScale * 100)}%",
                                    fontSize = 13.sp,
                                    color = Brand,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.width(48.dp),
                                    textAlign = TextAlign.Center
                                )
                                ScaleStepButton("+", enabled = cardScale < CARD_SCALE_MAX - 0.001f) {
                                    saveScale(cardScale + CARD_SCALE_STEP)
                                }
                            }
                        }
                    }
                }
                Box {
                    val current = SORT_ITEMS.firstOrNull { it.first == sortMode }?.second.orEmpty()
                    val direction = if (sortReversed) "倒序" else "正序"
                    TextButton(onClick = { sortOpen = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("排序 · $current · $direction", color = Brand, maxLines = 1)
                        Spacer(Modifier.width(5.dp))
                        Canvas(Modifier.size(12.dp)) {
                            val left = Offset(size.width * .15f, size.height * .36f)
                            val middle = Offset(size.width * .50f, size.height * .66f)
                            val right = Offset(size.width * .85f, size.height * .36f)
                            drawLine(Brand, left, middle, 1.5.dp.toPx(), StrokeCap.Round)
                            drawLine(Brand, middle, right, 1.5.dp.toPx(), StrokeCap.Round)
                        }
                    }
                    DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                        SORT_ITEMS.forEach { (key, label) ->
                            val selected = sortMode == key
                            DropdownMenuItem(
                                text = { Text(SORT_LABEL[key] ?: label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) },
                                trailingIcon = if (selected) ({
                                    Text(if (sortReversed) "✓ 倒序" else "✓ 正序", color = Brand, fontSize = 12.sp)
                                }) else null,
                                // 再点一次当前排序：正序 ↔ 倒序；换排序则回到该排序的默认方向
                                onClick = {
                                    sortOpen = false
                                    if (selected) onSortReverse(!sortReversed) else onSortChange(key)
                                }
                            )
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(selected = !favoritesOnly, onClick = { onFavoritesChange(false) }, label = { Text("全部") })
                FilterChip(selected = favoritesOnly, onClick = { onFavoritesChange(true) }, label = { Text("最爱") })
                Spacer(Modifier.weight(1f))
                if (searchOpen || favoritesOnly) {
                    Text("${shown.size} 支", color = Text2, fontSize = 12.sp)
                }
            }
            LazyVerticalGrid(
                columns = when (view) {
                    HomeView.LARGE_ICON -> GridCells.Fixed(2)
                    HomeView.SMALL_ICON -> GridCells.Fixed(3)
                    HomeView.DETAILS, HomeView.LIST -> GridCells.Fixed(1)
                },
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f).pointerInput(keyboardVisible) {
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
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 18.dp)
            ) {
                if (shown.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        if (favoritesOnly && collection.isEmpty() && pens.isNotEmpty()) {
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 40.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("还没有最爱", color = InkText, fontWeight = FontWeight.SemiBold)
                                TextButton(onClick = { onFavoritesChange(false) }) { Text("查看全部钢笔") }
                            }
                        } else {
                            EmptyState(pens.isEmpty())
                        }
                    }
                } else if (sortMode in GROUPED_SORTS) {
                    groups.forEachIndexed { index, group ->
                        item(key = "group_${sortMode}_${index}_${group.title}", span = { GridItemSpan(maxLineSpan) }) {
                            GroupHeader(group.title, group.pens.size)
                        }
                        penItems(group.pens, photoOf, onOpenDetail, view, cardScale)
                    }
                } else {
                    penItems(shown, photoOf, onOpenDetail, view, cardScale)
                }
            }
            if (!keyboardVisible) {
                HorizontalDivider(color = Line)
                Row(
                    Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HomeTool("统计", onStats, Modifier.weight(1f)) { drawActionIcon(ActionIcon.STATS, Brand) }
                    HomeTool("墨水", onInks, Modifier.weight(1f)) { drawActionIcon(ActionIcon.INK, Brand) }
                    HomeTool("同步", onSync, Modifier.weight(1f)) { drawActionIcon(ActionIcon.SYNC, Brand) }
                    Box(Modifier.weight(1f)) {
                        HomeTool("更多", { moreOpen = true }, Modifier.fillMaxWidth()) {
                            for (i in 1..3) drawCircle(Brand, 1.5.dp.toPx(), Offset(size.width * i / 4, size.height / 2))
                        }
                        DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                            listOf(
                                Triple(ActionIcon.AGENT, "Agent", onAgent),
                                Triple(ActionIcon.SHARE, "钢笔分享", onExport),
                                Triple(ActionIcon.CSV, "导出 CSV", onExportCsv),
                                Triple(ActionIcon.IMPORT, "导入备份", onImport)
                            ).forEach { (icon, label, action) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    leadingIcon = { Canvas(Modifier.size(18.dp)) { drawActionIcon(icon, Brand) } },
                                    onClick = { moreOpen = false; action() }
                                )
                            }
                        }
                    }
                    Button(onClick = onAdd, shape = RoundedCornerShape(8.dp), modifier = Modifier.heightIn(min = 52.dp), contentPadding = PaddingValues(horizontal = 14.dp)) {
                        Canvas(Modifier.size(16.dp)) {
                            val mid = center
                            val a = size.width * .32f
                            drawLine(Color.White, mid.copy(x = mid.x - a), mid.copy(x = mid.x + a), 1.8.dp.toPx(), StrokeCap.Round)
                            drawLine(Color.White, mid.copy(y = mid.y - a), mid.copy(y = mid.y + a), 1.8.dp.toPx(), StrokeCap.Round)
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("新增", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTool(label: String, onClick: () -> Unit, modifier: Modifier, icon: DrawScope.() -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Canvas(Modifier.size(18.dp), onDraw = icon)
        Spacer(Modifier.height(3.dp))
        Text(label, color = Brand2, fontSize = 12.sp, maxLines = 1)
    }
}

private fun DrawScope.drawSearchMark(color: Color) {
    val stroke = 1.7.dp.toPx()
    drawCircle(color, size.width * .26f, Offset(size.width * .40f, size.height * .40f), style = Stroke(stroke))
    drawLine(color, Offset(size.width * .59f, size.height * .59f), Offset(size.width * .88f, size.height * .88f), stroke, StrokeCap.Round)
}

private fun DrawScope.drawNibMark(color: Color) {
    val w = size.width
    val h = size.height
    val tip = Offset(w * .50f, h * .90f)
    val left = Offset(w * .22f, h * .39f)
    val right = Offset(w * .78f, h * .39f)
    val topLeft = Offset(w * .37f, h * .10f)
    val topRight = Offset(w * .63f, h * .10f)
    val stroke = 1.35.dp.toPx()
    listOf(tip to left, left to topLeft, topLeft to topRight, topRight to right, right to tip).forEach { (a, b) ->
        drawLine(color, a, b, stroke, StrokeCap.Round)
    }
    drawLine(color, tip, Offset(w * .50f, h * .51f), stroke, StrokeCap.Round)
    drawCircle(color, w * .07f, Offset(w * .50f, h * .46f))
}

private fun LazyGridScope.penItems(
    pens: List<Pen>,
    photoOf: (String) -> File,
    onOpenDetail: (String) -> Unit,
    view: HomeView,
    cardScale: Float
) {
    items(pens, key = { it.id }) { pen ->
        val photo = pen.photo?.let(photoOf)?.takeIf { it.exists() }
        val open = { onOpenDetail(pen.id) }
        when (view) {
            HomeView.LARGE_ICON -> CollectionCard(pen, photo, cardScale, open)
            HomeView.SMALL_ICON -> SmallIconCard(pen, photo, cardScale, open)
            HomeView.DETAILS -> DetailRow(pen, open)
            HomeView.LIST -> PenCard(pen, photo, open)
        }
    }
}

@Composable
private fun CollectionCard(pen: Pen, photo: File?, scale: Float, onOpen: () -> Unit) {
    // 字号跟着缩放走一半，避免大档位时文字挤成一团；图片高度则整体变高
    val ts = 1f + (scale - 1f) * 0.5f
    val pad = (12 * ts).dp
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        color = Color.White
    ) {
        Column {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1.24f / scale)
                    .background(Brush.linearGradient(listOf(Brand2, BrandLight))),
                contentAlignment = Alignment.Center
            ) {
                if (photo != null) {
                    AsyncImage(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Canvas(Modifier.size((46 * scale).dp)) { drawNibMark(GoldSoft) }
                }
                if (pen.favorite) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(8.dp).size(26.dp)
                            .clip(CircleShape).background(Paper)
                            .semantics { contentDescription = "最爱" },
                        contentAlignment = Alignment.Center
                    ) { Text("♥", color = Danger, fontSize = 14.sp) }
                }
            }
            Column(Modifier.padding(pad), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(pen.brand.ifBlank { "未填写品牌" }, color = Color(0xFF52615B), fontSize = (12 * ts).sp, lineHeight = (16 * ts).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(pen.model.ifBlank { "未命名" }, color = InkText, fontFamily = FontFamily.Serif, fontSize = (20 * ts).sp, lineHeight = (25 * ts).sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(pen.nib, pen.inkColor.ifBlank { pen.inkName }).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { pen.status }, color = Color(0xFF485C55), fontSize = (13 * ts).sp, lineHeight = (18 * ts).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** 小图标：三列方块 + 极简文字 */
@Composable
private fun SmallIconCard(pen: Pen, photo: File?, scale: Float, onOpen: () -> Unit) {
    val ts = 1f + (scale - 1f) * 0.5f
    Surface(onClick = onOpen, shape = RoundedCornerShape(12.dp), color = Color.White) {
        Column {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1f / scale)
                    .background(Brush.linearGradient(listOf(Brand2, BrandLight))),
                contentAlignment = Alignment.Center
            ) {
                if (photo != null) {
                    AsyncImage(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Canvas(Modifier.size((28 * scale).dp)) { drawNibMark(GoldSoft) }
                }
                if (pen.favorite) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(5.dp).size(16.dp)
                            .clip(CircleShape).background(Paper)
                            .semantics { contentDescription = "最爱" },
                        contentAlignment = Alignment.Center
                    ) { Text("♥", color = Danger, fontSize = 9.sp) }
                }
            }
            Column(Modifier.padding(horizontal = 8.dp, vertical = (7 * ts).dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    pen.model.ifBlank { pen.brand.ifBlank { "未命名" } },
                    color = InkText,
                    fontSize = (13 * ts).sp,
                    lineHeight = (16 * ts).sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    pen.brand.ifBlank { pen.status },
                    color = Text2,
                    fontSize = (11 * ts).sp,
                    lineHeight = (14 * ts).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** 详细信息：只有文字，没有图片 */
@Composable
private fun DetailRow(pen: Pen, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    val ink = listOf(pen.inkName, pen.inkColor).filter { it.isNotBlank() }.joinToString(" ")
    val nibAndInk = listOf(pen.nibText, ink).filter { it.isNotBlank() }.joinToString(" · ")
    val days = daysSince(pen.date)
    Column(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Line, shape)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                pen.displayName,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = InkText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (pen.favorite) Text("♥", color = Danger, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            StatusBadge(pen.status)
        }
        if (nibAndInk.isNotEmpty()) {
            Text(nibAndInk, fontSize = 12.5.sp, color = Text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val meta = listOf(
            if (pen.date.isNotBlank()) pen.date else "",
            when {
                days == null -> ""
                days == 0 -> "今天"
                else -> "${days}天"
            }
        ).filter { it.isNotBlank() }.joinToString(" · ")
        if (meta.isNotBlank()) {
            Text(meta, fontSize = 11.sp, color = Text3, maxLines = 1)
        }
    }
}

/** 卡片大小加减按钮 */
@Composable
private fun ScaleStepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(32.dp)
            .clip(CircleShape)
            .border(1.dp, if (enabled) Line else Color(0xFFE8E8E8), CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 16.sp, color = if (enabled) Brand else Text3)
    }
}

/** 视图菜单里的示意图标 */
private fun DrawScope.drawViewIcon(view: HomeView, c: Color) {
    val w = size.width
    val h = size.height
    val sw = 1.3f * density
    when (view) {
        HomeView.LARGE_ICON -> {
            drawRoundRect(c, Offset(w * .06f, h * .10f), Size(w * .40f, h * .80f), CornerRadius(w * .08f, w * .08f), style = Stroke(sw))
            drawRoundRect(c, Offset(w * .54f, h * .10f), Size(w * .40f, h * .80f), CornerRadius(w * .08f, w * .08f), style = Stroke(sw))
        }

        HomeView.SMALL_ICON -> {
            val s = w * .26f
            listOf(w * .06f, w * .37f, w * .68f).forEach { x ->
                drawRoundRect(c, Offset(x, h * .18f), Size(s, s), CornerRadius(w * .05f, w * .05f), style = Stroke(sw))
            }
            drawLine(c, Offset(w * .12f, h * .62f), Offset(w * .88f, h * .62f), sw, cap = StrokeCap.Round)
            drawLine(c, Offset(w * .12f, h * .80f), Offset(w * .60f, h * .80f), sw, cap = StrokeCap.Round)
        }

        HomeView.DETAILS -> {
            listOf(h * .16f, h * .40f, h * .64f, h * .88f).forEachIndexed { i, y ->
                drawLine(c, Offset(w * .10f, y), Offset(w * .90f, y), sw, cap = StrokeCap.Round)
                if (i == 0) drawLine(c, Offset(w * .44f, y - h * .02f), Offset(w * .44f, y + h * .34f), sw * .8f, cap = StrokeCap.Round)
            }
        }

        HomeView.LIST -> {
            listOf(h * .20f, h * .50f, h * .80f).forEach { y ->
                drawRoundRect(c, Offset(w * .06f, y - h * .10f), Size(w * .18f, h * .20f), CornerRadius(w * .04f, w * .04f), style = Stroke(sw))
                drawLine(c, Offset(w * .32f, y - h * .04f), Offset(w * .94f, y - h * .04f), sw, cap = StrokeCap.Round)
                drawLine(c, Offset(w * .32f, y + h * .06f), Offset(w * .72f, y + h * .06f), sw * .8f, cap = StrokeCap.Round)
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

    val shape = RoundedCornerShape(8.dp)
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = TextStyle(color = InkText, fontSize = 14.sp),
        cursorBrush = SolidColor(Brand),
        modifier = modifier.focusRequester(focusRequester),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 40.dp)
                    .background(Color(0xFFFFFDF8), shape)
                    .border(1.dp, Line, shape)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Canvas(Modifier.size(14.dp)) {
                    val stroke = 1.5.dp.toPx()
                    drawCircle(Brand, size.width * .28f, Offset(size.width * .40f, size.height * .40f), style = Stroke(stroke))
                    drawLine(Brand, Offset(size.width * .61f, size.height * .61f), Offset(size.width * .86f, size.height * .86f), stroke, StrokeCap.Round)
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text("搜索我的钢笔", color = Text2, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
            }
        }
    )
}

/** 排序维度：key 与 SORT_LABEL / GROUPED_SORTS 一致 */
private val SORT_ITEMS = listOf(
    "time" to "时间",
    "inkedDate" to "上墨时间",
    "manufactureDate" to "生产日期",
    "brand" to "品牌",
    "ink" to "墨水",
    "nibmat" to "笔尖材质",
    "nib" to "粗细",
    "price" to "价格",
    "fav" to "最爱"
)

private enum class ActionIcon { STATS, INK, SYNC, AGENT, SHARE, CSV, IMPORT }

/** 首页操作的自绘图标，统一 1.6dp 圆头描边 */
private fun DrawScope.drawActionIcon(kind: ActionIcon, c: Color) {
    val sw = 1.6f * density
    val w = size.width
    val h = size.height
    when (kind) {
        ActionIcon.STATS -> {
            // 三根递增柱
            val bw = w * 0.18f
            val xs = listOf(w * 0.12f, w * 0.41f, w * 0.70f)
            val hs = listOf(h * 0.38f, h * 0.62f, h * 0.88f)
            xs.forEachIndexed { i, x ->
                drawRoundRect(
                    color = c,
                    topLeft = Offset(x, h - hs[i]),
                    size = Size(bw, hs[i]),
                    cornerRadius = CornerRadius(bw / 2, bw / 2)
                )
            }
        }

        ActionIcon.INK -> {
            // 墨水瓶：瓶身 + 瓶颈 + 瓶盖
            drawRoundRect(
                color = c,
                topLeft = Offset(w * 0.20f, h * 0.42f),
                size = Size(w * 0.60f, h * 0.44f),
                cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
                style = Stroke(sw)
            )
            drawLine(c, Offset(w * 0.36f, h * 0.42f), Offset(w * 0.36f, h * 0.26f), sw, cap = StrokeCap.Round)
            drawLine(c, Offset(w * 0.64f, h * 0.42f), Offset(w * 0.64f, h * 0.26f), sw, cap = StrokeCap.Round)
            drawLine(c, Offset(w * 0.30f, h * 0.20f), Offset(w * 0.70f, h * 0.20f), sw, cap = StrokeCap.Round)
            drawCircle(c, radius = w * 0.09f, center = Offset(w * 0.5f, h * 0.64f))
        }

        ActionIcon.SYNC -> {
            // 双向箭头 ⇄
            drawLine(c, Offset(w * 0.14f, h * 0.34f), Offset(w * 0.86f, h * 0.34f), sw, cap = StrokeCap.Round)
            drawLine(c, Offset(w * 0.62f, h * 0.14f), Offset(w * 0.86f, h * 0.34f), sw, cap = StrokeCap.Round)
            drawLine(c, Offset(w * 0.62f, h * 0.54f), Offset(w * 0.86f, h * 0.34f), sw, cap = StrokeCap.Round)
            drawLine(c, Offset(w * 0.86f, h * 0.66f), Offset(w * 0.14f, h * 0.66f), sw, cap = StrokeCap.Round)
            drawLine(c, Offset(w * 0.38f, h * 0.46f), Offset(w * 0.14f, h * 0.66f), sw, cap = StrokeCap.Round)
            drawLine(c, Offset(w * 0.38f, h * 0.86f), Offset(w * 0.14f, h * 0.66f), sw, cap = StrokeCap.Round)
        }

        ActionIcon.AGENT -> {
            // 机器人头
            drawLine(c, Offset(w * 0.5f, h * 0.06f), Offset(w * 0.5f, h * 0.22f), sw, cap = StrokeCap.Round)
            drawCircle(c, radius = w * 0.06f, center = Offset(w * 0.5f, h * 0.06f))
            drawRoundRect(
                color = c,
                topLeft = Offset(w * 0.14f, h * 0.22f),
                size = Size(w * 0.72f, h * 0.58f),
                cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
                style = Stroke(sw)
            )
            drawCircle(c, radius = w * 0.07f, center = Offset(w * 0.36f, h * 0.45f))
            drawCircle(c, radius = w * 0.07f, center = Offset(w * 0.64f, h * 0.45f))
            drawLine(c, Offset(w * 0.38f, h * 0.64f), Offset(w * 0.62f, h * 0.64f), sw, cap = StrokeCap.Round)
        }

        ActionIcon.SHARE -> {
            // 三点分享
            val r = w * 0.13f
            val a = Offset(w * 0.20f, h * 0.5f)
            val b = Offset(w * 0.78f, h * 0.22f)
            val d = Offset(w * 0.78f, h * 0.78f)
            drawLine(c, a, b, sw)
            drawLine(c, a, d, sw)
            listOf(a, b, d).forEach {
                drawCircle(c, radius = r, center = it, style = Stroke(sw))
            }
        }

        ActionIcon.CSV -> {
            // 表格网格
            drawRoundRect(
                color = c,
                topLeft = Offset(w * 0.10f, h * 0.14f),
                size = Size(w * 0.80f, h * 0.72f),
                cornerRadius = CornerRadius(2f * density, 2f * density),
                style = Stroke(sw)
            )
            drawLine(c, Offset(w * 0.10f, h * 0.40f), Offset(w * 0.90f, h * 0.40f), sw)
            drawLine(c, Offset(w * 0.10f, h * 0.62f), Offset(w * 0.90f, h * 0.62f), sw)
            drawLine(c, Offset(w * 0.44f, h * 0.14f), Offset(w * 0.44f, h * 0.86f), sw)
        }

        ActionIcon.IMPORT -> {
            // 下箭头 + 托盘
            drawLine(c, Offset(w * 0.5f, h * 0.08f), Offset(w * 0.5f, h * 0.52f), sw, cap = StrokeCap.Round)
            drawLine(c, Offset(w * 0.30f, h * 0.34f), Offset(w * 0.5f, h * 0.54f), sw, cap = StrokeCap.Round)
            drawLine(c, Offset(w * 0.70f, h * 0.34f), Offset(w * 0.5f, h * 0.54f), sw, cap = StrokeCap.Round)
            drawLine(c, Offset(w * 0.12f, h * 0.72f), Offset(w * 0.12f, h * 0.86f), sw, cap = StrokeCap.Round)
            drawLine(c, Offset(w * 0.12f, h * 0.86f), Offset(w * 0.88f, h * 0.86f), sw, cap = StrokeCap.Round)
            drawLine(c, Offset(w * 0.88f, h * 0.86f), Offset(w * 0.88f, h * 0.72f), sw, cap = StrokeCap.Round)
        }
    }
}

/** 白底描边小按钮，Agent 面板内使用 */
@Composable
private fun OutlineChip(text: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(999.dp)
    Text(
        text,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = Brand,
        modifier = Modifier
            .clip(shape)
            .background(Color(0x99FFFFFF))
            .border(1.dp, Color(0x471B4D40), shape)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

@Composable
private fun GroupHeader(title: String, count: Int) {
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(top = 10.dp, bottom = 6.dp)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(18.dp).height(1.dp).background(Color(0xFFA39B86)))
        Spacer(Modifier.width(9.dp))
        Text(
            title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = Brand,
            modifier = Modifier.weight(1f)
        )
        Text("$count 支", fontSize = 11.sp, color = Text2)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PenCard(pen: Pen, photo: File?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    val ink = listOf(pen.inkName, pen.inkColor).filter { it.isNotBlank() }.joinToString(" ")
    val nibAndInk = listOf(pen.nibText, ink).filter { it.isNotBlank() }.joinToString(" · ")
    val days = daysSince(pen.date)
    Row(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 10.dp)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Line, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(74.dp).clip(shape)
                .background(Brush.linearGradient(listOf(ThumbStart, ThumbEnd))),
            contentAlignment = Alignment.Center
        ) {
            if (photo != null) {
                AsyncImage(
                    model = photo,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    pen.displayName.take(1),
                    fontFamily = FontFamily.Serif,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Brand
                )
            }
            if (pen.favorite) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(3.dp)
                        .size(16.dp).background(Gold, CircleShape)
                        .semantics { contentDescription = "最爱" },
                    contentAlignment = Alignment.Center
                ) {
                    Text("♥", color = Color.White, fontSize = 10.sp)
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                pen.displayName,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                color = InkText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (nibAndInk.isNotEmpty()) {
                Text(
                    nibAndInk,
                    fontSize = 12.5.sp,
                    color = Text2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StatusBadge(pen.status)
                if (pen.date.isNotBlank()) {
                    Text(pen.date, fontSize = 11.sp, color = Text2, modifier = Modifier.align(Alignment.CenterVertically))
                }
                if (days != null) {
                    Text(if (days == 0) "今天" else "${days}天", fontSize = 11.sp, color = Text3, modifier = Modifier.align(Alignment.CenterVertically))
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(status: String) {
    val bg = when (status) {
        "已落灰" -> Color(0xFFF0EEE9)
        "已损坏" -> DangerSoft
        else -> Color(0xFFE7F2EC)
    }
    val fg = when (status) {
        "已落灰" -> GrayBadge
        "已损坏" -> Danger
        else -> Color(0xFF1B6B52)
    }
    Row(
        Modifier.background(bg, RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(5.dp).background(fg, CircleShape))
        Spacer(Modifier.width(5.dp))
        Text(
            status.ifBlank { "—" },
            fontSize = 11.sp,
            color = fg,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun EmptyState(isEmpty: Boolean) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 54.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            if (isEmpty) "还没有钢笔" else "没有符合条件的钢笔",
            fontSize = 13.5.sp,
            color = Text3
        )
        Spacer(Modifier.height(10.dp))
        Text(
            if (isEmpty) "点右下角「新增」添加一支" else "换个关键词试试",
            fontSize = 12.sp,
            color = Text3,
            textAlign = TextAlign.Center
        )
    }
}

// ============================ 详情 ============================

/** 一条变更历史：字段名 + 前后值 + 来源 + 时间 */
@Composable
private fun HistoryRow(change: PenChange) {
    val timeFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }
    val sourceLabel = when (change.source) {
        PenChange.SOURCE_UNDO -> "撤销"
        PenChange.SOURCE_SYNC -> "同步"
        PenChange.SOURCE_AGENT -> "接口"
        else -> "手动"
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                change.fieldLabel,
                fontSize = 12.sp,
                color = Text2,
                modifier = Modifier.weight(1f)
            )
            Text(
                "$sourceLabel · ${timeFmt.format(Date(change.at))}",
                fontSize = 10.5.sp,
                color = Text3
            )
        }
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                change.before.ifBlank { "（空）" },
                fontSize = 12.5.sp,
                color = Text3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Text(" → ", fontSize = 12.sp, color = Text3)
            Text(
                change.after.ifBlank { "（空）" },
                fontSize = 12.5.sp,
                color = InkText,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
    HorizontalDivider(color = LineSoft)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailContent(
    pen: Pen,
    photo: File?,
    history: List<PenChange>,
    onToggleFav: () -> Unit,
    onUndo: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCleanNoInkChange: () -> Unit,
    onCleanNoReink: () -> Unit,
    onInkCount: () -> Unit,
    onPhotoClick: () -> Unit,
    onClose: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmClean by remember { mutableStateOf(false) }
    var askReink by remember { mutableStateOf(false) }
    var askInkChange by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
        ) {
            if (photo != null) {
                Box(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(246.dp)
                        .clip(RoundedCornerShape(20.dp)).background(Brand2)
                        .clickable(role = Role.Button, onClick = onPhotoClick),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(photo, "查看钢笔照片", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Text(
                        "查看原图",
                        Modifier.align(Alignment.BottomEnd).padding(10.dp)
                            .clip(CircleShape).background(Brand2).padding(horizontal = 10.dp, vertical = 6.dp),
                        color = Color.White, fontSize = 12.sp
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (photo == null) {
                    Box(
                        Modifier.size(60.dp).clip(RoundedCornerShape(8.dp)).background(BrandSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(Modifier.size(28.dp)) { drawNibMark(Brand) }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (pen.brand.isNotBlank()) {
                        Text(pen.brand, fontSize = 13.sp, color = Brand, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        pen.model.ifBlank { "未命名" },
                        fontFamily = FontFamily.Serif,
                        fontSize = 24.sp,
                        lineHeight = 29.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = InkText
                    )
                    StatusBadge(pen.status)
                }
                Box(
                    Modifier.size(48.dp).clip(CircleShape)
                        .clickable(
                            onClickLabel = if (pen.favorite) "取消最爱" else "加入最爱",
                            onClick = onToggleFav
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (pen.favorite) "♥" else "♡",
                        fontSize = 23.sp,
                        color = if (pen.favorite) Danger else Brand
                    )
                }
            }
            HorizontalDivider(color = Line)

            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(16.dp)).background(Color.White).padding(16.dp)
            ) {
                Text("钢笔参数", fontSize = 16.sp, color = InkText, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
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
                            InfoCell("上墨时间", pen.inkedDate, Modifier.weight(1f))
                        }
                        if (pen.manufactureDate.isNotBlank()) {
                            InfoCell("生产日期", pen.manufactureDate, Modifier.weight(1f))
                        }
                    }
                }
                HorizontalDivider(color = LineSoft)
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InfoCell("上墨次数", "${pen.inkCount} 次", Modifier.weight(1f))
                    Box(
                        Modifier.height(36.dp).clip(RoundedCornerShape(10.dp))
                            .border(1.dp, Brand.copy(alpha = 0.32f), RoundedCornerShape(10.dp))
                            .clickable(onClick = onInkCount).padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("上墨 +1", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Brand)
                    }
                }
                if (pen.feel.isNotBlank() || pen.note.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                            .background(Paper).padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (pen.feel.isNotBlank()) NoteBlock("使用感受", pen.feel)
                        if (pen.note.isNotBlank()) NoteBlock("备注", pen.note)
                    }
                }
            }
        }

        HorizontalDivider(color = Line)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                TextButton(onClick = { moreOpen = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("更多", color = Text2)
                }
                DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(if (history.isEmpty()) "修改历史" else "修改历史（${history.size}）") },
                        onClick = { moreOpen = false; historyOpen = true }
                    )
                    DropdownMenuItem(
                        text = { Text("删除钢笔", color = Danger) },
                        onClick = { moreOpen = false; confirmDelete = true }
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("关闭", color = Text2)
            }
            Box(
                Modifier.height(48.dp).clip(RoundedCornerShape(12.dp))
                    .border(1.dp, Brand.copy(alpha = 0.32f), RoundedCornerShape(12.dp))
                    .clickable { confirmClean = true }.padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("清洗", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Brand)
            }
            SheetButton("编辑", Brand2, Color.White, Modifier.width(104.dp), height = 48, onClick = onEdit)
        }
    }

    // ── 清洗：二级确认 → 先问是否上墨 → 上墨才问是否更换墨水 ──
    if (confirmClean) {
        AlertDialog(
            onDismissRequest = { confirmClean = false },
            title = { Text("清洗钢笔", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = { Text("确定清洗「${pen.brand} ${pen.model}」吗？") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClean = false
                    askReink = true
                }) { Text("确定", color = Brand) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClean = false }) { Text("取消", color = Text2) }
            },
            containerColor = Color.White
        )
    }
    if (askReink) {
        AlertDialog(
            onDismissRequest = { askReink = false },
            title = { Text("清洗后是否上墨", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = { Text("不上墨会把这支笔标记为「已落灰」；上墨则继续选择是否更换墨水。") },
            confirmButton = {
                TextButton(onClick = {
                    askReink = false
                    onCleanNoReink()
                }) { Text("不上墨", color = Brand) }
            },
            dismissButton = {
                TextButton(onClick = {
                    askReink = false
                    askInkChange = true
                }) { Text("上墨", color = Brand) }
            },
            containerColor = Color.White
        )
    }
    if (askInkChange) {
        AlertDialog(
            onDismissRequest = { askInkChange = false },
            title = { Text("是否更换墨水", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = { Text("未更换墨水时，上墨时间会重置为今天；更换墨水则进入编辑。") },
            confirmButton = {
                TextButton(onClick = {
                    askInkChange = false
                    onCleanNoInkChange()
                }) { Text("未更换墨水", color = Brand) }
            },
            dismissButton = {
                TextButton(onClick = {
                    askInkChange = false
                    onEdit()
                }) { Text("更换墨水", color = Brand) }
            },
            containerColor = Color.White
        )
    }

    // ── 二级面板：修改历史 ──
    if (historyOpen) {
        ModalBottomSheet(
            onDismissRequest = { historyOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color.White,
            dragHandle = { SheetHandle() }
        ) {
            HistorySheet(history, onUndo, onClose = { historyOpen = false })
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除钢笔", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = { Text("确定删除「${pen.brand} ${pen.model}」吗？此操作不可恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("删除", color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消", color = Text2) }
            },
            containerColor = Color.White
        )
    }
}

@Composable
private fun InfoCell(
    label: String,
    value: String,
    modifier: Modifier,
    valueColor: Color = InkText
) {
    Column(modifier.padding(vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, fontSize = 12.sp, color = Text2)
        Text(
            value.ifBlank { "未记录" },
            fontSize = 15.sp,
            lineHeight = 20.sp,
            color = if (value.isBlank()) Text2 else valueColor,
            fontWeight = if (value.isBlank()) FontWeight.Normal else FontWeight.SemiBold
        )
    }
}

@Composable
private fun NoteBlock(label: String, text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 12.sp, color = Brand, fontWeight = FontWeight.SemiBold)
        Text(text, fontSize = 14.sp, color = InkText, lineHeight = 21.sp)
    }
}

/** 二级面板：修改历史 + 撤销 */
@Composable
private fun HistorySheet(
    history: List<PenChange>,
    onUndo: () -> Unit,
    onClose: () -> Unit
) {
    Column(Modifier.fillMaxWidth().fillMaxHeight(0.88f)) {
        Row(
            Modifier.fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "修改历史",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = InkText,
                modifier = Modifier.weight(1f)
            )
            if (history.isNotEmpty()) {
                Text(
                    "撤销上一次",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Brand,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(BrandSoft)
                        .clickable { onUndo() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        HorizontalDivider(color = Line)
        Column(
            Modifier.fillMaxWidth().weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            if (history.isEmpty()) {
                Text("暂无修改记录", fontSize = 13.sp, color = Text3, modifier = Modifier.padding(vertical = 24.dp))
            }
            history.take(20).forEach { change ->
                HistoryRow(change)
            }
            Spacer(Modifier.height(20.dp))
        }
        HorizontalDivider(color = Line)
        Box(
            Modifier.fillMaxWidth().background(Color.White)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            SheetButton(
                "关闭", Color(0xFFF2F1EC), InkText,
                Modifier.fillMaxWidth(), height = 42, onClick = onClose
            )
        }
    }
}

// ============================ 表单 ============================

private enum class FormDateField { PURCHASE, INKED }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormContent(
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

    androidx.compose.runtime.DisposableEffect(key) {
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

    Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
        Row(
            Modifier.fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (initial == null) "添加钢笔" else "编辑钢笔",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = InkText,
                modifier = Modifier.weight(1f)
            )
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(Color(0xFFF2F1EC))
                    .clickable { onCancel() },
                contentAlignment = Alignment.Center
            ) {
                Text("✕", fontSize = 14.sp, color = Text2)
            }
        }
        HorizontalDivider(color = Line)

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

            Spacer(Modifier.height(20.dp))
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
                            onDismissRequest = { showCatMenu = false }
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
                    if (nibCat.isNotBlank()) {
                        Spacer(Modifier.height(9.dp))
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
                                    onDismissRequest = { showGoldMenu = false }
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
            }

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
            if (inkBrand.isNotBlank() && inkBrand != InkRules.NO_INK) {
                TextButton(onClick = {
                    inkBrand = ""
                    inkModel = ""
                    inkColor = ""
                }) { Text("清空墨水") }
            }
            if (inkedDate.isNotBlank()) {
                TextButton(onClick = {
                    inkedDate = ""
                    dateError = null
                }) { Text("清空上墨时间") }
            }

            Spacer(Modifier.height(20.dp))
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
                            onDismissRequest = { showStatusMenu = false }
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
            Row(verticalAlignment = Alignment.CenterVertically) {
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
                    TextButton(onClick = {
                        manufactureDate = ""
                        dateError = null
                    }) { Text("清空") }
                }
            }

            Spacer(Modifier.height(20.dp))
            FormSection("使用记录")
            FieldLabel("使用感受")
            AppTextField(feel, { feel = it }, "写点什么…", singleLine = false, minHeight = 64)

            FieldLabel("备注")
            AppTextField(note, { note = it }, "如：和另一支互换笔尖、购买渠道…", singleLine = false, minHeight = 56)

            FieldLabel("图片")
            val currentPhoto = photo
            if (currentPhoto != null) {
                Box(
                    Modifier.size(140.dp).clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF1EFE9)),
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
                    Modifier.size(140.dp)
                        .border(1.dp, Color(0xFFD8D2C4), RoundedCornerShape(12.dp))
                        .background(Color(0xFFFBFAF6)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("未选择图片", fontSize = 12.sp, color = Text3)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetButton(
                    text = "选择图片",
                    background = Color(0xFFF2F1EC),
                    contentColor = InkText,
                    modifier = Modifier.weight(1f),
                    height = 36,
                    onClick = { photoLauncher.launch("image/*") }
                )
                SheetButton(
                    text = "移除图片",
                    background = Color(0xFFF2F1EC),
                    contentColor = InkText,
                    modifier = Modifier.weight(1f),
                    height = 36,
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
            Spacer(Modifier.height(20.dp))
        }

        HorizontalDivider(color = Line)
        dateError?.let { message ->
            Text(
                message,
                color = Danger,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp)
            )
        }
        Row(
            Modifier.fillMaxWidth().background(Color.White)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SheetButton("取消", Color(0xFFF2F1EC), InkText, Modifier.weight(1f), onClick = onCancel)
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

// ============================ 墨水收藏 ============================

@Composable
private fun InkCollectionSheet(
    inks: List<Ink>,
    photoOf: (String) -> File,
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    onClose: () -> Unit
) {
    val collator = remember { Collator.getInstance(Locale.CHINA) }
    val sorted = remember(inks) {
        inks.sortedWith(Comparator { a, b ->
            var c = collator.compare(a.brand, b.brand)
            if (c == 0) c = collator.compare(a.model, b.model)
            if (c == 0) c = collator.compare(a.color, b.color)
            c
        })
    }

    Column(Modifier.fillMaxWidth().fillMaxHeight(0.88f)) {
        Row(
            Modifier.fillMaxWidth()
                .padding(start = 18.dp, end = 14.dp, top = 4.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("墨水收藏", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = InkText)
                Text("共 ${inks.size} 瓶", fontSize = 12.sp, color = Text2)
            }
            TextButton(onClick = onAdd) { Text("+ 新增", color = Brand, fontWeight = FontWeight.SemiBold) }
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(Color(0xFFF2F1EC))
                    .clickable { onClose() },
                contentAlignment = Alignment.Center
            ) {
                Text("✕", fontSize = 14.sp, color = Text2)
            }
        }
        HorizontalDivider(color = Line)

        if (sorted.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().weight(1f).padding(horizontal = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("还没有墨水", color = InkText, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "把常用墨水加进来，编辑钢笔时就能直接选，不用每次手填。",
                    fontSize = 12.5.sp,
                    color = Text2,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                SheetButton(
                    text = "添加第一瓶墨水",
                    background = Brand2,
                    contentColor = Color.White,
                    primary = true,
                    height = 42,
                    onClick = onAdd
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)
            ) {
                items(sorted, key = { it.id }) { ink ->
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFFBFAF6))
                            .border(1.dp, Line, RoundedCornerShape(12.dp))
                            .clickable { onEdit(ink.id) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            Modifier.size(52.dp).clip(RoundedCornerShape(9.dp))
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
                                Text("墨", fontSize = 18.sp, color = Brand.copy(alpha = 0.55f))
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                ink.displayName,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = InkText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                ink.detailText.ifBlank { "未补充颜色 / 价格 / 购入时间" },
                                fontSize = 12.sp,
                                color = Text2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text("编辑", fontSize = 12.5.sp, color = Brand)
                    }
                }
            }
        }

        HorizontalDivider(color = Line)
        Box(
            Modifier.fillMaxWidth().background(Color.White)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            SheetButton(
                "关闭", Color(0xFFF2F1EC), InkText,
                Modifier.fillMaxWidth(), height = 42, onClick = onClose
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InkFormContent(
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

    androidx.compose.runtime.DisposableEffect(key) {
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
            id = initial?.id ?: java.util.UUID.randomUUID().toString(),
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
        onSave(ink, initial == null)
    }

    Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f)) {
        Row(
            Modifier.fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (initial == null) "添加墨水" else "编辑墨水",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = InkText,
                modifier = Modifier.weight(1f)
            )
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(Color(0xFFF2F1EC))
                    .clickable { onCancel() },
                contentAlignment = Alignment.Center
            ) {
                Text("✕", fontSize = 14.sp, color = Text2)
            }
        }
        HorizontalDivider(color = Line)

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

            Spacer(Modifier.height(20.dp))
            FormSection("购入记录")
            bottles.forEachIndexed { index, bottle ->
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (index == 0) "第 1 瓶" else "第 ${index + 1} 瓶",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Brand,
                        modifier = Modifier.weight(1f)
                    )
                    if (index > 0) {
                        Text(
                            "删除",
                            fontSize = 12.5.sp,
                            color = Danger,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    bottles.removeAt(index)
                                    dateError = null
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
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
                    TextButton(onClick = {
                        bottles[index] = bottle.copy(date = "")
                        dateError = null
                    }) { Text("清空第 ${index + 1} 瓶的购入时间", fontSize = 12.sp) }
                }
            }
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = {
                bottles.add(InkPurchase())
            }) { Text("+ 再买一瓶（追加购入记录）", color = Brand, fontSize = 13.sp) }

            Spacer(Modifier.height(20.dp))
            FormSection("图片")
            val currentPhoto = photo
            if (currentPhoto != null) {
                Box(
                    Modifier.size(140.dp).clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF1EFE9)),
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
                    Modifier.size(140.dp)
                        .border(1.dp, Color(0xFFD8D2C4), RoundedCornerShape(12.dp))
                        .background(Color(0xFFFBFAF6)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("未选择图片", fontSize = 12.sp, color = Text3)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetButton(
                    text = "选择图片",
                    background = Color(0xFFF2F1EC),
                    contentColor = InkText,
                    modifier = Modifier.weight(1f),
                    height = 36,
                    onClick = { photoLauncher.launch("image/*") }
                )
                SheetButton(
                    text = "移除图片",
                    background = Color(0xFFF2F1EC),
                    contentColor = InkText,
                    modifier = Modifier.weight(1f),
                    height = 36,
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
                Spacer(Modifier.height(22.dp))
                TextButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("删除这瓶墨水", color = Danger) }
            }
            Spacer(Modifier.height(20.dp))
        }

        HorizontalDivider(color = Line)
        dateError?.let { message ->
            Text(
                message,
                color = Danger,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp)
            )
        }
        Row(
            Modifier.fillMaxWidth().background(Color.White)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SheetButton("取消", Color(0xFFF2F1EC), InkText, Modifier.weight(1f), onClick = onCancel)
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
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除墨水", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = { Text("「${initial.displayName}」会从墨水收藏里删除，已使用它的钢笔不受影响。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    saved.value = true
                    onDelete(initial.id)
                }) { Text("删除", color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消", color = Text2) }
            },
            containerColor = Color.White
        )
    }
}

@Composable
private fun InkPickerDialog(
    inks: List<Ink>,
    currentBrand: String,
    currentModel: String,
    currentColor: String,
    onPick: (Ink) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val collator = remember { Collator.getInstance(Locale.CHINA) }
    val sorted = remember(inks) {
        inks.sortedWith(Comparator { a, b ->
            var c = collator.compare(a.brand, b.brand)
            if (c == 0) c = collator.compare(a.model, b.model)
            if (c == 0) c = collator.compare(a.color, b.color)
            c
        })
    }
    val currentKey = Ink.contentKey(currentBrand, currentModel, currentColor)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .background(Color.White)
            ) {
                Row(
                    Modifier.fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "选择墨水",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = InkText,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(Color(0xFFF2F1EC))
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✕", fontSize = 14.sp, color = Text2)
                    }
                }
                HorizontalDivider(color = Line)

                if (sorted.isEmpty()) {
                    Text(
                        "墨水收藏是空的。先回首页点「墨水」，把常用墨水加进来。",
                        fontSize = 13.sp,
                        color = Text3,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 34.dp)
                    )
                } else {
                    LazyColumn(
                        Modifier.fillMaxWidth().heightIn(max = 400.dp).padding(horizontal = 12.dp)
                    ) {
                        items(sorted, key = { it.id }) { ink ->
                            val selected = Ink.contentKey(ink.brand, ink.model, ink.color) == currentKey
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) Color(0xFFE9F2ED) else Color.Transparent)
                                    .clickable { onPick(ink) }
                                    .padding(horizontal = 12.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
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
                                            color = if (selected) Brand.copy(alpha = 0.7f) else Text3,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (selected) Text("✓", color = Brand, fontSize = 14.sp)
                            }
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onClear, modifier = Modifier.weight(1f)) {
                        Text("不使用墨水", color = Text2)
                    }
                    TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("取消", color = Brand)
                    }
                }
            }
        }
    }
}

// ============================ 选择器 ============================

private data class PickEntry(
    val canon: String,
    val count: Int,
    val meta: String,
    val usualColor: String = ""
)

@Composable
private fun PickerSheet(
    kind: String,
    allPens: List<Pen>,
    current: String,
    onPick: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val entries = remember(kind, allPens) { buildEntries(kind, allPens) }
    var newValue by remember { mutableStateOf("") }
    val currentKey = NibRules.normKey(current)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .background(Color.White)
            ) {
                Row(
                    Modifier.fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        when (kind) {
                            "inkBrand" -> "选择墨水品牌"
                            else -> "笔尖粗细"
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = InkText,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(Color(0xFFF2F1EC))
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✕", fontSize = 14.sp, color = Text2)
                    }
                }
                HorizontalDivider(color = Line)

                if (entries.isEmpty()) {
                    Text(
                        "还没有记录，直接在下面新增",
                        fontSize = 13.sp,
                        color = Text3,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                        textAlign = TextAlign.Center
                    )
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp).padding(horizontal = 12.dp)) {
                        items(entries, key = { it.canon }) { entry ->
                            val selected = NibRules.normKey(entry.canon) == currentKey
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) Color(0xFFE9F2ED) else Color.Transparent)
                                    .clickable { onPick(entry.canon, entry.usualColor) }
                                    .padding(horizontal = 12.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    entry.canon,
                                    fontSize = 14.5.sp,
                                    color = if (selected) Brand else InkText,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    entry.meta,
                                    fontSize = 11.5.sp,
                                    color = if (selected) Brand.copy(alpha = 0.7f) else Text3
                                )
                            }
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.weight(1f).heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFFBFAF6))
                            .border(1.dp, Line, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 11.dp)
                    ) {
                        if (newValue.isEmpty()) {
                            Text(
                                if (kind == "inkBrand") "新增墨水品牌" else "新增粗细，如 XXF",
                                fontSize = 13.5.sp,
                                color = Text3
                            )
                        }
                        BasicTextField(
                            value = newValue,
                            onValueChange = { newValue = it },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 14.sp, color = InkText),
                            cursorBrush = SolidColor(Brand),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Text(
                        "添加",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brand)
                            .clickable {
                                val v = newValue.trim()
                                if (v.isEmpty()) {
                                    return@clickable
                                }
                                onPick(v, "")
                                newValue = ""
                            }
                            .padding(horizontal = 18.dp, vertical = 11.dp)
                    )
                }
            }
        }
    }
}

private fun buildEntries(kind: String, pens: List<Pen>): List<PickEntry> {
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

private fun usualColor(group: List<Pen>): String {
    val counts = LinkedHashMap<String, Int>()
    group.forEach { pen ->
        val c = pen.inkColor.trim()
        if (c.isNotEmpty() && c != InkRules.NO_COLOR) counts[c] = (counts[c] ?: 0) + 1
    }
    return counts.maxByOrNull { it.value }?.key ?: ""
}

// ============================ 通用小部件 ============================

@Composable
private fun SyncSheet(vm: PenViewModel, onClose: () -> Unit) {
    val st by vm.syncState.collectAsState()
    // 每秒刷新一次，让重试倒计时走起来
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            tick++
        }
    }
    var url by remember { mutableStateOf(st.serverUrl) }
    LaunchedEffect(st.serverUrl) { if (st.serverUrl.isNotBlank()) url = st.serverUrl }
    val timeFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) }
    val context = LocalContext.current
    val blePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) vm.discoverViaBle() else vm.showToast("没有蓝牙扫描权限，去系统设置里允许后再试")
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 22.dp)) {
        Text("数据同步", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = InkText)
        Spacer(Modifier.height(6.dp))
        Text(
            "电脑上运行同步服务后，两台手机填入同一个地址。任一端新增、修改或删除，其他端下次接入时会自动对齐。",
            fontSize = 12.sp,
            color = Text2,
            lineHeight = 18.sp
        )
        FieldLabel("电脑地址")
        AppTextField(
            value = url,
            onValueChange = { url = it },
            placeholder = "例如 192.168.1.10:18765",
            keyboardType = KeyboardType.Uri
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "自动发现电脑",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = Brand,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { vm.discoverServer() }
                    .padding(horizontal = 2.dp, vertical = 4.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "同一 Wi-Fi 下，电脑 IP 变了也能自动找回",
                fontSize = 11.sp,
                color = Text3
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "蓝牙发现电脑",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = Brand,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        if (BleDiscovery.hasPermission(context)) {
                            vm.discoverViaBle()
                        } else {
                            blePermLauncher.launch(Manifest.permission.BLUETOOTH_SCAN)
                        }
                    }
                    .padding(horizontal = 2.dp, vertical = 4.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "跨网段时用：扫电脑的蓝牙广播定位",
                fontSize = 11.sp,
                color = Text3
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "写入 NFC 标签",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = Brand,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        val act = context.findActivity()
                        if (act == null) return@clickable
                        vm.prepareTagWrite { id ->
                            if (id == null) {
                                vm.showToast("先连上电脑，再写标签")
                            } else {
                                vm.showToast("请把 NFC 标签贴到手机背面…")
                                NfcTagWriter.write(act, id) { result -> vm.showToast(result) }
                            }
                        }
                    }
                    .padding(horizontal = 2.dp, vertical = 4.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "碰一下即可同步，跨网段也能用",
                fontSize = 11.sp,
                color = Text3
            )
        }
        Spacer(Modifier.height(2.dp))
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("自动同步", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = InkText)
                Text("打开 App 时每分钟与电脑对比一次", fontSize = 11.5.sp, color = Text3)
            }
            Switch(checked = st.auto, onCheckedChange = { vm.setSyncAuto(it) })
        }
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFFFBFAF6))
                .padding(12.dp)
        ) {
            Text(
                if (st.serverUrl.isBlank()) "尚未设置电脑地址" else "服务器：${st.serverUrl}",
                fontSize = 12.sp,
                color = Text2
            )
            Spacer(Modifier.height(3.dp))
            Text(
                "上次同步：" +
                    if (st.lastSyncAt > 0) timeFmt.format(Date(st.lastSyncAt)) else "还没有同步过",
                fontSize = 12.sp,
                color = Text2
            )
            if (st.serverCount >= 0) {
                Spacer(Modifier.height(3.dp))
                Text("服务器记录：${st.serverCount} 支", fontSize = 12.sp, color = Text2)
            }
            if (st.running) {
                Spacer(Modifier.height(3.dp))
                Text("正在同步…", fontSize = 12.sp, color = Gold)
            }
            if (!st.ok && st.errorKind != com.zhangxi.mypens.data.SyncErrorKind.NONE) {
                Spacer(Modifier.height(5.dp))
                Text(
                    "建议：" + vm.syncAdvice(st.errorKind),
                    fontSize = 11.5.sp,
                    color = Text2,
                    lineHeight = 16.sp
                )
            }
            if (st.pendingCount > 0 && !st.ok) {
                Spacer(Modifier.height(3.dp))
                Text(
                    "有 ${st.pendingCount} 条本地改动等待推送，恢复连接后自动补",
                    fontSize = 11.5.sp,
                    color = Gold
                )
            }
            if (st.retryAt > 0) {
                Spacer(Modifier.height(3.dp))
                val secs = ((st.retryAt - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
                Text(
                    "约 ${secs}s 后自动重试",
                    fontSize = 11.5.sp,
                    color = Text3
                )
            }
            if (st.message.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    st.message,
                    fontSize = 12.sp,
                    color = if (st.ok) Brand else Danger
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetButton(
                text = "保存并同步",
                background = Brand,
                contentColor = Color.White,
                modifier = Modifier.weight(1f),
                primary = true,
                onClick = { vm.setSyncServer(url) }
            )
            SheetButton(
                text = "立即同步",
                background = Color(0xFFF1EFE9),
                contentColor = Brand,
                modifier = Modifier.weight(1f),
                onClick = { vm.syncNow() }
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "关闭",
            fontSize = 13.sp,
            color = Text2,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { onClose() }
                .padding(vertical = 11.dp)
        )
    }
}

@Composable
private fun AgentSheet(vm: PenViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(vm.agentEnabled()) }
    var port by remember { mutableStateOf(vm.agentPort().toString()) }
    var token by remember { mutableStateOf(vm.agentToken()) }
    var checkToken by remember { mutableStateOf(vm.agentTokenCheck()) }
    var optimized by remember { mutableStateOf(isIgnoringBattery(context)) }
    var notifyGranted by remember { mutableStateOf(hasNotificationPermission(context)) }
    val clipboard = LocalClipboardManager.current
    val notifyLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifyGranted = granted
        vm.showToast(if (granted) "已授予通知权限" else "未授予通知权限，后台可能被杀")
    }
    // 从系统设置返回时刷新省电白名单 / 通知权限状态
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                optimized = isIgnoringBattery(context)
                notifyGranted = hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 22.dp)) {
        Text("Agent 本机接口", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = InkText)
        Spacer(Modifier.height(6.dp))
        Text(
            "只监听 127.0.0.1，手机内的 Agent 用 HTTP 直接读写钢笔数据。" +
                "接口开启时前台服务保活，退到后台、锁屏仍可访问；关闭开关或划掉最近任务即停止。",
            fontSize = 12.sp,
            color = Text2,
            lineHeight = 18.sp
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("启用接口", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = InkText)
                Text("关闭后端口与前台服务一起停止", fontSize = 11.5.sp, color = Text3)
            }
            Switch(
                checked = enabled,
                onCheckedChange = {
                    if (it && !notifyGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    enabled = it
                    vm.setAgentEnabled(it)
                    vm.showToast(if (it) "接口已开启" else "接口已关闭")
                }
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("后台保活", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = InkText)
                Text(
                    if (optimized) "已优化：系统不会按省电策略冻结接口"
                    else "未优化：深度休眠时可能被系统限制",
                    fontSize = 11.5.sp,
                    color = if (optimized) Brand else Gold
                )
            }
            if (!optimized) {
                OutlineChip("去设置") { openBatterySettings(context) }
            }
        }
        if (!notifyGranted) {
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFFFF6DC))
                    .clickable {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                    .padding(10.dp)
            ) {
                Text(
                    "未授予通知权限，后台可能被杀",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF8A5A00)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "接口仍可用，但没有常驻通知就无法享受前台服务保活。点此授予通知权限。",
                    fontSize = 11.sp,
                    color = Color(0xFF8A5A00),
                    lineHeight = 16.sp
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("校验令牌", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = InkText)
                Text("关闭后本机任意程序都能读写", fontSize = 11.5.sp, color = Text3)
            }
            Switch(
                checked = checkToken,
                onCheckedChange = {
                    checkToken = it
                    vm.setAgentTokenCheck(it)
                    vm.showToast(if (it) "已开启令牌校验" else "已关闭令牌校验")
                }
            )
        }
        FieldLabel("端口")
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppTextField(
                value = port,
                onValueChange = { port = it.filter { c -> c.isDigit() }.take(5) },
                placeholder = "18766",
                keyboardType = KeyboardType.Number,
                modifier = Modifier.weight(1f)
            )
            SheetButton(
                text = "保存并重启",
                background = Color(0xFFF1EFE9),
                contentColor = Brand,
                height = 42,
                onClick = {
                    if (vm.setAgentPort(port)) {
                        vm.setAgentEnabled(true)
                        enabled = true
                        vm.showToast("端口已改为 $port")
                    } else {
                        vm.showToast("端口需在 1024–65535")
                    }
                }
            )
        }
        FieldLabel("访问令牌")
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFFFBFAF6))
                .padding(12.dp)
        ) {
            Text(token, fontSize = 13.sp, color = InkText, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.height(3.dp))
            Text(
                "请求头带 X-Pen-Token: $token（关闭校验后可不带）",
                fontSize = 11.sp,
                color = Text3,
                lineHeight = 16.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineChip("复制令牌") {
                clipboard.setText(AnnotatedString(token))
                vm.showToast("令牌已复制")
            }
            OutlineChip("重置令牌") {
                token = vm.resetAgentToken()
                vm.showToast("已重置，旧令牌立即失效")
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "接口：GET /health、GET /meta、GET /pens、GET /pens/{id}、POST /pens、" +
                "PATCH /pens/{id}、DELETE /pens/{id}、POST /pens/bulk、GET /photos/{name}、POST /sync",
            fontSize = 11.sp,
            color = Text3,
            lineHeight = 16.sp
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "关闭",
            fontSize = 13.sp,
            color = Text2,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { onClose() }
                .padding(vertical = 11.dp)
        )
    }
}

private fun hasNotificationPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
        context, Manifest.permission.POST_NOTIFICATIONS
    ) == PackageManager.PERMISSION_GRANTED
}

private fun isIgnoringBattery(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

/** Compose 里拿到的常是 ContextThemeWrapper，需要一层层剥到 Activity */
private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return c as? Activity
}

/** 只做检测 + 跳转，不替用户改设置；厂商拦截时退到设置列表 */
private fun openBatterySettings(context: Context) {
    val request = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${context.packageName}")
    )
    if (runCatching { context.startActivity(request) }.isSuccess) return
    runCatching {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}

@Composable
private fun SheetHandle() {
    Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.width(36.dp).height(4.dp)
                .background(Color(0xFFDFDBD1), RoundedCornerShape(999.dp))
        )
    }
}

@Composable
private fun BoxScope.ToastBar(message: String) {
    Box(
        Modifier.align(Alignment.BottomCenter)
            .padding(start = 24.dp, end = 24.dp, bottom = 100.dp)
            .shadow(8.dp, RoundedCornerShape(999.dp))
            .background(Color(0xF0122D25), RoundedCornerShape(999.dp))
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Text(message, color = Color.White, fontSize = 13.sp)
    }
}

@Composable
private fun FormSection(title: String) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(title, color = Brand2, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        HorizontalDivider(Modifier.weight(1f), color = Line)
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text,
        fontSize = 11.5.sp,
        color = Text2,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.4.sp,
        modifier = Modifier.padding(bottom = 7.dp, top = 9.dp, start = 1.dp)
    )
}

@Composable
private fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minHeight: Int = 42,
    keyboardType: KeyboardType = KeyboardType.Text,
    onClick: (() -> Unit)? = null,
    trailing: String? = null,
    suffix: String? = null
) {
    val clickAction = onClick
    Box(
        modifier.fillMaxWidth().heightIn(min = minHeight.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFFBFAF6))
            .border(1.dp, Line, RoundedCornerShape(10.dp))
            .then(
                if (clickAction != null) Modifier.clickable { clickAction() } else Modifier
            )
            .padding(
                start = 12.dp,
                end = when {
                    trailing != null -> 26.dp
                    suffix != null -> 44.dp
                    else -> 12.dp
                },
                top = 11.dp,
                bottom = 11.dp
            )
    ) {
        if (clickAction != null) {
            // 选择型字段：只读展示，点击交给外层 Box 处理（避免输入框吞掉点击事件）
            Text(
                value.ifEmpty { placeholder },
                fontSize = 14.5.sp,
                color = if (value.isEmpty()) Text3 else InkText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            if (value.isEmpty() && placeholder.isNotEmpty()) {
                Text(placeholder, fontSize = 14.5.sp, color = Text3)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                textStyle = TextStyle(fontSize = 14.5.sp, color = InkText),
                cursorBrush = SolidColor(Brand),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (trailing != null) {
            Text(
                trailing,
                fontSize = 11.sp,
                color = Text3,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }
        if (suffix != null) {
            Text(
                suffix,
                fontSize = 14.sp,
                color = Text2,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }
    }
}

@Composable
private fun SheetButton(
    text: String,
    background: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    height: Int = 44,
    onClick: () -> Unit
) {
    Box(
        modifier.height(height.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = contentColor
        )
    }
}

// ============================ 排序 / 过滤 ============================

private data class PenGroup(val title: String, val pens: List<Pen>)

/** 常见笔尖粗细，按由细到粗排列；自定义值排在后面 */
private val NIB_SIZE_ORDER = listOf(
    "XXF", "EEF", "XF", "EF", "03F", "F", "MF", "M", "FM",
    "B", "BB", "BBB", "1.0", "1.1", "STUB", "X"
)

private fun nibSizeRank(raw: String): Int {
    val key = raw.trim().uppercase(Locale.ROOT).replace(" ", "")
    if (key.isEmpty()) return 999
    return NIB_SIZE_ORDER.indexOf(key).let { if (it < 0) 500 else it }
}

private fun nibCatOf(p: Pen): String =
    p.nibCat.trim().ifBlank { NibRules.catOf(p.nibMat) }.trim()

private fun nibMatTitle(p: Pen): String {
    val cat = nibCatOf(p)
    return if (cat.isEmpty() && p.nibMat.isBlank()) "未标注笔尖"
    else NibRules.display(cat, p.nibMat).ifBlank { "未标注笔尖" }
}

private fun nibCatRank(p: Pen): Int = when (nibCatOf(p)) {
    "金尖" -> 0
    "钢尖" -> 1
    "" -> 3
    else -> 2
}

private fun priceBucket(p: Pen): String {
    val v = priceNum(p.price)
    if (v <= 0.0) return "未标价"
    return when {
        v < 50 -> "¥0–50"
        v < 100 -> "¥50–100"
        v < 300 -> "¥100–300"
        v < 1000 -> "¥300–1000"
        else -> "¥1000 以上"
    }
}

private fun groupTitle(p: Pen, sortMode: String): String = when (sortMode) {
    "brand" -> p.brand.trim().ifBlank { "未标品牌" }
    "ink" -> p.inkName.trim().ifBlank { InkRules.NO_INK }
    "nibmat" -> nibMatTitle(p)
    "nib" -> p.nib.trim().uppercase(Locale.ROOT).ifBlank { "未标粗细" }
    "price" -> priceBucket(p)
    else -> ""
}

private fun buildGroups(pens: List<Pen>, sortMode: String): List<PenGroup> {
    if (sortMode !in GROUPED_SORTS) return emptyList()
    val map = LinkedHashMap<String, MutableList<Pen>>()
    pens.forEach { p -> map.getOrPut(groupTitle(p, sortMode)) { mutableListOf() }.add(p) }
    return map.map { (title, list) -> PenGroup(title, list) }
}

/**
 * 单个字段的模糊匹配：
 * 1) 直接包含，例如搜「英」命中「英雄」；
 * 2) 中文关键词允许中间跳过字符，例如搜「英雄616」命中「英雄 616S」；
 * 3) 中文关键词允许 1 个错字，例如「英字」命中「英雄」、「柏利金」命中「百利金」。
 * 两个字时要求首字相同，避免「派克」「永生」这类完全无关的词互相命中；
 * 代价是「金尖」这类同首字词也会带出「金豪」，取舍上偏向召回。
 * 纯数字 / 纯字母（型号、粗细）只做包含匹配，否则搜「616」会因跳字命中一堆日期。
 * 长文本（手感、备注）只做包含匹配，避免每次输入都跑编辑距离。
 */
private fun fuzzyHit(rawText: String, keyword: String): Boolean {
    val text = rawText.lowercase(Locale.CHINA)
    if (text.isBlank()) return false
    if (text.contains(keyword)) return true
    if (text.length > 24) return false
    if (keyword.none { it.isCjk() }) return false
    if (keyword.length >= 2 && isSubsequence(keyword, text)) return true
    if (keyword.length !in 2..8) return false
    val sameHead = keyword.length == 2
    if (nearMatch(text, keyword, 1, sameHead)) return true
    // 忽略空格再比一次：搜「驼鸟905」也能命中「鸵鸟 905」
    val tightText = text.replace(" ", "")
    val tightKeyword = keyword.replace(" ", "")
    if (tightText == text && tightKeyword == keyword) return false
    return nearMatch(tightText, tightKeyword, 1, sameHead)
}

private fun Char.isCjk(): Boolean = code in 0x4E00..0x9FFF

/** keyword 的字符是否按顺序出现在 text 里 */
private fun isSubsequence(keyword: String, text: String): Boolean {
    var i = 0
    for (ch in text) {
        if (i >= keyword.length) break
        if (ch == keyword[i]) i++
    }
    return i == keyword.length
}

/**
 * 允许一个错字的近似匹配：在同样长度的片段上比较编辑距离。
 * [sameHead] 为 true 时片段首字必须与关键词首字相同，用于两字词收紧范围。
 * 顺序颠倒（如「乐写」找「写乐」）属于 2 处编辑，不会被命中。
 */
private fun nearMatch(text: String, keyword: String, limit: Int, sameHead: Boolean): Boolean {
    val len = keyword.length
    if (text.length < len) return false
    for (start in 0..text.length - len) {
        val window = text.substring(start, start + len)
        if (sameHead && window[0] != keyword[0]) continue
        if (editDistanceWithin(keyword, window, limit)) return true
    }
    // 关键词比原文长时（如搜「英雄钢笔」命中「英雄」），允许原文作为窗口
    if (len > text.length && !sameHead && editDistanceWithin(keyword, text, limit)) return true
    return false
}

/** 带提前退出的编辑距离，超过 limit 直接返回 false */
private fun editDistanceWithin(a: String, b: String, limit: Int): Boolean {
    if (abs(a.length - b.length) > limit) return false
    var prev = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val cur = IntArray(b.length + 1)
        cur[0] = i
        var rowMin = cur[0]
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            if (cur[j] < rowMin) rowMin = cur[j]
        }
        if (rowMin > limit) return false
        prev = cur
    }
    return prev[b.length] <= limit
}

private fun sortAndFilter(pens: List<Pen>, query: String, sortMode: String, reversed: Boolean = false): List<Pen> {
    // 多个关键词用空格分隔，要求每个都能命中（可以落在不同字段上）
    val tokens = query.trim().lowercase(Locale.CHINA).split(Regex("\\s+")).filter { it.isNotBlank() }
    val collator = Collator.getInstance(Locale.CHINA)

    val filtered = if (tokens.isEmpty()) pens else pens.filter { p ->
        val fields = listOf(
            p.brand, p.model, p.nib, p.nibMat, p.nibCat,
            NibRules.display(p.nibCat, p.nibMat),
            p.inkName, p.inkBrand, p.inkModel, p.inkColor, p.status, p.date, p.price, p.feel,
            p.note, p.inkedDate, p.manufactureDate
        )
        tokens.all { kw -> fields.any { fuzzyHit(it, kw) } }
    }

    val byName = Comparator<Pen> { a, b ->
        var c = collator.compare(a.brand, b.brand)
        if (c == 0) c = collator.compare(a.model, b.model)
        c
    }

    return when (sortMode) {
        "brand" -> filtered.sortedWith(Comparator { a, b ->
            val aBlank = a.brand.isBlank()
            val bBlank = b.brand.isBlank()
            if (aBlank != bBlank) {
                if (aBlank) 1 else -1
            } else byName.compare(a, b)
        })

        "ink" -> filtered.sortedWith(Comparator { a, b ->
            val aEmpty = a.inkName.isBlank() || a.inkBrand == InkRules.NO_INK
            val bEmpty = b.inkName.isBlank() || b.inkBrand == InkRules.NO_INK
            if (aEmpty != bEmpty) {
                if (aEmpty) 1 else -1
            } else {
                var c = collator.compare(a.inkBrand, b.inkBrand)
                if (c == 0) c = collator.compare(a.inkModel, b.inkModel)
                if (c == 0) c = byName.compare(a, b)
                c
            }
        })

        "nibmat" -> filtered.sortedWith(Comparator { a, b ->
            val ar = nibCatRank(a)
            val br = nibCatRank(b)
            if (ar != br) ar - br
            else {
                var c = collator.compare(nibMatTitle(a), nibMatTitle(b))
                if (c == 0) c = byName.compare(a, b)
                c
            }
        })

        "nib" -> filtered.sortedWith(Comparator { a, b ->
            val ar = nibSizeRank(a.nib)
            val br = nibSizeRank(b.nib)
            if (ar != br) ar - br
            else {
                var c = collator.compare(a.nib, b.nib)
                if (c == 0) c = byName.compare(a, b)
                c
            }
        })

        "price" -> filtered.sortedWith(Comparator { a, b ->
            val av = priceNum(a.price)
            val bv = priceNum(b.price)
            val c = av.compareTo(bv)
            if (c != 0) c else byName.compare(a, b)
        })

        "fav" -> filtered.sortedWith(Comparator { a, b ->
            if (a.favorite != b.favorite) {
                if (a.favorite) -1 else 1
            } else {
                b.date.compareTo(a.date)
            }
        })

        "inkedDate" -> filtered.sortedByDescending { it.inkedDate.ifBlank { "" } }

        "manufactureDate" -> filtered.sortedByDescending { pen ->
            val date = pen.manufactureDate.ifBlank { "" }
            when (date.length) {
                4 -> "$date-01-01"
                7 -> "$date-01"
                else -> date
            }
        }

        else -> filtered.sortedByDescending { it.date }
    }.let { if (reversed) it.asReversed() else it }
}

// ============================ 日期工具 ============================

private fun dateToMillis(date: String): Long? {
    if (date.isBlank()) return null
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).apply {
        timeZone = TimeZone.getTimeZone("UTC")
        isLenient = false
    }
    return runCatching { fmt.parse(date)?.time }.getOrNull()
}

private fun millisToDate(ms: Long): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return fmt.format(Date(ms))
}
