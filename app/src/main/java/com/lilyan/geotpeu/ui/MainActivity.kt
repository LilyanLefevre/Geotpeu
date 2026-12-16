package com.lilyan.geotpeu.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.lifecycleScope
import com.lilyan.geotpeu.data.AppGraph
import com.lilyan.geotpeu.data.StellantisConfig
import com.lilyan.geotpeu.widget.ChargeWidget
import com.lilyan.geotpeu.widget.RefreshWorker
import com.lilyan.geotpeu.widget.ageLine
import com.lilyan.geotpeu.widget.statusLine
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val graph by lazy { AppGraph.get(this) }
    private val message = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleRedirect(intent)
        setContent {
            val dark = isSystemInDarkTheme()
            val colors = when {
                Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> if (dark) darkColorScheme() else lightColorScheme()
                dark -> dynamicDarkColorScheme(this)
                else -> dynamicLightColorScheme(this)
            }
            MaterialTheme(colorScheme = colors) {
                Scaffold { padding ->
                    Screen(Modifier.padding(padding))
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleRedirect(intent)
    }

    /** Redirection OAuth : mymap://oauth2redirect/fr?code=...&state=... */
    private fun handleRedirect(intent: Intent?) {
        val data = intent?.data ?: return
        val code = data.getQueryParameter("code")
        val error = data.getQueryParameter("error")
        when {
            code != null -> finishLogin(code, data.getQueryParameter("state"))
            error != null -> message.value = "Login refusé : $error"
        }
    }

    private fun finishLogin(code: String, state: String?) {
        lifecycleScope.launch {
            val expected = graph.store.current().pkceState
            if (state != null && expected != null && state != expected) {
                message.value = "State OAuth inattendu, recommence le login"
                return@launch
            }
            message.value = "Connexion…"
            val result = runCatching {
                graph.auth.completeLogin(code)
                graph.repository.refresh().getOrThrow()
            }
            message.value = result.fold({ "Connecté" }, { "Échec : ${it.message}" })
            if (result.isSuccess) {
                RefreshWorker.schedule(this@MainActivity)
                ChargeWidget().updateAll(this@MainActivity)
            }
        }
    }

    @Composable
    private fun Screen(modifier: Modifier) {
        val session by graph.store.session.collectAsState(initial = null)
        val msg by message
        Column(
            modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Geotpeu", style = MaterialTheme.typography.headlineMedium)
            msg?.let { Text(it, color = MaterialTheme.colorScheme.secondary) }
            when {
                session == null -> Unit
                session!!.isLoggedIn -> StatusSection()
                else -> LoginSection(session!!.config)
            }
        }
    }

    @Composable
    private fun StatusSection() {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val state by graph.repository.lastKnown.collectAsState(initial = null)
        state?.let {
            Text("${it.soc.value} %", style = MaterialTheme.typography.displayMedium)
            Text("${it.autonomy.km} km d'autonomie")
            Text(statusLine(it, wide = true))
            Text("Donnée voiture : ${ageLine(it)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } ?: Text("Pas encore de données")
        Button(
            onClick = {
                scope.launch {
                    message.value = "Actualisation…"
                    val r = graph.repository.refresh()
                    message.value = r.fold({ null }, { "Échec : ${it.message}" })
                    ChargeWidget().updateAll(context)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Actualiser") }
        TextButton(onClick = {
            scope.launch {
                RefreshWorker.cancel(context)
                graph.store.clear()
                ChargeWidget().updateAll(context)
                message.value = "Déconnecté"
            }
        }) { Text("Se déconnecter") }
    }

    @Composable
    private fun LoginSection(previous: StellantisConfig?) {
        val scope = rememberCoroutineScope()
        var clientId by remember { mutableStateOf(previous?.clientId.orEmpty()) }
        var clientSecret by remember { mutableStateOf(previous?.clientSecret.orEmpty()) }
        var country by remember { mutableStateOf(previous?.countryCode ?: "fr") }
        var manualCode by remember { mutableStateOf("") }

        Text("1. Identifiants de l'appli Stellantis", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(clientId, { clientId = it.trim() }, label = { Text("client_id") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(clientSecret, { clientSecret = it.trim() }, label = { Text("client_secret") },
            singleLine = true, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth())
        OutlinedTextField(country, { country = it.trim().lowercase() }, label = { Text("Pays (fr, be…)") },
            singleLine = true, modifier = Modifier.fillMaxWidth())

        Text("2. Login MyPeugeot", style = MaterialTheme.typography.titleMedium)
        Button(
            enabled = clientId.isNotBlank() && clientSecret.isNotBlank(),
            onClick = {
                scope.launch {
                    val url = graph.auth.startLogin(StellantisConfig(clientId, clientSecret, country))
                    startActivity(Intent(Intent.ACTION_VIEW, url))
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Ouvrir la page de connexion") }

        Text(
            "Si la redirection ne revient pas dans l'appli, récupère le paramètre code= " +
                "de l'URL mymap://… (outils dev du navigateur) et colle-le ici.",
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(manualCode, { manualCode = it.trim() }, label = { Text("Code (36 caractères)") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedButton(
            enabled = manualCode.length >= 30,
            onClick = { finishLogin(manualCode, state = null) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Valider le code") }
    }
}
