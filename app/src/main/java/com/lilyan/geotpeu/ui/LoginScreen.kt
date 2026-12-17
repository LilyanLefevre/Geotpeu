package com.lilyan.geotpeu.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lilyan.geotpeu.data.Brand
import com.lilyan.geotpeu.data.StellantisConfig
import kotlinx.coroutines.launch

/** Connexion en deux temps : identifiants de l'appli officielle, puis login de la marque dans le navigateur. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    previous: StellantisConfig?,
    error: String?,
    busy: Boolean,
    onOpenLogin: (StellantisConfig) -> Unit,
    onImport: suspend (brand: Brand, country: String) -> Result<StellantisConfig>,
    onManualCode: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var brand by rememberSaveable { mutableStateOf(previous?.brand ?: Brand.Peugeot) }
    var clientId by rememberSaveable { mutableStateOf(previous?.clientId.orEmpty()) }
    var clientSecret by rememberSaveable { mutableStateOf(previous?.clientSecret.orEmpty()) }
    var country by rememberSaveable { mutableStateOf(previous?.countryCode ?: "fr") }
    var manualCode by rememberSaveable { mutableStateOf("") }
    var manualEntry by rememberSaveable { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var importResult by remember { mutableStateOf<Result<Unit>?>(null) }
    val scope = rememberCoroutineScope()

    // Erreur fréquente : mettre son email et son mot de passe à la place des identifiants de l'appli.
    val looksLikeEmail = "@" in clientId
    val credentialsReady = clientId.isNotBlank() && clientSecret.isNotBlank() && !looksLikeEmail

    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .imePadding(),
    ) {
        CarStage(picturePath = null, name = null, floor = false, modifier = Modifier.fillMaxWidth().height(150.dp).padding(horizontal = 40.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Geotpeu", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(4.dp))
            Text(
                "Ta voiture Stellantis, sans attendre.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(24.dp))

        error?.let {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.sheet,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        ) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Step("1", "Ta marque")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    Brand.entries.forEachIndexed { i, b ->
                        SegmentedButton(
                            selected = brand == b,
                            onClick = { brand = b; importResult = null },
                            shape = SegmentedButtonDefaults.itemShape(i, Brand.entries.size),
                            colors = SegmentedButtonDefaults.colors(inactiveContainerColor = Color.Transparent),
                        ) { Text(b.label, maxLines = 1) }
                    }
                }
                OutlinedTextField(
                    country, { country = it.trim().lowercase().take(2) },
                    label = { Text("Pays") },
                    supportingText = { Text("Code à 2 lettres : fr, be, ch…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Step("2", "Identifiants de l'appli ${brand.appName}")
                Text(
                    "Geotpeu se présente à Stellantis comme l'appli officielle. Ses identifiants (pas les tiens) " +
                        "se lisent dans ${brand.appName}, si elle est installée sur ce téléphone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(
                    enabled = !importing && country.length == 2,
                    onClick = {
                        importing = true
                        scope.launch {
                            val r = onImport(brand, country)
                            r.onSuccess { clientId = it.clientId; clientSecret = it.clientSecret }
                            importResult = r.map { }
                            if (r.isFailure) manualEntry = true
                            importing = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(if (importing) "Lecture…" else "Lire depuis ${brand.appName}") }
                importResult?.let { r ->
                    val ok = r.isSuccess
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null, Modifier.size(18.dp),
                            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (ok) "Identifiants récupérés" else "Échec : ${r.exceptionOrNull()?.message}. Saisis-les à la main.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                TextButton(onClick = { manualEntry = !manualEntry }) {
                    Text(if (manualEntry) "Masquer la saisie manuelle" else "Saisir à la main")
                }
                AnimatedVisibility(manualEntry) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            clientId, { clientId = it.trim() },
                            label = { Text("client_id") },
                            isError = looksLikeEmail,
                            supportingText = if (looksLikeEmail) {
                                { Text("Ce n'est pas ton email : c'est l'identifiant de l'appli") }
                            } else null,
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
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Step("3", "Connexion ${brand.label}")
                Text(
                    "La page de connexion ${brand.label} s'ouvre dans le navigateur : ton email et ton mot de passe " +
                        "habituels. Au retour, si Android demande quelle appli ouvrir, choisis Geotpeu.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    enabled = !busy && credentialsReady && country.length == 2,
                    onClick = { onOpenLogin(StellantisConfig(clientId, clientSecret, country, brand)) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(if (busy) "Connexion…" else "Se connecter avec ${brand.label}") }

                Text(
                    "Si rien ne revient dans l'appli, copie la valeur code= de l'adresse de retour et colle-la ici.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    manualCode, { manualCode = it.trim() },
                    label = { Text("Code de retour") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    enabled = !busy && manualCode.length >= 30,
                    onClick = { onManualCode(manualCode) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Valider le code") }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
}

@Composable
private fun Step(number: String, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = RoundedCornerShape(50),
            modifier = Modifier.size(28.dp),
        ) {
            Text(number, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
    }
}
