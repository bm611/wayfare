package com.wayfare.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.DirectionsTransit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FlightTakeoff
import androidx.compose.material.icons.outlined.Hotel
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SyncProblem
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.wayfare.app.R
import com.wayfare.app.core.Category
import com.wayfare.app.core.SyncState
import com.wayfare.app.core.Trip
import com.wayfare.app.core.TripPhase
import com.wayfare.app.core.TripSummary
import com.wayfare.app.core.amountText
import com.wayfare.app.core.symbolFor
import com.wayfare.app.core.tripPhase
import java.math.BigDecimal
import java.math.RoundingMode

/* ------------------------------------------------------------------ shapes */

/**
 * Each category's glyph sits in its own Material shape, so a ledger or a day
 * plan can be read by silhouette before a single label is.
 */
fun categoryShape(category: Category): RoundedPolygon = when (category) {
    Category.Flights -> MaterialShapes.Cookie7Sided
    Category.Stays -> MaterialShapes.Arch
    Category.Food -> MaterialShapes.Clover4Leaf
    Category.Activities -> MaterialShapes.Sunny
    Category.Transport -> MaterialShapes.Pill
    Category.Shopping -> MaterialShapes.Gem
    Category.Other -> MaterialShapes.Cookie4Sided
}

fun categoryIcon(category: Category): ImageVector = when (category) {
    Category.Flights -> Icons.Outlined.FlightTakeoff
    Category.Stays -> Icons.Outlined.Hotel
    Category.Food -> Icons.Outlined.Restaurant
    Category.Activities -> Icons.Outlined.PhotoCamera
    Category.Transport -> Icons.Outlined.DirectionsTransit
    Category.Shopping -> Icons.Outlined.ShoppingBag
    Category.Other -> Icons.AutoMirrored.Outlined.ReceiptLong
}

/**
 * A glyph inside a Material shape. [rotation] turns the shape but never the
 * glyph, so a slowly spinning cookie still has an upright icon in it.
 */
@Composable
fun ShapedIcon(
    icon: ImageVector,
    shape: RoundedPolygon,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    contentDescription: String? = null,
    rotation: () -> Float = { 0f },
) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(size)
                .graphicsLayer { rotationZ = rotation() }
                .clip(shape.toShape())
                .background(containerColor),
        )
        Icon(icon, contentDescription, Modifier.size(iconSize), tint = contentColor)
    }
}

/** A slow, endless turn for a shape that marks something live. Still when motion is reduced. */
@Composable
fun rememberSpin(periodMillis: Int = 12_000): () -> Float {
    if (reducedMotion()) return { 0f }
    val angle = rememberInfiniteTransition(label = "spin").animateFloat(
        0f, 360f, infiniteRepeatable(tween(periodMillis, easing = LinearEasing)), label = "angle",
    )
    return { angle.value }
}

/* ------------------------------------------------------------------ brand */

/** The plane in a seven-sided cookie: the app's mark wherever there is room for one. */
@Composable
fun BrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
    ShapedIcon(
        Icons.Outlined.FlightTakeoff, MaterialShapes.Cookie9Sided, modifier,
        size = size, iconSize = size * 0.5f,
        containerColor = containerColor,
        contentColor = contentColor,
    )
}

@Composable
fun Brand(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        BrandMark()
        Text(
            "wayfare",
            Modifier.padding(start = 12.dp),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleLargeEmphasized,
        )
    }
}

/* ------------------------------------------------------------------ buttons */

/**
 * The one filled action on a surface. Its corners squeeze when pressed — the
 * expressive shape morph — and a busy state swaps the label for the
 * shape-shifting loading indicator.
 */
@Composable
fun PrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = modifier.heightIn(min = 56.dp),
        enabled = enabled && !busy,
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp),
    ) {
        ButtonContent(text, icon, busy)
    }
}

/** A tonal action: important, but not the screen's one call to action. */
@Composable
fun SecondaryButton(
    text: String,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = modifier.heightIn(min = 48.dp),
        enabled = !busy,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
    ) {
        ButtonContent(text, icon, busy)
    }
}

/** Outlined in the error colour: removing something, never the default path. */
@Composable
fun DestructiveButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = modifier.heightIn(min = 48.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = .5f)),
    ) {
        ButtonContent(text, icon, false)
    }
}

/** Google requires its mark on a neutral surface: an outlined button does exactly that. */
@Composable
fun GoogleButton(modifier: Modifier = Modifier, busy: Boolean = false, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = modifier.heightIn(min = 56.dp),
        enabled = !busy,
        colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        if (busy) {
            LoadingIndicator(Modifier.size(28.dp))
        } else {
            Image(painterResource(R.drawable.ic_google), null, Modifier.size(20.dp))
            Spacer(Modifier.size(12.dp))
            Text("Continue with Google", style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun ButtonContent(text: String, icon: ImageVector?, busy: Boolean) {
    if (busy) {
        LoadingIndicator(Modifier.size(28.dp), color = LocalContentColor.current)
    } else {
        icon?.let {
            Icon(it, null, Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
        }
        Text(text, style = MaterialTheme.typography.titleSmall)
    }
}

/** A light spring scale on press for large tappable cards. */
@Composable
fun Modifier.pressScale(interactionSource: MutableInteractionSource): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed && !reducedMotion()) .97f else 1f,
        MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "press",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/* ------------------------------------------------------------------ feedback */

@Composable
fun Notice(message: String, error: Boolean = false, modifier: Modifier = Modifier) {
    val container = if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (error) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Row(
        modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(container)
            .semantics { if (error) liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (error) Icons.Outlined.ErrorOutline else Icons.Outlined.Info, null, Modifier.size(20.dp), tint = content)
        Text(message, Modifier.padding(start = 12.dp), color = content, style = MaterialTheme.typography.bodyMedium)
    }
}

/** A sync state worth mentioning: synced entries say nothing. */
@Composable
fun SyncBadge(state: SyncState) {
    if (state == SyncState.Synced) return
    val failed = state == SyncState.Failed
    Row(
        Modifier.padding(top = 4.dp).clip(CircleShape)
            .background(if (failed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = if (failed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
        Icon(if (failed) Icons.Outlined.SyncProblem else Icons.Outlined.Sync, null, Modifier.size(12.dp), tint = tint)
        Text(
            if (failed) "Failed" else "Pending",
            Modifier.padding(start = 4.dp),
            color = tint,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

/** A centred expressive loading indicator, announced as [label]. */
@Composable
fun LoadingState(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().padding(vertical = 64.dp).clearAndSetSemantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        ContainedLoadingIndicator(Modifier.size(72.dp))
    }
}

/**
 * A big glyph in a slowly turning shape, a line of title and a line of help,
 * then whatever actions the empty screen offers.
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    shape: RoundedPolygon,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actions: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val spin = rememberSpin(24_000)
    Column(
        modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ShapedIcon(
            icon, shape, size = 96.dp, iconSize = 40.dp,
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            rotation = spin,
        )
        Text(
            title, Modifier.padding(top = 20.dp),
            style = MaterialTheme.typography.titleLargeEmphasized,
            textAlign = TextAlign.Center,
        )
        Text(
            body, Modifier.padding(top = 6.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        if (actions != null) Column(
            Modifier.padding(top = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = actions,
        )
    }
}

/* ------------------------------------------------------------------ text */

/** A section title with an optional count pill and a trailing action. */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    count: Int? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLargeEmphasized,
        )
        if (count != null) Box(
            Modifier.padding(start = 10.dp).sizeIn(minWidth = 28.dp, minHeight = 28.dp)
                .clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer)
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                count.toString(),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                style = MaterialTheme.typography.labelLargeEmphasized,
            )
        }
        Spacer(Modifier.weight(1f))
        action?.invoke()
    }
}

/** Small capitals above a title: "UNDER WAY", "IN 12 DAYS". */
@Composable
fun Overline(text: String, modifier: Modifier = Modifier, color: Color = LocalContentColor.current) {
    Text(
        text.uppercase(), modifier, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.labelMediumEmphasized.copy(letterSpacing = MaterialTheme.typography.labelMedium.letterSpacing * 3),
    )
}

/* ------------------------------------------------------------------ money */

/** Whole units for glanceable totals ("€1,600"); cents belong on the trip itself. */
fun moneyShort(value: BigDecimal, currency: String = "EUR"): String =
    symbolFor(currency) + amountText(value, cents = false)

fun spendText(summary: TripSummary): String {
    val trip = summary.trip
    return when {
        summary.spent.signum() > 0 && trip.budget.signum() > 0 ->
            "${moneyShort(summary.spent, trip.currency)} of ${moneyShort(trip.budget, trip.currency)}"
        summary.spent.signum() > 0 -> "${moneyShort(summary.spent, trip.currency)} spent"
        trip.budget.signum() > 0 -> "${moneyShort(trip.budget, trip.currency)} budget"
        else -> "No expenses yet"
    }
}

/** Share of [budget] spent, 0 when there is no budget. May exceed 1. */
fun budgetRatio(spent: BigDecimal, budget: BigDecimal): Float =
    if (budget.signum() <= 0) 0f
    else spent.divide(budget, 4, RoundingMode.HALF_UP).toFloat().coerceAtLeast(0f)

/**
 * Spend against budget as a wavy line: the wave runs while there is budget
 * left and flattens as it fills. Over budget it turns the error colour.
 */
@Composable
fun BudgetMeter(
    spent: BigDecimal,
    budget: BigDecimal,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
    val raw = budgetRatio(spent, budget)
    val ratio by animateFloatAsState(
        raw.coerceAtMost(1f), MaterialTheme.motionScheme.slowEffectsSpec(), label = "budget",
    )
    LinearWavyProgressIndicator(
        progress = { ratio.coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth(),
        color = if (raw > 1f) MaterialTheme.colorScheme.error else color,
        trackColor = trackColor,
    )
}

/* ------------------------------------------------------------------ phase */

fun phaseLabel(trip: Trip): String = when (val phase = tripPhase(trip)) {
    is TripPhase.Active -> "Day ${phase.day} of ${phase.total}"
    is TripPhase.Upcoming -> "In ${phase.days} ${if (phase.days == 1L) "day" else "days"}"
    TripPhase.Past -> "Past trip"
    TripPhase.Undated -> "Dates open"
}

/**
 * Segmented rows need a fill to read as one rounded group against the page;
 * the default matches the surface, so give them the container colour.
 */
@Composable
fun segmentColors(container: Color = MaterialTheme.colorScheme.surfaceContainer) =
    androidx.compose.material3.ListItemDefaults.colors(containerColor = container)

/** One remembered interaction source per card, for its press scale. */
@Composable
fun rememberInteraction() = remember { MutableInteractionSource() }
