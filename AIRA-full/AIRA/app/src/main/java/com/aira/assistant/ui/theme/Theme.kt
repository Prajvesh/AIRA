package com.aira.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val AiraColors = darkColorScheme(
    primary = AiraCyan,
    secondary = AiraBlue,
    background = AiraBlack,
    surface = AiraNavy,
    onPrimary = AiraBlack,
    onBackground = AiraTextPrimary,
    onSurface = AiraTextPrimary
)

private val AiraTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 26.sp,
        letterSpacing = 8.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 2.sp
    )
)

@Composable
fun AiraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AiraColors,
        typography = AiraTypography,
        content = content
    )
}
