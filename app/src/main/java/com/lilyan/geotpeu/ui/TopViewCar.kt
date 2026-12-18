package com.lilyan.geotpeu.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.lilyan.geotpeu.domain.ChargingStatus
import com.lilyan.geotpeu.domain.ClimateState
import com.lilyan.geotpeu.domain.LockState
import com.lilyan.geotpeu.domain.VehicleCommand
import com.lilyan.geotpeu.domain.VehicleSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import kotlin.math.PI
import kotlin.math.sin

/**
 * La voiture vue de dessus (avant en haut), dessin original, animée selon l'état : verrous, ouvrants,
 * clim, charge ; phares et klaxon juste après une commande réussie. La commande en cours pulse.
 */
@Composable
fun TopViewCar(
    snapshot: VehicleSnapshot?,
    picturePath: String?,
    pending: VehicleCommand?,
    lastDone: Pair<VehicleCommand, Instant>?,
    modifier: Modifier = Modifier,
    /** false : image fixe (réglage « Supprimer les animations » d'Android, captures de test). */
    animated: Boolean = !rememberReduceMotion(),
) {
    val c = MaterialTheme.colorScheme
    val paint = rememberCarColor(picturePath) ?: c.secondary
    val dark = c.surface.luminance() < 0.5f

    val locked = snapshot?.lock == LockState.Locked
    val climateOn = snapshot?.climate == ClimateState.On
    val status = snapshot?.charge?.status
    val charging = status is ChargingStatus.Charging
    val plugged = charging || status == ChargingStatus.Plugged || status == ChargingStatus.Finished
    val open = snapshot?.openings.orEmpty().filter { it.open }.map { it.name }
    val warm = (snapshot?.outsideTempC ?: 20.0) < 15.0

    // États continus : transitions douces quand l'état change (commande réussie, nouveau relevé).
    val mirrorFold by animateFloatAsState(if (locked) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 120f), label = "mirrors")
    val lockShut by animateFloatAsState(if (locked) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = 300f), label = "lock")
    val climate by animateFloatAsState(if (climateOn) 1f else 0f, tween(800), label = "climate")
    val cable by animateFloatAsState(if (plugged) 1f else 0f, tween(700, easing = FastOutSlowInEasing), label = "cable")
    fun door(name: String) = if (name in open) 1f else 0f
    val dFL by animateFloatAsState(door("Conducteur"), tween(600), label = "dfl")
    val dFR by animateFloatAsState(door("Passager"), tween(600), label = "dfr")
    val dRL by animateFloatAsState(door("Arrière gauche"), tween(600), label = "drl")
    val dRR by animateFloatAsState(door("Arrière droite"), tween(600), label = "drr")
    val trunk by animateFloatAsState(door("Coffre"), tween(700), label = "trunk")

    // Boucles : flux d'air, énergie dans le câble, pulsation de la commande en cours. Figées si animations coupées.
    val flow: Float
    val pulse: Float
    if (animated) {
        val loop = rememberInfiniteTransition(label = "loop")
        flow = loop.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "flow").value
        pulse = loop.animateFloat(0.25f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse").value
    } else {
        flow = 0.35f
        pulse = 1f
    }

    // Effets ponctuels après réussite : phares (2 éclats) et klaxon (ondes).
    val lights = remember { Animatable(0f) }
    val horn = remember { Animatable(0f) }
    LaunchedEffect(lastDone) {
        val (cmd, at) = lastDone ?: return@LaunchedEffect
        if (Duration.between(at, Instant.now()) > Duration.ofSeconds(8)) return@LaunchedEffect
        when (cmd) {
            VehicleCommand.Lights -> repeat(2) {
                lights.animateTo(1f, tween(180)); lights.animateTo(0f, tween(320))
            }
            VehicleCommand.Horn -> repeat(2) { horn.snapTo(0f); horn.animateTo(1f, tween(900, easing = LinearEasing)) }
            VehicleCommand.Lock, VehicleCommand.Unlock -> launch { lights.animateTo(0.7f, tween(150)); lights.animateTo(0f, tween(400)) }
            else -> Unit
        }
        horn.snapTo(0f)
    }

    val glow = c.primary
    val describe = listOfNotNull(
        "Vue de dessus de la voiture",
        if (locked) "verrouillée" else if (snapshot?.lock == LockState.Unlocked) "déverrouillée" else null,
        if (climateOn) "climatisation en marche" else null,
        if (charging) "en charge" else if (plugged) "branchée" else null,
        open.takeIf { it.isNotEmpty() }?.joinToString(prefix = "ouvert : "),
    ).joinToString(", ")

    Canvas(modifier.semantics { contentDescription = describe }) {
        val s = minOf(size.width / W, size.height / H)
        translate((size.width - W * s) / 2, (size.height - H * s) / 2) {
            scale(s, pivot = Offset.Zero) {
                // Faisceaux des phares (sous la carrosserie).
                if (lights.value > 0f) drawBeams(lights.value)
                if (horn.value > 0f) ripples(horn.value, c.onSurface)
                shadow(c.scrim)
                wheels(if (dark) Color(0xFF0B0C0E) else Color(0xFF1C1D20))
                drawCable(cable, charging, flow, glow, c.onSurfaceVariant, pending.isCharge(), pulse)
                body(paint, trunk, dFL, dFR, dRL, dRR)
                glass(paint, dark)
                mirrors(paint, mirrorFold)
                climateFlow(climate, flow, warm)
                drawHeadlights(lights.value)
                // Verrouillage inconnu (certaines voitures ne le remontent pas) : pas de cadenas plutôt qu'un faux.
                if (snapshot?.lock != LockState.Unknown && snapshot != null || pending.isLock()) {
                    padlock(lockShut, c.inverseSurface, c.inverseOnSurface, if (pending.isLock()) pulse else 0f, glow)
                }
                if (pending.isClimate()) drawRoundRect(glow.copy(alpha = 0.25f * pulse), Offset(52f, 150f), Size(96f, 150f), CornerRadius(30f))
            }
        }
    }
}

private const val W = 200f
private const val H = 420f

private fun VehicleCommand?.isLock() = this is VehicleCommand.Lock || this is VehicleCommand.Unlock
private fun VehicleCommand?.isClimate() = this is VehicleCommand.StartClimate || this is VehicleCommand.StopClimate
private fun VehicleCommand?.isCharge() = this is VehicleCommand.StartCharge || this is VehicleCommand.StopCharge || this is VehicleCommand.ScheduleCharge

/** Silhouette de citadine vue de dessus : 160 de large, 360 de long, avant arrondi, arrière plus droit. */
private fun bodyPath(): Path = Path().apply {
    moveTo(100f, 30f)
    cubicTo(150f, 30f, 178f, 44f, 180f, 90f)
    lineTo(182f, 330f)
    cubicTo(182f, 372f, 160f, 390f, 100f, 390f)
    cubicTo(40f, 390f, 18f, 372f, 18f, 330f)
    lineTo(20f, 90f)
    cubicTo(22f, 44f, 50f, 30f, 100f, 30f)
    close()
}

private fun DrawScope.shadow(scrim: Color) {
    drawRoundRect(
        Brush.radialGradient(listOf(scrim.copy(alpha = 0.22f), Color.Transparent), center = Offset(100f, 212f), radius = 210f),
        topLeft = Offset(0f, 14f), size = Size(200f, 400f), cornerRadius = CornerRadius(90f),
    )
}

private fun DrawScope.wheels(tire: Color) {
    listOf(Offset(10f, 88f), Offset(170f, 88f), Offset(10f, 300f), Offset(170f, 300f)).forEach {
        drawRoundRect(tire, it, Size(20f, 50f), CornerRadius(8f))
    }
}

private fun DrawScope.body(paint: Color, trunk: Float, dFL: Float, dFR: Float, dRL: Float, dRR: Float) {
    val highlight = lerp(paint, Color.White, 0.25f)
    val low = lerp(paint, Color.Black, 0.25f)
    drawPath(bodyPath(), Brush.horizontalGradient(listOf(low, paint, highlight, paint, low), startX = 18f, endX = 182f))
    // Hayon : glisse vers l'arrière quand il est ouvert.
    if (trunk > 0f) {
        drawRoundRect(lerp(paint, Color.Black, 0.15f), Offset(34f, 352f + 34f * trunk), Size(132f, 40f), CornerRadius(16f))
    }
    // Portes : pivotent vers l'extérieur autour de leur charnière avant.
    door(paint, hinge = Offset(20f, 150f), length = 80f, left = true, open = dFL)
    door(paint, hinge = Offset(180f, 150f), length = 80f, left = false, open = dFR)
    door(paint, hinge = Offset(20f, 236f), length = 70f, left = true, open = dRL)
    door(paint, hinge = Offset(180f, 236f), length = 70f, left = false, open = dRR)
}

private fun DrawScope.door(paint: Color, hinge: Offset, length: Float, left: Boolean, open: Float) {
    if (open <= 0f) {
        drawLine(lerp(paint, Color.Black, 0.35f), hinge.copy(y = hinge.y + length), hinge.copy(y = hinge.y + length), 1f)
        drawLine(lerp(paint, Color.Black, 0.35f), Offset(hinge.x + (if (left) 2f else -2f), hinge.y), Offset(hinge.x + (if (left) 2f else -2f), hinge.y + length), 1.5f)
        return
    }
    rotate(degrees = (if (left) 1f else -1f) * 38f * open, pivot = hinge) {
        drawRoundRect(lerp(paint, Color.White, 0.1f), Offset(hinge.x - if (left) 6f else 0f, hinge.y), Size(6f, length), CornerRadius(3f))
    }
}

private fun DrawScope.glass(paint: Color, dark: Boolean) {
    val glass = if (dark) Color(0xFF0E1013) else Color(0xFF1E2228)
    val sheen = Brush.verticalGradient(listOf(lerp(glass, Color.White, 0.22f), glass))
    // Pare-brise, toit, lunette.
    drawPath(Path().apply {
        moveTo(46f, 128f); cubicTo(70f, 104f, 130f, 104f, 154f, 128f); lineTo(146f, 160f); lineTo(54f, 160f); close()
    }, sheen)
    drawRoundRect(lerp(paint, Color.Black, 0.1f), Offset(52f, 162f), Size(96f, 136f), CornerRadius(18f))
    drawPath(Path().apply {
        moveTo(54f, 302f); lineTo(146f, 302f); lineTo(150f, 330f); cubicTo(120f, 342f, 80f, 342f, 50f, 330f); close()
    }, sheen)
    // Vitres latérales.
    drawRoundRect(glass, Offset(40f, 164f), Size(8f, 128f), CornerRadius(4f))
    drawRoundRect(glass, Offset(152f, 164f), Size(8f, 128f), CornerRadius(4f))
}

private fun DrawScope.mirrors(paint: Color, fold: Float) {
    listOf(Offset(20f, 138f) to 1f, Offset(180f, 138f) to -1f).forEach { (pivot, side) ->
        rotate(degrees = side * 70f * fold, pivot = pivot) {
            drawRoundRect(paint, Offset(pivot.x - if (side > 0) 16f else 0f, pivot.y - 5f), Size(16f, 10f), CornerRadius(5f))
        }
    }
}

private fun DrawScope.drawHeadlights(on: Float) {
    val c = lerp(Color(0xFFDDE6F0), Color(0xFFFFF6C8), on)
    drawRoundRect(c, Offset(34f, 44f), Size(30f, 8f), CornerRadius(4f))
    drawRoundRect(c, Offset(136f, 44f), Size(30f, 8f), CornerRadius(4f))
}

private fun DrawScope.drawBeams(on: Float) {
    listOf(49f, 151f).forEach { x ->
        drawPath(Path().apply { moveTo(x - 10f, 46f); lineTo(x - 40f, -60f); lineTo(x + 40f, -60f); lineTo(x + 10f, 46f); close() },
            Brush.verticalGradient(listOf(Color(0x00FFF2B0), Color(0xFFFFF2B0).copy(alpha = 0.55f * on)), startY = -60f, endY = 46f))
    }
}

private fun DrawScope.ripples(t: Float, ink: Color) {
    repeat(3) { i ->
        val p = ((t + i / 3f) % 1f)
        drawCircle(ink.copy(alpha = 0.35f * (1f - p)), radius = 30f + 120f * p, center = Offset(100f, 40f), style = Stroke(3f))
    }
}

/** Flux d'air : trois ondes qui avancent dans l'habitacle, bleues ou chaudes selon la température extérieure. */
private fun DrawScope.climateFlow(on: Float, t: Float, warm: Boolean) {
    if (on <= 0f) return
    val tint = if (warm) Color(0xFFFF9E5E) else Color(0xFF7FC8FF)
    repeat(3) { i ->
        val path = Path()
        val y0 = 170f + ((t + i / 3f) % 1f) * 120f
        for (k in 0..24) {
            val x = 60f + k * 80f / 24f
            val y = y0 + sin((k / 24f) * 2 * PI + t * 2 * PI).toFloat() * 4f
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val alpha = on * (1f - ((t + i / 3f) % 1f)) * 0.9f
        drawPath(path, tint.copy(alpha = alpha), style = Stroke(3f, cap = StrokeCap.Round))
    }
}

/** Câble de charge à l'arrière gauche (trappe de la e-208) ; l'énergie circule pendant la charge. */
private fun DrawScope.drawCable(plug: Float, charging: Boolean, t: Float, glow: Color, ink: Color, pending: Boolean, pulse: Float) {
    if (plug <= 0f && !pending) return
    val port = Offset(20f, 318f)
    val end = Offset(-60f, 380f)
    val tip = Offset(port.x + (end.x - port.x) * (1f - plug), port.y + (end.y - port.y) * (1f - plug))
    if (plug > 0f) {
        val path = Path().apply { moveTo(end.x, end.y); quadraticTo(-30f, 330f, tip.x, tip.y) }
        drawPath(path, ink, style = Stroke(6f, cap = StrokeCap.Round))
        if (charging) drawPath(path, glow, style = Stroke(3f, cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 14f), phase = -t * 48f)))
    }
    val halo = if (pending) pulse else if (charging) 0.6f + 0.4f * sin(t * 2 * PI).toFloat() else 0.3f
    drawCircle(glow.copy(alpha = 0.35f * halo), radius = 14f, center = port)
    drawCircle(glow, radius = 4f, center = port)
}

/** Cadenas au centre du toit : l'anse descend quand la voiture se verrouille. */
private fun DrawScope.padlock(shut: Float, plate: Color, ink: Color, pendingPulse: Float, glow: Color) {
    val center = Offset(100f, 230f)
    if (pendingPulse > 0f) drawCircle(glow.copy(alpha = 0.3f * pendingPulse), 34f, center)
    drawCircle(plate.copy(alpha = 0.85f), 24f, center)
    val body = Rect(center.x - 10f, center.y - 2f, center.x + 10f, center.y + 12f)
    drawRoundRect(ink, body.topLeft, body.size, CornerRadius(3f))
    val lift = (1f - shut) * 6f
    val shackle = Path().apply {
        moveTo(center.x - 6f, center.y - 2f)
        lineTo(center.x - 6f, center.y - 8f - lift)
        cubicTo(center.x - 6f, center.y - 16f - lift, center.x + 6f, center.y - 16f - lift, center.x + 6f, center.y - 8f - lift)
        lineTo(center.x + 6f, center.y - 2f - (1f - shut) * 10f)
    }
    drawPath(shackle, ink, style = Stroke(2.5f, cap = StrokeCap.Round))
}

/** Réglage système « Supprimer les animations » (échelle de durée des animations à 0). */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/**
 * Couleur de la carrosserie lue sur la photo officielle : moyenne des pixels opaques et saturés
 * (on écarte pneus, vitres et ombre). null sans photo.
 */
@Composable
fun rememberCarColor(picturePath: String?): Color? {
    var color by remember(picturePath) { mutableStateOf<Color?>(null) }
    val context = LocalContext.current
    LaunchedEffect(picturePath, context) {
        val path = picturePath ?: return@LaunchedEffect
        color = withContext(Dispatchers.Default) {
            val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 4 }) ?: return@withContext null
            var r = 0L; var g = 0L; var b = 0L; var n = 0L
            val hsv = FloatArray(3)
            for (y in 0 until bmp.height step 2) for (x in 0 until bmp.width step 2) {
                val p = bmp.getPixel(x, y)
                if ((p ushr 24) < 200) continue
                android.graphics.Color.colorToHSV(p, hsv)
                if (hsv[1] < 0.3f || hsv[2] < 0.25f) continue
                r += (p shr 16) and 0xff; g += (p shr 8) and 0xff; b += p and 0xff; n++
            }
            if (n < 50) null else Color((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
        }
    }
    return color
}
