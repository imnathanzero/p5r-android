package io.github.p5rrecomp

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object P5rColors {
    val Surface = Color(0xFF1A1112)
    val SurfaceLow = Color(0xFF22191A)
    val SurfaceContainer = Color(0xFF271D1E)
    val SurfaceHigh = Color(0xFF322829)
    val SurfaceHighest = Color(0xFF3D3233)

    val Primary = Color(0xFFFFB3B4)
    val OnPrimary = Color(0xFF680008)
    val PrimaryContainer = Color(0xFF93000E)
    val OnPrimaryContainer = Color(0xFFFFDAD8)
    val VividPrimary = Color(0xFFC80014)

    val Secondary = Color(0xFFE7BDBB)
    val OnSecondary = Color(0xFF442929)
    val SecondaryContainer = Color(0xFF5D3F3E)
    val OnSecondaryContainer = Color(0xFFFFDAD8)

    val OnSurface = Color(0xFFF1DFDF)
    val OnSurfaceVariant = Color(0xFFD7C1C1)
    val DisabledText = Color(0xFFA69393)
    val Outline = Color(0xFFA08C8C)
    val OutlineVariant = Color(0xFF534343)

    val ReadyBg = Color(0xFF1D3A24)
    val ReadyFg = Color(0xFFC3F0C8)
    val WarnBg = Color(0xFF5E161B)
    val WarnFg = Color(0xFFFFDAD8)
}

private val P5rDarkColorScheme = darkColorScheme(
    primary = P5rColors.Primary,
    onPrimary = P5rColors.OnPrimary,
    primaryContainer = P5rColors.PrimaryContainer,
    onPrimaryContainer = P5rColors.OnPrimaryContainer,
    secondary = P5rColors.Secondary,
    onSecondary = P5rColors.OnSecondary,
    secondaryContainer = P5rColors.SecondaryContainer,
    onSecondaryContainer = P5rColors.OnSecondaryContainer,
    background = P5rColors.Surface,
    onBackground = P5rColors.OnSurface,
    surface = P5rColors.Surface,
    onSurface = P5rColors.OnSurface,
    surfaceVariant = P5rColors.SurfaceHigh,
    onSurfaceVariant = P5rColors.OnSurfaceVariant,
    surfaceContainerLowest = Color(0xFF140C0D),
    surfaceContainerLow = P5rColors.SurfaceLow,
    surfaceContainer = P5rColors.SurfaceContainer,
    surfaceContainerHigh = P5rColors.SurfaceHigh,
    surfaceContainerHighest = P5rColors.SurfaceHighest,
    outline = P5rColors.Outline,
    outlineVariant = P5rColors.OutlineVariant
)

private val P5rExpressiveTypography = Typography(
    headlineMedium = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

private val P5rExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun P5rMd3eTheme(content: @Composable () -> Unit) {
    MaterialExpressiveTheme(
        colorScheme = P5rDarkColorScheme,
        motionScheme = MotionScheme.expressive(),
        typography = P5rExpressiveTypography,
        shapes = P5rExpressiveShapes,
        content = content
    )
}
