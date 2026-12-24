package com.example.minimalphone.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.minimalphone.domain.model.InstalledApp
import com.example.minimalphone.domain.usecase.AppSearch
import com.example.minimalphone.ui.clock.Clock
import com.example.minimalphone.ui.clock.rememberCurrentTime
import com.example.minimalphone.ui.components.SearchField
import com.example.minimalphone.util.formatMinutes
import com.example.minimalphone.viewmodel.Screen
import kotlinx.coroutines.delay
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

/** The launcher: clock, time left today, favourites, gestures and the searchable list of all apps. */
@Composable
fun HomeScreen(
    state: HomeUiState,
    appListOpen: Boolean,
    onAppListOpenChange: (Boolean) -> Unit,
    onOpenApp: (String) -> Unit,
    onSearchWeb: (String) -> Unit,
    onLockPhone: () -> Unit,
    onOpenScreen: (Screen) -> Unit,
) {
    val home = state.settings.home
    val currentHome by rememberUpdatedState(home)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val favouritesMaxHeight = maxHeight * 0.55f

        Column(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { if (currentHome.doubleTapToLock) onLockPhone() },
                        onLongPress = { onOpenScreen(Screen.HOME_SETUP) },
                    )
                }
                .pointerInput(Unit) {
                    val threshold = 64.dp.toPx()
                    var drag = Offset.Zero
                    detectDragGestures(
                        onDragStart = { drag = Offset.Zero },
                        onDragEnd = {
                            when {
                                abs(drag.x) > abs(drag.y) && drag.x < -threshold ->
                                    currentHome.swipeLeftPackage?.let(onOpenApp)
                                abs(drag.x) > abs(drag.y) && drag.x > threshold ->
                                    currentHome.swipeRightPackage?.let(onOpenApp)
                                drag.y < -threshold -> onAppListOpenChange(true)
                            }
                        },
                    ) { change, amount ->
                        change.consume()
                        drag += amount
                    }
                }
                .safeDrawingPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                // The weight means the date and usage lines get their space before the clock does.
                Clock(
                    style = home.clockStyle,
                    use24Hour = home.use24Hour,
                    showSeconds = home.showSeconds,
                    modifier = Modifier.weight(1f, fill = false).shrinkToFit(),
                )
                if (home.showDate) {
                    val today = rememberCurrentTime(everySecond = false)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                TextButton(onClick = { onOpenScreen(Screen.TODAY) }) {
                    Text(usageLine(state), color = MaterialTheme.colorScheme.secondary)
                }
            }

            val favouritesScroll = rememberScrollState()
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = favouritesMaxHeight)
                    // Only scrolls when it must, so swiping up over the names still opens all apps.
                    .verticalScroll(favouritesScroll, enabled = favouritesScroll.maxValue > 0),
            ) {
                state.favourites.forEach { app ->
                    AppName(app, state.isLocked(app.packageName), onClick = { onOpenApp(app.packageName) })
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = { onAppListOpenChange(true) }) { Text("All apps") }
                TextButton(onClick = { onOpenScreen(Screen.FOCUS) }) { Text("Focus") }
            }
        }

        AnimatedVisibility(
            visible = appListOpen,
            enter = slideInVertically { it / 4 } + fadeIn(),
            exit = slideOutVertically { it / 4 } + fadeOut(),
        ) {
            AppList(state, onClose = { onAppListOpenChange(false) }, onOpenApp = onOpenApp, onSearchWeb = onSearchWeb)
        }
    }
}

/** Scales content down when it is taller than the space it is given. */
private fun Modifier.shrinkToFit(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val scale = if (placeable.height > constraints.maxHeight) {
        constraints.maxHeight / placeable.height.toFloat()
    } else {
        1f
    }
    layout(placeable.width, (placeable.height * scale).roundToInt()) {
        placeable.placeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0.5f, 0f)
        }
    }
}

private fun usageLine(state: HomeUiState): String {
    val used = when (val usage = state.usage) {
        HomeUsage.Loading -> return "Reading usage"
        HomeUsage.NoAccess -> return "Set up screen-time tracking"
        is HomeUsage.Ready -> usage.minutes
    }
    val left = state.settings.dailyLimitMinutes - used
    val remaining = if (left > 0) "${formatMinutes(left)} left" else "limit reached"
    return "${formatMinutes(used)} today · $remaining"
}

@Composable
private fun AppName(app: InstalledApp, locked: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = app.label,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Light),
            color = if (locked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (locked) {
            Text(
                text = "Locked today",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

@Composable
private fun AppList(
    state: HomeUiState,
    onClose: () -> Unit,
    onOpenApp: (String) -> Unit,
    onSearchWeb: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var isDeleting by remember { mutableStateOf(false) }
    val searching = query.isNotBlank()
    val shownApps = remember(state.apps, query) {
        if (searching) AppSearch.matches(state.apps, query) else state.apps
    }

    // The pause tells "what", meaning WhatsApp, from the start of "what is Claude".
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(query) {
        if (isDeleting) return@LaunchedEffect
        val app = AppSearch.appToOpen(state.apps, query) ?: return@LaunchedEffect
        delay(AUTO_OPEN_DELAY_MILLIS)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) onOpenApp(app.packageName)
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding().padding(horizontal = 24.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "All apps",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f).padding(start = 8.dp).semantics { heading() },
                )
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Close app list")
                }
            }
            SearchField(
                query = query,
                onQueryChange = {
                    isDeleting = it.length < query.length
                    query = it
                },
                modifier = Modifier.padding(bottom = 8.dp),
                placeholder = "Search apps or Google",
                onSearch = {
                    val app = shownApps.firstOrNull()
                    when {
                        !searching -> Unit
                        app != null -> onOpenApp(app.packageName)
                        else -> onSearchWeb(query.trim())
                    }
                },
            )
            LazyColumn {
                items(shownApps, key = { it.packageName }) { app ->
                    AppName(app, state.isLocked(app.packageName), onClick = { onOpenApp(app.packageName) })
                }
                if (searching) {
                    item(key = "google") { GoogleRow(query.trim(), onClick = { onSearchWeb(query.trim()) }) }
                }
            }
        }
    }
}

@Composable
private fun GoogleRow(query: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
        Text(
            text = "Search Google for “$query”",
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val AUTO_OPEN_DELAY_MILLIS = 700L
