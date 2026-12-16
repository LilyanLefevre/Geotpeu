package com.lilyan.geotpeu.widget

import android.content.Context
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
import com.lilyan.geotpeu.domain.ClimateState
import com.lilyan.geotpeu.domain.VehicleSnapshot
import com.lilyan.geotpeu.ui.Format
import com.lilyan.geotpeu.ui.MainActivity
import kotlinx.coroutines.flow.first

/** Widget secondaire : l'essentiel d'un coup d'œil, un tap ouvre l'appli. */
class ChargeWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = AppGraph.get(context).repository.lastKnown.first()
        provideContent {
            GlanceTheme { Content(snapshot) }
        }
    }

    @Composable
    private fun Content(s: VehicleSnapshot?) {
        val wide = LocalSize.current.width >= WIDE.width
        val muted = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onSurfaceVariant)
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(16.dp)
                .padding(16.dp)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            if (s == null) {
                Text("e-208", style = muted)
                Text("Ouvre l'appli pour te connecter",
                    style = TextStyle(fontSize = 15.sp, color = GlanceTheme.colors.onSurface))
                return@Column
            }
            val charge = s.charge
            Row(verticalAlignment = Alignment.Vertical.Bottom) {
                Text(
                    "${charge.soc.value} %",
                    style = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, color = GlanceTheme.colors.onSurface),
                )
                Text("  ${Format.km(charge.autonomy.km)}", style = TextStyle(fontSize = 15.sp, color = GlanceTheme.colors.onSurfaceVariant))
            }
            Spacer(GlanceModifier.height(8.dp))
            LinearProgressIndicator(
                progress = charge.soc.value / 100f,
                modifier = GlanceModifier.fillMaxWidth().height(8.dp),
                color = if (charge.status is ChargingStatus.Charging) GlanceTheme.colors.tertiary
                else GlanceTheme.colors.primary,
                backgroundColor = GlanceTheme.colors.surfaceVariant,
            )
            Spacer(GlanceModifier.height(8.dp))
            Text(Format.status(charge, short = !wide), maxLines = 1,
                style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onSurface))
            if (wide) {
                val extras = listOfNotNull(
                    if (s.climate == ClimateState.On) "Clim en marche" else null,
                    s.odometerKm?.let { Format.km(it) },
                ).joinToString(" · ")
                if (extras.isNotEmpty()) Text(extras, maxLines = 1, style = muted)
            }
            Text(Format.age(charge.readAt), maxLines = 1, style = muted)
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
