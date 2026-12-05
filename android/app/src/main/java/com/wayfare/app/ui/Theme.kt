package com.wayfare.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.wayfare.app.R
import com.wayfare.app.core.StampStyle
import com.wayfare.app.core.StampTint
import com.wayfare.app.core.Trip

/*
 * Material 3 Expressive: a full tonal colour system, the expressive (springy)
 * motion scheme, the larger expressive shape scale, and emphasized type styles
 * for the moments that matter — the money left, the day of the trip.
 */

/**
 * Manrope is variable, so each weight is a real instance of the axis rather
 * than a synthesised bold. Expressive leans on weight for emphasis, so the
 * family carries the full 400–800 range.
 */
private fun manrope(weight: Int) = Font(
    R.font.manrope,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

private val Manrope = FontFamily(
    manrope(400), manrope(500), manrope(600), manrope(700), manrope(800),
)

private fun style(size: Int, line: Int, weight: Int, tracking: TextUnit = 0.sp) = TextStyle(
    fontFamily = Manrope,
    fontWeight = FontWeight(weight),
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking,
)

// The M3 type scale in Manrope. Display and headline sizes tighten their tracking;
// the emphasized set steps every role up a weight or two for hero numbers,
// selected states and the one thing on a screen that should be read first.
// Body copy sits at 400 so titles (600) and emphasized roles (700–800) stand
// clear of it.
private val WayfareTypography = Typography(
    displayLarge = style(57, 64, 600, (-1.2).sp),
    displayMedium = style(45, 52, 600, (-0.9).sp),
    displaySmall = style(36, 44, 600, (-0.6).sp),
    headlineLarge = style(32, 40, 600, (-0.5).sp),
    headlineMedium = style(28, 36, 600, (-0.4).sp),
    headlineSmall = style(24, 32, 600, (-0.3).sp),
    titleLarge = style(22, 28, 600, (-0.2).sp),
    titleMedium = style(16, 24, 600, 0.sp),
    titleSmall = style(14, 20, 600, 0.sp),
    bodyLarge = style(16, 24, 400),
    bodyMedium = style(14, 20, 400),
    bodySmall = style(12, 16, 400, 0.1.sp),
    labelLarge = style(14, 20, 600, 0.1.sp),
    labelMedium = style(12, 16, 600, 0.3.sp),
    labelSmall = style(11, 16, 600, 0.4.sp),
    displayLargeEmphasized = style(57, 64, 800, (-1.4).sp),
    displayMediumEmphasized = style(45, 52, 800, (-1.1).sp),
    displaySmallEmphasized = style(36, 44, 800, (-0.8).sp),
    headlineLargeEmphasized = style(32, 40, 800, (-0.6).sp),
    headlineMediumEmphasized = style(28, 36, 800, (-0.5).sp),
    headlineSmallEmphasized = style(24, 32, 700, (-0.4).sp),
    titleLargeEmphasized = style(22, 28, 700, (-0.3).sp),
    titleMediumEmphasized = style(16, 24, 700, 0.sp),
    titleSmallEmphasized = style(14, 20, 700, 0.sp),
    bodyLargeEmphasized = style(16, 24, 600),
    bodyMediumEmphasized = style(14, 20, 600),
    bodySmallEmphasized = style(12, 16, 600, 0.1.sp),
    labelLargeEmphasized = style(14, 20, 700, 0.1.sp),
    labelMediumEmphasized = style(12, 16, 700, 0.3.sp),
    labelSmallEmphasized = style(11, 16, 700, 0.6.sp),
)

/** The expressive shape scale: 4 / 8 / 12 / 16 / 20 / 28 / 32 / 48. */
private val WayfareShapes = Shapes()

/** The scheme for a stamp's tint, so a trip's page wears the stamp's colours. */
fun tripColorScheme(tint: StampTint, dark: Boolean): ColorScheme = when (tint) {
    StampTint.Peach -> if (dark) PeachDark else PeachLight
    StampTint.Sky -> if (dark) SkyDark else SkyLight
    StampTint.Sage -> if (dark) SageDark else SageLight
    StampTint.Lilac -> if (dark) LilacDark else LilacLight
}

@Composable
private fun ExpressiveTheme(colors: ColorScheme, content: @Composable () -> Unit) {
    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = MotionScheme.expressive(),
        shapes = WayfareShapes,
        typography = WayfareTypography,
        content = { CompositionLocalProvider(LocalContentColor provides colors.onSurface, content = content) },
    )
}

@Composable
fun WayfareTheme(content: @Composable () -> Unit) {
    ExpressiveTheme(if (isSystemInDarkTheme()) BrandDark else BrandLight, content)
}

/**
 * Re-themes [content] in [trip]'s own colours — the tint its stamp is pressed in.
 * With no trip (still loading) it keeps the brand scheme, so nothing flashes.
 */
@Composable
fun TripTheme(trip: Trip?, content: @Composable () -> Unit) {
    if (trip == null) return content()
    val dark = isSystemInDarkTheme()
    val tint = remember(trip.id) { StampStyle.of(trip.id).tint }
    ExpressiveTheme(tripColorScheme(tint, dark), content)
}

/**
 * Figures in a column of money line up digit for digit: tabular numerals, so a
 * changing total doesn't jitter and amounts stacked in a ledger align.
 */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

/** True when the system asks for less motion; decorative loops stand still. */
fun reducedMotion(): Boolean = !android.animation.ValueAnimator.areAnimatorsEnabled()
