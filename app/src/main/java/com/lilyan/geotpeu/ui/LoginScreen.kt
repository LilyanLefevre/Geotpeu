package com.lilyan.geotpeu.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lilyan.geotpeu.data.StellantisConfig

@Composable
fun LoginScreen(
    previous: StellantisConfig?,
    error: String?,
    busy: Boolean,
    onOpenLogin: (StellantisConfig) -> Unit,
    onManualCode: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var clientId by remember { mutableStateOf(previous?.clientId.orEmpty()) }
    var clientSecret by remember { mutableStateOf(previous?.clientSecret.orEmpty()) }
    var country by remember { mutableStateOf(previous?.countryCode ?: "fr") }
    var manualCode by remember { mutableStateOf("") }
    val shape = RoundedCornerShape(14.dp)

    Column(
        modifier
            .fillMaxSize()
            .background(Palette.Background)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Geotpeu", style = MaterialTheme.typography.titleLarge)
        Text("Connecte ta e-208", style = MaterialTheme.typography.bodyLarge, color = Palette.Muted)
        error?.let { Text(it, color = Palette.Error, style = MaterialTheme.typography.bodyMedium) }

        Text("Identifiants de l'appli Stellantis", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(clientId, { clientId = it.trim() }, label = { Text("client_id") },
            singleLine = true, shape = shape, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(clientSecret, { clientSecret = it.trim() }, label = { Text("client_secret") },
            singleLine = true, shape = shape, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth())
        OutlinedTextField(country, { country = it.trim().lowercase().take(2) }, label = { Text("Pays (fr, be…)") },
            singleLine = true, shape = shape, modifier = Modifier.fillMaxWidth())

        Button(
            enabled = !busy && clientId.isNotBlank() && clientSecret.isNotBlank() && country.length == 2,
            onClick = { onOpenLogin(StellantisConfig(clientId, clientSecret, country)) },
            shape = shape,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("Se connecter avec MyPeugeot") }

        Text(
            "Si la page ne revient pas dans l'appli : récupère le paramètre code= de l'URL " +
                "mymap://… (outils dev du navigateur) et colle-le ici.",
            style = MaterialTheme.typography.bodyMedium,
            color = Palette.Muted,
        )
        OutlinedTextField(manualCode, { manualCode = it.trim() }, label = { Text("Code (36 caractères)") },
            singleLine = true, shape = shape, modifier = Modifier.fillMaxWidth())
        OutlinedButton(
            enabled = !busy && manualCode.length >= 30,
            onClick = { onManualCode(manualCode) },
            shape = shape,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(if (busy) "Connexion…" else "Valider le code") }
    }
}
