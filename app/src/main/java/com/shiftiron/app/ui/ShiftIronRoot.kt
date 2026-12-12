package com.shiftiron.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shiftiron.app.ui.theme.ShiftColors

private sealed interface Route {
    data object Today : Route
    data object Workout : Route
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
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (tab) {
                NavigationBar(containerColor = ShiftColors.Charcoal) {
                    Tab("Today", Icons.Filled.Home, route is Route.Today) { stack = listOf(Route.Today) }
                    Tab("Plans", Icons.Filled.DateRange, route is Route.Programs) { stack = listOf(Route.Programs) }
                    Tab("History", Icons.Filled.List, route is Route.History) { stack = listOf(Route.History) }
                    Tab("Settings", Icons.Filled.Settings, route is Route.Settings) { stack = listOf(Route.Settings) }
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).padding(horizontal = 16.dp)) {
            if (!state.ready) {
                Text("Opening the log", modifier = Modifier.padding(top = 48.dp))
            } else {
                when (val current = route) {
                    Route.Today -> TodayScreen(
                        state,
                        vm,
                        onStart = { stack = stack + Route.Workout },
                        onPlans = { stack = stack + Route.Programs },
                    )
                    Route.Workout -> WorkoutScreen(state, vm) { stack = listOf(Route.Today) }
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
                    Route.History -> HistoryScreen(state, vm) { id ->
                        vm.resumeSession(id) { opened ->
                            if (opened) stack = listOf(Route.Today, Route.Workout)
                        }
                    }
                    Route.Settings -> SettingsScreen(state, vm)
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Tab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(icon, contentDescription = label) },
        label = { Text(label) },
    )
}
