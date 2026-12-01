package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ElectricRickshaw
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DriverProfile
import com.example.data.model.DriverVerificationStatus
import com.example.data.model.FareCalculator
import com.example.data.model.RideBooking
import com.example.data.model.RideStatus
import com.example.data.model.UserRole
import com.example.localization.TotoStrings
import com.example.ui.components.EmptyStateIllustrationCard
import com.example.ui.components.MetricStatCard
import com.example.ui.components.StatusPill
import com.example.ui.components.statusColorFor
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.NumericFontFamily
import com.example.ui.theme.StarGold
import com.example.ui.theme.StatusBusy
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusOffline
import com.example.ui.theme.StatusOnline
import com.example.ui.viewmodel.TotoViewModel
import com.example.ui.viewmodel.UiState
import java.util.Locale

enum class DriverTab { DUTY, REQUESTS, EARNINGS, PROFILE }

@Composable
fun DriverPanel(
    viewModel: TotoViewModel,
    strings: TotoStrings,
    isAdmin: Boolean,
    onRequestLocationPermission: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var currentTab by remember { mutableStateOf(DriverTab.DUTY) }
    val driverState by viewModel.driverProfileState.collectAsStateWithLifecycle()
    val userState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val assignedRidesState by viewModel.driverRidesState.collectAsStateWithLifecycle()
    val incomingState by viewModel.incomingRequestsState.collectAsStateWithLifecycle()
    val paymentsState by viewModel.driverPaymentsState.collectAsStateWithLifecycle()
    val rejectedIds by viewModel.rejectedRideIds.collectAsStateWithLifecycle()
    val gps by viewModel.gpsState.collectAsStateWithLifecycle()
    val busyAction by viewModel.busyAction.collectAsStateWithLifecycle()

    val driver = (driverState as? UiState.Success)?.data
    val user = (userState as? UiState.Success)?.data
    val assignedRides = (assignedRidesState as? UiState.Success)?.data.orEmpty()
    val incomingRides = (incomingState as? UiState.Success)?.data.orEmpty()
        .filter { it.id !in rejectedIds && it.passengerId != user?.userId }
    val payments = (paymentsState as? UiState.Success)?.data.orEmpty()

    val activeRide = assignedRides.firstOrNull { it.statusEnum().isActive() }
    val isApproved = driver?.verificationEnum() == DriverVerificationStatus.APPROVED

    Column(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f)) {
            when (currentTab) {
                DriverTab.DUTY -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Driver Onboarding / Verification Gate
                        if (driver == null || !isApproved) {
                            item {
                                DriverVerificationFormCard(
                                    driver = driver,
                                    defaultName = user?.displayName ?: "",
                                    defaultPhone = user?.phone ?: "",
                                    defaultArea = user?.area ?: "Howrah",
                                    strings = strings,
                                    busy = busyAction,
                                    onSubmit = { name, phone, veh, model, area, lic, aadhaar, doc ->
                                        viewModel.submitDriverVerification(name, phone, veh, model, area, lic, aadhaar, doc)
                                    }
                                )
                            }
                        } else {
                            // Approved Driver Duty Control Card
                            item {
                                Card(
                                    shape = RoundedCornerShape(22.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (driver.online) {
                                            StatusOnline.copy(alpha = 0.14f)
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        }
                                    ),
                                    border = BorderStroke(
                                        1.5.dp,
                                        if (driver.online) StatusOnline else MaterialTheme.colorScheme.outline
                                    )
                                ) {
                                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(driver.fullName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                                Text("${driver.vehicleNumber} · ${driver.area}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            StatusPill(strings.verificationApproved, StatusOnline)
                                        }

                                        Button(
                                            onClick = {
                                                if (!driver.online && !gps.permissionGranted) {
                                                    onRequestLocationPermission()
                                                } else {
                                                    viewModel.toggleDriverOnline(!driver.online)
                                                }
                                            },
                                            enabled = !busyAction,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(58.dp)
                                                .testTag("driver_online_toggle"),
                                            shape = RoundedCornerShape(16.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (driver.online) StatusError else EmeraldPrimary
                                            )
                                        ) {
                                            Icon(Icons.Default.PowerSettingsNew, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = if (driver.online) "${strings.youAreOnline} · ${strings.goOffline}" else "${strings.youAreOffline} · ${strings.goOnline}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Default.GpsFixed, contentDescription = null, modifier = Modifier.size(16.dp), tint = if (gps.permissionGranted) StatusOnline else StatusBusy)
                                                Text(
                                                    text = if (gps.latitude != null) {
                                                        String.format(Locale.US, "GPS ±%.0fm", gps.accuracyMeters)
                                                    } else if (gps.permissionGranted) "GPS Ready" else strings.gpsPermissionNeeded,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                            StatusPill(
                                                text = if (driver.busy) strings.busyLabel else if (driver.online) strings.onlineLabel else strings.offlineLabel,
                                                color = if (driver.busy) StatusBusy else if (driver.online) StatusOnline else StatusOffline
                                            )
                                        }
                                        Text(
                                            text = strings.gpsForegroundNotice,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            // Active Assigned Ride Workflow Card
                            if (activeRide != null) {
                                item {
                                    DriverActiveRideCard(
                                        ride = activeRide,
                                        strings = strings,
                                        busy = busyAction,
                                        onAdvance = { next, cashPaid -> viewModel.advanceRideStatus(activeRide, next, cashPaid) }
                                    )
                                }
                            }

                            // Driver Statistics Grid
                            item {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    MetricStatCard(
                                        label = strings.todayRides,
                                        value = driver.todayRides.toString(),
                                        icon = Icons.Default.ElectricRickshaw,
                                        accent = StatusOnline,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricStatCard(
                                        label = strings.todayEarnings,
                                        value = "₹${driver.todayEarningsInr.toInt()}",
                                        icon = Icons.Default.AccountBalanceWallet,
                                        accent = EmeraldPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            item {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    MetricStatCard(
                                        label = strings.acceptanceRate,
                                        value = "${driver.acceptancePercent()}%",
                                        icon = Icons.AutoMirrored.Filled.TrendingUp,
                                        accent = StatusInfo,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricStatCard(
                                        label = strings.rating,
                                        value = if (driver.ratingCount > 0) String.format(Locale.US, "%.1f ★", driver.averageRating()) else "--",
                                        icon = Icons.Default.Star,
                                        accent = StarGold,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                DriverTab.REQUESTS -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text(strings.requests, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                        if (!isApproved) {
                            item {
                                EmptyStateIllustrationCard(
                                    title = strings.driverVerificationTitle,
                                    subtitle = strings.driverVerifiedLockNotice
                                )
                            }
                        } else if (!driver.online) {
                            item {
                                EmptyStateIllustrationCard(
                                    title = strings.youAreOffline,
                                    subtitle = "Go online on the Duty tab to receive live passenger ride requests."
                                )
                            }
                        } else if (incomingRides.isEmpty()) {
                            item {
                                EmptyStateIllustrationCard(
                                    title = strings.noRideRequests,
                                    subtitle = "New ride bookings from nearby passengers will appear here in real time."
                                )
                            }
                        } else {
                            items(incomingRides, key = { it.id }) { ride ->
                                val distToPickup = if (gps.latitude != null && gps.longitude != null) {
                                    FareCalculator.haversineKm(gps.latitude!!, gps.longitude!!, ride.pickupLat, ride.pickupLng)
                                } else null
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(ride.passengerName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = "₹${ride.estimatedFareInr.toInt()}",
                                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = NumericFontFamily),
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Text("Pickup: ${ride.pickupAddress}", style = MaterialTheme.typography.bodyMedium)
                                        Text("Drop: ${ride.destinationAddress}", style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            text = buildString {
                                                append("Trip: ${ride.distanceKm} km (${ride.estimatedDurationMin} min)")
                                                if (distToPickup != null) {
                                                    append(" · Pickup ${String.format(Locale.US, "%.1f km", distToPickup)} away")
                                                }
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Button(
                                                onClick = {
                                                    viewModel.acceptRide(ride)
                                                    currentTab = DriverTab.DUTY
                                                },
                                                enabled = !busyAction && activeRide == null,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .testTag("accept_ride_${ride.id}"),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Text(strings.acceptRide, fontWeight = FontWeight.Bold)
                                            }
                                            OutlinedButton(
                                                onClick = { viewModel.rejectRide(ride.id) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .testTag("reject_ride_${ride.id}"),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Text(strings.rejectRide)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                DriverTab.EARNINGS -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text(strings.earnings, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MetricStatCard(
                                    label = strings.totalEarnings,
                                    value = "₹${(driver?.totalEarningsInr ?: 0.0).toInt()}",
                                    icon = Icons.Default.AccountBalanceWallet,
                                    accent = EmeraldPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                MetricStatCard(
                                    label = strings.totalRides,
                                    value = (driver?.completedRides ?: 0L).toString(),
                                    icon = Icons.Default.History,
                                    accent = StatusInfo,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = strings.cashOnlyNotice,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        if (payments.isEmpty()) {
                            item {
                                EmptyStateIllustrationCard(
                                    title = strings.noDataYet,
                                    subtitle = "Completed ride earnings and cash payment confirmations appear here."
                                )
                            }
                        } else {
                            items(payments, key = { it.id }) { pay ->
                                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(pay.transactionRef, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text("Driver Net: ₹${pay.driverEarningsInr.toInt()} (Comm: ₹${pay.platformCommissionInr.toInt()})", style = MaterialTheme.typography.bodySmall)
                                            StatusPill(pay.status, statusColorFor(pay.status))
                                        }
                                        if (pay.status == "PENDING") {
                                            Button(onClick = { viewModel.confirmCashPayment(pay.id) }) {
                                                Text(strings.confirmCashPaid, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                DriverTab.PROFILE -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            Text(strings.profile, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                        item {
                            DriverVerificationFormCard(
                                driver = driver,
                                defaultName = user?.displayName ?: "",
                                defaultPhone = user?.phone ?: "",
                                defaultArea = user?.area ?: "Howrah",
                                strings = strings,
                                busy = busyAction,
                                onSubmit = { name, phone, veh, model, area, lic, aadhaar, doc ->
                                    viewModel.submitDriverVerification(name, phone, veh, model, area, lic, aadhaar, doc)
                                }
                            )
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { viewModel.switchPanel(UserRole.PASSENGER) }, modifier = Modifier.weight(1f)) {
                                    Text(strings.passengerMode)
                                }
                                if (isAdmin) {
                                    Button(onClick = { viewModel.switchPanel(UserRole.ADMIN) }, modifier = Modifier.weight(1f)) {
                                        Text(strings.adminPanel)
                                    }
                                }
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = onSignOut,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text(strings.signOut, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        NavigationBar {
            NavigationBarItem(
                selected = currentTab == DriverTab.DUTY,
                onClick = { currentTab = DriverTab.DUTY },
                icon = { Icon(Icons.Default.ElectricRickshaw, contentDescription = strings.duty) },
                label = { Text(strings.duty, maxLines = 1) },
                modifier = Modifier.testTag("nav_driver_duty")
            )
            NavigationBarItem(
                selected = currentTab == DriverTab.REQUESTS,
                onClick = { currentTab = DriverTab.REQUESTS },
                icon = { Icon(Icons.Default.NotificationsActive, contentDescription = strings.requests) },
                label = { Text("${strings.requests} (${incomingRides.size})", maxLines = 1) },
                modifier = Modifier.testTag("nav_driver_requests")
            )
            NavigationBarItem(
                selected = currentTab == DriverTab.EARNINGS,
                onClick = { currentTab = DriverTab.EARNINGS },
                icon = { Icon(Icons.Default.AccountBalanceWallet, contentDescription = strings.earnings) },
                label = { Text(strings.earnings, maxLines = 1) },
                modifier = Modifier.testTag("nav_driver_earnings")
            )
            NavigationBarItem(
                selected = currentTab == DriverTab.PROFILE,
                onClick = { currentTab = DriverTab.PROFILE },
                icon = { Icon(Icons.Default.Person, contentDescription = strings.profile) },
                label = { Text(strings.profile, maxLines = 1) },
                modifier = Modifier.testTag("nav_driver_profile")
            )
        }
    }
}

@Composable
private fun DriverVerificationFormCard(
    driver: DriverProfile?,
    defaultName: String,
    defaultPhone: String,
    defaultArea: String,
    strings: TotoStrings,
    busy: Boolean,
    onSubmit: (String, String, String, String, String, String, String, String) -> Unit
) {
    var fullName by remember(driver?.fullName, defaultName) { mutableStateOf(driver?.fullName?.ifBlank { defaultName } ?: defaultName) }
    var phone by remember(driver?.phone, defaultPhone) { mutableStateOf(driver?.phone?.ifBlank { defaultPhone } ?: defaultPhone) }
    var vehicleNumber by remember(driver?.vehicleNumber) { mutableStateOf(driver?.vehicleNumber ?: "") }
    var vehicleModel by remember(driver?.vehicleModel) { mutableStateOf(driver?.vehicleModel ?: "Mayuri / E-Toto") }
    var area by remember(driver?.area, defaultArea) { mutableStateOf(driver?.area?.ifBlank { defaultArea } ?: defaultArea) }
    var licenseNumber by remember(driver?.licenseNumber) { mutableStateOf(driver?.licenseNumber ?: "") }
    var aadhaarLast4 by remember(driver?.aadhaarLast4) { mutableStateOf(driver?.aadhaarLast4 ?: "") }
    var documentSummary by remember(driver?.documentSummary) { mutableStateOf(driver?.documentSummary ?: "") }

    // Google Play Policy compliant zero-permission Android Photo Picker
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            documentSummary = "Document image attached (${uri.lastPathSegment ?: "selected"})"
        }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = if (driver?.verificationEnum() == DriverVerificationStatus.APPROVED) Icons.Default.VerifiedUser else Icons.Default.Lock,
                        contentDescription = null,
                        tint = if (driver?.verificationEnum() == DriverVerificationStatus.APPROVED) StatusOnline else StatusBusy
                    )
                    Text(strings.driverVerificationTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                if (driver != null) {
                    StatusPill(driver.verificationStatus, statusColorFor(driver.verificationStatus))
                }
            }

            if (driver == null || driver.verificationEnum() != DriverVerificationStatus.APPROVED) {
                Surface(shape = RoundedCornerShape(12.dp), color = StatusBusy.copy(alpha = 0.12f)) {
                    Text(
                        text = buildString {
                            append(strings.driverVerifiedLockNotice)
                            val adminNote = driver?.verificationNote
                            if (!adminNote.isNullOrBlank()) {
                                append("\nAdmin Note: $adminNote")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Driver Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number (+91)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = vehicleNumber, onValueChange = { vehicleNumber = it }, label = { Text("Toto Number (e.g. WB-12-T-4821)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = vehicleModel, onValueChange = { vehicleModel = it }, label = { Text("Toto Model / Brand") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = area, onValueChange = { area = it }, label = { Text("Operating Area (West Bengal)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = licenseNumber, onValueChange = { licenseNumber = it }, label = { Text("License / Municipal Permit No.") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = aadhaarLast4, onValueChange = { aadhaarLast4 = it.take(4) }, label = { Text("ID Last 4 Digits (Optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            OutlinedButton(
                onClick = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.fillMaxWidth().testTag("pick_driver_doc_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (documentSummary.isBlank()) strings.pickDocumentPhoto else documentSummary)
            }

            Button(
                onClick = {
                    onSubmit(
                        fullName, phone, vehicleNumber, vehicleModel, area, licenseNumber, aadhaarLast4,
                        documentSummary.ifBlank { "Vehicle RC & Permit details declared" }
                    )
                },
                enabled = !busy && fullName.trim().length >= 2 && phone.trim().length >= 8 && vehicleNumber.trim().length >= 4 && licenseNumber.trim().length >= 4,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("submit_driver_verification_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(strings.submitVerification, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DriverActiveRideCard(
    ride: RideBooking,
    strings: TotoStrings,
    busy: Boolean,
    onAdvance: (RideStatus, Boolean) -> Unit
) {
    val nextAction: Pair<RideStatus, String>? = when (ride.statusEnum()) {
        RideStatus.ACCEPTED -> RideStatus.ARRIVING to strings.goingToPickup
        RideStatus.ARRIVING -> RideStatus.ARRIVED to strings.arrivedAtPickup
        RideStatus.ARRIVED -> RideStatus.STARTED to strings.startRide
        RideStatus.STARTED -> RideStatus.COMPLETED to strings.completeRide
        else -> null
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${strings.activeRide} · ${ride.passengerName}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                StatusPill(ride.status, statusColorFor(ride.status))
            }
            Text("Pickup: ${ride.pickupAddress}", style = MaterialTheme.typography.bodyMedium)
            Text("Drop: ${ride.destinationAddress}", style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "Est. Fare: ₹${ride.estimatedFareInr.toInt()} (${ride.distanceKm} km)",
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = NumericFontFamily),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            if (nextAction != null) {
                Button(
                    onClick = { onAdvance(nextAction.first, nextAction.first == RideStatus.COMPLETED) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("driver_advance_ride_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(nextAction.second, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
