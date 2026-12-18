package com.lilyan.geotpeu.ui

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import com.github.takahirom.roborazzi.captureRoboImage
import com.lilyan.geotpeu.data.Brand
import com.lilyan.geotpeu.data.StellantisConfig
import com.lilyan.geotpeu.domain.BatteryHealth
import com.lilyan.geotpeu.domain.ChargeSpeed
import com.lilyan.geotpeu.domain.ChargeState
import com.lilyan.geotpeu.domain.ChargingStatus
import com.lilyan.geotpeu.domain.ClimateState
import com.lilyan.geotpeu.domain.Distance
import com.lilyan.geotpeu.domain.GeoPoint
import com.lilyan.geotpeu.domain.LockState
import com.lilyan.geotpeu.domain.Opening
import com.lilyan.geotpeu.domain.Percent
import com.lilyan.geotpeu.domain.RemoteStatus
import com.lilyan.geotpeu.domain.VehicleInfo
import com.lilyan.geotpeu.domain.VehicleSnapshot
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.lilyan.geotpeu.R
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.time.Instant

/**
 * Captures des écrans réels avec des données de démonstration (aucune donnée personnelle),
 * écrites dans docs/screenshots pour le README. Thème de repli fixe pour des images stables.
 */
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xxhdpi")
class ScreenshotTest {

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) =
        captureRoboImage("../docs/screenshots/$name.png") {
            GeotpeuTheme(dark = dark, dynamic = false) { content() }
        }

    @Test fun dashboard_light() = shot("dashboard-light") { Dashboard(demo()) }

    @Test fun dashboard_dark() = shot("dashboard-dark", dark = true) { Dashboard(demo()) }

    @Test fun dashboard_details() = shot("dashboard-details") { Dashboard(demo(), SheetValue.Expanded) }

    @Test fun dashboard_rate_limited() = shot("dashboard-rate-limited") {
        Dashboard(
            demo().copy(
                error = "Stellantis limite ton compte (trop d'appels). Pause jusqu'à 23:40.",
                errorRetryable = false,
            )
        )
    }

    @Test fun login_light() = shot("login-light") { Login() }

    // Contrôles de revue, hors doc : grandes polices et icône.
    private fun review(name: String, dark: Boolean = false, content: @Composable () -> Unit) =
        captureRoboImage("build/outputs/roborazzi/review/$name.png") {
            GeotpeuTheme(dark = dark, dynamic = false) { content() }
        }

    @Test fun controls_active() = shot("controls-light") {
        val d = demo()
        Controls(d.copy(remote = RemoteStatus.Ready, snapshot = d.snapshot!!.copy(lock = LockState.Locked, openings = emptyList())))
    }

    @Test fun controls_activation_dark() = shot("controls-dark", dark = true) {
        val d = demo()
        Controls(d.copy(remote = RemoteStatus.NotActivated, snapshot = d.snapshot!!.copy(
            climate = ClimateState.Off,
            openings = listOf(Opening("Conducteur", true), Opening("Coffre", true)),
            charge = d.snapshot.charge.copy(status = ChargingStatus.Disconnected),
        )))
    }

    @Composable
    private fun Controls(state: UiState) = ControlsScreen(
        state = state, onBack = {}, onCommand = {}, onRequestSms = {}, onActivate = { _, _ -> },
        onDeactivate = {}, onChargeLimit = {}, onMessageShown = {}, animated = false,
    )

    @Test fun details_dark() = review("details-dark", dark = true) { Dashboard(demo(), SheetValue.Expanded) }

    @Test fun font_scale_130() {
        RuntimeEnvironment.setFontScale(1.3f)
        review("font-130") { Dashboard(demo()) }
    }

    @Test fun font_scale_200() {
        RuntimeEnvironment.setFontScale(2.0f)
        review("font-200") { Dashboard(demo()) }
    }

    @Test fun launcher_icon() = review("icon") {
        Row(Modifier.background(Color(0xFFDDDDDD)).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            listOf(CircleShape, RoundedCornerShape(30)).forEach { shape ->
                AndroidView(
                    factory = { ImageView(it).apply { setImageResource(R.mipmap.ic_launcher) } },
                    modifier = Modifier.size(144.dp).clip(shape),
                )
            }
            AndroidView(
                factory = { ImageView(it).apply { setImageResource(R.drawable.ic_launcher_monochrome); setColorFilter(0xFF1D3A63.toInt()) } },
                modifier = Modifier.size(144.dp).clip(CircleShape).background(Color(0xFFD6E3FF)),
            )
        }
    }

    @Test fun login_dark() = shot("login-dark", dark = true) { Login() }

    @Composable
    private fun Dashboard(state: UiState, sheet: SheetValue = SheetValue.PartiallyExpanded) =
        DashboardScreen(state, onRefresh = {}, onCommand = {}, onLogout = {}, initialSheet = sheet)

    @Composable
    private fun Login() = LoginScreen(
        previous = StellantisConfig("", "", "fr", Brand.Peugeot),
        error = null,
        busy = false,
        onOpenLogin = {},
        onImport = { _, _ -> Result.failure(IllegalStateException("démo")) },
        onManualCode = {},
    )

    companion object {
        /** Une e-208 fictive en charge, coffre ouvert. Position fictive (centre de Paris). */
        fun demo(): UiState {
            val readAt = Instant.now().minus(Duration.ofMinutes(2))
            return UiState(
                session = SessionUi.LoggedIn,
                vehicle = VehicleInfo(name = "e-208", brand = "Peugeot", picturePath = null),
                snapshot = VehicleSnapshot(
                    charge = ChargeState(
                        soc = Percent.of(64),
                        autonomy = Distance(231),
                        status = ChargingStatus.Charging(Duration.ofMinutes(85), 42, ChargeSpeed.Slow),
                        readAt = readAt,
                    ),
                    batteryHealth = BatteryHealth(94.5, BatteryHealth.Basis.Capacity),
                    climate = ClimateState.On,
                    lock = LockState.Unlocked,
                    openings = listOf(Opening("Conducteur", false), Opening("Coffre", true)),
                    odometerKm = 23456,
                    outsideTempC = 7.5,
                    aux12VLevel = Percent.of(91),
                    moving = false,
                    position = GeoPoint(48.8566, 2.3522),
                    fetchedAt = readAt.plusSeconds(60),
                ),
            )
        }
    }
}
