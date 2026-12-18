package com.lilyan.geotpeu.domain

/** Ce qui mérite une notification entre deux états connus de la voiture. */
sealed interface ChargeAlert {
    data class ThresholdReached(val percent: Int) : ChargeAlert
    data object Finished : ChargeAlert
}

/**
 * Compare l'état précédent au nouveau. Ne prévient qu'une fois par franchissement :
 * le seuil est « franchi » s'il était sous le seuil avant et au-dessus maintenant, en charge.
 * Sans état précédent (premier refresh), rien : on ne sait pas ce qui a changé.
 */
fun chargeAlerts(previous: VehicleSnapshot?, current: VehicleSnapshot, threshold: Int): List<ChargeAlert> {
    if (previous == null) return emptyList()
    // Même relevé de la voiture : rien de neuf, même si l'appli a refait l'appel.
    if (previous.charge.readAt == current.charge.readAt) return emptyList()
    val before = previous.charge
    val now = current.charge
    return buildList {
        val charging = now.status is ChargingStatus.Charging || now.status == ChargingStatus.Finished
        if (charging && before.soc.value < threshold && now.soc.value >= threshold) add(ChargeAlert.ThresholdReached(threshold))
        if (now.status == ChargingStatus.Finished && before.status != ChargingStatus.Finished) add(ChargeAlert.Finished)
    }
}
