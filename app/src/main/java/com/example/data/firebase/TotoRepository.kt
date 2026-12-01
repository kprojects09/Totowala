package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.AccountStatus
import com.example.data.model.AdminLog
import com.example.data.model.AppNotification
import com.example.data.model.DriverLocation
import com.example.data.model.DriverProfile
import com.example.data.model.DriverVerificationStatus
import com.example.data.model.FareBreakdown
import com.example.data.model.FareSetting
import com.example.data.model.PaymentRecord
import com.example.data.model.RideBooking
import com.example.data.model.RideReview
import com.example.data.model.RideStatus
import com.example.data.model.SavedPlace
import com.example.data.model.SupportTicket
import com.example.data.model.TicketStatus
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.WebsiteSettings
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.round

class TotoRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth
    private val tsBehavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun <T> Flow<T>.logAndRethrow(uid: String, op: OperationType, path: String): Flow<T> =
        this.catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val toLog = fsErr ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }

    // --- USER PROFILE & ADMIN CHECK ---

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val path = "users/${user.uid}"
        return try {
            val uid = requireUserId()
            check(uid == user.uid) { "Session mismatch" }
            val ref = db.collection("users").document(uid)
            val snap = ref.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to (user.displayName?.takeIf { it.isNotBlank() }?.take(100) ?: "Toto User"),
                    "email" to (user.email ?: "").take(200),
                    "phone" to (user.phoneNumber ?: "").take(20),
                    "photoUrl" to user.photoUrl?.toString()?.take(500),
                    "activeRole" to UserRole.PASSENGER.name,
                    "passengerEnabled" to true,
                    "driverEnabled" to false,
                    "accountStatus" to AccountStatus.ACTIVE.name,
                    "preferredLanguage" to "bn",
                    "area" to "Howrah",
                    "totalRides" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun checkIsAdmin(user: FirebaseUser): Boolean {
        if (AuthManager.isBootstrappedAdmin(user)) return true
        return try {
            val snap = db.collection("admins").document(user.uid).get().await()
            snap.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "admins/${user.uid}")
            false
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(UserProfile::class.java, tsBehavior) else null
                }
                .logAndRethrow(userId, OperationType.GET, path)
        )
    }

    suspend fun updateUserProfile(
        displayName: String,
        phone: String,
        area: String,
        preferredLanguage: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            require(displayName.trim().isNotEmpty()) { "Name is required" }
            val updates = mutableMapOf<String, Any>(
                "displayName" to displayName.trim().take(100),
                "phone" to phone.trim().take(20),
                "area" to area.trim().take(100),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (preferredLanguage != null && preferredLanguage in listOf("bn", "en", "hi")) {
                updates["preferredLanguage"] = preferredLanguage
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateActiveRole(role: UserRole, enableDriver: Boolean? = null): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val updates = mutableMapOf<String, Any>(
                "activeRole" to role.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (enableDriver != null) {
                updates["driverEnabled"] = enableDriver
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- DRIVER PROFILE & LIVE LOCATION ---

    fun observeDriverProfile(driverId: String): Flow<DriverProfile?> = flow {
        val path = "drivers/$driverId"
        emitAll(
            db.collection("drivers").document(driverId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(DriverProfile::class.java, tsBehavior) else null
                }
                .logAndRethrow(driverId, OperationType.GET, path)
        )
    }

    suspend fun submitDriverVerification(
        fullName: String,
        phone: String,
        vehicleNumber: String,
        vehicleModel: String,
        area: String,
        licenseNumber: String,
        aadhaarLast4: String,
        documentSummary: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "drivers/$uid"
        return try {
            require(fullName.trim().length >= 2) { "Full name must be at least 2 characters" }
            require(phone.trim().length >= 8) { "Valid phone number required" }
            require(vehicleNumber.trim().length >= 4) { "Valid vehicle number required" }
            require(licenseNumber.trim().length >= 4) { "License/Permit number required" }

            val ref = db.collection("drivers").document(uid)
            val existing = ref.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "driverId" to uid,
                    "userId" to uid,
                    "fullName" to fullName.trim().take(100),
                    "phone" to phone.trim().take(20),
                    "vehicleNumber" to vehicleNumber.trim().uppercase().take(30),
                    "vehicleModel" to vehicleModel.trim().ifBlank { "Electric Toto" }.take(60),
                    "area" to area.trim().ifBlank { "Howrah" }.take(100),
                    "licenseNumber" to licenseNumber.trim().uppercase().take(40),
                    "aadhaarLast4" to aadhaarLast4.trim().take(8),
                    "documentSummary" to documentSummary.trim().take(300),
                    "verificationStatus" to DriverVerificationStatus.PENDING.name,
                    "accountStatus" to AccountStatus.ACTIVE.name,
                    "online" to false,
                    "busy" to false,
                    "completedRides" to 0L,
                    "todayRides" to 0L,
                    "totalEarningsInr" to 0.0,
                    "todayEarningsInr" to 0.0,
                    "acceptedCount" to 0L,
                    "rejectedCount" to 0L,
                    "ratingSum" to 0.0,
                    "ratingCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            } else {
                val updates = mapOf(
                    "fullName" to fullName.trim().take(100),
                    "phone" to phone.trim().take(20),
                    "vehicleNumber" to vehicleNumber.trim().uppercase().take(30),
                    "vehicleModel" to vehicleModel.trim().ifBlank { "Electric Toto" }.take(60),
                    "area" to area.trim().ifBlank { "Howrah" }.take(100),
                    "licenseNumber" to licenseNumber.trim().uppercase().take(40),
                    "aadhaarLast4" to aadhaarLast4.trim().take(8),
                    "documentSummary" to documentSummary.trim().take(300),
                    "verificationStatus" to DriverVerificationStatus.PENDING.name,
                    "online" to false,
                    "busy" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.update(updates).await()
            }
            db.collection("users").document(uid).update(
                mapOf(
                    "driverEnabled" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun setDriverOnlineStatus(
        driver: DriverProfile,
        online: Boolean,
        latitude: Double?,
        longitude: Double?,
        accuracyMeters: Double
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val driverPath = "drivers/$uid"
        val locPath = "driver_locations/$uid"
        return try {
            require(driver.verificationEnum() == DriverVerificationStatus.APPROVED) {
                "Driver must be verified by admin before going online."
            }
            db.collection("drivers").document(uid).update(
                mapOf(
                    "online" to online,
                    "busy" to if (!online) false else driver.busy,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (online && latitude != null && longitude != null) {
                val locPayload = mapOf(
                    "driverId" to uid,
                    "driverName" to driver.fullName.take(100),
                    "vehicleNumber" to driver.vehicleNumber.take(30),
                    "area" to driver.area.take(100),
                    "latitude" to latitude,
                    "longitude" to longitude,
                    "accuracyMeters" to accuracyMeters.coerceIn(0.0, 50000.0),
                    "online" to true,
                    "busy" to driver.busy,
                    "verified" to true,
                    "rating" to driver.averageRating().coerceIn(0.0, 5.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("driver_locations").document(uid).set(locPayload).await()
            } else if (!online) {
                val locRef = db.collection("driver_locations").document(uid)
                val snap = locRef.get().await()
                if (snap.exists()) {
                    locRef.update(
                        mapOf(
                            "online" to false,
                            "busy" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$driverPath | $locPath")
            Result.failure(e)
        }
    }

    suspend fun publishDriverCoordinates(
        driver: DriverProfile,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (!driver.online || driver.verificationEnum() != DriverVerificationStatus.APPROVED) {
            return Result.success(Unit)
        }
        val path = "driver_locations/$uid"
        return try {
            val payload = mapOf(
                "driverId" to uid,
                "driverName" to driver.fullName.take(100),
                "vehicleNumber" to driver.vehicleNumber.take(30),
                "area" to driver.area.take(100),
                "latitude" to latitude,
                "longitude" to longitude,
                "accuracyMeters" to accuracyMeters.coerceIn(0.0, 50000.0),
                "online" to true,
                "busy" to driver.busy,
                "verified" to true,
                "rating" to driver.averageRating().coerceIn(0.0, 5.0),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("driver_locations").document(uid).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // Filtered query matching rule: resource.data.online == true
    fun observeOnlineDriverLocations(currentUserId: String): Flow<List<DriverLocation>> = flow {
        val path = "driver_locations"
        emitAll(
            db.collection(path)
                .whereEqualTo("online", true)
                .snapshots()
                .map { it.toObjects(DriverLocation::class.java, tsBehavior) }
                .logAndRethrow(currentUserId, OperationType.LIST, path)
        )
    }

    // --- RIDES (PASSENGER & DRIVER ATOMIC DISPATCH) ---

    fun observePassengerRides(passengerId: String): Flow<List<RideBooking>> = flow {
        val path = "rides"
        emitAll(
            db.collection(path)
                .whereEqualTo("passengerId", passengerId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RideBooking::class.java, tsBehavior)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logAndRethrow(passengerId, OperationType.LIST, path)
        )
    }

    fun observeDriverAssignedRides(driverId: String): Flow<List<RideBooking>> = flow {
        val path = "rides"
        emitAll(
            db.collection(path)
                .whereEqualTo("driverId", driverId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RideBooking::class.java, tsBehavior)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logAndRethrow(driverId, OperationType.LIST, path)
        )
    }

    fun observeIncomingRideRequests(currentUserId: String): Flow<List<RideBooking>> = flow {
        val path = "rides"
        emitAll(
            db.collection(path)
                .whereEqualTo("status", RideStatus.REQUESTED.name)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RideBooking::class.java, tsBehavior)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logAndRethrow(currentUserId, OperationType.LIST, path)
        )
    }

    suspend fun createRideRequest(
        passengerName: String,
        pickupAddress: String,
        pickupLat: Double,
        pickupLng: Double,
        destinationAddress: String,
        destinationLat: Double,
        destinationLng: Double,
        area: String,
        fare: FareBreakdown
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("rides").document()
        return try {
            require(pickupAddress.trim().length >= 2) { "Pickup address required" }
            require(destinationAddress.trim().length >= 2) { "Destination required" }
            val payload = mapOf(
                "passengerId" to uid,
                "passengerName" to passengerName.trim().ifBlank { "Passenger" }.take(100),
                "driverId" to "",
                "driverName" to "",
                "vehicleNumber" to "",
                "pickupAddress" to pickupAddress.trim().take(200),
                "pickupLat" to pickupLat,
                "pickupLng" to pickupLng,
                "destinationAddress" to destinationAddress.trim().take(200),
                "destinationLat" to destinationLat,
                "destinationLng" to destinationLng,
                "area" to area.trim().ifBlank { "Howrah" }.take(100),
                "distanceKm" to fare.roadDistanceKm,
                "estimatedDurationMin" to fare.estimatedDurationMin.toLong(),
                "estimatedFareInr" to fare.totalFareInr,
                "finalFareInr" to fare.totalFareInr,
                "baseFareInr" to fare.baseFareInr,
                "distanceChargeInr" to fare.distanceChargeInr,
                "serviceChargeInr" to fare.serviceChargeInr,
                "nightChargeInr" to fare.nightChargeInr,
                "waitingChargeInr" to fare.waitingChargeInr,
                "paymentMethod" to "CASH",
                "paymentStatus" to "PENDING",
                "status" to RideStatus.REQUESTED.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            sendNotification(
                targetUserId = uid,
                role = UserRole.PASSENGER,
                title = "Ride Requested",
                body = "$pickupAddress → $destinationAddress (₹${fare.totalFareInr.toInt()})",
                type = "RIDE_REQUESTED",
                relatedId = docRef.id
            )
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // Atomic Firestore transaction to prevent duplicate driver acceptance!
    suspend fun acceptRideAtomically(rideId: String, driver: DriverProfile): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val rideRef = db.collection("rides").document(rideId)
        return try {
            require(driver.verificationEnum() == DriverVerificationStatus.APPROVED) {
                "Only verified drivers can accept rides."
            }
            var passengerToNotify = ""
            db.runTransaction { tx ->
                val snap = tx.get(rideRef)
                if (!snap.exists()) throw IllegalStateException("Ride no longer exists.")
                val status = snap.getString("status") ?: ""
                val existingDriver = snap.getString("driverId") ?: ""
                if (status != RideStatus.REQUESTED.name || existingDriver.isNotEmpty()) {
                    throw IllegalStateException("This ride was already accepted by another driver.")
                }
                passengerToNotify = snap.getString("passengerId") ?: ""
                tx.update(
                    rideRef,
                    mapOf(
                        "driverId" to uid,
                        "driverName" to driver.fullName.take(100),
                        "vehicleNumber" to driver.vehicleNumber.take(30),
                        "status" to RideStatus.ACCEPTED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                Unit
            }.await()

            db.collection("drivers").document(uid).update(
                mapOf(
                    "busy" to true,
                    "acceptedCount" to FieldValue.increment(1),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val locRef = db.collection("driver_locations").document(uid)
            if (locRef.get().await().exists()) {
                locRef.update(mapOf("busy" to true, "updatedAt" to FieldValue.serverTimestamp())).await()
            }
            if (passengerToNotify.isNotBlank()) {
                sendNotification(
                    targetUserId = passengerToNotify,
                    role = UserRole.PASSENGER,
                    title = "Toto Assigned!",
                    body = "${driver.fullName} (${driver.vehicleNumber}) accepted your ride.",
                    type = "RIDE_ACCEPTED",
                    relatedId = rideId
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, rideRef.path)
            Result.failure(e)
        }
    }

    suspend fun recordDriverRejection(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "drivers/$uid"
        return try {
            db.collection("drivers").document(uid).update(
                mapOf(
                    "rejectedCount" to FieldValue.increment(1),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun advanceRideStatus(
        ride: RideBooking,
        nextStatus: RideStatus,
        markCashPaid: Boolean = false
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val rideRef = db.collection("rides").document(ride.id)
        return try {
            val updates = mutableMapOf<String, Any>(
                "status" to nextStatus.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (nextStatus == RideStatus.COMPLETED) {
                updates["finalFareInr"] = ride.estimatedFareInr
                updates["paymentStatus"] = if (markCashPaid) "PAID" else "PENDING"
                updates["completedAt"] = FieldValue.serverTimestamp()
            } else if (nextStatus == RideStatus.CANCELLED) {
                updates["cancelledBy"] = "DRIVER"
                updates["cancelReason"] = "Cancelled by driver"
            }
            rideRef.update(updates).await()

            if (nextStatus == RideStatus.COMPLETED || nextStatus == RideStatus.CANCELLED) {
                val driverUpdates = mutableMapOf<String, Any>(
                    "busy" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (nextStatus == RideStatus.COMPLETED) {
                    val fare = ride.estimatedFareInr
                    val commission = round(fare * 0.05)
                    val driverNet = (fare - commission).coerceAtLeast(0.0)
                    driverUpdates["completedRides"] = FieldValue.increment(1)
                    driverUpdates["todayRides"] = FieldValue.increment(1)
                    driverUpdates["totalEarningsInr"] = FieldValue.increment(driverNet)
                    driverUpdates["todayEarningsInr"] = FieldValue.increment(driverNet)

                    val payRef = db.collection("payments").document()
                    payRef.set(
                        mapOf(
                            "rideId" to ride.id,
                            "passengerId" to ride.passengerId,
                            "driverId" to uid,
                            "amountInr" to fare,
                            "driverEarningsInr" to driverNet,
                            "platformCommissionInr" to commission,
                            "method" to "CASH",
                            "status" to if (markCashPaid) "CASH_CONFIRMED" else "PENDING",
                            "transactionRef" to "CASH-${ride.id.take(8).uppercase()}",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                db.collection("drivers").document(uid).update(driverUpdates).await()
                val locRef = db.collection("driver_locations").document(uid)
                if (locRef.get().await().exists()) {
                    locRef.update(mapOf("busy" to false, "updatedAt" to FieldValue.serverTimestamp())).await()
                }
            }

            if (ride.passengerId.isNotBlank()) {
                sendNotification(
                    targetUserId = ride.passengerId,
                    role = UserRole.PASSENGER,
                    title = "Ride Update: ${nextStatus.name}",
                    body = "${ride.pickupAddress} → ${ride.destinationAddress}",
                    type = "RIDE_${nextStatus.name}",
                    relatedId = ride.id
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, rideRef.path)
            Result.failure(e)
        }
    }

    suspend fun cancelRideByPassenger(ride: RideBooking, reason: String): Result<Unit> {
        val rideRef = db.collection("rides").document(ride.id)
        return try {
            rideRef.update(
                mapOf(
                    "status" to RideStatus.CANCELLED.name,
                    "cancelledBy" to "PASSENGER",
                    "cancelReason" to reason.trim().ifBlank { "Passenger cancelled" }.take(200),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (ride.driverId.isNotBlank()) {
                sendNotification(
                    targetUserId = ride.driverId,
                    role = UserRole.DRIVER,
                    title = "Ride Cancelled",
                    body = "Passenger cancelled ride to ${ride.destinationAddress}",
                    type = "RIDE_CANCELLED",
                    relatedId = ride.id
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, rideRef.path)
            Result.failure(e)
        }
    }

    // --- FARE SETTINGS ---

    fun observeActiveFareSettings(currentUserId: String): Flow<List<FareSetting>> = flow {
        val path = "fare_settings"
        emitAll(
            db.collection(path)
                .whereEqualTo("active", true)
                .snapshots()
                .map { it.toObjects(FareSetting::class.java, tsBehavior) }
                .logAndRethrow(currentUserId, OperationType.LIST, path)
        )
    }

    suspend fun saveFareSetting(setting: FareSetting): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docId = setting.id.ifBlank { "default" }
        val ref = db.collection("fare_settings").document(docId)
        return try {
            val snap = ref.get().await()
            val payload = mapOf(
                "areaName" to setting.areaName.trim().ifBlank { "West Bengal Standard" }.take(100),
                "baseFareInr" to setting.baseFareInr.coerceIn(0.0, 5000.0),
                "perKmRateInr" to setting.perKmRateInr.coerceIn(0.0, 1000.0),
                "minDistanceKm" to setting.minDistanceKm.coerceIn(0.0, 100.0),
                "waitingChargePerMinInr" to setting.waitingChargePerMinInr.coerceIn(0.0, 500.0),
                "serviceChargeInr" to setting.serviceChargeInr.coerceIn(0.0, 1000.0),
                "nightChargePercent" to setting.nightChargePercent.coerceIn(0.0, 200.0),
                "nightChargeEnabled" to setting.nightChargeEnabled,
                "waitingChargeEnabled" to setting.waitingChargeEnabled,
                "serviceChargeEnabled" to setting.serviceChargeEnabled,
                "active" to setting.active,
                "effectiveDate" to setting.effectiveDate.ifBlank { "2026-12-01" }.take(40),
                "updatedBy" to uid,
                "createdAt" to (snap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            logAdminAction("UPDATE_FARE_POLICY", "FARE_SETTING", docId, "Base ₹${setting.baseFareInr}, ₹${setting.perKmRateInr}/km")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            Result.failure(e)
        }
    }

    // --- SAVED PLACES ---

    fun observeSavedPlaces(userId: String): Flow<List<SavedPlace>> = flow {
        val path = "saved_places"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SavedPlace::class.java, tsBehavior)
                        .sortedByDescending { it.favorite }
                }
                .logAndRethrow(userId, OperationType.LIST, path)
        )
    }

    suspend fun addSavedPlace(
        label: String,
        address: String,
        latitude: Double,
        longitude: Double,
        favorite: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val ref = db.collection("saved_places").document()
        return try {
            require(label.trim().isNotEmpty() && address.trim().length >= 2) { "Label and address required" }
            ref.set(
                mapOf(
                    "userId" to uid,
                    "label" to label.trim().take(80),
                    "address" to address.trim().take(200),
                    "latitude" to latitude,
                    "longitude" to longitude,
                    "favorite" to favorite,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun deleteSavedPlace(placeId: String): Result<Unit> {
        val ref = db.collection("saved_places").document(placeId)
        return try {
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            Result.failure(e)
        }
    }

    // --- REVIEWS, NOTIFICATIONS & SUPPORT TICKETS ---

    suspend fun submitReview(ride: RideBooking, rating: Int, comment: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val ref = db.collection("reviews").document()
        return try {
            val safeRating = rating.coerceIn(1, 5)
            ref.set(
                mapOf(
                    "rideId" to ride.id,
                    "passengerId" to uid,
                    "passengerName" to ride.passengerName.ifBlank { "Passenger" }.take(100),
                    "driverId" to ride.driverId,
                    "rating" to safeRating.toLong(),
                    "comment" to comment.trim().take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (ride.driverId.isNotBlank()) {
                db.collection("drivers").document(ride.driverId).update(
                    mapOf(
                        "ratingSum" to FieldValue.increment(safeRating.toDouble()),
                        "ratingCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    fun observeNotifications(userId: String): Flow<List<AppNotification>> = flow {
        val path = "notifications"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppNotification::class.java, tsBehavior)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logAndRethrow(userId, OperationType.LIST, path)
        )
    }

    suspend fun sendNotification(
        targetUserId: String,
        role: UserRole,
        title: String,
        body: String,
        type: String,
        relatedId: String = ""
    ) {
        try {
            db.collection("notifications").document().set(
                mapOf(
                    "userId" to targetUserId,
                    "role" to role.name,
                    "title" to title.take(120),
                    "body" to body.take(400),
                    "type" to type.take(50),
                    "read" to false,
                    "relatedId" to relatedId.take(128),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "notifications")
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val ref = db.collection("notifications").document(notificationId)
        return try {
            ref.update(mapOf("read" to true)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    fun observeUserTickets(userId: String): Flow<List<SupportTicket>> = flow {
        val path = "support_tickets"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SupportTicket::class.java, tsBehavior)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logAndRethrow(userId, OperationType.LIST, path)
        )
    }

    suspend fun createSupportTicket(
        userName: String,
        role: UserRole,
        subject: String,
        description: String,
        attachmentLabel: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val ref = db.collection("support_tickets").document()
        return try {
            require(subject.trim().length >= 3) { "Subject must be at least 3 characters" }
            require(description.trim().length >= 5) { "Description must be at least 5 characters" }
            val ticketRole = if (role == UserRole.DRIVER) "DRIVER" else "PASSENGER"
            ref.set(
                mapOf(
                    "userId" to uid,
                    "userName" to userName.trim().ifBlank { "User" }.take(100),
                    "userRole" to ticketRole,
                    "subject" to subject.trim().take(120),
                    "description" to description.trim().take(1000),
                    "attachmentLabel" to attachmentLabel.trim().take(150),
                    "status" to TicketStatus.OPEN.name,
                    "adminReply" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    fun observeDriverPayments(driverId: String): Flow<List<PaymentRecord>> = flow {
        val path = "payments"
        emitAll(
            db.collection(path)
                .whereEqualTo("driverId", driverId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PaymentRecord::class.java, tsBehavior)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logAndRethrow(driverId, OperationType.LIST, path)
        )
    }

    suspend fun confirmCashPayment(paymentId: String): Result<Unit> {
        val ref = db.collection("payments").document(paymentId)
        return try {
            ref.update(
                mapOf(
                    "status" to "CASH_CONFIRMED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    fun observeWebsiteSettings(currentUserId: String): Flow<WebsiteSettings> = flow {
        val path = "website_settings/main"
        emitAll(
            db.collection("website_settings").document("main")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(WebsiteSettings::class.java, tsBehavior) ?: WebsiteSettings()
                    } else {
                        WebsiteSettings()
                    }
                }
                .logAndRethrow(currentUserId, OperationType.GET, path)
        )
    }

    // --- ADMIN STREAMS & ACTIONS (Called ONLY when isAdmin == true) ---

    fun observeAllUsersAdmin(adminUid: String): Flow<List<UserProfile>> = flow {
        emitAll(
            db.collection("users")
                .snapshots()
                .map { it.toObjects(UserProfile::class.java, tsBehavior) }
                .logAndRethrow(adminUid, OperationType.LIST, "users")
        )
    }

    fun observeAllDriversAdmin(adminUid: String): Flow<List<DriverProfile>> = flow {
        emitAll(
            db.collection("drivers")
                .snapshots()
                .map { it.toObjects(DriverProfile::class.java, tsBehavior) }
                .logAndRethrow(adminUid, OperationType.LIST, "drivers")
        )
    }

    fun observeAllDriverLocationsAdmin(adminUid: String): Flow<List<DriverLocation>> = flow {
        emitAll(
            db.collection("driver_locations")
                .snapshots()
                .map { it.toObjects(DriverLocation::class.java, tsBehavior) }
                .logAndRethrow(adminUid, OperationType.LIST, "driver_locations")
        )
    }

    fun observeAllRidesAdmin(adminUid: String): Flow<List<RideBooking>> = flow {
        emitAll(
            db.collection("rides")
                .snapshots()
                .map { snap ->
                    snap.toObjects(RideBooking::class.java, tsBehavior)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logAndRethrow(adminUid, OperationType.LIST, "rides")
        )
    }

    fun observeAllPaymentsAdmin(adminUid: String): Flow<List<PaymentRecord>> = flow {
        emitAll(
            db.collection("payments")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PaymentRecord::class.java, tsBehavior)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logAndRethrow(adminUid, OperationType.LIST, "payments")
        )
    }

    fun observeAllReviewsAdmin(adminUid: String): Flow<List<RideReview>> = flow {
        emitAll(
            db.collection("reviews")
                .snapshots()
                .map { snap ->
                    snap.toObjects(RideReview::class.java, tsBehavior)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logAndRethrow(adminUid, OperationType.LIST, "reviews")
        )
    }

    fun observeAllTicketsAdmin(adminUid: String): Flow<List<SupportTicket>> = flow {
        emitAll(
            db.collection("support_tickets")
                .snapshots()
                .map { snap ->
                    snap.toObjects(SupportTicket::class.java, tsBehavior)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logAndRethrow(adminUid, OperationType.LIST, "support_tickets")
        )
    }

    fun observeAdminLogs(adminUid: String): Flow<List<AdminLog>> = flow {
        emitAll(
            db.collection("admin_logs")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdminLog::class.java, tsBehavior)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logAndRethrow(adminUid, OperationType.LIST, "admin_logs")
        )
    }

    suspend fun adminUpdateDriverVerification(
        driverId: String,
        status: DriverVerificationStatus,
        note: String
    ): Result<Unit> {
        val ref = db.collection("drivers").document(driverId)
        return try {
            val updates = mutableMapOf<String, Any>(
                "verificationStatus" to status.name,
                "verificationNote" to note.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (status != DriverVerificationStatus.APPROVED) {
                updates["online"] = false
                updates["busy"] = false
            }
            ref.update(updates).await()
            sendNotification(
                targetUserId = driverId,
                role = UserRole.DRIVER,
                title = "Verification: ${status.name}",
                body = note.ifBlank { "Your driver verification status was updated to ${status.name}." },
                type = "DRIVER_VERIFICATION",
                relatedId = driverId
            )
            logAdminAction("VERIFY_${status.name}", "DRIVER", driverId, note.ifBlank { status.name })
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun adminSetDriverAccountStatus(driverId: String, status: AccountStatus): Result<Unit> {
        val ref = db.collection("drivers").document(driverId)
        return try {
            val updates = mutableMapOf<String, Any>(
                "accountStatus" to status.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (status == AccountStatus.SUSPENDED) {
                updates["online"] = false
                updates["busy"] = false
            }
            ref.update(updates).await()
            logAdminAction("DRIVER_${status.name}", "DRIVER", driverId, "Status set to ${status.name}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun adminSetUserAccountStatus(userId: String, status: AccountStatus): Result<Unit> {
        val ref = db.collection("users").document(userId)
        return try {
            ref.update(
                mapOf(
                    "accountStatus" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction("USER_${status.name}", "USER", userId, "User status set to ${status.name}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun adminCancelRide(rideId: String, reason: String): Result<Unit> {
        val ref = db.collection("rides").document(rideId)
        return try {
            ref.update(
                mapOf(
                    "status" to RideStatus.CANCELLED.name,
                    "cancelledBy" to "ADMIN",
                    "cancelReason" to reason.ifBlank { "Cancelled by admin" }.take(200),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction("ADMIN_CANCEL_RIDE", "RIDE", rideId, reason)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdatePaymentStatus(paymentId: String, status: String): Result<Unit> {
        val ref = db.collection("payments").document(paymentId)
        return try {
            ref.update(
                mapOf(
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction("PAYMENT_$status", "PAYMENT", paymentId, "Updated payment to $status")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun adminReplyTicket(ticketId: String, status: TicketStatus, reply: String): Result<Unit> {
        val ref = db.collection("support_tickets").document(ticketId)
        return try {
            ref.update(
                mapOf(
                    "status" to status.name,
                    "adminReply" to reply.trim().take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction("TICKET_${status.name}", "SUPPORT_TICKET", ticketId, reply.take(120))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun adminSaveWebsiteSettings(settings: WebsiteSettings): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val ref = db.collection("website_settings").document("main")
        return try {
            val snap = ref.get().await()
            ref.set(
                mapOf(
                    "appName" to settings.appName.trim().ifBlank { "Toto Finder" }.take(60),
                    "tagline" to settings.tagline.trim().take(160),
                    "contactEmail" to settings.contactEmail.trim().take(150),
                    "contactPhone" to settings.contactPhone.trim().take(30),
                    "supportHours" to settings.supportHours.trim().take(120),
                    "aboutText" to settings.aboutText.trim().take(1500),
                    "termsText" to settings.termsText.trim().take(2000),
                    "privacyText" to settings.privacyText.trim().take(2000),
                    "updatedBy" to uid,
                    "createdAt" to (snap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction("UPDATE_WEBSITE_SETTINGS", "WEBSITE_SETTINGS", "main", "Updated platform info")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            Result.failure(e)
        }
    }

    private suspend fun logAdminAction(
        action: String,
        targetType: String,
        targetId: String,
        details: String
    ) {
        val user = auth.currentUser ?: return
        try {
            db.collection("admin_logs").document().set(
                mapOf(
                    "adminId" to user.uid,
                    "adminEmail" to (user.email ?: "").take(200),
                    "action" to action.take(80),
                    "targetType" to targetType.take(50),
                    "targetId" to targetId.take(128),
                    "details" to details.take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "admin_logs")
        }
    }
}
