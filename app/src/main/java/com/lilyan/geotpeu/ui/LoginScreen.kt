package com.lilyan.geotpeu.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lilyan.geotpeu.data.StellantisConfig
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    previous: StellantisConfig?,
    error: String?,
    busy: Boolean,
    onOpenLogin: (StellantisConfig) -> Unit,
    onImport: suspend (country: String) -> Result<StellantisConfig>,
    onManualCode: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var clientId by rememberSaveable { mutableStateOf(previous?.clientId.orEmpty()) }
    var clientSecret by rememberSaveable { mutableStateOf(previous?.clientSecret.orEmpty()) }
    var country by rememberSaveable { mutableStateOf(previous?.countryCode ?: "fr") }
    var manualCode by rememberSaveable { mutableStateOf("") }
    var showHelp by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var importMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // Erreur fréquente : mettre son email et son mot de passe MyPeugeot ici.
    val looksLikeEmail = "@" in clientId
    val idError = if (looksLikeEmail) "Ce n'est pas ton email : c'est l'identifiant de l'appli" else null

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Geotpeu", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Deux étapes : les identifiants de l'appli Stellantis, puis ton login MyPeugeot habituel.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        error?.let {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("1. Identifiants de l'appli", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Ce ne sont PAS ton email et ton mot de passe. Ce sont les identifiants OAuth " +
                        "de l'application (client_id / client_secret). Si MyPeugeot est installée, " +
                        "Geotpeu peut les y lire.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(
                    enabled = !importing && country.length == 2,
                    onClick = {
                        importing = true
                        scope.launch {
                            onImport(country).fold(
                                onSuccess = {
                                    clientId = it.clientId
                                    clientSecret = it.clientSecret
                                    importMessage = "Identifiants récupérés depuis MyPeugeot"
                                },
                                onFailure = { importMessage = "Échec : ${it.message}. Saisis-les à la main." },
                            )
                            importing = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(if (importing) "Lecture…" else "Récupérer depuis MyPeugeot") }
                importMessage?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { showHelp = !showHelp }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                    Text(if (showHelp) "Masquer l'aide" else "Où les trouver ?")
                }
                AnimatedVisibility(showHelp) {
                    Text(
                        "• Portail développeur Stellantis : dans la fiche de ton application.\n" +
                            "• Ou psa_car_controller : son assistant de config les récupère depuis l'appli " +
                            "MyPeugeot et les écrit dans config.json (client_id, client_secret).",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                OutlinedTextField(
                    clientId, { clientId = it.trim() },
                    label = { Text("client_id") },
                    isError = looksLikeEmail,
                    supportingText = idError?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    clientSecret, { clientSecret = it.trim() },
                    label = { Text("client_secret") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    country, { country = it.trim().lowercase().take(2) },
                    label = { Text("Pays") },
                    supportingText = { Text("Code à 2 lettres : fr, be, ch…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("2. Connexion MyPeugeot", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Tu seras redirigé vers la page Peugeot. Là, tu mets ton email et ton mot de passe. " +
                        "Au retour, si Android demande quelle appli ouvrir, choisis Geotpeu.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    enabled = !busy && !looksLikeEmail && clientId.isNotBlank() &&
                        clientSecret.isNotBlank() && country.length == 2,
                    onClick = { onOpenLogin(StellantisConfig(clientId, clientSecret, country)) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(if (busy) "Connexion…" else "Ouvrir la page Peugeot") }

                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text(
                    "Si la page ne revient pas dans l'appli, copie le paramètre code= de l'adresse " +
                        "mymap://… et colle-le ici.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    manualCode, { manualCode = it.trim() },
                    label = { Text("Code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    enabled = !busy && manualCode.length >= 30,
                    onClick = { onManualCode(manualCode) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Valider le code") }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
