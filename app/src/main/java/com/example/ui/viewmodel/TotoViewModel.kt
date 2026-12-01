package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.TotoRepository
import com.example.data.location.DeviceGpsState
import com.example.data.location.LocationTracker
import com.example.data.model.AccountStatus
import com.example.data.model.AdminLog
import com.example.data.model.AppNotification
import com.example.data.model.DriverLocation
import com.example.data.model.DriverProfile
import com.example.data.model.DriverVerificationStatus
import com.example.data.model.FareBreakdown
import com.example.data.model.FareCalculator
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
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class AdminDashboardData(
    val users: List<UserProfile> = emptyList(),
    val drivers: List<DriverProfile> = emptyList(),
    val locations: List<DriverLocation> = emptyList(),
    val rides: List<RideBooking> = emptyList(),
    val payments: List<PaymentRecord> = emptyList(),
    val reviews: List<RideReview> = emptyList(),
    val tickets: List<SupportTicket> = emptyList(),
    val logs: List<AdminLog> = emptyList()
)

class TotoViewModel(
    private val repository: TotoRepository,
    val locationTracker: LocationTracker,
    private val currentUser: FirebaseUser
) : ViewModel() {

    private val currentUserId: String = currentUser.uid

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _selectedPanel = MutableStateFlow(UserRole.PASSENGER)
    val selectedPanel: StateFlow<UserRole> = _selectedPanel.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _busyAction = MutableStateFlow(false)
    val busyAction: StateFlow<Boolean> = _busyAction.asStateFlow()

    private val _rejectedRideIds = MutableStateFlow<Set<String>>(emptySet())
    val rejectedRideIds: StateFlow<Set<String>> = _rejectedRideIds.asStateFlow()

    val gpsState: StateFlow<DeviceGpsState> = locationTracker.gpsState

    private fun <T> Flow<T>.toUiState(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "Stream error ($label)", root)
                emit(UiState.Error(root.message ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiState("profile")

    val driverProfileState: StateFlow<UiState<DriverProfile?>> =
        repository.observeDriverProfile(currentUserId).toUiState("driver")

    val onlineDriversState: StateFlow<UiState<List<DriverLocation>>> =
        repository.observeOnlineDriverLocations(currentUserId).toUiState("online_drivers")

    val passengerRidesState: StateFlow<UiState<List<RideBooking>>> =
        repository.observePassengerRides(currentUserId).toUiState("passenger_rides")

    val driverRidesState: StateFlow<UiState<List<RideBooking>>> =
        repository.observeDriverAssignedRides(currentUserId).toUiState("driver_rides")

    val incomingRequestsState: StateFlow<UiState<List<RideBooking>>> =
        repository.observeIncomingRideRequests(currentUserId).toUiState("incoming_requests")

    val fareSettingsState: StateFlow<UiState<List<FareSetting>>> =
        repository.observeActiveFareSettings(currentUserId).toUiState("fare_settings")

    val savedPlacesState: StateFlow<UiState<List<SavedPlace>>> =
        repository.observeSavedPlaces(currentUserId).toUiState("saved_places")

    val notificationsState: StateFlow<UiState<List<AppNotification>>> =
        repository.observeNotifications(currentUserId).toUiState("notifications")

    val userTicketsState: StateFlow<UiState<List<SupportTicket>>> =
        repository.observeUserTickets(currentUserId).toUiState("support_tickets")

    val driverPaymentsState: StateFlow<UiState<List<PaymentRecord>>> =
        repository.observeDriverPayments(currentUserId).toUiState("driver_payments")

    val websiteSettingsState: StateFlow<UiState<WebsiteSettings>> =
        repository.observeWebsiteSettings(currentUserId).toUiState("website_settings")

    // Admin streams started ONLY if verified admin
    private val _adminData = MutableStateFlow(AdminDashboardData())
    val adminData: StateFlow<AdminDashboardData> = _adminData.asStateFlow()
    private val adminJobs = mutableListOf<Job>()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUser)
            val adminFlag = repository.checkIsAdmin(currentUser)
            _isAdmin.value = adminFlag
            if (adminFlag) {
                startAdminStreams()
            }
            if (locationTracker.hasLocationPermission()) {
                locationTracker.requestSingleFix()
            }
        }
    }

    private fun startAdminStreams() {
        adminJobs.forEach { it.cancel() }
        adminJobs.clear()

        fun <T> collectSafe(flow: Flow<T>, update: (AdminDashboardData, T) -> AdminDashboardData) {
            adminJobs += viewModelScope.launch {
                flow.catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    Log.w(TAG, "Admin stream warning", fsErr ?: error)
                }.collect { value ->
                    _adminData.value = update(_adminData.value, value)
                }
            }
        }

        collectSafe(repository.observeAllUsersAdmin(currentUserId)) { s, v -> s.copy(users = v) }
        collectSafe(repository.observeAllDriversAdmin(currentUserId)) { s, v -> s.copy(drivers = v) }
        collectSafe(repository.observeAllDriverLocationsAdmin(currentUserId)) { s, v -> s.copy(locations = v) }
        collectSafe(repository.observeAllRidesAdmin(currentUserId)) { s, v -> s.copy(rides = v) }
        collectSafe(repository.observeAllPaymentsAdmin(currentUserId)) { s, v -> s.copy(payments = v) }
        collectSafe(repository.observeAllReviewsAdmin(currentUserId)) { s, v -> s.copy(reviews = v) }
        collectSafe(repository.observeAllTicketsAdmin(currentUserId)) { s, v -> s.copy(tickets = v) }
        collectSafe(repository.observeAdminLogs(currentUserId)) { s, v -> s.copy(logs = v) }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun switchPanel(role: UserRole) {
        if (role == UserRole.ADMIN && !_isAdmin.value) {
            _snackbarMessage.value = "Admin access is restricted to authorized administrators."
            return
        }
        _selectedPanel.value = role
        if (role != UserRole.ADMIN) {
            viewModelScope.launch {
                repository.updateActiveRole(role)
            }
        }
    }

    fun activeFareSetting(): FareSetting {
        val list = (fareSettingsState.value as? UiState.Success)?.data.orEmpty()
        return list.firstOrNull { it.id == "default" } ?: list.firstOrNull() ?: FareSetting()
    }

    fun calculateFare(
        pickupLat: Double,
        pickupLng: Double,
        destLat: Double,
        destLng: Double,
        waitingMinutes: Int = 0
    ): FareBreakdown = FareCalculator.calculate(
        pickupLat = pickupLat,
        pickupLng = pickupLng,
        destLat = destLat,
        destLng = destLng,
        setting = activeFareSetting(),
        waitingMinutes = waitingMinutes
    )

    // --- PASSENGER ACTIONS ---

    fun requestRide(
        pickupAddress: String,
        pickupLat: Double,
        pickupLng: Double,
        destinationAddress: String,
        destinationLat: Double,
        destinationLng: Double,
        area: String,
        fare: FareBreakdown
    ) {
        val profile = (userProfileState.value as? UiState.Success)?.data
        if (profile?.statusEnum() == AccountStatus.SUSPENDED) {
            _snackbarMessage.value = "Your account is suspended."
            return
        }
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.createRideRequest(
                passengerName = profile?.displayName ?: currentUser.displayName ?: "Passenger",
                pickupAddress = pickupAddress,
                pickupLat = pickupLat,
                pickupLng = pickupLng,
                destinationAddress = destinationAddress,
                destinationLat = destinationLat,
                destinationLng = destinationLng,
                area = area,
                fare = fare
            )
            _busyAction.value = false
            res.onSuccess {
                _snackbarMessage.value = "Toto ride requested! Searching for nearby verified drivers."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to request ride."
            }
        }
    }

    fun cancelRide(ride: RideBooking, reason: String) {
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.cancelRideByPassenger(ride, reason)
            _busyAction.value = false
            res.onSuccess {
                _snackbarMessage.value = "Ride cancelled."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not cancel ride."
            }
        }
    }

    fun submitReview(ride: RideBooking, rating: Int, comment: String) {
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.submitReview(ride, rating, comment)
            _busyAction.value = false
            res.onSuccess {
                _snackbarMessage.value = "Thank you for rating your ride!"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to submit review."
            }
        }
    }

    fun addSavedPlace(label: String, address: String, lat: Double, lng: Double, favorite: Boolean) {
        viewModelScope.launch {
            val res = repository.addSavedPlace(label, address, lat, lng, favorite)
            res.onSuccess { _snackbarMessage.value = "Saved location added." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not save place." }
        }
    }

    fun deleteSavedPlace(placeId: String) {
        viewModelScope.launch {
            repository.deleteSavedPlace(placeId)
        }
    }

    fun updateProfile(name: String, phone: String, area: String, languageCode: String? = null) {
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.updateUserProfile(name, phone, area, languageCode)
            _busyAction.value = false
            res.onSuccess { _snackbarMessage.value = "Profile updated." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to update profile." }
        }
    }

    fun submitSupportTicket(subject: String, description: String, attachmentLabel: String = "") {
        val profile = (userProfileState.value as? UiState.Success)?.data
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.createSupportTicket(
                userName = profile?.displayName ?: currentUser.displayName ?: "User",
                role = _selectedPanel.value,
                subject = subject,
                description = description,
                attachmentLabel = attachmentLabel
            )
            _busyAction.value = false
            res.onSuccess { _snackbarMessage.value = "Support ticket submitted." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Could not submit ticket." }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            repository.markNotificationRead(id)
        }
    }

    // --- DRIVER ACTIONS ---

    fun submitDriverVerification(
        fullName: String,
        phone: String,
        vehicleNumber: String,
        vehicleModel: String,
        area: String,
        licenseNumber: String,
        aadhaarLast4: String,
        documentSummary: String
    ) {
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.submitDriverVerification(
                fullName, phone, vehicleNumber, vehicleModel, area, licenseNumber, aadhaarLast4, documentSummary
            )
            _busyAction.value = false
            res.onSuccess {
                _snackbarMessage.value = "Verification submitted! Awaiting Admin approval."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Verification submission failed."
            }
        }
    }

    fun toggleDriverOnline(goOnline: Boolean) {
        val driver = (driverProfileState.value as? UiState.Success)?.data
        if (driver == null || driver.verificationEnum() != DriverVerificationStatus.APPROVED) {
            _snackbarMessage.value = "Admin approval is required before going online."
            return
        }
        if (driver.accountStatusEnum() == AccountStatus.SUSPENDED) {
            _snackbarMessage.value = "Driver account is suspended."
            return
        }
        if (goOnline && !locationTracker.hasLocationPermission()) {
            _snackbarMessage.value = "Please grant GPS location permission before going online."
            return
        }

        if (goOnline) {
            val gps = locationTracker.gpsState.value
            val lat = gps.latitude ?: 22.5839
            val lng = gps.longitude ?: 88.3426
            viewModelScope.launch {
                _busyAction.value = true
                val res = repository.setDriverOnlineStatus(driver, true, lat, lng, gps.accuracyMeters)
                _busyAction.value = false
                res.onSuccess {
                    locationTracker.startLiveUpdates(intervalMs = 10_000L) { newLat, newLng, acc ->
                        val latestDriver = (driverProfileState.value as? UiState.Success)?.data ?: driver
                        if (latestDriver.online) {
                            viewModelScope.launch {
                                repository.publishDriverCoordinates(latestDriver, newLat, newLng, acc)
                            }
                        }
                    }
                    _snackbarMessage.value = "You are now ONLINE and visible to nearby passengers."
                }.onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Could not go online."
                }
            }
        } else {
            locationTracker.stopLiveUpdates()
            viewModelScope.launch {
                _busyAction.value = true
                val res = repository.setDriverOnlineStatus(driver, false, null, null, 0.0)
                _busyAction.value = false
                res.onSuccess {
                    _snackbarMessage.value = "You are now OFFLINE. Location sharing stopped."
                }.onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Could not go offline."
                }
            }
        }
    }

    suspend fun goOfflineBeforeSignOut() {
        locationTracker.stopLiveUpdates()
        val driver = (driverProfileState.value as? UiState.Success)?.data
        if (driver != null && driver.online) {
            repository.setDriverOnlineStatus(driver, false, null, null, 0.0)
        }
    }

    fun acceptRide(ride: RideBooking) {
        val driver = (driverProfileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.acceptRideAtomically(ride.id, driver)
            _busyAction.value = false
            res.onSuccess {
                _snackbarMessage.value = "Ride accepted! Proceed to pickup."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Ride already taken or unavailable."
            }
        }
    }

    fun rejectRide(rideId: String) {
        _rejectedRideIds.value = _rejectedRideIds.value + rideId
        viewModelScope.launch {
            repository.recordDriverRejection()
        }
    }

    fun advanceRideStatus(ride: RideBooking, next: RideStatus, markCashPaid: Boolean = false) {
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.advanceRideStatus(ride, next, markCashPaid)
            _busyAction.value = false
            res.onSuccess {
                _snackbarMessage.value = "Ride updated to ${next.name}."
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to update ride status."
            }
        }
    }

    fun confirmCashPayment(paymentId: String) {
        viewModelScope.launch {
            val res = repository.confirmCashPayment(paymentId)
            res.onSuccess { _snackbarMessage.value = "Cash payment confirmed." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to confirm cash." }
        }
    }

    // --- ADMIN ACTIONS ---

    fun adminVerifyDriver(driverId: String, status: DriverVerificationStatus, note: String) {
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.adminUpdateDriverVerification(driverId, status, note)
            _busyAction.value = false
            res.onSuccess { _snackbarMessage.value = "Driver status updated to ${status.name}." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Action failed." }
        }
    }

    fun adminSetDriverAccountStatus(driverId: String, status: AccountStatus) {
        viewModelScope.launch {
            val res = repository.adminSetDriverAccountStatus(driverId, status)
            res.onSuccess { _snackbarMessage.value = "Driver account ${status.name}." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Action failed." }
        }
    }

    fun adminSetUserAccountStatus(userId: String, status: AccountStatus) {
        viewModelScope.launch {
            val res = repository.adminSetUserAccountStatus(userId, status)
            res.onSuccess { _snackbarMessage.value = "User account ${status.name}." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Action failed." }
        }
    }

    fun adminCancelRide(rideId: String, reason: String) {
        viewModelScope.launch {
            val res = repository.adminCancelRide(rideId, reason)
            res.onSuccess { _snackbarMessage.value = "Ride cancelled by Admin." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to cancel ride." }
        }
    }

    fun adminSaveFareSetting(setting: FareSetting) {
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.saveFareSetting(setting)
            _busyAction.value = false
            res.onSuccess { _snackbarMessage.value = "Fare policy updated and published." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save fare policy." }
        }
    }

    fun adminUpdatePaymentStatus(paymentId: String, status: String) {
        viewModelScope.launch {
            val res = repository.adminUpdatePaymentStatus(paymentId, status)
            res.onSuccess { _snackbarMessage.value = "Payment updated to $status." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Update failed." }
        }
    }

    fun adminReplyTicket(ticketId: String, status: TicketStatus, reply: String) {
        viewModelScope.launch {
            val res = repository.adminReplyTicket(ticketId, status, reply)
            res.onSuccess { _snackbarMessage.value = "Ticket updated." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Update failed." }
        }
    }

    fun adminSaveWebsiteSettings(settings: WebsiteSettings) {
        viewModelScope.launch {
            _busyAction.value = true
            val res = repository.adminSaveWebsiteSettings(settings)
            _busyAction.value = false
            res.onSuccess { _snackbarMessage.value = "Platform settings saved." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Save failed." }
        }
    }

    override fun onCleared() {
        super.onCleared()
        locationTracker.stopLiveUpdates()
        adminJobs.forEach { it.cancel() }
    }

    private companion object {
        const val TAG = "TotoViewModel"
    }
}
