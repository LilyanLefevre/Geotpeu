package com.lilyan.geotpeu.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lilyan.geotpeu.domain.ChargingStatus
import com.lilyan.geotpeu.domain.ClimateState
import com.lilyan.geotpeu.domain.LockState
import com.lilyan.geotpeu.domain.VehicleCommand
import com.lilyan.geotpeu.domain.VehicleSnapshot
import java.time.Duration
import java.time.Instant
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    state: UiState,
    onRefresh: () -> Unit,
    onCommand: (VehicleCommand) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PullToRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            TopBar(state, onRefresh)
            AnimatedVisibility(state.error != null) {
                ErrorBanner(state.error.orEmpty(), onRefresh)
            }
            val s = state.snapshot
            if (s == null) {
                EmptyState(state.refreshing)
            } else {
                Hero(s)
                ChargeDetails(s)
                Controls(s, state.controlsReady, state.pendingCommand, onCommand)
                InfoGrid(s)
                Footer(s, onLogout)
            }
        }
    }
}

@Composable
private fun TopBar(state: UiState, onRefresh: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("e-208", style = MaterialTheme.typography.titleLarge)
            val s = state.snapshot
            if (s != null) {
                val stale = Duration.between(s.charge.readAt, Instant.now()) > Duration.ofHours(1)
                Text(
                    "Mis à jour ${Format.age(s.charge.readAt)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (stale) Palette.Warning else Palette.Muted,
                )
            }
        }
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            if (state.refreshing) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = Palette.Text)
            } else {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Actualiser", tint = Palette.Text)
                }
            }
        }
    }
}

@Composable
private fun ErrorBanner(message: String, onRetry: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Palette.Error.copy(alpha = 0.15f))
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Palette.Text)
        TextButton(onClick = onRetry) { Text("Réessayer", color = Palette.Error) }
    }
}

@Composable
private fun EmptyState(loading: Boolean) {
    Box(Modifier.fillMaxWidth().heightIn(min = 300.dp), contentAlignment = Alignment.Center) {
        if (loading) CircularProgressIndicator(color = Palette.Text)
        else Text("Tire vers le bas pour charger les données", color = Palette.Muted)
    }
}

@Composable
private fun Hero(s: VehicleSnapshot) {
    val charging = s.charge.status is ChargingStatus.Charging
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${s.charge.soc.value}", style = MaterialTheme.typography.displayLarge)
            Text("%", fontSize = 32.sp, color = Palette.Muted, modifier = Modifier.padding(bottom = 18.dp, start = 4.dp))
        }
        Text(
            Format.km(s.charge.autonomy.km) + " d'autonomie",
            style = MaterialTheme.typography.titleMedium,
            color = Palette.Muted,
        )
        Spacer(Modifier.height(20.dp))
        BatteryBar(s.charge.soc.value / 100f, charging)
        Spacer(Modifier.height(12.dp))
        Text(
            Format.status(s.charge),
            style = MaterialTheme.typography.titleMedium,
            color = if (charging) Palette.Charging else Palette.Text,
        )
    }
}

@Composable
private fun BatteryBar(level: Float, charging: Boolean) {
    val animated by animateFloatAsState(level.coerceIn(0f, 1f), tween(700), label = "level")
    val sheen by rememberInfiniteTransition(label = "sheen").animateFloat(
        initialValue = -0.3f, targetValue = 1.3f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "sheenPos",
    )
    val fill = when {
        charging -> Palette.Charging
        level <= 0.15f -> Palette.Error
        level <= 0.25f -> Palette.Warning
        else -> Palette.Accent
    }
    val track = Palette.Track
    val marker = Palette.Background
    Canvas(Modifier.fillMaxWidth().height(28.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        val w = size.width * animated
        if (w > 0f) {
            drawRoundRect(fill, size = Size(w, size.height), cornerRadius = r)
            if (charging) {
                val x = size.width * sheen
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.35f), Color.Transparent),
                        startX = x - 80f, endX = x + 80f,
                    ),
                    size = Size(w, size.height),
                    cornerRadius = r,
                )
            }
        }
        // Repère 80 %, la limite conseillée au quotidien.
        val m = size.width * 0.8f
        drawLine(marker.copy(alpha = 0.6f), Offset(m, 4f), Offset(m, size.height - 4f), strokeWidth = 3f)
    }
}

@Composable
private fun ChargeDetails(s: VehicleSnapshot) {
    val status = s.charge.status
    if (status !is ChargingStatus.Charging) return
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Format.remaining(status)?.let { StatCard("Temps restant", it, Modifier.weight(1f)) }
        Format.speed(status)?.let { StatCard("Vitesse", it, Modifier.weight(1f)) }
    }
}

@Composable
private fun Controls(
    s: VehicleSnapshot,
    ready: Boolean,
    pending: VehicleCommand?,
    onCommand: (VehicleCommand) -> Unit,
) {
    val climateOn = s.climate == ClimateState.On
    val charging = s.charge.status is ChargingStatus.Charging
    val locked = s.lock == LockState.Locked
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ControlButton(Icons.Outlined.AcUnit, if (climateOn) "Clim off" else "Clim",
                active = climateOn, enabled = ready, pending = pending is VehicleCommand.StartClimate || pending is VehicleCommand.StopClimate,
            ) { onCommand(if (climateOn) VehicleCommand.StopClimate else VehicleCommand.StartClimate) }
            ControlButton(Icons.Outlined.Bolt, if (charging) "Stop charge" else "Charger",
                active = charging, enabled = ready, pending = pending is VehicleCommand.StartCharge || pending is VehicleCommand.StopCharge,
            ) { onCommand(if (charging) VehicleCommand.StopCharge else VehicleCommand.StartCharge) }
            ControlButton(if (locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen, if (locked) "Ouvrir" else "Verrouiller",
                active = locked, enabled = ready, pending = pending is VehicleCommand.Lock || pending is VehicleCommand.Unlock,
            ) { onCommand(if (locked) VehicleCommand.Unlock else VehicleCommand.Lock) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ControlButton(Icons.Outlined.Campaign, "Klaxon", false, ready, pending is VehicleCommand.Horn) {
                onCommand(VehicleCommand.Horn)
            }
            ControlButton(Icons.Outlined.Lightbulb, "Phares", false, ready, pending is VehicleCommand.Lights) {
                onCommand(VehicleCommand.Lights)
            }
            ControlButton(Icons.Outlined.WifiTethering, "Réveiller", false, ready, pending is VehicleCommand.WakeUp) {
                onCommand(VehicleCommand.WakeUp)
            }
        }
        if (!ready) {
            Text(
                "Commandes à distance pas encore activées (prochaine étape : MQTT + code SMS + PIN).",
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.Muted,
            )
        }
    }
}

@Composable
private fun ControlButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean,
    pending: Boolean,
    onClick: () -> Unit,
) {
    val alpha = if (enabled) 1f else 0.35f
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(96.dp)) {
        Box(
            Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(if (active) Palette.Accent.copy(alpha = alpha) else Palette.Card)
                .clickable(enabled = enabled && !pending, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (pending) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = Palette.Text)
            else Icon(
                icon,
                contentDescription = label,
                tint = (if (active) Palette.OnAccent else Palette.Text).copy(alpha = alpha),
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = Palette.Muted.copy(alpha = alpha),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun InfoGrid(s: VehicleSnapshot) {
    val context = LocalContext.current
    val openings = s.openings.filter { it.open }
    val tiles = listOf(
        "Kilométrage" to (s.odometerKm?.let(Format::km) ?: "—"),
        "Santé batterie (SoH)" to (s.sohPercent?.let { String.format(Locale.FRANCE, "%.1f %%", it) } ?: "Non fourni"),
        "Climatisation" to Format.climate(s.climate),
        "Verrouillage" to Format.lock(s.lock),
        "Ouvrants" to if (openings.isEmpty()) "Tout fermé" else openings.joinToString { it.name },
        "Batterie 12 V" to (s.aux12V?.let { String.format(Locale.FRANCE, "%.1f V", it) } ?: "—"),
        "Extérieur" to (s.outsideTempC?.let { String.format(Locale.FRANCE, "%.0f °C", it) } ?: "—"),
        "En mouvement" to when (s.moving) { true -> "Oui"; false -> "Non"; null -> "—" },
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (label, value) -> StatCard(label, value, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        s.position?.let { p ->
            StatCard("Position", "Ouvrir dans Maps", Modifier.fillMaxWidth().clickable {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${p.lat},${p.lon}?q=${p.lat},${p.lon}(e-208)")))
            })
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.Card)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.titleMedium, color = Palette.Text, maxLines = 2,
            overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Footer(s: VehicleSnapshot, onLogout: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "Donnée voiture ${Format.age(s.charge.readAt)} · reçue ${Format.age(s.fetchedAt)}",
            style = MaterialTheme.typography.labelMedium,
            color = Palette.Muted,
        )
        TextButton(onClick = onLogout) { Text("Se déconnecter", color = Palette.Muted) }
    }
}
