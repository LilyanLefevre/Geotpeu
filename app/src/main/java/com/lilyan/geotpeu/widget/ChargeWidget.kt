package com.lilyan.geotpeu.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import com.lilyan.geotpeu.domain.LockState
import com.lilyan.geotpeu.domain.ClimateState
import com.lilyan.geotpeu.R
import androidx.glance.appwidget.components.CircleIconButton
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.lilyan.geotpeu.data.AppGraph
import com.lilyan.geotpeu.domain.ChargingStatus
import com.lilyan.geotpeu.domain.VehicleSnapshot
import com.lilyan.geotpeu.ui.Format
import com.lilyan.geotpeu.ui.MainActivity
import kotlinx.coroutines.flow.first

/**
 * Widget d'écran d'accueil, dans le même monde que l'appli : la voiture et sa charge.
 * Quatre mises en page selon la place : bandeau, carré, barre, grand.
 * L'heure du relevé est absolue : le widget n'est redessiné qu'au refresh, un « il y a 2 min » mentirait.
 */
class ChargeWidget : GlanceAppWidget() {

    // En mode responsive, LocalSize vaut le point de rupture retenu, pas la taille réelle.
    override val sizeMode = SizeMode.Responsive(setOf(STRIP, STRIP_TALL, SQUARE, BAR, LARGE, COMMANDS))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val graph = AppGraph.get(context)
        val snapshot = graph.repository.lastKnown.first()
        val vehicle = graph.repository.vehicle.first()
        val picture = vehicle?.picturePath?.let { decodeSmall(it) }
        val session = graph.store.current()
        val remote = Remote(ready = session.remote?.otp != null, last = session.lastCommand)
        provideContent {
            GlanceTheme { Content(snapshot, vehicle?.name, picture, remote) }
        }
    }

    /** Ce que le widget sait des commandes : activées ou non, et la dernière commande. */
    private data class Remote(val ready: Boolean, val last: String?)

    @Composable
    private fun Content(s: VehicleSnapshot?, name: String?, picture: Bitmap?, remote: Remote) {
        val size = LocalSize.current
        val wide = size.width >= BAR.width
        val tall = size.height >= SQUARE.height
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(24.dp)
                .padding(horizontal = 14.dp, vertical = if (tall) 12.dp else 6.dp)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            if (s == null) {
                Text(name ?: "Geotpeu", style = muted())
                Text("Ouvre l'appli pour te connecter", style = TextStyle(fontSize = 14.sp, color = GlanceTheme.colors.onSurface))
                return@Column
            }
            when {
                wide && size.height >= COMMANDS.height -> WithCommands(s, name, picture, remote)
                wide && tall -> Large(s, name, picture)
                wide -> Bar(s, name, picture)
                tall -> Square(s, name, picture)
                else -> if (picture != null) PhotoStrip(s, name, picture) else Strip(s)
            }
        }
    }

    /**
     * 2×1 avec photo : la voiture (fond transparent) calée à droite, le texte à gauche par-dessus.
     * Le rendu trois-quarts avant laisse l'avant à droite : le texte ne chevauche que l'arrière, plus calme.
     */
    @Composable
    private fun PhotoStrip(s: VehicleSnapshot, name: String?, picture: Bitmap) {
        Box(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.Horizontal.End,
                verticalAlignment = Alignment.Vertical.CenterVertically) {
                Image(
                    ImageProvider(picture),
                    contentDescription = name?.let { "Photo de la $it" },
                    contentScale = ContentScale.Fit,
                    modifier = GlanceModifier.width(112.dp).fillMaxHeight(),
                )
            }
            Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                Percent(s, 26)
                Text(Format.km(s.charge.autonomy.km), style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onSurface))
                Text("relevé ${Format.stamp(s.charge.readAt)}", maxLines = 1, style = muted())
            }
        }
    }

    /** 2×1 sans photo : la charge en une ligne, la jauge si la hauteur le permet, l'heure du relevé dessous. */
    @Composable
    private fun Strip(s: VehicleSnapshot) {
        Row(verticalAlignment = Alignment.Vertical.Bottom) {
            Percent(s, 26)
            Text("  ${Format.km(s.charge.autonomy.km)}", style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onSurface))
        }
        if (LocalSize.current.height >= STRIP_TALL.height) {
            Spacer(GlanceModifier.height(4.dp))
            ChargeTrack(s)
            Spacer(GlanceModifier.height(4.dp))
        }
        Text("relevé ${Format.stamp(s.charge.readAt)}", maxLines = 1, style = muted())
    }

    @Composable
    private fun ChargeTrack(s: VehicleSnapshot) {
        LinearProgressIndicator(
            progress = s.charge.soc.value / 100f,
            modifier = GlanceModifier.fillMaxWidth().height(6.dp),
            color = GlanceTheme.colors.primary,
            backgroundColor = GlanceTheme.colors.surfaceVariant,
        )
    }

    /** 2×2 : la voiture en haut, la charge dessous. */
    @Composable
    private fun ColumnScope.Square(s: VehicleSnapshot, name: String?, picture: Bitmap?) {
        Car(picture, name, GlanceModifier.fillMaxWidth().defaultWeight())
        Row(verticalAlignment = Alignment.Vertical.Bottom) {
            Percent(s, 28)
            Text("  ${Format.km(s.charge.autonomy.km)}", style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onSurface))
        }
        Text("relevé ${Format.stamp(s.charge.readAt)}", maxLines = 1, style = muted())
    }

    /** 4×1 : la voiture à gauche, la charge et l'état à droite. */
    @Composable
    private fun Bar(s: VehicleSnapshot, name: String?, picture: Bitmap?) {
        Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.Vertical.CenterVertically) {
            Car(picture, name, GlanceModifier.width(96.dp).fillMaxHeight())
            Spacer(GlanceModifier.width(10.dp))
            Column(GlanceModifier.defaultWeight()) {
                Row(verticalAlignment = Alignment.Vertical.Bottom) {
                    Percent(s, 26)
                    Text("  ${Format.km(s.charge.autonomy.km)}", style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onSurface))
                }
                Text(statusLine(s), maxLines = 1, style = status(s))
            }
        }
    }

    /** 4×2 et plus : la voiture en grand, tout l'essentiel à côté. */
    @Composable
    private fun Large(s: VehicleSnapshot, name: String?, picture: Bitmap?) {
        Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.Vertical.CenterVertically) {
            Car(picture, name, GlanceModifier.defaultWeight().fillMaxHeight())
            Spacer(GlanceModifier.width(12.dp))
            Column(GlanceModifier.defaultWeight()) {
                Percent(s, 40)
                Text(Format.km(s.charge.autonomy.km), style = TextStyle(fontSize = 14.sp, color = GlanceTheme.colors.onSurface))
                Spacer(GlanceModifier.height(6.dp))
                ChargeTrack(s)
                Spacer(GlanceModifier.height(6.dp))
                Text(Format.status(s.charge), maxLines = 1, style = status(s))
                Text("relevé ${Format.stamp(s.charge.readAt)}", maxLines = 1, style = muted())
            }
        }
    }

    /**
     * 4×2 (assez haut) : la voiture et l'essentiel, puis les boutons essentiels.
     * Clim et charge basculent selon l'état ; verrouiller seulement : jamais de déverrouillage depuis l'accueil.
     */
    @Composable
    private fun ColumnScope.WithCommands(s: VehicleSnapshot, name: String?, picture: Bitmap?, remote: Remote) {
        Row(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.Vertical.CenterVertically) {
            Car(picture, name, GlanceModifier.defaultWeight().fillMaxHeight())
            Spacer(GlanceModifier.width(12.dp))
            Column(GlanceModifier.defaultWeight()) {
                Percent(s, 34)
                Text(Format.km(s.charge.autonomy.km), style = TextStyle(fontSize = 14.sp, color = GlanceTheme.colors.onSurface))
                Text(Format.status(s.charge), maxLines = 1, style = status(s))
                Text(remote.last ?: "relevé ${Format.stamp(s.charge.readAt)}", maxLines = 1, style = muted())
            }
        }
        Spacer(GlanceModifier.height(8.dp))
        if (!remote.ready) {
            Text(
                "Commandes : à activer dans l'appli",
                style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.primary),
                modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>(actionParametersOf(OPEN_CONTROLS to true))),
            )
            return
        }
        val climateOn = s.climate == ClimateState.On
        val charging = s.charge.status is ChargingStatus.Charging
        Row(GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.Horizontal.CenterHorizontally) {
            CommandButton(R.drawable.ic_cmd_climate, if (climateOn) "Arrêter la clim" else "Démarrer la clim",
                if (climateOn) "StopClimate" else "StartClimate", active = climateOn)
            Spacer(GlanceModifier.width(16.dp))
            CommandButton(R.drawable.ic_cmd_charge, if (charging) "Arrêter la charge" else "Démarrer la charge",
                if (charging) "StopCharge" else "StartCharge", active = charging)
            Spacer(GlanceModifier.width(16.dp))
            CommandButton(R.drawable.ic_cmd_lock, "Verrouiller", "Lock", active = s.lock == LockState.Locked)
        }
    }

    @Composable
    private fun CommandButton(icon: Int, label: String, command: String, active: Boolean) {
        CircleIconButton(
            imageProvider = ImageProvider(icon),
            contentDescription = label,
            onClick = actionRunCallback<WidgetCommandAction>(actionParametersOf(WidgetCommandAction.COMMAND to command)),
            backgroundColor = if (active) GlanceTheme.colors.primary else GlanceTheme.colors.secondaryContainer,
            contentColor = if (active) GlanceTheme.colors.onPrimary else GlanceTheme.colors.onSecondaryContainer,
        )
    }

    @Composable
    private fun Percent(s: VehicleSnapshot, sizeSp: Int) {
        Row(verticalAlignment = Alignment.Vertical.Bottom) {
            Text(
                "${s.charge.soc.value}",
                style = TextStyle(fontSize = sizeSp.sp, fontWeight = FontWeight.Normal, color = GlanceTheme.colors.onSurface),
            )
            Text(" %", style = TextStyle(fontSize = (sizeSp * 0.45f).sp, color = GlanceTheme.colors.onSurfaceVariant))
        }
    }

    /** La photo officielle si on l'a ; sinon rien (le widget reste lisible sans). */
    @Composable
    private fun Car(picture: Bitmap?, name: String?, modifier: GlanceModifier) {
        if (picture == null) return
        Image(
            ImageProvider(picture),
            contentDescription = name?.let { "Photo de la $it" },
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    }

    private fun statusLine(s: VehicleSnapshot) = "${Format.status(s.charge, short = true)} · ${Format.stamp(s.charge.readAt)}"

    @Composable
    private fun status(s: VehicleSnapshot) = TextStyle(
        fontSize = 13.sp,
        color = if (s.charge.status is ChargingStatus.Charging) GlanceTheme.colors.primary else GlanceTheme.colors.onSurface,
    )

    @Composable
    private fun muted() = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.onSurfaceVariant)

    /** RemoteViews limite la taille des bitmaps : 400 px de large suffisent pour un widget. */
    private fun decodeSmall(path: String): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 400) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    companion object {
        val STRIP = DpSize(110.dp, 48.dp)
        val STRIP_TALL = DpSize(110.dp, 72.dp)
        val SQUARE = DpSize(110.dp, 110.dp)
        val BAR = DpSize(250.dp, 48.dp)
        val LARGE = DpSize(250.dp, 110.dp)
        /** 4×2 assez haut pour une rangée de boutons. */
        val COMMANDS = DpSize(250.dp, 140.dp)
        val OPEN_CONTROLS = ActionParameters.Key<Boolean>(MainActivity.EXTRA_CONTROLS)
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        RefreshWorker.runNow(context)
    }
}

/** Entrée « Charge » du sélecteur de widgets : compacte, 2×1 par défaut. */
class ChargeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ChargeWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.schedule(context)
    }
}

/** Entrée « Voiture » du sélecteur : la photo et l'essentiel, 4×2 par défaut. Même widget, autre taille. */
class CarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ChargeWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.schedule(context)
    }
}
