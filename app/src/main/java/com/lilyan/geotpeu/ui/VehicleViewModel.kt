package com.lilyan.geotpeu.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lilyan.geotpeu.data.AppGraph
import com.lilyan.geotpeu.data.Brand
import com.lilyan.geotpeu.data.StellantisConfig
import com.lilyan.geotpeu.domain.RefreshError
import kotlinx.coroutines.delay
import com.lilyan.geotpeu.domain.RemoteStatus
import com.lilyan.geotpeu.domain.LockState
import com.lilyan.geotpeu.domain.CommandProgress
import com.lilyan.geotpeu.domain.ClimateState
import com.lilyan.geotpeu.domain.ChargingStatus
import com.lilyan.geotpeu.domain.ChargeSpeed
import com.lilyan.geotpeu.domain.VehicleCommand
import com.lilyan.geotpeu.domain.VehicleInfo
import com.lilyan.geotpeu.domain.VehicleSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

sealed interface SessionUi {
    data object Loading : SessionUi
    data class LoggedOut(val previous: StellantisConfig?) : SessionUi
    data object LoggedIn : SessionUi
}

data class UiState(
    val session: SessionUi = SessionUi.Loading,
    /** État affiché : le dernier relevé, corrigé par le résultat attendu d'une commande réussie. */
    val snapshot: VehicleSnapshot? = null,
    val vehicle: VehicleInfo? = null,
    val chargeNotifications: Boolean = false,
    val refreshing: Boolean = false,
    val error: String? = null,
    /** false pendant une pause anti-blocage : réessayer ne servirait à rien. */
    val errorRetryable: Boolean = true,
    val remote: RemoteStatus = RemoteStatus.NotActivated,
    val pendingCommand: VehicleCommand? = null,
    val progress: CommandProgress? = null,
    /** Dernière commande réussie et son heure : déclenche l'animation correspondante. */
    val lastDone: Pair<VehicleCommand, Instant>? = null,
    val activationBusy: Boolean = false,
    val activationError: String? = null,
    val chargeLimit: Int? = null,
    val toast: String? = null,
) {
    val controlsReady: Boolean get() = remote == RemoteStatus.Ready
}

/** Résultat attendu d'une commande réussie, tant que la voiture n'a pas remonté plus récent. */
data class Expected(val command: VehicleCommand, val at: Instant)

fun VehicleSnapshot.withExpected(e: Expected?): VehicleSnapshot {
    if (e == null || charge.readAt.isAfter(e.at)) return this
    return when (e.command) {
        VehicleCommand.StartClimate -> copy(climate = ClimateState.On)
        VehicleCommand.StopClimate -> copy(climate = ClimateState.Off)
        VehicleCommand.StartCharge -> if (charge.status is ChargingStatus.Charging) this
            else copy(charge = charge.copy(status = ChargingStatus.Charging(null, null, ChargeSpeed.Unknown)))
        VehicleCommand.StopCharge -> if (charge.status is ChargingStatus.Charging) copy(charge = charge.copy(status = ChargingStatus.Plugged)) else this
        VehicleCommand.Lock -> copy(lock = LockState.Locked)
        VehicleCommand.Unlock -> copy(lock = LockState.Unlocked)
        else -> this
    }
}

private data class Transient(
    val refreshing: Boolean = false,
    val error: String? = null,
    val errorRetryable: Boolean = true,
    val pendingCommand: VehicleCommand? = null,
    val progress: CommandProgress? = null,
    val expected: Expected? = null,
    val activationBusy: Boolean = false,
    val activationError: String? = null,
    val toast: String? = null,
)

class VehicleViewModel(private val graph: AppGraph) : ViewModel() {

    private val transient = MutableStateFlow(Transient())

    val state: StateFlow<UiState> = combine(
        graph.store.session,
        graph.repository.lastKnown,
        graph.control.status,
        transient,
        graph.repository.vehicle,
    ) { session, snapshot, remote, t, vehicle ->
        // Verrou : le REST ne le donne pas pour toutes les voitures ; MQTT ou la dernière commande, si plus récent.
        val shown = snapshot?.let { s ->
            val live = session.liveLock?.let { if (it == "Locked") LockState.Locked else LockState.Unlocked }
            val liveNewer = session.liveLockAtEpochSec > s.charge.readAt.epochSecond
            (if (live != null && (s.lock == LockState.Unknown || liveNewer)) s.copy(lock = live) else s).withExpected(t.expected)
        }
        UiState(
            session = if (session.isLoggedIn) SessionUi.LoggedIn else SessionUi.LoggedOut(session.config),
            snapshot = shown,
            vehicle = vehicle,
            chargeNotifications = session.chargeNotifications,
            refreshing = t.refreshing,
            error = t.error,
            errorRetryable = t.errorRetryable,
            remote = remote,
            pendingCommand = t.pendingCommand,
            progress = t.progress,
            lastDone = t.expected?.let { it.command to it.at },
            activationBusy = t.activationBusy,
            activationError = t.activationError,
            chargeLimit = session.chargeLimit,
            toast = t.toast,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    /** Au retour au premier plan : refresh seulement si la donnée a plus de 2 min. */
    fun onResume() {
        viewModelScope.launch {
            if (!graph.store.current().isLoggedIn) return@launch
            val fetchedAt = graph.repository.lastKnown.first()?.fetchedAt
            if (fetchedAt == null || Duration.between(fetchedAt, Instant.now()) > STALE_AFTER) refresh()
        }
    }

    fun refresh() {
        if (transient.value.refreshing) return
        transient.update { it.copy(refreshing = true, error = null) }
        viewModelScope.launch {
            val result = graph.repository.refresh()
            val e = result.exceptionOrNull()
            transient.update {
                it.copy(refreshing = false, error = e?.let(Format::error), errorRetryable = e !is RefreshError.RateLimited)
            }
            if (result.exceptionOrNull() is RefreshError.NotAuthenticated) graph.store.update {
                it.copy(refreshToken = null, accessToken = null)
            }
        }
    }

    fun send(command: VehicleCommand) {
        if (transient.value.pendingCommand != null) return
        transient.update { it.copy(pendingCommand = command, progress = null) }
        viewModelScope.launch {
            val result = graph.control.send(command) { p -> transient.update { it.copy(progress = p) } }
            transient.update {
                it.copy(
                    pendingCommand = null,
                    progress = null,
                    expected = if (result.isSuccess) Expected(command, Instant.now()) else it.expected,
                    toast = result.fold({ Format.commandDone(command) }, { e -> e.message ?: "Échec de la commande" }),
                )
            }
            // La voiture met un peu à remonter son nouvel état : on relit après un court délai.
            if (result.isSuccess) {
                delay(10_000)
                refresh()
            }
        }
    }

    fun requestActivationSms() = activation { graph.control.requestActivationSms() }

    fun activate(smsCode: String, pin: String) = activation { graph.control.activate(smsCode, pin) }

    fun deactivateRemote() {
        viewModelScope.launch { graph.control.deactivate() }
    }

    fun setChargeLimit(percent: Int?) {
        viewModelScope.launch { graph.store.update { it.copy(chargeLimit = percent, chargeLimitHandledAt = 0) } }
    }

    private fun activation(block: suspend () -> Result<Unit>) {
        if (transient.value.activationBusy) return
        transient.update { it.copy(activationBusy = true, activationError = null) }
        viewModelScope.launch {
            val r = block()
            transient.update { it.copy(activationBusy = false, activationError = r.exceptionOrNull()?.message) }
        }
    }

    fun setChargeNotifications(on: Boolean) {
        viewModelScope.launch { graph.store.update { it.copy(chargeNotifications = on) } }
    }

    fun rename(name: String?) {
        viewModelScope.launch { graph.repository.rename(name) }
    }

    fun toastShown() = transient.update { it.copy(toast = null) }

    suspend fun startLogin(config: StellantisConfig): Uri = graph.auth.startLogin(config)

    /** client_id / client_secret lus dans l'appli officielle de la marque, installée sur le téléphone. */
    suspend fun importFromBrandApp(brand: Brand, country: String): Result<StellantisConfig> =
        runCatching { graph.brandApp.read(brand, country) }

    fun completeLogin(code: String, state: String?) {
        viewModelScope.launch {
            val expected = graph.store.current().pkceState
            if (state != null && expected != null && state != expected) {
                transient.update { it.copy(error = "Réponse de login inattendue, recommence.") }
                return@launch
            }
            transient.update { it.copy(refreshing = true, error = null) }
            val login = runCatching { graph.auth.completeLogin(code) }
            if (login.isFailure) {
                transient.update {
                    it.copy(refreshing = false, error = "Login refusé : ${login.exceptionOrNull()?.message}")
                }
                return@launch
            }
            transient.update { it.copy(refreshing = false) }
            refresh()
        }
    }

    fun loginError(message: String) = transient.update { it.copy(error = message) }

    fun logout() {
        viewModelScope.launch {
            graph.store.clear()
            graph.pictures.clear()
            transient.value = Transient()
        }
    }

    private companion object {
        val STALE_AFTER: Duration = Duration.ofMinutes(2)
    }
}
