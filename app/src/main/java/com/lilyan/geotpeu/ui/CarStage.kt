package com.lilyan.geotpeu.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Le studio : la voiture posée sur un sol légèrement plus sombre que le mur, un peu plus large que l'écran,
 * comme sur un configurateur. Photo officielle détourée si on l'a, sinon une silhouette neutre.
 * Occupe la place qu'on lui donne : quand le panneau monte, la voiture rétrécit.
 */
@Composable
fun CarStage(picturePath: String?, name: String?, modifier: Modifier = Modifier, floor: Boolean = true) {
    var bitmap by remember(picturePath) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(picturePath) {
        val path = picturePath ?: return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
    }
    val b = bitmap
    val ratio = b?.let { it.width.toFloat() / it.height } ?: (SILHOUETTE_W / SILHOUETTE_H)
    val description = if (b != null && name != null) "Photo de la $name" else "Silhouette de voiture"
    val floorColor = MaterialTheme.colorScheme.surfaceContainerHighest
    BoxWithConstraints(
        modifier
            .then(
                if (floor) Modifier.background(
                    Brush.verticalGradient(0.55f to Color.Transparent, 1f to floorColor.copy(alpha = 0.7f))
                ) else Modifier
            )
            .semantics { contentDescription = description },
        // Centrée, un peu vers le sol.
        contentAlignment = BiasAlignment(0f, 0.45f),
    ) {
        // La silhouette de profil peut déborder un peu ; une vraie photo (souvent de trois-quarts) reste entière.
        val w = min(maxWidth * (if (b != null) 0.96f else 1.08f), maxHeight * 0.86f * ratio)
        Box(Modifier.requiredSize(w, w / ratio)) {
            FloorShadow(Modifier.fillMaxSize())
            if (b != null) {
                Image(b, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            } else {
                CarSilhouette(Modifier.fillMaxSize())
            }
        }
    }
}

/** Ombre douce au sol, sous les roues. */
@Composable
private fun FloorShadow(modifier: Modifier) {
    val shade = MaterialTheme.colorScheme.scrim
    Canvas(modifier) {
        val w = size.width * 0.9f
        val h = size.height * 0.14f
        val top = size.height - h * 0.7f
        translate(left = (size.width - w) / 2, top = top) {
            scale(scaleX = 1f, scaleY = h / w, pivot = Offset(w / 2, 0f)) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(shade.copy(alpha = 0.26f), Color.Transparent),
                        center = Offset(w / 2, 0f),
                        radius = w / 2,
                    ),
                    radius = w / 2,
                    center = Offset(w / 2, 0f),
                )
            }
        }
    }
}

/**
 * Silhouette de repli : citadine à hayon vue de profil (avant à droite), dessin original et neutre,
 * tracée dans un viewBox 400×150 et teintée par les rôles du thème.
 */
@Composable
private fun CarSilhouette(modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val dark = c.surface.luminance() < 0.5f
    val paint = if (dark) c.outline else c.secondary
    val paintTop = lerp(paint, Color.White, if (dark) 0.18f else 0.22f)
    val paintLow = lerp(paint, Color.Black, if (dark) 0.35f else 0.3f)
    val glass = if (dark) c.surfaceContainerLowest else lerp(c.onSurface, paint, 0.15f)
    val tire = if (dark) c.surfaceContainerLowest else c.onSurface
    val rim = if (dark) c.outlineVariant else c.outline
    val paths = remember { SilhouettePaths() }
    Canvas(modifier) {
        val s = minOf(size.width / SILHOUETTE_W, size.height / SILHOUETTE_H)
        translate(left = (size.width - SILHOUETTE_W * s) / 2, top = (size.height - SILHOUETTE_H * s) / 2) {
            scale(s, pivot = Offset.Zero) {
                drawPath(paths.body, Brush.verticalGradient(listOf(paintTop, paint, paintLow), startY = 26f, endY = 120f))
                drawPath(paths.glass, Brush.verticalGradient(listOf(lerp(glass, Color.White, 0.18f), glass), startY = 30f, endY = 64f))
                drawPath(paths.pillar, paint)
                drawPath(paths.belt, lerp(paint, Color.White, 0.35f), style = Stroke(width = 2.5f))
                drawPath(paths.headlight, lerp(paint, Color.White, 0.75f))
                drawPath(paths.taillight, lerp(paint, Color.White, 0.55f))
                drawPath(paths.tires, tire)
                drawPath(paths.rims, rim)
                drawPath(paths.hubs, tire)
            }
        }
    }
}

private class SilhouettePaths {
    private fun p(d: String): Path = PathParser().parsePathString(d).toPath()

    /** Carrosserie avec passages de roue. */
    val body = p(
        "M28 118 L24 86 C23 72 30 62 44 56 L70 34 C78 28 90 26 104 26 L236 26 C256 26 270 32 284 44 " +
            "L310 66 C342 70 366 78 374 92 C378 100 378 110 374 118 L336 118 A30 30 0 0 0 276 118 " +
            "L126 118 A30 30 0 0 0 66 118 Z"
    )
    val glass = p("M76 58 L96 38 C100 34 106 32 112 32 L232 32 C246 32 258 37 268 46 L286 62 L80 62 Z")
    val pillar = p("M178 32 L188 32 L186 62 L176 62 Z")
    val belt = p("M62 70 L300 70")
    val headlight = p("M346 80 C356 80 366 84 370 90 L352 90 C348 88 346 84 346 80 Z")
    val taillight = p("M26 74 L36 72 L36 84 L26 86 Z")
    val tires = p("M74 116a22 22 0 1 0 44 0a22 22 0 1 0 -44 0z M284 116a22 22 0 1 0 44 0a22 22 0 1 0 -44 0z")
    val rims = p("M83 116a13 13 0 1 0 26 0a13 13 0 1 0 -26 0z M293 116a13 13 0 1 0 26 0a13 13 0 1 0 -26 0z")
    val hubs = p("M92 116a4 4 0 1 0 8 0a4 4 0 1 0 -8 0z M302 116a4 4 0 1 0 8 0a4 4 0 1 0 -8 0z")
}

private const val SILHOUETTE_W = 400f
private const val SILHOUETTE_H = 150f
