package com.lilyan.geotpeu.widget

import android.content.Context
import androidx.glance.layout.width
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.ContentScale
import androidx.glance.ImageProvider
import androidx.glance.Image
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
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
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.lilyan.geotpeu.data.AppGraph
import com.lilyan.geotpeu.domain.ChargingStatus
import com.lilyan.geotpeu.domain.VehicleSnapshot
import com.lilyan.geotpeu.ui.Format
import com.lilyan.geotpeu.ui.MainActivity
import kotlinx.coroutines.flow.first

/** Widget secondaire : l'essentiel d'un coup d'œil, un tap ouvre l'appli. */
class ChargeWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val graph = AppGraph.get(context)
        val snapshot = graph.repository.lastKnown.first()
        val vehicle = graph.repository.vehicle.first()
        val picture = vehicle?.picturePath?.let { BitmapFactory.decodeFile(it) }
        provideContent {
            GlanceTheme { Content(snapshot, vehicle?.name, picture) }
        }
    }

    @Composable
    private fun Content(s: VehicleSnapshot?, name: String?, picture: Bitmap?) {
        val wide = LocalSize.current.width >= WIDE.width
        val muted = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.onSurfaceVariant)
        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(24.dp)
                .padding(horizontal = 16.dp, vertical = if (wide) 12.dp else 8.dp)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            if (wide && picture != null) {
                Image(
                    ImageProvider(picture),
                    contentDescription = name?.let { "Photo de la $it" },
                    contentScale = ContentScale.Fit,
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                )
                Spacer(GlanceModifier.width(12.dp))
            }
            Column(modifier = GlanceModifier.defaultWeight()) {
                if (s == null) {
                    Text(name ?: "Geotpeu", style = muted)
                    Text("Ouvre l'appli pour te connecter",
                        style = TextStyle(fontSize = 15.sp, color = GlanceTheme.colors.onSurface))
                    return@Column
                }
                val charge = s.charge
                Row(verticalAlignment = Alignment.Vertical.Bottom) {
                    Text(
                        "${charge.soc.value}",
                        style = TextStyle(fontSize = if (wide) 40.sp else 32.sp, fontWeight = FontWeight.Normal, color = GlanceTheme.colors.onSurface),
                    )
                    Text(" %", style = TextStyle(fontSize = 18.sp, color = GlanceTheme.colors.onSurfaceVariant))
                }
                Text(Format.km(charge.autonomy.km), style = TextStyle(fontSize = 14.sp, color = GlanceTheme.colors.onSurface))
                Spacer(GlanceModifier.height(if (wide) 6.dp else 4.dp))
                LinearProgressIndicator(
                    progress = charge.soc.value / 100f,
                    modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                    color = GlanceTheme.colors.primary,
                    backgroundColor = GlanceTheme.colors.surfaceVariant,
                )
                Spacer(GlanceModifier.height(if (wide) 6.dp else 4.dp))
                // Au petit format, l'état cède la place : l'heure du relevé doit toujours tenir.
                if (wide) Text(
                    Format.status(charge), maxLines = 1,
                    style = TextStyle(
                        fontSize = 13.sp,
                        color = if (charge.status is ChargingStatus.Charging) GlanceTheme.colors.primary
                        else GlanceTheme.colors.onSurface,
                    ),
                )
                // Heure absolue : le widget n'est redessiné qu'au refresh, un « il y a 2 min » mentirait.
                Text("relevé ${Format.stamp(charge.readAt)}", maxLines = 1, style = muted)
            }
        }
    }

    companion object {
        val SMALL = DpSize(110.dp, 110.dp)
        val WIDE = DpSize(250.dp, 110.dp)
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        RefreshWorker.runNow(context)
    }
}

class ChargeWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ChargeWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.schedule(context)
    }
}
