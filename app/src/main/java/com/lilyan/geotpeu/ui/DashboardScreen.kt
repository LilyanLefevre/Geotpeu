package com.lilyan.geotpeu.ui

import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.compose.material3.Switch
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.os.Build
import android.content.pm.PackageManager
import android.Manifest
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Battery5Bar
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lilyan.geotpeu.domain.BatteryHealth
import com.lilyan.geotpeu.domain.ChargingStatus
import com.lilyan.geotpeu.domain.ClimateState
import com.lilyan.geotpeu.domain.CommandProgress
import com.lilyan.geotpeu.domain.LockState
import com.lilyan.geotpeu.domain.VehicleCommand
import com.lilyan.geotpeu.domain.VehicleSnapshot
import java.time.Duration
import java.time.Instant
import java.util.Locale

/**
 * Écran principal : la voiture occupe l'écran, tout le reste vit dans un panneau qui remonte.
 * Le panneau entrouvert montre l'essentiel ; ouvert, les détails. La voiture rétrécit sans disparaître.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    state: UiState,
    onRefresh: () -> Unit,
    onCommand: (VehicleCommand) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    onMessageShown: () -> Unit = {},
    onRename: (String?) -> Unit = {},
    onChargeNotifications: (Boolean) -> Unit = {},
    onOpenControls: () -> Unit = {},
    initialSheet: SheetValue = SheetValue.PartiallyExpanded,
) {
    // L'âge affiché (« il y a 3 min ») avance tout seul, même sans nouvelle donnée.
    val now by produceState(Instant.now()) {
        while (true) {
            delay(60_000)
            value = Instant.now()
        }
    }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.toast) {
        state.toast?.let {
            snackbar.showSnackbar(it)
            onMessageShown()
        }
    }
    val sheetState = rememberStandardBottomSheetState(initialValue = initialSheet, skipHiddenState = true)
    val scaffold = rememberBottomSheetScaffoldState(sheetState)
    val density = LocalDensity.current
    var peekPx by remember { mutableIntStateOf(0) }
    var headerPx by remember { mutableIntStateOf(0) }
    val name = state.vehicle?.name ?: "Ma voiture"

    BoxWithConstraints(modifier.fillMaxSize()) {
        val screen = maxHeight
        val screenPx = constraints.maxHeight.toFloat()
        // L'essentiel, mais jamais au point de cacher l'en-tête et la voiture (grandes polices).
        val peek = minOf(
            if (peekPx == 0) 340.dp else with(density) { peekPx.toDp() } + HANDLE_HEIGHT,
            screen * 0.6f,
        )
        BottomSheetScaffold(
            scaffoldState = scaffold,
            snackbarHost = { SnackbarHost(snackbar) },
            sheetPeekHeight = peek,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            sheetContainerColor = MaterialTheme.colorScheme.sheet,
            sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            sheetShadowElevation = 2.dp,
            sheetDragHandle = { DragHandle() },
            sheetContent = {
                Column(
                    Modifier
                        .fillMaxWidth()
                        // La voiture garde toujours au moins 22 % de l'écran au-dessus du panneau.
                        .heightIn(max = screen * 0.78f - HANDLE_HEIGHT)
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding(),
                ) {
                    Column(Modifier.onSizeChanged { peekPx = it.height }) {
                        Essentials(state, onRefresh, onCommand, onOpenControls)
                    }
                    state.snapshot?.let { Details(it, state.chargeNotifications, onChargeNotifications) }
                    Footer(state.snapshot, now, onLogout)
                }
            },
        ) {
            PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Column(Modifier.onSizeChanged { headerPx = it.height }) {
                        Header(state, name, now, onRefresh, onRename)
                        AnimatedVisibility(state.error != null) {
                            ErrorBanner(state.error.orEmpty(), state.errorRetryable, onRefresh)
                        }
                    }
                    // La scène occupe exactement l'espace entre l'en-tête et le haut du panneau :
                    // quand on remonte le panneau, la voiture rétrécit au lieu d'être recouverte.
                    CarStage(
                        picturePath = state.vehicle?.picturePath,
                        name = name,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clipToBounds()
                            .layout { measurable, constraints ->
                                // Au repos, le haut du panneau est connu (écran − peek) ; pendant un geste,
                                // on suit l'offset réel. Le plus petit des deux garantit que la voiture tient.
                                val rest = screenPx - peek.toPx()
                                val sheetTop = runCatching { sheetState.requireOffset() }.getOrDefault(rest)
                                    .let { if (sheetState.currentValue == SheetValue.PartiallyExpanded) minOf(it, rest) else it }
                                val h = (sheetTop - headerPx).toInt().coerceAtLeast(0)
                                val p = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
                                layout(p.width, h) { p.place(0, 0) }
                            },
                    )
                }
            }
        }
    }
}

private val HANDLE_HEIGHT = 28.dp

@Composable
private fun DragHandle() {
    Box(Modifier.fillMaxWidth().height(HANDLE_HEIGHT), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(width = 32.dp, height = 4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.outlineVariant)
                .semantics { contentDescription = "Tirer pour voir les détails" },
        )
    }
}

@Composable
private fun Header(state: UiState, name: String, now: Instant, onRefresh: () -> Unit, onRename: (String?) -> Unit) {
    val s = state.snapshot
    var renaming by remember { mutableStateOf(false) }
    if (renaming) RenameDialog(name, onDismiss = { renaming = false }) { onRename(it); renaming = false }
    val stale = s != null && Duration.between(s.charge.readAt, now) > STALE
    Row(
        Modifier.fillMaxWidth().padding(start = 64.dp, end = 8.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                name,
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClickLabel = "Renommer la voiture") { renaming = true }
                    .padding(horizontal = 8.dp)
                    .semantics { heading() },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (stale) {
                    Icon(Icons.Outlined.Schedule, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.tertiary)
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    listOfNotNull(
                        state.vehicle?.brand?.takeIf { !it.equals(name, ignoreCase = true) },
                        s?.let { "relevé ${Format.age(it.charge.readAt, now)}" },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (stale) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            if (state.refreshing) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            } else {
                IconButton(onClick = onRefresh) { Icon(Icons.Outlined.Refresh, contentDescription = "Actualiser") }
            }
        }
    }
}

@Composable
private fun RenameDialog(current: String, onDismiss: () -> Unit, onSave: (String?) -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nom de la voiture") },
        text = {
            OutlinedTextField(
                text, { text = it.take(40) },
                singleLine = true,
                supportingText = { Text("Vide : nom par défaut") },
            )
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Enregistrer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun ErrorBanner(message: String, retryable: Boolean, onRetry: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(message, Modifier.weight(1f).padding(vertical = 10.dp), style = MaterialTheme.typography.bodyMedium)
            if (retryable) TextButton(onClick = onRetry) { Text("Réessayer") }
        }
    }
}

/** Partie visible du panneau entrouvert : charge, état, commandes, verrous. */
@Composable
private fun Essentials(state: UiState, onRefresh: () -> Unit, onCommand: (VehicleCommand) -> Unit, onOpenControls: () -> Unit) {
    val s = state.snapshot
    Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 20.dp)) {
        if (s == null) {
            EmptyEssentials(state.refreshing, onRefresh)
        } else {
            Charge(s)
        }
        Spacer(Modifier.height(20.dp))
        Commands(state, onCommand, onOpenControls)
        if (s != null) {
            Spacer(Modifier.height(16.dp))
            LockLine(s)
        }
    }
}

@Composable
private fun EmptyEssentials(loading: Boolean, onRefresh: () -> Unit) {
    if (loading) {
        Text("Récupération de l'état de la voiture…", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else {
        Text("Pas encore de données", style = MaterialTheme.typography.titleMedium)
        Text(
            "La voiture n'a encore rien remonté à l'appli.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        Button(onClick = onRefresh) { Text("Actualiser") }
    }
}

@Composable
private fun Charge(s: VehicleSnapshot) {
    val c = s.charge
    val charging = c.status is ChargingStatus.Charging
    val level = c.soc.value
    val big = LocalDensity.current.fontScale >= LARGE_FONT
    val percent: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$level", style = MaterialTheme.typography.displayLarge)
            Text(
                "%",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp, bottom = 10.dp),
            )
        }
    }
    val range: @Composable (Alignment.Horizontal) -> Unit = { align ->
        Column(horizontalAlignment = align, modifier = Modifier.padding(bottom = 8.dp)) {
            Text(Format.km(c.autonomy.km), style = MaterialTheme.typography.titleLarge)
            Text("d'autonomie", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (big) {
        Column(Modifier.semantics(mergeDescendants = true) {}) { percent(); range(Alignment.Start) }
    } else {
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.semantics(mergeDescendants = true) {}) {
            percent()
            Spacer(Modifier.weight(1f))
            range(Alignment.End)
        }
    }
    Spacer(Modifier.height(12.dp))
    LinearProgressIndicator(
        progress = { level / 100f },
        modifier = Modifier.fillMaxWidth().height(8.dp),
        color = when {
            level <= 15 && !charging -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.primary
        },
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        strokeCap = StrokeCap.Round,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
    Spacer(Modifier.height(10.dp))
    val status = c.status
    Text(
        Format.statusLine(c),
        style = MaterialTheme.typography.titleSmall,
        color = when (status) {
            is ChargingStatus.Charging -> MaterialTheme.colorScheme.primary
            ChargingStatus.Failure -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Commands(
    state: UiState,
    onCommand: (VehicleCommand) -> Unit,
    onOpenControls: () -> Unit,
) {
    val s = state.snapshot
    val ready = state.controlsReady
    val pending = state.pendingCommand
    val climateOn = s?.climate == ClimateState.On
    val charging = s?.charge?.status is ChargingStatus.Charging
    val locked = s?.lock == LockState.Locked
    var confirmUnlock by remember { mutableStateOf(false) }
    if (confirmUnlock) ConfirmUnlock(onDismiss = { confirmUnlock = false }) { confirmUnlock = false; onCommand(VehicleCommand.Unlock) }
    // Avec une très grande police, deux commandes par ligne plutôt que des libellés coupés.
    val big = LocalDensity.current.fontScale >= LARGE_FONT
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        maxItemsInEachRow = if (big) 2 else 4,
    ) {
        CommandButton(Icons.Outlined.AcUnit, if (climateOn) "Arrêter clim" else "Clim", climateOn, ready && pending == null,
            pending is VehicleCommand.StartClimate || pending is VehicleCommand.StopClimate,
        ) { onCommand(if (climateOn) VehicleCommand.StopClimate else VehicleCommand.StartClimate) }
        CommandButton(Icons.Outlined.Bolt, if (charging) "Arrêter charge" else "Charger", charging, ready && pending == null,
            pending is VehicleCommand.StartCharge || pending is VehicleCommand.StopCharge,
        ) { onCommand(if (charging) VehicleCommand.StopCharge else VehicleCommand.StartCharge) }
        CommandButton(if (locked) Icons.Outlined.LockOpen else Icons.Outlined.Lock, if (locked) "Ouvrir" else "Verrouiller",
            false, ready && pending == null, pending is VehicleCommand.Lock || pending is VehicleCommand.Unlock,
        ) { if (locked) confirmUnlock = true else onCommand(VehicleCommand.Lock) }
        CommandButton(Icons.Outlined.MoreHoriz, "Plus", false, enabled = true, pending = false, onClick = onOpenControls)
    }
    CommandStatus(state, onOpenControls)
}

/** Sous la rangée : l'avancement d'une commande, ou l'invitation à activer les commandes. */
@Composable
fun CommandStatus(state: UiState, onActivate: () -> Unit, offerActivation: Boolean = true) {
    val text = when {
        state.pendingCommand != null -> when (state.progress) {
            CommandProgress.WakingUp -> "La voiture se réveille… (jusqu'à une minute)"
            else -> "Envoyée à la voiture…"
        }
        else -> null
    }
    if (text != null) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else if (!state.controlsReady && offerActivation) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Commandes à distance à activer une fois (code SMS + PIN de l'appli officielle).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onActivate) { Text("Activer") }
        }
    }
}

/** Déverrouiller ouvre la voiture : on demande toujours confirmation. */
@Composable
fun ConfirmUnlock(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.LockOpen, null) },
        title = { Text("Déverrouiller la voiture ?") },
        text = { Text("Les portes seront ouvertes à distance.") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Déverrouiller") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun CommandButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean,
    pending: Boolean,
    onClick: () -> Unit,
) {
    val big = LocalDensity.current.fontScale >= LARGE_FONT
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(if (big) 150.dp else 80.dp)) {
        val content: @Composable () -> Unit = {
            if (pending) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            else Icon(icon, contentDescription = label, modifier = Modifier.size(24.dp))
        }
        val m = Modifier.size(56.dp)
        if (active) FilledIconButton(onClick, m, enabled = enabled && !pending, shape = CircleShape) { content() }
        else FilledTonalIconButton(
            onClick, m, enabled = enabled && !pending, shape = CircleShape,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                // Un cran au-dessus du panneau, en clair comme en sombre.
                containerColor = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) MaterialTheme.colorScheme.surfaceContainerHighest
                else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) { content() }
        Spacer(Modifier.height(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.6f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** Verrous et ouvrants : en rouge avec icône quand quelque chose est ouvert, jamais par la couleur seule. */
@Composable
private fun LockLine(s: VehicleSnapshot) {
    val open = s.openings.filter { it.open }.map { it.name.lowercase(Locale.FRANCE) }
    val alert = s.lock == LockState.Unlocked || open.isNotEmpty()
    val text = listOfNotNull(
        Format.lock(s.lock).takeIf { s.lock != LockState.Unknown },
        if (open.isEmpty()) "tout est fermé".takeIf { s.openings.isNotEmpty() } else "ouvert : ${open.joinToString()}",
    ).joinToString(" · ").ifEmpty { "Verrous et portes non remontés par la voiture" }
    val color = if (alert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(if (alert) Icons.Outlined.LockOpen else Icons.Outlined.Lock, null, Modifier.size(18.dp), tint = color)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color, fontWeight = if (alert) FontWeight.Medium else null)
    }
}

/** Panneau ouvert : chaque mesure une seule fois, en liste Material. */
@Composable
private fun Details(s: VehicleSnapshot, notifications: Boolean, onNotifications: (Boolean) -> Unit) {
    val context = LocalContext.current
    // Android 13+ : la permission est demandée au moment où l'utilisateur active l'option.
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onNotifications(true)
    }
    HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Text(
        "Détails",
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 24.dp, top = 20.dp, bottom = 4.dp).semantics { heading() },
    )
    val colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    fun fmt(pattern: String, v: Double) = String.format(Locale.FRANCE, pattern, v)
    val rows = listOf(
        Triple(Icons.Outlined.AcUnit, "Climatisation", Format.climate(s.climate)),
        Triple(Icons.Outlined.Battery5Bar, "Batterie 12 V", s.aux12VLevel?.let { "${it.value} %" } ?: "—"),
        Triple(
            Icons.Outlined.FavoriteBorder,
            if (s.batteryHealth?.basis == BatteryHealth.Basis.Resistance) "Santé batterie (résistance)" else "Santé de la batterie",
            s.batteryHealth?.let { Format.percent(it.percent) } ?: "Non fournie",
        ),
        Triple(Icons.Outlined.Thermostat, "Température extérieure", s.outsideTempC?.let { fmt("%.0f °C", it) } ?: "—"),
        Triple(Icons.Outlined.DirectionsCar, "État", when (s.moving) { true -> "En mouvement"; false -> "À l'arrêt"; null -> "—" }),
        Triple(Icons.Outlined.Speed, "Kilométrage", s.odometerKm?.let(Format::km) ?: "—"),
    )
    rows.forEach { (icon, label, value) ->
        ListItem(
            headlineContent = { Text(label) },
            leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            trailingContent = { Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface) },
            colors = colors,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
    ListItem(
        headlineContent = { Text("Prévenir à 80 % et en fin de charge") },
        supportingContent = { Text("Vérifié en arrière-plan toutes les 15 min environ") },
        leadingContent = { Icon(Icons.Outlined.NotificationsNone, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingContent = {
            Switch(
                checked = notifications,
                onCheckedChange = { on ->
                    val needsPermission = on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    if (needsPermission) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else onNotifications(on)
                },
            )
        },
        colors = colors,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
    s.position?.let { p ->
        ListItem(
            headlineContent = { Text("Position") },
            supportingContent = { Text("Ouvrir dans une appli de cartes") },
            leadingContent = { Icon(Icons.Outlined.Place, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            colors = colors,
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = "Ouvrir la position dans une appli de cartes") {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${p.lat},${p.lon}?q=${p.lat},${p.lon}")))
                },
        )
    }
}

@Composable
private fun Footer(s: VehicleSnapshot?, now: Instant, onLogout: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (s != null) {
            Text(
                "Données de la voiture : ${Format.stamp(s.charge.readAt, now)} (${Format.age(s.charge.readAt, now)})\n" +
                    "Reçues par l'appli : ${Format.stamp(s.fetchedAt, now)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp,
            )
        }
        TextButton(onClick = onLogout) { Text("Se déconnecter") }
    }
}

private val STALE: Duration = Duration.ofHours(1)

/** Échelle de police à partir de laquelle la mise en page passe en mode « grande police ». */
private const val LARGE_FONT = 1.5f
