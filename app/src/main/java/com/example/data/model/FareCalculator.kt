package com.example.data.model

import java.util.Calendar
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

data class FareBreakdown(
    val straightLineKm: Double,
    val roadDistanceKm: Double,
    val estimatedDurationMin: Int,
    val baseFareInr: Double,
    val distanceChargeInr: Double,
    val waitingChargeInr: Double,
    val serviceChargeInr: Double,
    val nightChargeInr: Double,
    val totalFareInr: Double,
    val isNightActive: Boolean
)

object FareCalculator {
    private const val EARTH_RADIUS_KM = 6371.0
    private const val WB_ROAD_WINDING_FACTOR = 1.28
    private const val AVG_TOTO_SPEED_KMH = 18.0

    fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_KM * c
    }

    fun calculate(
        pickupLat: Double,
        pickupLng: Double,
        destLat: Double,
        destLng: Double,
        setting: FareSetting,
        waitingMinutes: Int = 0,
        forceNightCheck: Boolean? = null
    ): FareBreakdown {
        val straight = haversineKm(pickupLat, pickupLng, destLat, destLng)
        val roadKm = round((straight * WB_ROAD_WINDING_FACTOR).coerceAtLeast(0.4) * 10.0) / 10.0
        val durationMin = max(3, round((roadKm / AVG_TOTO_SPEED_KMH) * 60.0).toInt())

        val billableExtraKm = max(0.0, roadKm - setting.minDistanceKm)
        val baseFare = setting.baseFareInr
        val distanceCharge = round(billableExtraKm * setting.perKmRateInr)
        val waitingCharge = if (setting.waitingChargeEnabled && waitingMinutes > 0) {
            round(waitingMinutes * setting.waitingChargePerMinInr)
        } else 0.0
        val serviceCharge = if (setting.serviceChargeEnabled) setting.serviceChargeInr else 0.0

        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val isNight = forceNightCheck ?: (hour >= 22 || hour < 5)
        val subtotal = baseFare + distanceCharge + waitingCharge + serviceCharge
        val nightCharge = if (setting.nightChargeEnabled && isNight) {
            round(subtotal * (setting.nightChargePercent / 100.0))
        } else 0.0

        val total = round(subtotal + nightCharge)

        return FareBreakdown(
            straightLineKm = round(straight * 100.0) / 100.0,
            roadDistanceKm = roadKm,
            estimatedDurationMin = durationMin,
            baseFareInr = baseFare,
            distanceChargeInr = distanceCharge,
            waitingChargeInr = waitingCharge,
            serviceChargeInr = serviceCharge,
            nightChargeInr = nightCharge,
            totalFareInr = total,
            isNightActive = setting.nightChargeEnabled && isNight
        )
    }
}
