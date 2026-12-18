package com.lilyan.geotpeu.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VehiclePictureStoreTest {
    private val white = 0xFFFFFFFF.toInt()
    private val blue = 0xFF2F5E9E.toInt()

    /** Fond blanc 10×6, « voiture » bleue de 4×2 en (3,2), avec une vitre blanche fermée au centre. */
    private fun studio(): IntArray = IntArray(60) { white }.also { px ->
        for (y in 2..3) for (x in 3..6) px[y * 10 + x] = blue
    }

    @Test
    fun `le fond relie au bord devient transparent, la voiture reste`() {
        val px = studio()
        assertTrue(removeUniformBackground(px, 10, 6))
        assertEquals(0, px[0])
        assertEquals(blue, px[2 * 10 + 4])
        assertArrayEquals(intArrayOf(3, 2, 6, 3), opaqueBounds(px, 10, 6))
    }

    @Test
    fun `un blanc entoure par la carrosserie n'est pas efface`() {
        val px = IntArray(49) { white }
        for (y in 1..5) for (x in 1..5) px[y * 7 + x] = blue
        px[3 * 7 + 3] = white // vitre blanche au centre, non reliée au bord
        removeUniformBackground(px, 7, 7)
        assertEquals(white, px[3 * 7 + 3])
    }

    @Test
    fun `vues exterieures seulement, trois-quarts avant d'abord`() {
        val base = "https://visuel3d-secure.peugeot.com/V3DImage.ashx?client=x&back=0&format=png&view="
        val urls = (1..12).map { base + "%03d".format(it) }
        val ordered = exteriorViewsFirst(urls).map { it.substringAfterLast("view=") }
        assertEquals(listOf("006", "007", "008", "009", "002", "001", "003", "004", "005"), ordered)
        // Sans paramètre view : l'URL est gardée telle quelle.
        assertEquals(listOf("https://x/a.png"), exteriorViewsFirst(listOf("https://x/a.png")))
    }

    @Test
    fun `image deja detouree ou coins heterogenes - rien ne change`() {
        val transparent = IntArray(60).also { it[25] = blue }
        assertFalse(removeUniformBackground(transparent, 10, 6))
        val mixed = studio().also { it[59] = blue }
        assertFalse(removeUniformBackground(mixed, 10, 6))
    }
}
