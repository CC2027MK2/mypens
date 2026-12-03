package com.zhangxi.mypens.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// ===== 视觉系统：深墨绿 / 暖纸白 / 黄铜金（沿用原 App v2.0 规范） =====
val Brand = Color(0xFF1B4D40)
val Brand2 = Color(0xFF123A30)
val BrandLight = Color(0xFF1E5546)
val BrandSoft = Color(0xFFE8F1EC)
val Gold = Color(0xFFC9A227)
val GoldSoft = Color(0xFFF4EAD0)
val Paper = Color(0xFFF6F4EF)
val InkText = Color(0xFF1E2A26)
val Text2 = Color(0xFF6E7A74)
val Text3 = Color(0xFFA6ADA7)
val Line = Color(0xFFE9E6DE)
val LineSoft = Color(0xFFF1EFE9)
val Danger = Color(0xFFB4534B)
val DangerSoft = Color(0xFFFBECEA)
val GrayBadge = Color(0xFF8A8377)
val ThumbStart = Color(0xFFF2ECDF)
val ThumbEnd = Color(0xFFE9E1D0)

private val LightColors = lightColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    primaryContainer = BrandSoft,
    onPrimaryContainer = Brand,
    secondary = Gold,
    onSecondary = Brand2,
    secondaryContainer = BrandSoft,
    onSecondaryContainer = Brand2,
    background = Paper,
    onBackground = InkText,
    surface = Color.White,
    onSurface = InkText,
    surfaceVariant = Paper,
    onSurfaceVariant = Text2,
    outline = Line,
    error = Danger,
    onError = Color.White
)

@Composable
fun MyPensTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = Typography(),
        content = content
    )
}
