package com.lilyan.geotpeu.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lilyan.geotpeu.domain.ChargingStatus
import com.lilyan.geotpeu.domain.ClimateState
import com.lilyan.geotpeu.domain.LockState
import com.lilyan.geotpeu.domain.RemoteStatus
import com.lilyan.geotpeu.domain.VehicleCommand
import java.time.LocalTime
import kotlin.math.roundToInt

/**
 * Page « Plus » : la voiture vue de dessus, animée selon son état, et toutes les commandes.
 * Tant que les commandes ne sont pas activées, la page guide l'activation (SMS + PIN).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlsScreen(
    state: UiState,
    onBack: () -> Unit,
    onCommand: (VehicleCommand) -> Unit,
    onRequestSms: () -> Unit,
    onActivate: (sms: String, pin: String) -> Unit,
    onDeactivate: () -> Unit,
    onChargeLimit: (Int?) -> Unit,
    onMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
    animated: Boolean = !rememberReduceMotion(),
) {
    BackHandler(onBack = onBack)
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.toast) { state.toast?.let { snackbar.showSnackbar(it); onMessageShown() } }
    val s = state.snapshot
    val ready = state.controlsReady
    val free = ready && state.pendingCommand == null
    var confirmUnlock by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    if (confirmUnlock) ConfirmUnlock(onDismiss = { confirmUnlock = false }) { confirmUnlock = false; onCommand(VehicleCommand.Unlock) }
    if (pickTime) ChargeTimeDialog(onDismiss = { pickTime = false }) { pickTime = false; onCommand(VehicleCommand.ScheduleCharge(it)) }

    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Retour") }
                Text(state.vehicle?.name ?: "Commandes", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            }
            TopViewCar(
                snapshot = s,
                picturePath = state.vehicle?.picturePath,
                pending = state.pendingCommand,
                lastDone = state.lastDone,
                animated = animated,
                modifier = Modifier.fillMaxWidth().height(340.dp).padding(vertical = 8.dp),
            )
            Column(Modifier.padding(horizontal = 24.dp)) {
                CommandStatus(state, onActivate = {}, offerActivation = false)
            }
            SnackbarHost(snackbar, Modifier.padding(horizontal = 8.dp))

            Surface(
                color = MaterialTheme.colorScheme.sheet,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            ) {
                Column(Modifier.padding(vertical = 12.dp)) {
                    if (state.remote != RemoteStatus.Ready) {
                        Activation(state, onRequestSms, onActivate)
                        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    val climateOn = s?.climate == ClimateState.On
                    val charging = s?.charge?.status is ChargingStatus.Charging
                    val locked = s?.lock == LockState.Locked
                    CommandRow(Icons.Outlined.AcUnit, "Climatisation", if (climateOn) "En marche" else "Arrêtée",
                        if (climateOn) "Arrêter" else "Démarrer", free) {
                        onCommand(if (climateOn) VehicleCommand.StopClimate else VehicleCommand.StartClimate)
                    }
                    CommandRow(Icons.Outlined.Bolt, "Charge", s?.let { Format.status(it.charge) } ?: "—",
                        if (charging) "Arrêter" else "Démarrer", free) {
                        onCommand(if (charging) VehicleCommand.StopCharge else VehicleCommand.StartCharge)
                    }
                    CommandRow(Icons.Outlined.Schedule, "Charge différée", "Choisir l'heure de début", "Programmer", free) { pickTime = true }
                    ChargeLimitRow(state.chargeLimit, enabled = ready, onChange = onChargeLimit)
                    CommandRow(if (locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen, "Verrouillage", Format.lock(s?.lock ?: LockState.Unknown).takeIf { it != "—" } ?: "Inconnu",
                        if (locked) "Déverrouiller" else "Verrouiller", free) {
                        if (locked) confirmUnlock = true else onCommand(VehicleCommand.Lock)
                    }
                    CommandRow(Icons.Outlined.Campaign, "Klaxon", "Deux coups", "Klaxonner", free) { onCommand(VehicleCommand.Horn) }
                    CommandRow(Icons.Outlined.Lightbulb, "Appel de phares", "10 secondes", "Allumer", free) { onCommand(VehicleCommand.Lights) }
                    CommandRow(Icons.Outlined.WifiTethering, "Réveiller la voiture", "Pour qu'elle remonte un état frais", "Réveiller", free) {
                        onCommand(VehicleCommand.WakeUp)
                    }
                    if (ready) {
                        TextButton(onClick = onDeactivate, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text("Désactiver les commandes sur ce téléphone")
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun CommandRow(icon: ImageVector, title: String, detail: String, action: String, enabled: Boolean, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(detail) },
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingContent = { FilledTonalButton(onClick = onClick, enabled = enabled) { Text(action) } },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.padding(horizontal = 8.dp),
    )
}

/** Limite de charge gérée par l'appli : quand elle est atteinte, l'appli arrête la charge. */
@Composable
private fun ChargeLimitRow(limit: Int?, enabled: Boolean, onChange: (Int?) -> Unit) {
    var value by remember(limit) { mutableFloatStateOf((limit ?: 80).toFloat()) }
    ListItem(
        headlineContent = { Text("Limite de charge") },
        supportingContent = {
            Text(
                if (limit != null) "Arrêt automatique à ${value.roundToInt()} % (vérifié toutes les 15 min environ)"
                else "Désactivée",
            )
        },
        leadingContent = { Icon(Icons.Outlined.Tune, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingContent = { Switch(checked = limit != null, enabled = enabled, onCheckedChange = { onChange(if (it) value.roundToInt() else null) }) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.padding(horizontal = 8.dp),
    )
    if (limit != null) {
        Slider(
            value = value,
            onValueChange = { value = it },
            onValueChangeFinished = { onChange(value.roundToInt()) },
            valueRange = 50f..100f,
            steps = 9,
            enabled = enabled,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

/** Activation en deux temps : SMS demandé, puis code SMS + PIN de l'appli officielle. */
@Composable
private fun Activation(state: UiState, onRequestSms: () -> Unit, onActivate: (String, String) -> Unit) {
    var sms by rememberSaveable { mutableStateOf("") }
    var pin by rememberSaveable { mutableStateOf("") }
    Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Activer les commandes à distance", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text(
            "Une seule fois sur ce téléphone. Stellantis envoie un code par SMS au numéro de ton compte ; " +
                "il faut aussi le code PIN à 4 chiffres de ton appli officielle (celui des commandes à distance).",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        state.activationError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        if (state.remote == RemoteStatus.NotActivated) {
            Button(onClick = onRequestSms, enabled = !state.activationBusy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (state.activationBusy) "Envoi du SMS…" else "Recevoir le code par SMS")
            }
        } else {
            OutlinedTextField(
                // Le code SMS peut faire 9 caractères ou plus : on accepte large, sans espaces.
                sms, { sms = it.filter(Char::isLetterOrDigit).take(12) },
                label = { Text("Code reçu par SMS") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                pin, { pin = it.filter(Char::isDigit).take(4) },
                label = { Text("Code PIN de l'appli officielle") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onRequestSms, enabled = !state.activationBusy) { Text("Renvoyer le SMS") }
                Spacer(Modifier.width(0.dp))
                Button(
                    onClick = { onActivate(sms, pin) },
                    enabled = !state.activationBusy && sms.length >= 4 && pin.length == 4,
                ) { Text(if (state.activationBusy) "Activation…" else "Activer") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChargeTimeDialog(onDismiss: () -> Unit, onConfirm: (LocalTime) -> Unit) {
    val time = rememberTimePickerState(initialHour = 22, initialMinute = 30, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Début de la charge différée") },
        text = { TimePicker(state = time) },
        confirmButton = { TextButton(onClick = { onConfirm(LocalTime.of(time.hour, time.minute)) }) { Text("Programmer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}
