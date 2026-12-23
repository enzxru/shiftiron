package com.shiftiron.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shiftiron.app.ui.theme.ShiftColors

private sealed interface Route {
    data object Today : Route
    data class Workout(val sessionId: String? = null) : Route
    data object Programs : Route
    data class Editor(val id: String) : Route
    data class Exercise(val id: String?, val programId: String?, val dayId: String?) : Route
    data object Library : Route
    data object History : Route
    data object Settings : Route
}

@Composable
fun ShiftIronRoot(vm: ShiftIronViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    var stack by remember { mutableStateOf(listOf<Route>(Route.Today)) }
    val route = stack.last()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        vm.clearMessage()
    }
    val tab = route is Route.Today || route is Route.Programs || route is Route.History || route is Route.Settings
    BackHandler(enabled = stack.size > 1) {
        stack = stack.dropLast(1)
    }
    Scaffold(
        containerColor = ShiftColors.Obsidian,
        bottomBar = {
            AnimatedVisibility(
                visible = tab,
                enter = fadeIn(tween(Motion.Screen)) + slideInVertically(tween(Motion.Screen)) { it / 2 },
                exit = fadeOut(tween(Motion.Fade)) + slideOutVertically(tween(Motion.Fade)) { it / 2 },
            ) {
                Surface(color = Color(0xFF10141B)) {
                    Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)) {
                        HorizontalDivider(thickness = 1.dp, color = ShiftColors.Line)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Tab("Today", Icons.Filled.Home, route is Route.Today) { stack = listOf(Route.Today) }
                            Tab("Plans", Icons.Filled.DateRange, route is Route.Programs) { stack = listOf(Route.Programs) }
                            Tab("Log", Icons.AutoMirrored.Filled.List, route is Route.History) { stack = listOf(Route.History) }
                            Tab("Settings", Icons.Filled.Settings, route is Route.Settings) { stack = listOf(Route.Settings) }
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).imePadding()) {
            Box(Modifier.padding(horizontal = 16.dp)) {
                AnimatedContent(
                    targetState = state.ready,
                    transitionSpec = { screenMove(push = true, tabs = true) },
                    label = "ready",
                ) { ready ->
                    if (!ready) {
                        Text("Opening the log", modifier = Modifier.padding(top = 48.dp))
                    } else {
                        val screen = Screen(route, stack.size)
                        AnimatedContent(
                            targetState = screen,
                            contentKey = { it.route },
                            transitionSpec = {
                                val tabs = initialState.route.isTab && targetState.route.isTab && initialState.depth == targetState.depth
                                screenMove(push = targetState.depth > initialState.depth, tabs = tabs)
                            },
                            label = "screen",
                        ) { frame ->
                            when (val current = frame.route) {
                                Route.Today -> TodayScreen(
                                    state = state,
                                    vm = vm,
                                    onStart = { stack = stack + Route.Workout() },
                                    onPlans = { stack = stack + Route.Programs },
                                    onHistory = { stack = listOf(Route.History) },
                                )
                                is Route.Workout -> WorkoutScreen(state, vm, current.sessionId) {
                                    stack = if (stack.size > 1) stack.dropLast(1) else listOf(Route.Today)
                                }
                                Route.Programs -> ProgramsScreen(
                                    state,
                                    vm,
                                    onOpen = { stack = stack + Route.Editor(it) },
                                    onExercise = { stack = stack + Route.Library },
                                )
                                is Route.Editor -> ProgramEditorScreen(
                                    current.id,
                                    state,
                                    vm,
                                    onExercise = { exerciseId, dayId ->
                                        stack = stack + Route.Exercise(exerciseId, current.id, dayId)
                                    },
                                    onBack = { stack = stack.dropLast(1) },
                                )
                                is Route.Exercise -> ExerciseScreen(
                                    current.id,
                                    current.dayId,
                                    current.programId,
                                    state,
                                    vm,
                                    onBack = { stack = stack.dropLast(1) },
                                )
                                Route.Library -> ExerciseLibraryScreen(
                                    state,
                                    onOpen = { stack = stack + Route.Exercise(it, null, null) },
                                    onCreate = { stack = stack + Route.Exercise(null, null, null) },
                                    onBack = { stack = stack.dropLast(1) },
                                )
                                Route.History -> HistoryScreen(
                                    state,
                                    vm,
                                    onOpen = { id ->
                                        vm.resumeSession(id) { opened ->
                                            if (opened) stack = listOf(Route.Today, Route.Workout())
                                        }
                                    },
                                    onEdit = { id -> stack = stack + Route.Workout(id) },
                                )
                                Route.Settings -> SettingsScreen(state, vm)
                            }
                        }
                    }
                }
            }

            // Sleek emerald top toast banner matching the preview
            SnackbarHost(
                hostState = snackbar,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) { data ->
                Surface(
                    color = Color(0xFF0E2920),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ShiftColors.Ok.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = data.visuals.message,
                            color = ShiftColors.Ok,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                        )
                        Text(
                            text = "Dismiss",
                            color = ShiftColors.Ok,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { data.dismiss() },
                        )
                    }
                }
            }
        }
    }
}

private data class Screen(val route: Route, val depth: Int)

private val Route.isTab: Boolean
    get() = this is Route.Today || this is Route.Programs || this is Route.History || this is Route.Settings

@Composable
private fun RowScope.Tab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.94f,
        animationSpec = tween(Motion.Status),
        label = "tab",
    )
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .tapScale(interaction = interaction)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(
            modifier = Modifier
                .height(32.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (selected) Color(0xFF14323C) else Color.Transparent)
                .then(
                    if (selected) Modifier.border(1.dp, ShiftColors.Cyan.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    else Modifier
                )
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (selected) ShiftColors.Cyan else ShiftColors.Muted,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
            )
        }
        Text(
            text = label,
            color = if (selected) ShiftColors.Cyan else ShiftColors.Muted,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}
