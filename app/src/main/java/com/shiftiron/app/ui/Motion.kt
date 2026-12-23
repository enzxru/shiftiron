package com.shiftiron.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp

object Motion {
    const val Tap = 90
    const val Fade = 120
    const val Status = 160
    const val Screen = 200
}

private val ease = FastOutSlowInEasing

@Composable
fun Modifier.tapScale(enabled: Boolean = true, interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) 0.97f else 1f,
        animationSpec = tween(Motion.Tap, easing = ease),
        label = "tap",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun MotionLabel(text: String, fontWeight: FontWeight? = null) {
    AnimatedContent(
        targetState = text,
        transitionSpec = { statusMove() },
        label = "label",
    ) { value ->
        Text(
            value,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            fontWeight = fontWeight,
            maxLines = 3,
        )
    }
}

@Composable
fun MotionText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
) {
    AnimatedContent(
        targetState = text,
        modifier = modifier,
        transitionSpec = { statusMove() },
        label = "status",
    ) { value ->
        Text(
            value,
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            letterSpacing = letterSpacing,
        )
    }
}

@Composable
fun FadeIn(content: @Composable () -> Unit) {
    val appear = remember { MutableTransitionState(false) }
    LaunchedEffect(Unit) { appear.targetState = true }
    AnimatedVisibility(
        visibleState = appear,
        enter = fadeIn(tween(Motion.Status, easing = ease)),
    ) {
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberShiftSheetState(): SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

@Composable
fun PressChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
            containerColor = com.shiftiron.app.ui.theme.ShiftColors.Panel,
            labelColor = com.shiftiron.app.ui.theme.ShiftColors.Ink,
            selectedContainerColor = Color(0xFF14323C),
            selectedLabelColor = com.shiftiron.app.ui.theme.ShiftColors.Cyan,
        ),
        border = androidx.compose.material3.FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = com.shiftiron.app.ui.theme.ShiftColors.Line,
            selectedBorderColor = com.shiftiron.app.ui.theme.ShiftColors.Cyan,
            borderWidth = androidx.compose.ui.unit.Dp(1f),
            selectedBorderWidth = androidx.compose.ui.unit.Dp(1f),
        ),
        label = { Text(label, maxLines = 2, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium) },
        interactionSource = interaction,
        modifier = modifier.tapScale(enabled, interaction),
    )
}

fun screenMove(push: Boolean, tabs: Boolean): ContentTransform {
    val enter = tween<Float>(Motion.Screen, easing = ease)
    val exit = tween<Float>(Motion.Fade, easing = ease)
    val slide = tween<IntOffset>(Motion.Screen, easing = ease)
    val size = SizeTransform(clip = false) { _, _ -> snap() }
    return if (tabs) {
        ContentTransform(fadeIn(enter), fadeOut(exit), sizeTransform = size)
    } else if (push) {
        ContentTransform(fadeIn(enter) + slideInHorizontally(slide) { it / 10 }, fadeOut(exit), sizeTransform = size)
    } else {
        ContentTransform(fadeIn(exit), fadeOut(enter) + slideOutHorizontally(slide) { it / 10 }, sizeTransform = size)
    }
}

fun statusMove(): ContentTransform {
    return ContentTransform(
        fadeIn(tween(Motion.Status, easing = ease)),
        fadeOut(tween(Motion.Fade, easing = ease)),
        sizeTransform = SizeTransform(clip = false) { _, _ -> snap() },
    )
}
