package com.zhangxi.mypens.ui

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil.compose.AsyncImage
import com.zhangxi.mypens.PenViewModel
import com.zhangxi.mypens.data.PenRepository
import com.zhangxi.mypens.data.findNibForPen
import com.zhangxi.mypens.data.todayString
import kotlinx.coroutines.delay
import java.io.File

/**
 * 应用根节点：只负责状态编排、回退顺序与各面板的开关，
 * 具体界面分别在 HomeScreen / PenDetail / PenForm / InkSheets / SyncAgentSheets / StatsSheet。
 */
@Composable
fun AppRoot(vm: PenViewModel) {
    val pens by vm.pens.collectAsState()
    val inks by vm.inks.collectAsState()
    val nibs by vm.nibs.collectAsState()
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
    var sortMode by rememberSaveable { mutableStateOf("smart") }
    var sortReversed by rememberSaveable { mutableStateOf(false) }
    var filterKey by rememberSaveable { mutableStateOf("all") }
    val collection = remember(pens, filterKey) {
        when (filterKey) {
            "fav" -> pens.filter { it.favorite }
            "inuse" -> pens.filter { it.status == "使用中" }
            else -> pens
        }
    }
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var formOpen by rememberSaveable { mutableStateOf(false) }
    var lightboxPhoto by rememberSaveable { mutableStateOf<String?>(null) }
    var toastMsg by remember { mutableStateOf<String?>(null) }
    var toastSeq by remember { mutableStateOf(0) }
    // 面板开关都用 rememberSaveable：换主题时整树重建，面板不能被顺手关掉
    var syncOpen by rememberSaveable { mutableStateOf(false) }
    var agentOpen by rememberSaveable { mutableStateOf(false) }
    var statsOpen by rememberSaveable { mutableStateOf(false) }
    var inksOpen by rememberSaveable { mutableStateOf(false) }
    var inkFormOpen by rememberSaveable { mutableStateOf(false) }
    var nibsOpen by rememberSaveable { mutableStateOf(false) }
    var nibFormOpen by rememberSaveable { mutableStateOf(false) }
    var themeOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOrigin by rememberSaveable { mutableStateOf<String?>(null) }
    var editingInkId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingNibId by rememberSaveable { mutableStateOf<String?>(null) }
    var noteMigrations by remember { mutableStateOf<List<PenRepository.NoteMigration>?>(null) }
    var lastBack by remember { mutableStateOf(0L) }

    // 首次进入检查一次：nibMat 里是否还塞着备注内容，提供一次性迁移
    LaunchedEffect(Unit) {
        val found = vm.findNoteMigrations()
        if (found.isNotEmpty()) noteMigrations = found
    }

    fun showToast(msg: String) {
        toastMsg = msg
        toastSeq++
    }

    LaunchedEffect(Unit) {
        vm.toast.collect {
            toastMsg = it
            toastSeq++
        }
    }
    // 点前台服务通知 → 直接打开 Agent 面板
    val openAgentRequest by vm.openAgentRequest.collectAsState()
    LaunchedEffect(openAgentRequest) {
        if (openAgentRequest) {
            if (!settingsOpen) settingsOrigin = null
            agentOpen = true
            vm.consumeOpenAgentRequest()
        }
    }
    LaunchedEffect(toastSeq) {
        if (toastMsg != null) {
            delay(1700)
            toastMsg = null
        }
    }

    BackHandler {
        when {
            lightboxPhoto != null -> lightboxPhoto = null
            themeOpen -> {
                themeOpen = false
                if (settingsOrigin == "theme") {
                    settingsOrigin = null
                    settingsOpen = true
                }
            }
            inkFormOpen -> inkFormOpen = false
            inksOpen -> inksOpen = false
            nibFormOpen -> nibFormOpen = false
            nibsOpen -> nibsOpen = false
            agentOpen -> {
                agentOpen = false
                if (settingsOrigin == "agent") {
                    settingsOrigin = null
                    settingsOpen = true
                }
            }
            statsOpen -> statsOpen = false
            settingsOpen -> {
                settingsOpen = false
                settingsOrigin = null
            }
            syncOpen -> {
                syncOpen = false
                if (settingsOrigin == "sync") {
                    settingsOrigin = null
                    settingsOpen = true
                }
            }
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
            inks = inks,
            collection = collection,
            filterKey = filterKey,
            onFilterChange = { filterKey = it },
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
            onInks = { inksOpen = true },
            onNibs = { nibsOpen = true },
            onStats = { statsOpen = true },
            onSettings = { settingsOpen = true }
        )
    }

    val detailPen = pens.firstOrNull { it.id == detailId }
    if (detailPen != null) {
        val detailNib = findNibForPen(nibs, detailPen)
        AppSheet(onDismiss = { if (detailId == detailPen.id) detailId = null }, containerColor = Paper) { close ->
            DetailContent(
                pen = detailPen,
                photo = detailPen.photo?.let { photoOf(it) },
                nib = detailNib,
                nibPhoto = detailNib?.photo?.let { photoOf(it) },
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
                onClose = close,
                inks = inks,
                onReplaceInk = { vm.replaceInk(detailPen.id, it) }
            )
        }
    }

    if (formOpen) {
        AppSheet(onDismiss = { formOpen = false }, containerColor = SheetBg) { close ->
            FormContent(
                initial = pens.firstOrNull { it.id == editingId },
                allPens = pens,
                inks = inks,
                goldNibs = nibs,
                photoOf = photoOf,
                onCancel = close,
                onSave = { pen, isNew ->
                    vm.save(pen, isNew)
                    formOpen = false
                },
                onSaveGoldNib = { nib, isNew -> vm.saveNib(nib, isNew) },
                onImportPhoto = { uri, callback -> vm.importPhoto(uri, callback) },
                onDiscardPhotos = { names -> vm.discardPhotos(names) },
                showToast = { showToast(it) }
            )
        }
    }

    if (syncOpen) {
        AppSheet(
            onDismiss = {
                syncOpen = false
                if (settingsOrigin == "sync") {
                    settingsOrigin = null
                    settingsOpen = true
                }
            },
            containerColor = SheetBg
        ) { close ->
            SyncSheet(vm = vm, onClose = close)
        }
    }

    if (agentOpen) {
        AppSheet(
            onDismiss = {
                agentOpen = false
                if (settingsOrigin == "agent") {
                    settingsOrigin = null
                    settingsOpen = true
                }
            },
            containerColor = SheetBg
        ) { close ->
            AgentSheet(vm = vm, onClose = close)
        }
    }

    if (statsOpen) {
        AppSheet(onDismiss = { statsOpen = false }, containerColor = SheetBg) { close ->
            StatsSheet(pens = pens, inks = inks, onClose = close)
        }
    }

    if (inksOpen) {
        AppSheet(onDismiss = { inksOpen = false }, containerColor = SheetBg) { close ->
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
                onClose = close
            )
        }
    }

    // 从设置页跳转出的子面板：无论点关闭、遮罩还是系统返回（均由 AppSheet 收口到 onDismiss），
    // 若 settingsOrigin 标记来自设置页，则在子面板退场动画完成后回到设置页，否则回首页（如通知直达 Agent）。
    if (settingsOpen) {
        AppSheet(onDismiss = { settingsOpen = false; settingsOrigin = null }, containerColor = SheetBg) { close ->
            SettingsSheet(
                onSync = {
                    settingsOrigin = "sync"
                    settingsOpen = false
                    syncOpen = true
                },
                onTheme = {
                    settingsOrigin = "theme"
                    settingsOpen = false
                    themeOpen = true
                },
                onAgent = {
                    settingsOrigin = "agent"
                    settingsOpen = false
                    agentOpen = true
                },
                onExportJson = {
                    settingsOrigin = null
                    settingsOpen = false
                    exportLauncher.launch("我的钢笔收藏_${todayString()}.json")
                },
                onExportCsv = {
                    settingsOrigin = null
                    settingsOpen = false
                    csvLauncher.launch("我的钢笔_${todayString()}.csv")
                },
                onImportBackup = {
                    settingsOrigin = null
                    settingsOpen = false
                    importLauncher.launch(arrayOf("*/*"))
                },
                onClose = close
            )
        }
    }

    if (themeOpen) {
        AppSheet(
            onDismiss = {
                themeOpen = false
                if (settingsOrigin == "theme") {
                    settingsOrigin = null
                    settingsOpen = true
                }
            },
            containerColor = SheetBg
        ) { close ->
            ThemeSheet(onClose = close)
        }
    }

    if (inkFormOpen) {
        AppSheet(onDismiss = { inkFormOpen = false; if (!inksOpen) inksOpen = true }, containerColor = Paper) { close ->
            InkFormContent(
                initial = inks.firstOrNull { it.id == editingInkId },
                photoOf = photoOf,
                onCancel = close,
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

    if (nibsOpen) {
        AppSheet(onDismiss = { nibsOpen = false }, containerColor = SheetBg) { close ->
            GoldNibCollectionSheet(
                nibs = nibs,
                photoOf = photoOf,
                onAdd = {
                    nibsOpen = false
                    editingNibId = null
                    nibFormOpen = true
                },
                onEdit = {
                    nibsOpen = false
                    editingNibId = it
                    nibFormOpen = true
                },
                onClose = close
            )
        }
    }

    if (nibFormOpen) {
        AppSheet(onDismiss = { nibFormOpen = false; if (!nibsOpen) nibsOpen = true }, containerColor = SheetBg) { close ->
            GoldNibFormContent(
                initial = nibs.firstOrNull { it.id == editingNibId },
                allPens = pens,
                photoOf = photoOf,
                onCancel = close,
                onSave = { nib, isNew ->
                    vm.saveNib(nib, isNew)
                    nibFormOpen = false
                    nibsOpen = true
                },
                onDelete = { id ->
                    vm.deleteNib(id)
                    nibFormOpen = false
                    nibsOpen = true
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
            title = { Text("发现旧式备注", style = Type.Title.copy(fontSize = 18.sp, lineHeight = 24.sp)) },
            text = {
                Column {
                    Text(
                        "有 ${pending.size} 条记录的「笔尖材质」里写着备注内容（如互换笔尖）。可以移到「备注」字段，材质收敛为大类：",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = Text2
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
                }) { Text("迁移", color = Brand, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { noteMigrations = null }) { Text("暂不", color = Text2) }
            },
            containerColor = SheetBg,
            shape = RoundedCornerShape(24.dp)
        )
    }

    val lightbox = lightboxPhoto
    if (lightbox != null) {
        Dialog(
            onDismissRequest = { lightboxPhoto = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                Modifier.fillMaxSize().background(Color(0xF2100D0B))
                    .clickable { lightboxPhoto = null },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = photoOf(lightbox),
                    contentDescription = "钢笔照片",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().padding(8.dp)
                )
                Text(
                    "点击任意处关闭",
                    color = Color(0x99FFFFFF),
                    fontSize = 11.5.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp)
                )
            }
        }
    }

    // 轻提示单独放在一个不拦截触摸的顶层窗口里，这样任何底部面板 / 确认框打开时也看得见
    ToastOverlay(message = toastMsg)
}

@Composable
private fun ToastOverlay(message: String?) {
    if (message == null) return
    // 每次新提示都会重建这个窗口里的内容；AnimatedVisibility 的初始状态为 false，首帧组合后立刻置 true 触发滑入
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = true
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(dialogWindow) {
            val attrs = dialogWindow?.attributes
            if (attrs != null) {
                // 纯展示窗口：不拦截触摸、不抢焦点、不去掉背景变暗（否则整屏会被压暗）
                attrs.flags = (attrs.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND.inv()) or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                attrs.dimAmount = 0f
                dialogWindow.attributes = attrs
            }
            onDispose {
                if (attrs != null) {
                    attrs.flags = attrs.flags and
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv() and
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
                    dialogWindow.attributes = attrs
                }
            }
        }
        Box(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visibleState = visible,
                enter = fadeIn(tween(180)) + slideInVertically(Motion.springSoft<IntOffset>()) { it / 2 },
                exit = fadeOut(tween(160)) + slideOutVertically(tween(160)) { it / 3 },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                ToastBar(message)
            }
        }
    }
}
