package com.lilyan.geotpeu.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.util.Log
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

private const val TAG = "Geotpeu"

/**
 * Photo officielle du véhicule (URL fournie par `/user/vehicles`), téléchargée une fois,
 * détourée (fond uni → transparent) et recadrée, pour que la voiture se pose sur le fond de l'appli.
 */
class VehiclePictureStore(context: Context, private val http: OkHttpClient) {

    val file = File(context.filesDir, "vehicle.png")

    /** Best effort : un échec laisse simplement la silhouette de repli. */
    suspend fun ensure(url: String?): Boolean = withContext(Dispatchers.IO) {
        if (file.exists()) return@withContext true
        if (url.isNullOrBlank()) return@withContext false
        runCatching {
            val host = url.toHttpUrlOrNull()?.host
            val bytes = http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) {
                    Log.w(TAG, "photo : HTTP ${r.code} depuis $host")
                    return@runCatching false
                }
                r.body?.bytes() ?: return@runCatching false
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            if (decoded == null) {
                Log.w(TAG, "photo : format illisible depuis $host (${bytes.size} octets)")
                return@runCatching false
            }
            val w = decoded.width
            val h = decoded.height
            val px = IntArray(w * h).also { decoded.getPixels(it, 0, w, 0, 0, w, h) }
            removeUniformBackground(px, w, h)
            val (l, t, r, b) = opaqueBounds(px, w, h) ?: return@runCatching false
            val out = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
                .let { Bitmap.createBitmap(it, l, t, r - l + 1, b - t + 1) }
            val tmp = File(file.parentFile, "vehicle.tmp")
            tmp.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
            tmp.renameTo(file)
        }.onFailure { Log.w(TAG, "photo : ${it.javaClass.simpleName}") }.getOrDefault(false)
    }

    fun clear() {
        file.delete()
    }
}

/**
 * Les rendus visuel3d (`V3DImage.ashx?...&view=NNN`) : 001 à 009 sont des vues extérieures,
 * 010 et au-delà l'habitacle. On garde l'extérieur, trois-quarts avant d'abord (le plus « configurateur »),
 * puis face, profil, arrière. Une URL sans paramètre view garde sa place, après les vues connues.
 */
internal fun exteriorViewsFirst(urls: List<String>): List<String> {
    val preference = listOf("006", "007", "008", "009", "002", "001", "003", "004", "005")
    fun view(url: String) = Regex("[?&]view=([0-9]+)").find(url)?.groupValues?.get(1)
    return urls
        .filter { url -> view(url)?.let { it.toIntOrNull()?.let { n -> n < 10 } ?: true } ?: true }
        .sortedBy { url -> view(url)?.let { preference.indexOf(it).takeIf { i -> i >= 0 } } ?: preference.size }
}

/**
 * Rend transparent le fond uni d'une photo studio, par remplissage depuis les bords :
 * une carrosserie blanche au centre n'est pas touchée car elle n'est pas reliée au bord.
 * Ne fait rien si l'image est déjà détourée ou si les coins ne sont pas d'une même couleur.
 */
internal fun removeUniformBackground(px: IntArray, w: Int, h: Int, tolerance: Int = 26): Boolean {
    val corners = intArrayOf(px[0], px[w - 1], px[(h - 1) * w], px[h * w - 1])
    if (corners.all { alpha(it) < 16 }) return false
    val ref = corners[0]
    if (corners.any { dist(it, ref) > tolerance }) return false

    val removed = BooleanArray(w * h)
    val queue = IntArray(w * h)
    var head = 0
    var tail = 0
    fun push(i: Int) {
        if (!removed[i] && dist(px[i], ref) <= tolerance) {
            removed[i] = true
            queue[tail++] = i
        }
    }
    for (x in 0 until w) { push(x); push((h - 1) * w + x) }
    for (y in 0 until h) { push(y * w); push(y * w + w - 1) }
    while (head < tail) {
        val i = queue[head++]
        val x = i % w
        val y = i / w
        if (x > 0) push(i - 1)
        if (x < w - 1) push(i + 1)
        if (y > 0) push(i - w)
        if (y < h - 1) push(i + w)
    }
    for (i in px.indices) {
        if (removed[i]) {
            px[i] = 0
        } else {
            // Bord adouci : un pixel proche du fond devient partiellement transparent.
            val d = dist(px[i], ref)
            if (d < tolerance * 2 && touchesRemoved(removed, i, w, h)) {
                val a = (255 * (d - tolerance).coerceAtLeast(0) / tolerance).coerceIn(64, 255)
                px[i] = (a shl 24) or (px[i] and 0xFFFFFF)
            }
        }
    }
    return true
}

/** Rectangle (gauche, haut, droite, bas) des pixels visibles, ou null si l'image est vide. */
internal fun opaqueBounds(px: IntArray, w: Int, h: Int): IntArray? {
    var l = w; var t = h; var r = -1; var b = -1
    for (y in 0 until h) for (x in 0 until w) {
        if (alpha(px[y * w + x]) > 16) {
            if (x < l) l = x
            if (x > r) r = x
            if (y < t) t = y
            if (y > b) b = y
        }
    }
    return if (r < 0) null else intArrayOf(l, t, r, b)
}

private fun touchesRemoved(removed: BooleanArray, i: Int, w: Int, h: Int): Boolean {
    val x = i % w
    val y = i / w
    return (x > 0 && removed[i - 1]) || (x < w - 1 && removed[i + 1]) ||
        (y > 0 && removed[i - w]) || (y < h - 1 && removed[i + w])
}

private fun alpha(c: Int) = c ushr 24

private fun dist(a: Int, b: Int): Int {
    val dr = ((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)
    val dg = ((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)
    val db = (a and 0xFF) - (b and 0xFF)
    return maxOf(kotlin.math.abs(dr), kotlin.math.abs(dg), kotlin.math.abs(db))
}
