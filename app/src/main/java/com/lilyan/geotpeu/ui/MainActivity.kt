package com.lilyan.geotpeu.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lilyan.geotpeu.data.AppGraph
import com.lilyan.geotpeu.widget.ChargeWidget
import com.lilyan.geotpeu.widget.RefreshWorker
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {

    private val vm: VehicleViewModel by viewModels {
        viewModelFactory { initializer { VehicleViewModel(AppGraph.get(applicationContext)) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge() // barres système claires ou sombres selon le mode du téléphone
        handleRedirect(intent)
        RefreshWorker.schedule(this)

        // Le widget suit l'appli : chaque nouvelle donnée le met à jour.
        lifecycleScope.launch {
            vm.state.distinctUntilChangedBy { it.snapshot?.fetchedAt }.collect {
                ChargeWidget().updateAll(this@MainActivity)
            }
        }

        setContent {
            GeotpeuTheme {
                val state by vm.state.collectAsStateWithLifecycle()
                // Page « Plus » (commandes) : simple bascule d'écran, Retour y revient au tableau de bord.
                var controls by rememberSaveable { mutableStateOf(intent?.getBooleanExtra(EXTRA_CONTROLS, false) == true) }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) { Box(Modifier.statusBarsPadding().displayCutoutPadding()) {
                    when (val session = state.session) {
                        SessionUi.Loading -> Unit
                        is SessionUi.LoggedOut -> LoginScreen(
                            previous = session.previous,
                            error = state.error,
                            busy = state.refreshing,
                            onOpenLogin = { config ->
                                lifecycleScope.launch {
                                    startActivity(Intent(Intent.ACTION_VIEW, vm.startLogin(config)))
                                }
                            },
                            onImport = vm::importFromBrandApp,
                            onManualCode = { vm.completeLogin(it, state = null) },
                        )
                        SessionUi.LoggedIn -> if (controls) {
                            ControlsScreen(
                                state = state,
                                onBack = { controls = false },
                                onCommand = vm::send,
                                onRequestSms = vm::requestActivationSms,
                                onActivate = vm::activate,
                                onDeactivate = vm::deactivateRemote,
                                onChargeLimit = vm::setChargeLimit,
                                onMessageShown = vm::toastShown,
                            )
                        } else {
                            DashboardScreen(
                                state = state,
                                onRefresh = vm::refresh,
                                onCommand = vm::send,
                                onLogout = vm::logout,
                                onMessageShown = vm::toastShown,
                                onRename = vm::rename,
                                onChargeNotifications = vm::setChargeNotifications,
                                onOpenControls = { controls = true },
                            )
                        }
                    }
                } }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleRedirect(intent)
    }

    /** Redirection OAuth : mymap://oauth2redirect/fr?code=...&state=... */
    private fun handleRedirect(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.host != "oauth2redirect") return
        val code = data.getQueryParameter("code")
        val error = data.getQueryParameter("error")
        when {
            code != null -> vm.completeLogin(code, data.getQueryParameter("state"))
            error != null -> vm.loginError("Login refusé : $error")
        }
        setIntent(Intent(intent).setData(null)) // évite de rejouer le code à la rotation
    }

    companion object {
        /** Ouvre directement la page des commandes (raccourci depuis le widget). */
        const val EXTRA_CONTROLS = "controls"
    }
}
