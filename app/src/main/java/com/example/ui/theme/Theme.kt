package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class FinanceExtendedColors(
    val income: Color,
    val incomeContainer: Color,
    val onIncomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val onExpenseContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val navyHeaderStart: Color,
    val navyHeaderEnd: Color,
    val cardBorder: Color,
    val mutedText: Color
)

val LocalFinanceColors = staticCompositionLocalOf {
    FinanceExtendedColors(
        income = Emerald600,
        incomeContainer = Emerald50,
        onIncomeContainer = Emerald700,
        expense = Rose600,
        expenseContainer = Rose50,
        onExpenseContainer = Rose600,
        warning = Amber600,
        warningContainer = Amber100,
        navyHeaderStart = TealOcean,
        navyHeaderEnd = TealBright,
        cardBorder = CloudBorder,
        mutedText = Ink600
    )
}

private val LightColorScheme = lightColorScheme(
    primary = TealOcean,
    onPrimary = PureWhite,
    primaryContainer = TealMist,
    onPrimaryContainer = TealDeep,
    secondary = TealBright,
    onSecondary = PureWhite,
    secondaryContainer = TealSoft,
    onSecondaryContainer = Emerald700,
    tertiary = Emerald500,
    onTertiary = PureWhite,
    background = PearlBackground,
    onBackground = Ink900,
    surface = PureWhite,
    onSurface = Ink900,
    surfaceVariant = CloudSurface,
    onSurfaceVariant = Ink600,
    outline = CloudBorder,
    outlineVariant = CloudBorder,
    error = Rose600,
    onError = PureWhite,
    errorContainer = Rose100,
    onErrorContainer = Rose600
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = TealMidnight,
    primaryContainer = Color(0xFF0E345A),
    onPrimaryContainer = TealMist,
    secondary = TealMint,
    onSecondary = TealMidnight,
    secondaryContainer = Color(0xFF0A3D36),
    onSecondaryContainer = Emerald100,
    tertiary = Emerald400,
    onTertiary = TealMidnight,
    background = TealMidnight,
    onBackground = PearlBackground,
    surface = Color(0xFF10233C),
    onSurface = PearlBackground,
    surfaceVariant = Color(0xFF173152),
    onSurfaceVariant = Ink400,
    outline = Color(0xFF23426B),
    outlineVariant = Color(0xFF1D385C),
    error = Rose400,
    onError = TealMidnight,
    errorContainer = Color(0xFF5C1D28),
    onErrorContainer = Rose100
)

val DanaFlowShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun DanaFlowTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) {
        FinanceExtendedColors(
            income = Emerald400,
            incomeContainer = Color(0xFF0B3D35),
            onIncomeContainer = Emerald100,
            expense = Rose400,
            expenseContainer = Color(0xFF5B1B29),
            onExpenseContainer = Rose100,
            warning = Color(0xFFFBBF24),
            warningContainer = Color(0xFF6B3F09),
            navyHeaderStart = Color(0xFF075985),
            navyHeaderEnd = Color(0xFF0D9488),
            cardBorder = Color(0xFF23426B),
            mutedText = Ink400
        )
    } else {
        FinanceExtendedColors(
            income = Emerald600,
            incomeContainer = Emerald50,
            onIncomeContainer = Emerald700,
            expense = Rose600,
            expenseContainer = Rose50,
            onExpenseContainer = Rose600,
            warning = Amber600,
            warningContainer = Amber100,
            navyHeaderStart = TealOcean,
            navyHeaderEnd = TealBright,
            cardBorder = CloudBorder,
            mutedText = Ink600
        )
    }

    CompositionLocalProvider(LocalFinanceColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DanaFlowTypography,
            shapes = DanaFlowShapes,
            content = content
        )
    }
}
