package com.lilyan.geotpeu.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandAppCredentialsTest {
    private val json = Json { ignoreUnknownKeys = true }

    // Même forme que dans l'APK MyPeugeot (valeurs factices).
    private val files = mapOf(
        "res/raw/cultures.json" to """{"FR":{"languages":["fr_FR"],"siteCode":"AP_FR_ESP"},"BE":{"languages":["fr_BE","nl_BE"]}}""",
        "res/raw-fr-rFR/parameters.json" to """{"cvsClientId":"id-fr","cvsSecret":"secret-fr","other":1}""",
    )

    @Test
    fun `lit les identifiants du pays`() {
        assertEquals("id-fr" to "secret-fr", credentialsFromApk(json, "fr", files::get))
    }

    @Test
    fun `pays sans fichier de paramètres donne une erreur claire`() {
        val e = assertThrows(IllegalStateException::class.java) { credentialsFromApk(json, "be", files::get) }
        assertTrue("fr_BE" in e.message.orEmpty())
    }

    @Test
    fun `pays inconnu donne une erreur claire`() {
        assertThrows(IllegalStateException::class.java) { credentialsFromApk(json, "zz", files::get) }
    }
}
