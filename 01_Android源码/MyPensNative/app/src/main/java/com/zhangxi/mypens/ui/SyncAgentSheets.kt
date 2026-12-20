package com.zhangxi.mypens.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.zhangxi.mypens.PenViewModel
import com.zhangxi.mypens.data.BleDiscovery
import com.zhangxi.mypens.data.NfcTagWriter
import com.zhangxi.mypens.data.SyncErrorKind
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 面板标题行：衬线标题 + 副标题 + 圆形关闭按钮 */
@Composable
private fun SheetHeader(title: String, subtitle: String, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = Type.Title)
            Text(subtitle, fontSize = 11.5.sp, color = Text3)
        }
        CloseCircle(onClick = onClose)
    }
}

/** 可点击的功能行：标题 + 说明，右侧箭头；按下有缩放与底色反馈 */
@Composable
private fun ActionRow(title: String, hint: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsStateSafe(if (pressed) BrandSoft else Surface2, "actionRowBg")
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp)
            .pressScale(interaction, 0.98f)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, LineSoft, RoundedCornerShape(14.dp))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Brand)
            Text(hint, fontSize = 11.sp, color = Text3, lineHeight = 15.sp)
        }
        Box(Modifier.size(14.dp).graphicsLayer { rotationZ = 270f }) {
            Box(Modifier.size(14.dp).drawBehind { drawGlyph(Glyph.CHEVRON, Text3) })
        }
    }
}

@Composable
fun SyncSheet(vm: PenViewModel, onClose: () -> Unit) {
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
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (BleDiscovery.hasPermission(context)) {
            vm.discoverViaBle()
        } else {
            vm.showToast("没有蓝牙扫描权限，去系统设置里允许后再试")
        }
    }

    Column(
        Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp)
    ) {
        SheetHeader("数据同步", "电脑与手机保持同一份收藏", onClose)
        Text(
            "电脑上运行同步服务后，两台手机填入同一个地址。任一端新增、修改或删除，其他端下次接入时会自动对齐。",
            fontSize = 12.sp,
            color = Text2,
            lineHeight = 18.sp
        )

        Spacer(Modifier.height(14.dp))
        FormSection("电脑地址")
        FieldLabel("电脑地址")
        AppTextField(
            value = url,
            onValueChange = { url = it },
            placeholder = "例如 192.168.1.10:18765",
            keyboardType = KeyboardType.Uri
        )

        Spacer(Modifier.height(12.dp))
        FormSection("发现与配对")
        ActionRow("自动发现电脑", "同一 Wi-Fi 下，电脑 IP 变了也能自动找回") { vm.discoverServer() }
        ActionRow("蓝牙发现电脑", "跨网段时用：扫电脑的蓝牙广播定位") {
            if (BleDiscovery.hasPermission(context)) {
                vm.discoverViaBle()
            } else {
                val needed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
                } else {
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                }
                blePermLauncher.launch(needed)
            }
        }
        ActionRow("写入 NFC 标签", "碰一下即可同步，跨网段也能用") {
            val act = context.findActivity()
            if (act == null) return@ActionRow
            vm.prepareTagWrite { id ->
                if (id == null) {
                    vm.showToast("先连上电脑，再写标签")
                } else {
                    vm.showToast("请把 NFC 标签贴到手机背面…")
                    NfcTagWriter.write(act, id) { result -> vm.showToast(result) }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("自动同步", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = InkText)
                Text("打开 App 时每分钟与电脑对比一次", fontSize = 11.5.sp, color = Text3)
            }
            Switch(checked = st.auto, onCheckedChange = { vm.setSyncAuto(it) })
        }

        Spacer(Modifier.height(10.dp))
        val cardColor by animateColorAsStateSafe(
            when {
                st.running -> GoldSoft.copy(alpha = 0.55f)
                !st.ok && st.errorKind != SyncErrorKind.NONE -> DangerSoft
                else -> Surface2
            },
            "syncCardBg"
        )
        val accent by animateColorAsStateSafe(
            when {
                st.running -> Gold
                !st.ok && st.errorKind != SyncErrorKind.NONE -> Danger
                else -> Brand
            },
            "syncCardAccent"
        )
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(cardColor)
                .drawBehind {
                    // 左侧状态色条
                    drawRoundRect(
                        accent,
                        androidx.compose.ui.geometry.Offset(0f, 14.dp.toPx()),
                        androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height - 28.dp.toPx()),
                        androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    )
                }
                .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)
        ) {
            Text(
                if (st.serverUrl.isBlank()) "尚未设置电脑地址" else "服务器：${st.serverUrl}",
                fontSize = 12.5.sp,
                color = InkText,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(4.dp))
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
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // 呼吸点：同步中
                    val pulse by androidx.compose.animation.core.animateFloatAsState(
                        if (tick % 2 == 0) 0.35f else 1f, tween(500), label = "syncPulse"
                    )
                    Box(Modifier.size(7.dp).graphicsLayer { alpha = pulse }.clip(RoundedCornerShape(999.dp)).background(Gold))
                    Text("正在同步…", fontSize = 12.sp, color = GoldDeep, fontWeight = FontWeight.Medium)
                }
            }
            if (!st.ok && st.errorKind != SyncErrorKind.NONE) {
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
                    color = GoldDeep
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
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SheetButton(
                text = "保存并同步",
                background = Brand2,
                contentColor = Color.White,
                modifier = Modifier.weight(1f),
                primary = true,
                onClick = { vm.setSyncServer(url) }
            )
            SheetButton(
                text = "立即同步",
                background = Surface3,
                contentColor = Brand,
                modifier = Modifier.weight(1f),
                onClick = { vm.syncNow() }
            )
        }
        Spacer(Modifier.height(10.dp))
        SheetButton(
            "关闭", Surface3, InkText,
            Modifier.fillMaxWidth(), height = 44, onClick = onClose
        )
    }
}

@Composable
private fun AgentSwitchRow(
    title: String,
    subtitle: String,
    subtitleColor: Color,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = InkText)
            Text(subtitle, fontSize = 11.5.sp, color = subtitleColor, lineHeight = 16.sp)
        }
        if (trailing != null) trailing()
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun AgentSheet(vm: PenViewModel, onClose: () -> Unit) {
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

    Column(
        Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp)
    ) {
        SheetHeader("Agent 本机接口", "仅监听 127.0.0.1", onClose)
        Text(
            "只监听 127.0.0.1，手机内的 Agent 用 HTTP 直接读写钢笔数据。" +
                "接口开启时前台服务保活，退到后台、锁屏仍可访问；关闭开关或划掉最近任务即停止。",
            fontSize = 12.sp,
            color = Text2,
            lineHeight = 18.sp
        )

        Spacer(Modifier.height(12.dp))
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Surface2)
                .border(1.dp, LineSoft, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 4.dp)
        ) {
            AgentSwitchRow(
                title = "启用接口",
                subtitle = "关闭后端口与前台服务一起停止",
                subtitleColor = Text3,
                checked = enabled,
                onCheckedChange = { on ->
                    if (on && !notifyGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    enabled = on
                    vm.setAgentEnabled(on)
                    vm.showToast(if (on) "接口已开启" else "接口已关闭")
                }
            )
            HorizontalDivider(color = LineSoft)
            AgentSwitchRow(
                title = "后台保活",
                subtitle = if (optimized) "已优化：系统不会按省电策略冻结接口"
                else "未优化：深度休眠时可能被系统限制",
                subtitleColor = if (optimized) Brand else GoldDeep,
                checked = optimized,
                onCheckedChange = { if (it != optimized) openBatterySettings(context) },
                trailing = if (!optimized) {
                    { OutlineChip("去设置") { openBatterySettings(context) } }
                } else null
            )
            AnimatedVisibility(
                visible = !notifyGranted,
                enter = fadeIn(tween(180)) + expandVertically(Motion.springSoft()),
                exit = fadeOut(tween(150)) + shrinkVertically()
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(GoldSoft)
                        .clickable {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        .padding(12.dp)
                ) {
                    Text(
                        "未授予通知权限，后台可能被杀",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = GoldDeep
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "接口仍可用，但没有常驻通知就无法享受前台服务保活。点此授予通知权限。",
                        fontSize = 11.sp,
                        color = GoldDeep,
                        lineHeight = 16.sp
                    )
                }
            }
            HorizontalDivider(color = LineSoft)
            AgentSwitchRow(
                title = "校验令牌",
                subtitle = "关闭后本机任意程序都能读写",
                subtitleColor = Text3,
                checked = checkToken,
                onCheckedChange = { on ->
                    checkToken = on
                    vm.setAgentTokenCheck(on)
                    vm.showToast(if (on) "已开启令牌校验" else "已关闭令牌校验")
                }
            )
        }

        Spacer(Modifier.height(10.dp))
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
                background = Surface3,
                contentColor = Brand,
                height = 44,
                onClick = {
                    if (vm.setAgentPort(port)) {
                        port = vm.agentPort().toString()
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
                .clip(RoundedCornerShape(14.dp))
                .background(Surface2)
                .border(1.dp, LineSoft, RoundedCornerShape(14.dp))
                .padding(12.dp)
        ) {
            Text(token, fontSize = 13.5.sp, color = InkText, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                "请求头带 X-Pen-Token: $token（关闭校验后可不带）",
                fontSize = 11.sp,
                color = Text3,
                lineHeight = 16.sp
            )
        }
        Spacer(Modifier.height(10.dp))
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

        Spacer(Modifier.height(14.dp))
        FormSection("接口列表")
        Text(
            "接口：GET /health、GET /meta、GET /pens、GET /pens/{id}、POST /pens、" +
                "PATCH /pens/{id}、DELETE /pens/{id}、POST /pens/bulk、GET /photos/{name}、POST /sync",
            fontSize = 11.sp,
            color = Text3,
            lineHeight = 16.sp
        )
        Spacer(Modifier.height(16.dp))
        SheetButton(
            "关闭", Surface3, InkText,
            Modifier.fillMaxWidth(), height = 44, onClick = onClose
        )
    }
}
