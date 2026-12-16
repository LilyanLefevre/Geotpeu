package com.lilyan.geotpeu.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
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

class MainActivity : ComponentActivity() {

    private val vm: VehicleViewModel by viewModels {
        viewModelFactory { initializer { VehicleViewModel(AppGraph.get(applicationContext)) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = SystemBarStyle.dark(Palette.Background.toArgb())
        enableEdgeToEdge(statusBarStyle = dark, navigationBarStyle = dark)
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
                LaunchedEffect(state.toast) {
                    state.toast?.let {
                        Toast.makeText(this@MainActivity, it, Toast.LENGTH_SHORT).show()
                        vm.toastShown()
                    }
                }
                Box(Modifier.fillMaxSize().background(Palette.Background).safeDrawingPadding()) {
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
                            onManualCode = { vm.completeLogin(it, state = null) },
                        )
                        SessionUi.LoggedIn -> DashboardScreen(
                            state = state,
                            onRefresh = vm::refresh,
                            onCommand = vm::send,
                            onLogout = vm::logout,
                        )
                    }
                }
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
}
