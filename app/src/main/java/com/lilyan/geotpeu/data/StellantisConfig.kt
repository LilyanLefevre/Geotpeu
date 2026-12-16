package com.lilyan.geotpeu.data

import kotlinx.serialization.Serializable

/**
 * Paramètres de connexion. client_id / client_secret sont saisis dans l'appli
 * au premier lancement et stockés chiffrés : ils ne sont jamais dans le dépôt.
 */
@Serializable
data class StellantisConfig(
    val clientId: String,
    val clientSecret: String,
    val countryCode: String = "fr",
    val brand: Brand = Brand.Peugeot,
) {
    val redirectUri: String get() = "${brand.scheme}://oauth2redirect/${countryCode.lowercase()}"
}

@Serializable
enum class Brand(
    val realm: String,
    val idpHost: String,
    val scheme: String,
) {
    Peugeot("clientsB2CPeugeot", "idpcvs.peugeot.com", "mymap"),
    Citroen("clientsB2CCitroen", "idpcvs.citroen.com", "mymacsdk"),
    DS("clientsB2CDS", "idpcvs.driveds.com", "mymdssdk"),
    Opel("clientsB2COpel", "idpcvs.opel.com", "mymopsdk");

    val authorizeUrl get() = "https://$idpHost/am/oauth2/authorize"
    val tokenUrl get() = "https://$idpHost/am/oauth2/access_token"
}

object StellantisEndpoints {
    const val API_BASE = "https://api.groupe-psa.com/connectedcar/v4"
    const val SCOPE = "openid profile"
}
