package com.wallet.expensetracker.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object WalletColors {
    val Forest = Color(0xFF174F40)
    val ForestDeep = Color(0xFF103B31)
    val Mint = Color(0xFFBDE9D5)
    val MintStrong = Color(0xFF62B994)
    val Coral = Color(0xFFD98271)
    val Amber = Color(0xFFD7A75C)
    val LightBackground = Color(0xFFF4F6F4)
    val LightSurface = Color(0xFFFFFFFF)
    val LightMuted = Color(0xFFE9EEEA)
    val LightText = Color(0xFF17231E)
    val LightSubtle = Color(0xFF6F7B74)
    val DarkBackground = Color(0xFF0D1512)
    val DarkSurface = Color(0xFF17211D)
    val DarkElevated = Color(0xFF202C26)
    val DarkText = Color(0xFFE8F0EB)
    val DarkSubtle = Color(0xFFA2B0A8)
}

private val walletTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = (-1.1).sp),
    displayMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.7).sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 23.sp, lineHeight = 29.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 11.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.2.sp)
)

@Composable
fun WalletTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = WalletColors.MintStrong,
            onPrimary = WalletColors.DarkBackground,
            secondary = WalletColors.Mint,
            onSecondary = WalletColors.ForestDeep,
            tertiary = WalletColors.Amber,
            background = WalletColors.DarkBackground,
            onBackground = WalletColors.DarkText,
            surface = WalletColors.DarkSurface,
            onSurface = WalletColors.DarkText,
            surfaceVariant = WalletColors.DarkElevated,
            onSurfaceVariant = WalletColors.DarkSubtle,
            outline = Color(0xFF526259),
            outlineVariant = Color(0xFF34443B),
            error = Color(0xFFFF9385)
        )
    } else {
        lightColorScheme(
            primary = WalletColors.Forest,
            onPrimary = Color.White,
            secondary = WalletColors.MintStrong,
            onSecondary = WalletColors.ForestDeep,
            tertiary = WalletColors.Amber,
            background = WalletColors.LightBackground,
            onBackground = WalletColors.LightText,
            surface = WalletColors.LightSurface,
            onSurface = WalletColors.LightText,
            surfaceVariant = WalletColors.LightMuted,
            onSurfaceVariant = WalletColors.LightSubtle,
            outline = Color(0xFFBAC5BD),
            outlineVariant = Color(0xFFDDE4DE),
            error = Color(0xFFB84C42)
        )
    }
    MaterialTheme(colorScheme = scheme, typography = walletTypography, content = content)
}
