package com.example

import com.example.data.model.FareCalculator
import com.example.data.model.FareSetting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun fareCalculator_computesWestBengalRoadFareWithBreakdown() {
        val setting = FareSetting(
            baseFareInr = 20.0,
            perKmRateInr = 12.0,
            minDistanceKm = 1.0,
            waitingChargePerMinInr = 2.0,
            serviceChargeInr = 5.0,
            nightChargePercent = 20.0,
            nightChargeEnabled = true,
            waitingChargeEnabled = true,
            serviceChargeEnabled = true
        )
        // Howrah Station -> Esplanade
        val dayFare = FareCalculator.calculate(
            pickupLat = 22.5839,
            pickupLng = 88.3426,
            destLat = 22.5646,
            destLng = 88.3522,
            setting = setting,
            waitingMinutes = 5,
            forceNightCheck = false
        )
        assertTrue(dayFare.roadDistanceKm > 2.0)
        assertTrue(dayFare.estimatedDurationMin >= 3)
        assertEquals(20.0, dayFare.baseFareInr, 0.01)
        assertEquals(10.0, dayFare.waitingChargeInr, 0.01)
        assertEquals(5.0, dayFare.serviceChargeInr, 0.01)
        assertEquals(0.0, dayFare.nightChargeInr, 0.01)

        val nightFare = FareCalculator.calculate(
            pickupLat = 22.5839,
            pickupLng = 88.3426,
            destLat = 22.5646,
            destLng = 88.3522,
            setting = setting,
            waitingMinutes = 5,
            forceNightCheck = true
        )
        assertTrue(nightFare.isNightActive)
        assertTrue(nightFare.totalFareInr > dayFare.totalFareInr)
    }
}
