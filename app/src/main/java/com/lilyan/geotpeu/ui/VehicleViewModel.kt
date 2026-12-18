package com.lilyan.geotpeu.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lilyan.geotpeu.data.AppGraph
import com.lilyan.geotpeu.data.Brand
import com.lilyan.geotpeu.data.StellantisConfig
import com.lilyan.geotpeu.domain.RefreshError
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
    val snapshot: VehicleSnapshot? = null,
    val vehicle: VehicleInfo? = null,
    val chargeNotifications: Boolean = false,
    val refreshing: Boolean = false,
    val error: String? = null,
    /** false pendant une pause anti-blocage : réessayer ne servirait à rien. */
    val errorRetryable: Boolean = true,
    val controlsReady: Boolean = false,
    val pendingCommand: VehicleCommand? = null,
    val toast: String? = null,
)

private data class Transient(
    val refreshing: Boolean = false,
    val error: String? = null,
    val errorRetryable: Boolean = true,
    val pendingCommand: VehicleCommand? = null,
    val toast: String? = null,
)

class VehicleViewModel(private val graph: AppGraph) : ViewModel() {

    private val transient = MutableStateFlow(Transient())

    val state: StateFlow<UiState> = combine(
        graph.store.session,
        graph.repository.lastKnown,
        graph.control.ready,
        transient,
        graph.repository.vehicle,
    ) { session, snapshot, ready, t, vehicle ->
        UiState(
            session = if (session.isLoggedIn) SessionUi.LoggedIn else SessionUi.LoggedOut(session.config),
            snapshot = snapshot,
            vehicle = vehicle,
            chargeNotifications = session.chargeNotifications,
            refreshing = t.refreshing,
            error = t.error,
            errorRetryable = t.errorRetryable,
            controlsReady = ready,
            pendingCommand = t.pendingCommand,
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
        transient.update { it.copy(pendingCommand = command) }
        viewModelScope.launch {
            val result = graph.control.send(command)
            transient.update {
                it.copy(
                    pendingCommand = null,
                    toast = result.fold({ "Commande envoyée" }, { e -> e.message ?: "Échec de la commande" }),
                )
            }
            if (result.isSuccess) refresh()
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

    /** client_id / client_secret lus dans l'appli MyPeugeot installée. */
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
