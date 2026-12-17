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
    /** Appli officielle d'où on lit client_id / client_secret (voir BrandAppCredentials). */
    val appPackage: String,
    val appName: String,
    val label: String,
) {
    Peugeot("clientsB2CPeugeot", "idpcvs.peugeot.com", "mymap", "com.psa.mym.mypeugeot", "MyPeugeot", "Peugeot"),
    Citroen("clientsB2CCitroen", "idpcvs.citroen.com", "mymacsdk", "com.psa.mym.mycitroen", "MyCitroën", "Citroën"),
    DS("clientsB2CDS", "idpcvs.driveds.com", "mymdssdk", "com.psa.mym.myds", "MyDS", "DS"),
    Opel("clientsB2COpel", "idpcvs.opel.com", "mymopsdk", "com.psa.mym.myopel", "MyOpel", "Opel");

    val authorizeUrl get() = "https://$idpHost/am/oauth2/authorize"
    val tokenUrl get() = "https://$idpHost/am/oauth2/access_token"
}

object StellantisEndpoints {
    const val API_BASE = "https://api.groupe-psa.com/connectedcar/v4"
    const val SCOPE = "openid profile"
}
