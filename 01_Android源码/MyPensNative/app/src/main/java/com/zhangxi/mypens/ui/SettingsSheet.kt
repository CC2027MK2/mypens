package com.zhangxi.mypens.ui

import android.content.pm.ApplicationInfo
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhangxi.mypens.BuildConfig
import com.zhangxi.mypens.R
import kotlinx.coroutines.delay

/**
 * 设置面板（由原首页「更多」升级而来，带齿轮入口）：
 * - 全高面板（fillMaxHeight，配合外层 AppSheet 的状态栏/导航栏/IME 避让），内容区独立滚动；
 * - 原「更多」的 6 个动作原样接入：同步、主题配色、Agent、钢笔分享、导出 CSV、导入备份；
 * - 按「外观 / 数据与连接 / 关于」分组，附真实版本（versionName / versionCode / 包名 / 测试构建标识）；
 * - 「授权信息」打开独立的全高离线许可面板（嵌套 AppSheet，返回时只关上层、保留设置与滚动位置）。
 */
@Composable
fun SettingsSheet(
    onSync: () -> Unit,
    onTheme: () -> Unit,
    onAgent: () -> Unit,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onImportBackup: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val versionInfo = remember { loadVersionInfo(context) }
    var licenseOpen by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().fillMaxHeight()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 2.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "设置",
                    style = Type.Title,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    if (versionInfo.isTestBuild) "测试构建 · 外观、数据与授权" else "外观、数据与授权",
                    fontSize = 11.5.sp,
                    color = Text2,
                    fontFamily = Fonts.Sans,
                    lineHeight = 16.sp
                )
            }
            CloseCircle(onClick = onClose)
        }
        HorizontalDivider(color = LineSoft)

        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            SettingsGroup("外观") {
                SettingsActionRow(
                    glyph = Glyph.PALETTE,
                    title = "主题配色",
                    subtitle = "墨色主题、经典主题与自定义配色",
                    onClick = onTheme,
                    showDivider = false
                )
            }

            SettingsGroup("数据与连接") {
                SettingsActionRow(
                    glyph = Glyph.SYNC,
                    title = "同步",
                    subtitle = "电脑与手机保持同一份收藏",
                    onClick = onSync
                )
                SettingsActionRow(
                    glyph = Glyph.AGENT,
                    title = "Agent",
                    subtitle = "本机 Agent 接口（仅监听 127.0.0.1）",
                    onClick = onAgent
                )
                SettingsActionRow(
                    glyph = Glyph.SHARE,
                    title = "钢笔分享",
                    subtitle = "导出全部钢笔为 JSON（含内嵌照片），保存后可分享",
                    onClick = onExportJson
                )
                SettingsActionRow(
                    glyph = Glyph.CSV,
                    title = "导出 CSV",
                    subtitle = "按当前筛选与排序导出表格（UTF-8，可直接用 Excel 打开）",
                    onClick = onExportCsv
                )
                SettingsActionRow(
                    glyph = Glyph.IMPORT,
                    title = "导入备份",
                    subtitle = "导入压缩备份或 JSON（会整体替换当前收藏）",
                    onClick = onImportBackup,
                    showDivider = false
                )
            }

            SettingsGroup("关于") {
                VersionInfoRow(versionInfo)
                SettingsActionRow(
                    glyph = null,
                    title = "授权信息",
                    subtitle = "MIT 开源许可与内置字体 OFL 1.1 全文（离线可看）",
                    onClick = { licenseOpen = true },
                    showDivider = false,
                    customIcon = { SettingsInfoGlyph(IconInk) }
                )
            }

            Text(
                "MyPens · ${versionInfo.packageName}",
                fontSize = 11.sp,
                color = Text2,
                fontFamily = Fonts.Sans,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp)
            )
        }
    }

    if (licenseOpen) {
        AppSheet(onDismiss = { licenseOpen = false }, containerColor = SheetBg) { close ->
            LicenseInfoSheet(onBack = close)
        }
    }
}

private data class AppVersionInfo(
    val versionName: String,
    val versionCode: Long,
    val packageName: String,
    val buildType: String,
    val isTestBuild: Boolean
)

@Suppress("DEPRECATION")
private fun loadVersionInfo(context: Context): AppVersionInfo {
    val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    val buildType = runCatching { BuildConfig.BUILD_TYPE }.getOrDefault("unknown")
    val packageName = context.packageName
    val officialApplicationId = runCatching { BuildConfig.APPLICATION_ID }.getOrDefault(packageName)
    val isTestBuild = debuggable || (buildType != "release") || (packageName != officialApplicationId)

    // 优先读系统实际安装包的 PackageInfo，读不到时退回编译期 BuildConfig
    val pInfo = runCatching { context.packageManager.getPackageInfo(packageName, 0) }.getOrNull()
    val vName = pInfo?.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
    val vCode = if (pInfo != null) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pInfo.longVersionCode
        } else {
            pInfo.versionCode.toLong()
        }
    } else {
        BuildConfig.VERSION_CODE.toLong()
    }
    return AppVersionInfo(
        versionName = vName,
        versionCode = vCode,
        packageName = packageName,
        buildType = buildType,
        isTestBuild = isTestBuild
    )
}

private fun readRawLicense(context: Context, resId: Int): String = runCatching {
    context.resources.openRawResource(resId).bufferedReader(Charsets.UTF_8).use { it.readText() }.trimEnd()
}.getOrDefault("（许可文本读取失败，请重新打开本页重试）")

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 2.dp).semantics { heading() }
        ) {
            Box(Modifier.width(3.dp).height(13.dp).clip(RoundedCornerShape(2.dp)).background(Brand))
            Text(title, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = InkText, fontFamily = Fonts.Sans, letterSpacing = 0.6.sp)
        }
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(CardBg)
                .border(1.dp, GoldLine.copy(alpha = 0.45f), RoundedCornerShape(18.dp)),
            content = content
        )
    }
}

@Composable
private fun SettingsActionRow(
    glyph: Glyph?,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    showDivider: Boolean = true,
    customIcon: (@Composable () -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val rowBg by animateColorAsState(
        if (pressed) Brand.copy(alpha = 0.08f) else Color.Transparent,
        tween(140),
        label = "settingsRowBg"
    )
    Column {
        Row(
            Modifier.fillMaxWidth()
                .pressScale(interaction, 0.99f)
                .clip(RoundedCornerShape(14.dp))
                .background(rowBg)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
                .heightIn(min = 60.dp)
                .padding(horizontal = 14.dp, vertical = 11.dp)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier.size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brand.copy(alpha = 0.10f))
                    .clearAndSetSemantics {},
                contentAlignment = Alignment.Center
            ) {
                if (glyph != null) {
                    Canvas(Modifier.size(19.dp)) { drawGlyph(glyph, IconInk) }
                } else {
                    customIcon?.invoke()
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = InkText, fontFamily = Fonts.Sans)
                Text(subtitle, fontSize = 11.5.sp, color = Text2, fontFamily = Fonts.Sans, lineHeight = 16.sp)
            }
            Box(Modifier.size(20.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                ChevronRightIcon(Text3)
            }
        }
        if (showDivider) {
            HorizontalDivider(Modifier.padding(start = 58.dp), color = LineSoft)
        }
    }
}

/** 版本行：只读展示真实 versionName / versionCode，测试构建额外打标；不伪造可点击入口 */
@Composable
private fun VersionInfoRow(info: AppVersionInfo) {
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier.size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brand.copy(alpha = 0.10f))
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(19.dp)) { drawGlyph(Glyph.NIB, IconInk) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("版本", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = InkText, fontFamily = Fonts.Sans)
            Text(
                "包名 ${info.packageName} · 构建 ${info.buildType}",
                fontSize = 11.5.sp,
                color = Text2,
                fontFamily = Fonts.Sans,
                lineHeight = 16.sp
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "${info.versionName} (${info.versionCode})",
                color = InkText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = Fonts.Sans
            )
            if (info.isTestBuild) {
                Box(
                    Modifier.clip(RoundedCornerShape(6.dp))
                        .background(BrandSoft)
                        .border(1.dp, Brand.copy(alpha = 0.28f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("测试构建", color = InkText, fontSize = 10.sp, fontWeight = FontWeight.Medium, fontFamily = Fonts.Sans)
                }
            }
        }
    }
}

/** 右向箭头 ›：CHEVRON 字形朝下，这里按面板方向自绘右向 */
@Composable
private fun ChevronRightIcon(color: Color) {
    Canvas(Modifier.size(13.dp)) {
        val w = size.width
        val h = size.height
        val sw = (w * 0.14f).coerceAtLeast(1.5.dp.toPx())
        drawLine(color, Offset(w * 0.28f, h * 0.16f), Offset(w * 0.72f, h * 0.5f), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.72f, h * 0.5f), Offset(w * 0.28f, h * 0.84f), sw, StrokeCap.Round)
    }
}

/** 授权信息小图标：外圈圆环 + 信息竖线（纯 Canvas 自绘，不依赖新增资源） */
@Composable
private fun SettingsInfoGlyph(color: Color) {
    Canvas(Modifier.size(19.dp)) {
        val stroke = size.minDimension * 0.11f
        val r = size.minDimension / 2f - stroke / 2f
        drawCircle(color = color, radius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
        drawLine(color, Offset(size.width / 2f, size.height * 0.44f), Offset(size.width / 2f, size.height * 0.74f), stroke, StrokeCap.Round)
        drawCircle(color = color, radius = stroke * 0.55f, center = Offset(size.width / 2f, size.height * 0.27f))
    }
}

/**
 * 授权信息离线全文面板：宿主于自己的 AppSheet（独立 Dialog 窗口），
 * 系统返回键 / 顶部关闭 / 底部「返回设置」三条路径都只关闭本层。
 */
@Composable
private fun LicenseInfoSheet(onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val mitText = remember { readRawLicense(context, com.zhangxi.mypens.R.raw.mypens_license) }
    val sansOflText = remember { readRawLicense(context, com.zhangxi.mypens.R.raw.ofl_noto_sans_sc) }
    val serifOflText = remember { readRawLicense(context, com.zhangxi.mypens.R.raw.ofl_noto_serif_sc) }

    var copiedKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(copiedKey) {
        if (copiedKey != null) {
            delay(1800)
            copiedKey = null
        }
    }

    fun copyLicense(key: String, label: String, body: String) {
        clipboard.setText(AnnotatedString(body))
        copiedKey = key
        Toast.makeText(context, "已复制$label", Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.fillMaxWidth().fillMaxHeight()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 2.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("授权信息", style = Type.Title, modifier = Modifier.semantics { heading() })
                Text("开源许可与内置字体授权 · 全文离线可看", fontSize = 11.5.sp, color = Text2, fontFamily = Fonts.Sans, lineHeight = 16.sp)
            }
            CloseCircle(onClick = onBack)
        }
        HorizontalDivider(color = LineSoft)

        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 许可边界说明：MIT 只覆盖项目代码，不覆盖第三方字体或依赖库
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(BrandSoft)
                    .border(1.dp, Brand.copy(alpha = 0.20f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("许可范围说明", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = InkText, fontFamily = Fonts.Sans)
                Text(
                    "MyPens 项目源代码以 MIT 开源许可证发布（见下方全文）。MIT 许可仅适用于项目代码本身，不覆盖随应用打包的第三方字体或依赖库；内置字体各自遵循 SIL Open Font License 1.1，条款全文如下。以下许可文本均已内置在应用中，断网也可查看。",
                    fontSize = 12.sp,
                    lineHeight = 19.sp,
                    color = InkText,
                    fontFamily = Fonts.Sans
                )
            }

            // 1. 项目源码 MIT
            LicenseCard(
                title = "MyPens 项目代码",
                tag = "MIT License",
                metaLines = listOf(
                    "版权：Copyright (c) 2026 MyPens contributors",
                    "来源：https://github.com/CC2027MK2/mypens/blob/main/LICENSE"
                ),
                fullText = mitText,
                copyLabel = if (copiedKey == "mit") "已复制" else "复制全文",
                onCopy = { copyLicense("mit", "MIT 许可全文", mitText) }
            )

            // 2. Noto Sans SC 字体许可（据实列出 TTF 内嵌版权与官方 OFL.txt）
            LicenseCard(
                title = "Noto Sans SC（内置无衬线字体）",
                tag = "SIL Open Font License 1.1",
                metaLines = listOf(
                    "随包文件：sans_regular.ttf / sans_medium.ttf / sans_semibold.ttf",
                    "字体版本（TTF name 表）：Version 2.04",
                    "TTF 内嵌版权：© 2014-2021 Adobe (http://www.adobe.com/), with Reserved Font Name 'Source'.",
                    "许可来源：Google Fonts 官方 Noto Sans SC OFL.txt（SIL OFL 1.1）",
                    "说明：下方为官方 OFL.txt 原样全文（含其文件自带版权行与 SIL OFL 1.1 条款）。本字体不受项目 MIT 许可证覆盖。"
                ),
                fullText = sansOflText,
                copyLabel = if (copiedKey == "sans") "已复制" else "复制全文",
                onCopy = { copyLicense("sans", "Noto Sans SC 许可全文", sansOflText) }
            )

            // 3. Noto Serif SC 字体许可（据实区分 TTF 内嵌版权与官方 OFL.txt 版权行，二者均如实展示）
            LicenseCard(
                title = "Noto Serif SC（内置衬线字体）",
                tag = "SIL Open Font License 1.1",
                metaLines = listOf(
                    "随包文件：serif_medium.ttf / serif_semibold.ttf",
                    "字体版本（TTF name 表）：Version 2.02",
                    "TTF 内嵌版权：© 2017-2023 Adobe (http://www.adobe.com/).",
                    "官方 OFL.txt 自带版权行：Copyright 2012 Google Inc. All Rights Reserved.（如实保留原文，与上方 TTF 内嵌版权一并列出）",
                    "许可来源：Google Fonts 官方 Noto Serif SC OFL.txt（SIL OFL 1.1）",
                    "说明：下方为官方 OFL.txt 原样全文（含上述自带版权行与 SIL OFL 1.1 条款）。本字体不受项目 MIT 许可证覆盖。"
                ),
                fullText = serifOflText,
                copyLabel = if (copiedKey == "serif") "已复制" else "复制全文",
                onCopy = { copyLicense("serif", "Noto Serif SC 许可全文", serifOflText) }
            )

            // 4. 其它第三方依赖：只据证说明归属与边界，不虚构或混同许可
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardBg)
                    .border(1.dp, GoldLine.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("第三方依赖组件", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = InkText, fontFamily = Fonts.Sans)
                Text(
                    "本应用还使用了 AndroidX / Jetpack Compose（UI、Activity、Lifecycle 等）、Material 3 与 Coil 图片加载库等开源组件，各组件版权归各自作者与贡献者所有，遵循其自身许可证条款；上述 MIT 许可不适用于这些第三方组件。",
                    fontSize = 11.5.sp,
                    lineHeight = 18.sp,
                    color = Text2,
                    fontFamily = Fonts.Sans
                )
            }
        }

        HorizontalDivider(color = LineSoft)
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            SettingsPrimaryTextButton("返回设置", onClick = onBack)
        }
    }
}

@Composable
private fun LicenseCard(
    title: String,
    tag: String,
    metaLines: List<String>,
    fullText: String,
    copyLabel: String,
    onCopy: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardBg)
            .border(1.dp, GoldLine.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = InkText, fontFamily = Fonts.Sans)
                Text(tag, fontSize = 11.5.sp, color = IconInk, fontWeight = FontWeight.SemiBold, fontFamily = Fonts.Sans)
            }
            CopyPillButton(copyLabel, onCopy)
        }
        SelectionContainer {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                metaLines.forEach { line ->
                    Text(line, fontSize = 12.sp, lineHeight = 18.sp, color = Text2, fontFamily = Fonts.Sans)
                }
            }
        }
        HorizontalDivider(color = LineSoft)
        SelectionContainer {
            Text(fullText, fontSize = 11.5.sp, lineHeight = 17.5.sp, color = InkText, fontFamily = Fonts.Sans)
        }
    }
}

@Composable
private fun CopyPillButton(label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.heightIn(min = 48.dp)
            .defaultMinSize(minWidth = 64.dp)
            .pressScale(interaction, 0.95f)
            .clip(RoundedCornerShape(12.dp))
            .background(BrandSoft)
            .border(1.dp, Brand.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = InkText, fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFamily = Fonts.Sans)
    }
}

@Composable
private fun SettingsPrimaryTextButton(label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .pressScale(interaction, 0.98f)
            .clip(RoundedCornerShape(14.dp))
            .background(BrandSoft)
            .border(1.dp, Brand.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = InkText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = Fonts.Sans)
    }
}
