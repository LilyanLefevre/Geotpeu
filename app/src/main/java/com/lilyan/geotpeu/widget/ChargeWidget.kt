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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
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
import com.lilyan.geotpeu.domain.ChargeState
import com.lilyan.geotpeu.domain.ChargingStatus
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class ChargeWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = AppGraph.get(context).repository.lastKnown.first()
        provideContent {
            GlanceTheme { Content(state) }
        }
    }

    @Composable
    private fun Content(state: ChargeState?) {
        val wide = LocalSize.current.width >= WIDE.width
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(16.dp)
                .padding(16.dp)
                .clickable(actionRunCallback<RefreshAction>()),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            Text("e-208", style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onSurfaceVariant))
            if (state == null) {
                Text(
                    "Ouvre l'appli pour te connecter",
                    style = TextStyle(fontSize = 15.sp, color = GlanceTheme.colors.onSurface),
                )
                return@Column
            }
            Row(verticalAlignment = Alignment.Vertical.Bottom) {
                Text(
                    "${state.soc.value} %",
                    style = TextStyle(
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        color = GlanceTheme.colors.onSurface,
                    ),
                )
                if (wide) {
                    Text(
                        "  ${state.autonomy.km} km",
                        style = TextStyle(fontSize = 17.sp, color = GlanceTheme.colors.onSurfaceVariant),
                    )
                }
            }
            Spacer(GlanceModifier.height(8.dp))
            LinearProgressIndicator(
                progress = state.soc.value / 100f,
                modifier = GlanceModifier.fillMaxWidth().height(8.dp),
                color = if (state.status is ChargingStatus.Charging) GlanceTheme.colors.tertiary
                else GlanceTheme.colors.primary,
                backgroundColor = GlanceTheme.colors.surfaceVariant,
            )
            Spacer(GlanceModifier.height(8.dp))
            Text(
                statusLine(state, wide),
                maxLines = 1,
                style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onSurface),
            )
            Text(
                ageLine(state),
                maxLines = 1,
                style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onSurfaceVariant),
            )
        }
    }

    companion object {
        val SMALL = DpSize(110.dp, 110.dp)
        val WIDE = DpSize(250.dp, 110.dp)
    }
}

private val hourFormat = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())

internal fun statusLine(state: ChargeState, wide: Boolean): String = when (val s = state.status) {
    is ChargingStatus.Charging -> {
        val end = state.estimatedEnd()
        when {
            end != null && wide -> "En charge · fin vers ${hourFormat.format(end)}"
            end != null -> "Charge → ${hourFormat.format(end)}"
            else -> "En charge"
        }
    }
    ChargingStatus.Plugged -> "Branchée"
    ChargingStatus.Finished -> "Charge terminée"
    ChargingStatus.Failure -> "Erreur de charge"
    ChargingStatus.Disconnected -> if (wide) "Débranchée · ${state.autonomy.km} km" else "${state.autonomy.km} km"
}

internal fun ageLine(state: ChargeState, now: Instant = Instant.now()): String {
    val age = Duration.between(state.readAt, now)
    return when {
        age.toMinutes() < 1 -> "à l'instant"
        age.toHours() < 1 -> "il y a ${age.toMinutes()} min"
        age.toDays() < 1 -> "il y a ${age.toHours()} h"
        else -> "il y a ${age.toDays()} j"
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

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        RefreshWorker.cancel(context)
    }
}
