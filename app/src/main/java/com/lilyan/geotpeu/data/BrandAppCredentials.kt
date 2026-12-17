package com.lilyan.geotpeu.data

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.zip.ZipFile

/**
 * Lit client_id / client_secret dans l'appli de la marque installée sur le téléphone
 * (MyPeugeot), comme psa_car_controller le fait depuis l'APK. Rien n'est dans le dépôt :
 * la valeur est lue sur l'appareil puis stockée chiffrée dans [SessionStore].
 */
class BrandAppCredentials(private val context: Context, private val json: Json) {

    suspend fun read(brand: Brand, country: String): StellantisConfig = withContext(Dispatchers.IO) {
        val info = try {
            context.packageManager.getApplicationInfo(brand.appPackage, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            throw IllegalStateException("${brand.appName} n'est pas installée sur ce téléphone")
        }
        // Avec un app bundle, les ressources par langue sont dans des APK « split ».
        val apks = listOf(info.sourceDir) + info.splitSourceDirs.orEmpty()
        val (id, secret) = credentialsFromApk(json, country) { path ->
            apks.firstNotNullOfOrNull { apk ->
                ZipFile(apk).use { zip -> zip.getEntry(path)?.let { zip.getInputStream(it).reader().readText() } }
            }
        }
        StellantisConfig(id, secret, country.lowercase(), brand)
    }
}

@Serializable
private class Culture(val languages: List<String> = emptyList())

@Serializable
private class Parameters(val cvsClientId: String? = null, val cvsSecret: String? = null)

/**
 * Logique pure, testable : cultures.json donne la langue du pays (FR → fr_FR),
 * puis res/raw-fr-rFR/parameters.json contient cvsClientId et cvsSecret.
 * Les identifiants changent selon le pays, d'où ce détour.
 */
internal fun credentialsFromApk(json: Json, country: String, file: (String) -> String?): Pair<String, String> {
    val cc = country.uppercase()
    val cultures = file("res/raw/cultures.json")
        ?: error("Format de l'appli inattendu (cultures.json absent)")
    val culture = json.decodeFromString<Map<String, Culture>>(cultures)[cc]?.languages?.firstOrNull()
        ?: error("Pays $cc inconnu de l'appli")
    val (lang, region) = culture.split("_").takeIf { it.size == 2 } ?: error("Langue inattendue : $culture")
    val params = file("res/raw-$lang-r$region/parameters.json")
        ?: error("Paramètres $culture absents (langue de l'appli non installée ?)")
    val p = json.decodeFromString<Parameters>(params)
    val id = p.cvsClientId?.takeIf { it.isNotBlank() } ?: error("cvsClientId absent")
    val secret = p.cvsSecret?.takeIf { it.isNotBlank() } ?: error("cvsSecret absent")
    return id to secret
}
