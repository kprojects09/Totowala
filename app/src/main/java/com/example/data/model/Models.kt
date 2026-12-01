package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ThemeMode {
    SYSTEM, LIGHT, DARK;

    companion object {
        fun safeParse(raw: String?): ThemeMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

enum class UserRole {
    PASSENGER, DRIVER, ADMIN;

    companion object {
        fun safeParse(raw: String?): UserRole =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PASSENGER
    }
}

enum class DriverVerificationStatus {
    PENDING, APPROVED, REJECTED, RESUBMIT_REQUIRED;

    companion object {
        fun safeParse(raw: String?): DriverVerificationStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class RideStatus {
    REQUESTED, ACCEPTED, ARRIVING, ARRIVED, STARTED, COMPLETED, CANCELLED, REJECTED;

    fun isTerminal(): Boolean = this == COMPLETED || this == CANCELLED || this == REJECTED
    fun isActive(): Boolean = !isTerminal()

    companion object {
        fun safeParse(raw: String?): RideStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: REQUESTED
    }
}

enum class AccountStatus {
    ACTIVE, SUSPENDED;

    companion object {
        fun safeParse(raw: String?): AccountStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ACTIVE
    }
}

enum class TicketStatus {
    OPEN, IN_PROGRESS, RESOLVED;

    companion object {
        fun safeParse(raw: String?): TicketStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val phone: String = "",
    val photoUrl: String? = null,
    val activeRole: String = UserRole.PASSENGER.name,
    val passengerEnabled: Boolean = true,
    val driverEnabled: Boolean = false,
    val accountStatus: String = AccountStatus.ACTIVE.name,
    val preferredLanguage: String = "bn",
    val area: String = "Howrah",
    val totalRides: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleEnum(): UserRole = UserRole.safeParse(activeRole)
    fun statusEnum(): AccountStatus = AccountStatus.safeParse(accountStatus)
}

@Keep
@IgnoreExtraProperties
data class DriverProfile(
    @DocumentId val id: String = "",
    val driverId: String = "",
    val userId: String = "",
    val fullName: String = "",
    val phone: String = "",
    val vehicleNumber: String = "",
    val vehicleModel: String = "",
    val area: String = "Howrah",
    val licenseNumber: String = "",
    val aadhaarLast4: String = "",
    val documentSummary: String = "",
    val verificationStatus: String = DriverVerificationStatus.PENDING.name,
    val verificationNote: String? = null,
    val accountStatus: String = AccountStatus.ACTIVE.name,
    val online: Boolean = false,
    val busy: Boolean = false,
    val completedRides: Long = 0L,
    val todayRides: Long = 0L,
    val totalEarningsInr: Double = 0.0,
    val todayEarningsInr: Double = 0.0,
    val acceptedCount: Long = 0L,
    val rejectedCount: Long = 0L,
    val ratingSum: Double = 0.0,
    val ratingCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun verificationEnum(): DriverVerificationStatus = DriverVerificationStatus.safeParse(verificationStatus)
    fun accountStatusEnum(): AccountStatus = AccountStatus.safeParse(accountStatus)
    fun averageRating(): Double = if (ratingCount > 0L) ratingSum / ratingCount else 0.0
    fun acceptancePercent(): Int {
        val total = acceptedCount + rejectedCount
        return if (total <= 0L) 100 else ((acceptedCount * 100L) / total).toInt()
    }
}

@Keep
@IgnoreExtraProperties
data class DriverLocation(
    @DocumentId val id: String = "",
    val driverId: String = "",
    val driverName: String = "",
    val vehicleNumber: String = "",
    val area: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val online: Boolean = false,
    val busy: Boolean = false,
    val verified: Boolean = false,
    val rating: Double = 0.0,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isFresh(maxAgeMs: Long = 180_000L): Boolean {
        val ts = updatedAt?.toDate()?.time ?: return false
        return (System.currentTimeMillis() - ts) <= maxAgeMs
    }
}

@Keep
@IgnoreExtraProperties
data class RideBooking(
    @DocumentId val id: String = "",
    val passengerId: String = "",
    val passengerName: String = "",
    val driverId: String = "",
    val driverName: String = "",
    val vehicleNumber: String = "",
    val pickupAddress: String = "",
    val pickupLat: Double = 0.0,
    val pickupLng: Double = 0.0,
    val destinationAddress: String = "",
    val destinationLat: Double = 0.0,
    val destinationLng: Double = 0.0,
    val area: String = "Howrah",
    val distanceKm: Double = 0.0,
    val estimatedDurationMin: Long = 1L,
    val estimatedFareInr: Double = 0.0,
    val finalFareInr: Double = 0.0,
    val baseFareInr: Double = 0.0,
    val distanceChargeInr: Double = 0.0,
    val serviceChargeInr: Double = 0.0,
    val nightChargeInr: Double = 0.0,
    val waitingChargeInr: Double = 0.0,
    val paymentMethod: String = "CASH",
    val paymentStatus: String = "PENDING",
    val status: String = RideStatus.REQUESTED.name,
    val cancelReason: String? = null,
    val cancelledBy: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @ServerTimestamp val completedAt: Timestamp? = null
) {
    fun statusEnum(): RideStatus = RideStatus.safeParse(status)
}

@Keep
@IgnoreExtraProperties
data class FareSetting(
    @DocumentId val id: String = "default",
    val areaName: String = "West Bengal Standard",
    val baseFareInr: Double = 20.0,
    val perKmRateInr: Double = 12.0,
    val minDistanceKm: Double = 1.0,
    val waitingChargePerMinInr: Double = 2.0,
    val serviceChargeInr: Double = 5.0,
    val nightChargePercent: Double = 20.0,
    val nightChargeEnabled: Boolean = true,
    val waitingChargeEnabled: Boolean = true,
    val serviceChargeEnabled: Boolean = true,
    val active: Boolean = true,
    val effectiveDate: String = "2026-12-01",
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PaymentRecord(
    @DocumentId val id: String = "",
    val rideId: String = "",
    val passengerId: String = "",
    val driverId: String = "",
    val amountInr: Double = 0.0,
    val driverEarningsInr: Double = 0.0,
    val platformCommissionInr: Double = 0.0,
    val method: String = "CASH",
    val status: String = "PENDING",
    val transactionRef: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RideReview(
    @DocumentId val id: String = "",
    val rideId: String = "",
    val passengerId: String = "",
    val passengerName: String = "",
    val driverId: String = "",
    val rating: Long = 5L,
    val comment: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = UserRole.PASSENGER.name,
    val title: String = "",
    val body: String = "",
    val type: String = "SYSTEM",
    val read: Boolean = false,
    val relatedId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportTicket(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val userRole: String = UserRole.PASSENGER.name,
    val subject: String = "",
    val description: String = "",
    val attachmentLabel: String = "",
    val status: String = TicketStatus.OPEN.name,
    val adminReply: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): TicketStatus = TicketStatus.safeParse(status)
}

@Keep
@IgnoreExtraProperties
data class SavedPlace(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val address: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val favorite: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminLog(
    @DocumentId val id: String = "",
    val adminId: String = "",
    val adminEmail: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WebsiteSettings(
    @DocumentId val id: String = "main",
    val appName: String = "Toto Finder",
    val tagline: String = "Find Your Toto, Reach Your Destination.",
    val contactEmail: String = "support@totofinder.in",
    val contactPhone: String = "+91 33 4000 8822",
    val supportHours: String = "6:00 AM - 11:00 PM IST (Daily)",
    val aboutText: String = "Toto Finder connects commuters across West Bengal with verified local electric toto (e-rickshaw) drivers for clean, affordable, last-mile mobility.",
    val termsText: String = "Fares follow the published West Bengal Toto Finder fare policy. Rides may be cancelled before trip start. Drivers must hold valid local registration and pass admin verification before accepting bookings.",
    val privacyText: String = "Location data is used only while searching for totos or during active online driver shifts. Going offline immediately stops GPS sharing. Identity documents are restricted strictly to authorized verification administrators.",
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class WestBengalHub(
    val nameEn: String,
    val nameBn: String,
    val area: String,
    val latitude: Double,
    val longitude: Double
)

object WestBengalLocations {
    val hubs = listOf(
        WestBengalHub("Howrah Station Gate 4", "হাওড়া স্টেশন গেট ৪", "Howrah", 22.5839, 88.3426),
        WestBengalHub("Esplanade Metro Hub", "এসপ্ল্যানেড মেট্রো", "Kolkata", 22.5646, 88.3522),
        WestBengalHub("Sealdah Railway Station", "শিয়ালদহ স্টেশন", "Kolkata", 22.5656, 88.3707),
        WestBengalHub("Salt Lake Sector V", "সল্টলেক সেক্টর ৫", "Bidhannagar", 22.5726, 88.4310),
        WestBengalHub("Dum Dum Junction", "দমদম জংশন", "North 24 Parganas", 22.6213, 88.3932),
        WestBengalHub("Barasat Colony More", "বারাসাত কলোনি মোড়", "North 24 Parganas", 22.7228, 88.4806),
        WestBengalHub("Jadavpur 8B Bus Stand", "যাদবপুর ৮বি স্ট্যান্ড", "South Kolkata", 22.4989, 88.3714),
        WestBengalHub("Garia More Metro", "গড়িয়া মোড়", "South Kolkata", 22.4660, 88.3917),
        WestBengalHub("Durgapur City Centre", "দুর্গাপুর সিটি সেন্টার", "Durgapur", 23.5416, 87.2913),
        WestBengalHub("Siliguri Junction", "শিলিগুড়ি জংশন", "Siliguri", 26.7271, 88.4239),
        WestBengalHub("Bardhaman Station", "বর্ধমান স্টেশন", "Bardhaman", 23.2500, 87.8699),
        WestBengalHub("Kharagpur IIT Gate", "খড়গপুর আইআইটি গেট", "Kharagpur", 22.3149, 87.3105)
    )
}
