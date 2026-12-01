package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ElectricRickshaw
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.model.DriverLocation
import com.example.data.model.FareCalculator
import com.example.data.model.RideBooking
import com.example.data.model.RideStatus
import com.example.data.model.UserRole
import com.example.data.model.WestBengalLocations
import com.example.localization.AppLanguage
import com.example.localization.TotoStrings
import com.example.ui.components.EmptyStateIllustrationCard
import com.example.ui.components.FareBreakdownCard
import com.example.ui.components.LiveTotoMap
import com.example.ui.components.MetricStatCard
import com.example.ui.components.PublicInfoShowcase
import com.example.ui.components.StatusPill
import com.example.ui.components.statusColorFor
import com.example.ui.theme.NumericFontFamily
import com.example.ui.theme.StarGold
import com.example.ui.theme.StatusBusy
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusOnline
import com.example.ui.viewmodel.TotoViewModel
import com.example.ui.viewmodel.UiState
import java.util.Locale

enum class PassengerTab { HOME, RIDES, SAVED_FARE, PROFILE }

@Composable
fun PassengerPanel(
    viewModel: TotoViewModel,
    strings: TotoStrings,
    language: AppLanguage,
    isAdmin: Boolean,
    onRequestLocationPermission: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var currentTab by remember { mutableStateOf(PassengerTab.HOME) }
    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val onlineDriversState by viewModel.onlineDriversState.collectAsStateWithLifecycle()
    val ridesState by viewModel.passengerRidesState.collectAsStateWithLifecycle()
    val savedPlacesState by viewModel.savedPlacesState.collectAsStateWithLifecycle()
    val ticketsState by viewModel.userTicketsState.collectAsStateWithLifecycle()
    val websiteState by viewModel.websiteSettingsState.collectAsStateWithLifecycle()
    val gps by viewModel.gpsState.collectAsStateWithLifecycle()
    val busyAction by viewModel.busyAction.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val allOnlineDrivers = (onlineDriversState as? UiState.Success)?.data.orEmpty().filter { it.isFresh() }
    val rides = (ridesState as? UiState.Success)?.data.orEmpty()
    val savedPlaces = (savedPlacesState as? UiState.Success)?.data.orEmpty()
    val tickets = (ticketsState as? UiState.Success)?.data.orEmpty()
    val website = (websiteState as? UiState.Success)?.data ?: com.example.data.model.WebsiteSettings()

    var radiusKm by remember { mutableDoubleStateOf(5.0) }
    var pickupLabel by remember { mutableStateOf(WestBengalLocations.hubs[0].nameEn) }
    var pickupLat by remember { mutableDoubleStateOf(WestBengalLocations.hubs[0].latitude) }
    var pickupLng by remember { mutableDoubleStateOf(WestBengalLocations.hubs[0].longitude) }
    var pickupArea by remember { mutableStateOf(WestBengalLocations.hubs[0].area) }

    var destLabel by remember { mutableStateOf(WestBengalLocations.hubs[1].nameEn) }
    var destLat by remember { mutableDoubleStateOf(WestBengalLocations.hubs[1].latitude) }
    var destLng by remember { mutableDoubleStateOf(WestBengalLocations.hubs[1].longitude) }

    var reviewRideTarget by remember { mutableStateOf<RideBooking?>(null) }

    val activeCenterLat = gps.latitude ?: pickupLat
    val activeCenterLng = gps.longitude ?: pickupLng

    val nearbyDrivers = remember(allOnlineDrivers, activeCenterLat, activeCenterLng, radiusKm) {
        allOnlineDrivers.filter {
            FareCalculator.haversineKm(activeCenterLat, activeCenterLng, it.latitude, it.longitude) <= radiusKm
        }
    }
    val availableNearby = nearbyDrivers.filter { !it.busy }
    val busyNearby = nearbyDrivers.filter { it.busy }
    val nearestKm = availableNearby.minOfOrNull {
        FareCalculator.haversineKm(activeCenterLat, activeCenterLng, it.latitude, it.longitude)
    }

    val activeRide = rides.firstOrNull { it.statusEnum().isActive() }
    val fareEstimate = remember(pickupLat, pickupLng, destLat, destLng, viewModel.fareSettingsState.collectAsStateWithLifecycle().value) {
        viewModel.calculateFare(pickupLat, pickupLng, destLat, destLng)
    }

    Column(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f)) {
            when (currentTab) {
                PassengerTab.HOME -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item { Spacer(Modifier.height(4.dp)) }

                        // Welcome & GPS Status Card
                        item {
                            Card(
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${strings.welcomeGreeting}, ${profile?.displayName ?: "Passenger"}",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = if (gps.latitude != null) {
                                                    String.format(Locale.US, "GPS: %.4f, %.4f (±%.0fm)", gps.latitude, gps.longitude, gps.accuracyMeters)
                                                } else {
                                                    "${strings.currentLocation}: $pickupLabel"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        StatusPill(
                                            text = if (gps.permissionGranted) strings.gpsActive else strings.gpsPermissionNeeded,
                                            color = if (gps.permissionGranted) StatusOnline else StatusBusy
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (!gps.permissionGranted) {
                                            Button(
                                                onClick = onRequestLocationPermission,
                                                modifier = Modifier.testTag("grant_gps_button"),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Icon(Icons.Default.GpsFixed, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(strings.grantGpsPermission)
                                            }
                                        } else {
                                            OutlinedButton(
                                                onClick = {
                                                    viewModel.locationTracker.requestSingleFix { lat, lng, _ ->
                                                        pickupLat = lat
                                                        pickupLng = lng
                                                        pickupLabel = "My GPS (${String.format(Locale.US, "%.4f, %.4f", lat, lng)})"
                                                    }
                                                },
                                                modifier = Modifier.testTag("use_current_location_button"),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(strings.refreshLocation)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Active Ride Tracker Card (if any ride is currently in progress)
                        if (activeRide != null) {
                            item {
                                ActivePassengerRideCard(
                                    ride = activeRide,
                                    strings = strings,
                                    onCancel = { viewModel.cancelRide(activeRide, "Cancelled by passenger") }
                                )
                            }
                        }

                        // Radius Filter Row
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(strings.liveTotoMap, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(1.0, 2.0, 5.0, 10.0).forEach { r ->
                                        FilterChip(
                                            selected = radiusKm == r,
                                            onClick = { radiusKm = r },
                                            label = { Text("${r.toInt()} km", style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }
                        }

                        // Live Toto Map
                        item {
                            LiveTotoMap(
                                centerLat = activeCenterLat,
                                centerLng = activeCenterLng,
                                radiusKm = radiusKm,
                                drivers = nearbyDrivers,
                                destinationLat = destLat,
                                destinationLng = destLng,
                                destinationLabel = destLabel,
                                onRefreshLocation = {
                                    if (gps.permissionGranted) viewModel.locationTracker.requestSingleFix()
                                    else onRequestLocationPermission()
                                }
                            )
                        }

                        // Nearby Toto Statistics
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MetricStatCard(
                                    label = strings.availableNearby,
                                    value = availableNearby.size.toString(),
                                    icon = Icons.Default.ElectricRickshaw,
                                    accent = StatusOnline,
                                    modifier = Modifier.weight(1f)
                                )
                                MetricStatCard(
                                    label = strings.nearestToto,
                                    value = if (nearestKm != null) String.format(Locale.US, "%.1f km", nearestKm) else "--",
                                    icon = Icons.Default.LocationOn,
                                    accent = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                MetricStatCard(
                                    label = strings.busyDrivers,
                                    value = busyNearby.size.toString(),
                                    icon = Icons.Default.DirectionsCar,
                                    accent = StatusBusy,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        if (availableNearby.isEmpty()) {
                            item {
                                EmptyStateIllustrationCard(
                                    title = strings.noNearbyDrivers,
                                    subtitle = strings.noNearbyDriversHint
                                )
                            }
                        }

                        // Pickup & Destination Search + West Bengal Hubs
                        item {
                            Card(
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(strings.fareEstimator, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    OutlinedTextField(
                                        value = pickupLabel,
                                        onValueChange = { pickupLabel = it },
                                        label = { Text(strings.pickupLocation) },
                                        leadingIcon = { Icon(Icons.Default.MyLocation, contentDescription = null) },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("pickup_input")
                                    )
                                    OutlinedTextField(
                                        value = destLabel,
                                        onValueChange = { destLabel = it },
                                        label = { Text(strings.destinationLocation) },
                                        leadingIcon = { Icon(Icons.Default.Place, contentDescription = null) },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("destination_input")
                                    )
                                    Text("West Bengal Hubs (Tap to set Destination):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(WestBengalLocations.hubs) { hub ->
                                            val label = if (language == AppLanguage.BENGALI) hub.nameBn else hub.nameEn
                                            FilterChip(
                                                selected = destLabel == hub.nameEn || destLabel == hub.nameBn,
                                                onClick = {
                                                    destLabel = label
                                                    destLat = hub.latitude
                                                    destLng = hub.longitude
                                                    pickupArea = hub.area
                                                },
                                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                    if (savedPlaces.isNotEmpty()) {
                                        Text(strings.savedPlaces, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(savedPlaces) { sp ->
                                                FilterChip(
                                                    selected = destLabel == sp.address,
                                                    onClick = {
                                                        destLabel = sp.address
                                                        destLat = sp.latitude
                                                        destLng = sp.longitude
                                                    },
                                                    label = { Text(sp.label, style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Fare Breakdown & Request Toto Button
                        item {
                            FareBreakdownCard(fare = fareEstimate, strings = strings)
                        }

                        item {
                            Button(
                                onClick = {
                                    viewModel.requestRide(
                                        pickupAddress = pickupLabel,
                                        pickupLat = activeCenterLat,
                                        pickupLng = activeCenterLng,
                                        destinationAddress = destLabel,
                                        destinationLat = destLat,
                                        destinationLng = destLng,
                                        area = pickupArea,
                                        fare = fareEstimate
                                    )
                                },
                                enabled = !busyAction && activeRide == null && pickupLabel.isNotBlank() && destLabel.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("request_toto_button"),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(Icons.Default.ElectricRickshaw, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${strings.requestToto} · ₹${fareEstimate.totalFareInr.toInt()}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                }

                PassengerTab.RIDES -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text(strings.rides, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                        if (rides.isEmpty()) {
                            item {
                                EmptyStateIllustrationCard(
                                    title = strings.noDataYet,
                                    subtitle = "Your booked toto trips will appear here with fare details and ratings."
                                )
                            }
                        } else {
                            items(rides, key = { it.id }) { ride ->
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            StatusPill(text = ride.status, color = statusColorFor(ride.status))
                                            Text(
                                                text = "₹${ride.finalFareInr.toInt()}",
                                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = NumericFontFamily),
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Text("${ride.pickupAddress} → ${ride.destinationAddress}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "${ride.distanceKm} km · ${ride.estimatedDurationMin} min · ${ride.paymentMethod}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (ride.driverName.isNotBlank()) {
                                            Text(
                                                text = "Driver: ${ride.driverName} (${ride.vehicleNumber})",
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                        if (ride.statusEnum() == RideStatus.COMPLETED && ride.driverId.isNotBlank()) {
                                            OutlinedButton(
                                                onClick = { reviewRideTarget = ride },
                                                modifier = Modifier.testTag("rate_ride_${ride.id}"),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Icon(Icons.Default.Star, contentDescription = null, tint = StarGold, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(strings.rateDriver)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                PassengerTab.SAVED_FARE -> {
                    SavedPlacesAndFareScreen(
                        strings = strings,
                        savedPlaces = savedPlaces,
                        viewModel = viewModel,
                        onPickDestination = { address, lat, lng ->
                            destLabel = address
                            destLat = lat
                            destLng = lng
                            currentTab = PassengerTab.HOME
                        }
                    )
                }

                PassengerTab.PROFILE -> {
                    PassengerProfileAndSupportTab(
                        viewModel = viewModel,
                        strings = strings,
                        profile = profile,
                        tickets = tickets,
                        website = website,
                        isAdmin = isAdmin,
                        onSignOut = onSignOut
                    )
                }
            }
        }

        NavigationBar {
            NavigationBarItem(
                selected = currentTab == PassengerTab.HOME,
                onClick = { currentTab = PassengerTab.HOME },
                icon = { Icon(Icons.Default.Home, contentDescription = strings.home) },
                label = { Text(strings.home, maxLines = 1) },
                modifier = Modifier.testTag("nav_passenger_home")
            )
            NavigationBarItem(
                selected = currentTab == PassengerTab.RIDES,
                onClick = { currentTab = PassengerTab.RIDES },
                icon = { Icon(Icons.Default.History, contentDescription = strings.rides) },
                label = { Text(strings.rides, maxLines = 1) },
                modifier = Modifier.testTag("nav_passenger_rides")
            )
            NavigationBarItem(
                selected = currentTab == PassengerTab.SAVED_FARE,
                onClick = { currentTab = PassengerTab.SAVED_FARE },
                icon = { Icon(Icons.Default.Map, contentDescription = strings.savedFare) },
                label = { Text(strings.savedFare, maxLines = 1) },
                modifier = Modifier.testTag("nav_passenger_saved")
            )
            NavigationBarItem(
                selected = currentTab == PassengerTab.PROFILE,
                onClick = { currentTab = PassengerTab.PROFILE },
                icon = { Icon(Icons.Default.Person, contentDescription = strings.profile) },
                label = { Text(strings.profile, maxLines = 1) },
                modifier = Modifier.testTag("nav_passenger_profile")
            )
        }
    }

    reviewRideTarget?.let { target ->
        var stars by remember { mutableIntStateOf(5) }
        var comment by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reviewRideTarget = null },
            title = { Text(strings.rateDriver) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${target.driverName} (${target.vehicleNumber})")
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..5).forEach { s ->
                            IconButton(onClick = { stars = s }) {
                                Icon(
                                    Icons.Default.Star,
                                    contentDescription = "$s stars",
                                    tint = if (s <= stars) StarGold else MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text("Comment (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.submitReview(target, stars, comment)
                    reviewRideTarget = null
                }) {
                    Text(strings.submitReview)
                }
            },
            dismissButton = {
                TextButton(onClick = { reviewRideTarget = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun ActivePassengerRideCard(
    ride: RideBooking,
    strings: TotoStrings,
    onCancel: () -> Unit
) {
    val canCancel = ride.statusEnum() in listOf(
        RideStatus.REQUESTED, RideStatus.ACCEPTED, RideStatus.ARRIVING, RideStatus.ARRIVED
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.activeRide, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                StatusPill(text = ride.status, color = statusColorFor(ride.status))
            }
            Text("${ride.pickupAddress} → ${ride.destinationAddress}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            if (ride.driverId.isBlank()) {
                Text(strings.waitingForDriver, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(
                    text = "Assigned Driver: ${ride.driverName} · ${ride.vehicleNumber}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "₹${ride.estimatedFareInr.toInt()} · ${ride.distanceKm} km · ${ride.estimatedDurationMin} min",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = NumericFontFamily),
                    fontWeight = FontWeight.Bold
                )
                if (canCancel) {
                    OutlinedButton(
                        onClick = onCancel,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError),
                        modifier = Modifier.testTag("cancel_active_ride_button")
                    ) {
                        Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.cancelRide)
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedPlacesAndFareScreen(
    strings: TotoStrings,
    savedPlaces: List<com.example.data.model.SavedPlace>,
    viewModel: TotoViewModel,
    onPickDestination: (String, Double, Double) -> Unit
) {
    var label by remember { mutableStateOf("") }
    var selectedHubIndex by remember { mutableIntStateOf(0) }
    var waitingMin by remember { mutableIntStateOf(0) }
    var fromIdx by remember { mutableIntStateOf(0) }
    var toIdx by remember { mutableIntStateOf(2) }

    val fromHub = WestBengalLocations.hubs[fromIdx]
    val toHub = WestBengalLocations.hubs[toIdx]
    val calc = viewModel.calculateFare(fromHub.latitude, fromHub.longitude, toHub.latitude, toHub.longitude, waitingMin)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(strings.fareEstimator, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${strings.pickupLocation}: ${fromHub.nameEn}", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(WestBengalLocations.hubs.indices.toList()) { idx ->
                            FilterChip(
                                selected = fromIdx == idx,
                                onClick = { fromIdx = idx },
                                label = { Text(WestBengalLocations.hubs[idx].nameEn.take(18), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Text("${strings.destinationLocation}: ${toHub.nameEn}", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(WestBengalLocations.hubs.indices.toList()) { idx ->
                            FilterChip(
                                selected = toIdx == idx,
                                onClick = { toIdx = idx },
                                label = { Text(WestBengalLocations.hubs[idx].nameEn.take(18), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${strings.waitingCharge}: $waitingMin min", style = MaterialTheme.typography.labelMedium)
                        listOf(0, 5, 10, 15).forEach { w ->
                            FilterChip(selected = waitingMin == w, onClick = { waitingMin = w }, label = { Text("${w}m") })
                        }
                    }
                }
            }
        }
        item { FareBreakdownCard(fare = calc, strings = strings) }
        item {
            Text(strings.savedPlaces, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Label (e.g., Home, Office, Station)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(WestBengalLocations.hubs.indices.toList()) { idx ->
                            FilterChip(
                                selected = selectedHubIndex == idx,
                                onClick = { selectedHubIndex = idx },
                                label = { Text(WestBengalLocations.hubs[idx].nameEn.take(16), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Button(
                        onClick = {
                            val h = WestBengalLocations.hubs[selectedHubIndex]
                            viewModel.addSavedPlace(
                                label = label.ifBlank { h.area },
                                address = h.nameEn,
                                lat = h.latitude,
                                lng = h.longitude,
                                favorite = true
                            )
                            label = ""
                        },
                        modifier = Modifier.fillMaxWidth().testTag("save_place_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.addSavedPlace)
                    }
                }
            }
        }
        items(savedPlaces, key = { it.id }) { place ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPickDestination(place.address, place.latitude, place.longitude) }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(place.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(place.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { viewModel.deleteSavedPlace(place.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete place")
                    }
                }
            }
        }
    }
}

@Composable
private fun PassengerProfileAndSupportTab(
    viewModel: TotoViewModel,
    strings: TotoStrings,
    profile: com.example.data.model.UserProfile?,
    tickets: List<com.example.data.model.SupportTicket>,
    website: com.example.data.model.WebsiteSettings,
    isAdmin: Boolean,
    onSignOut: () -> Unit
) {
    var name by remember(profile?.displayName) { mutableStateOf(profile?.displayName ?: "") }
    var phone by remember(profile?.phone) { mutableStateOf(profile?.phone ?: "") }
    var area by remember(profile?.area) { mutableStateOf(profile?.area ?: "Howrah") }

    var ticketSubject by remember { mutableStateOf("") }
    var ticketDesc by remember { mutableStateOf("") }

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
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(profile?.email ?: "", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone (+91)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = area, onValueChange = { area = it }, label = { Text("Area (West Bengal)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = { viewModel.updateProfile(name, phone, area) },
                        modifier = Modifier.fillMaxWidth().testTag("save_profile_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(strings.saveChanges)
                    }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Switch Panel / Role", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { viewModel.switchPanel(UserRole.DRIVER) }, modifier = Modifier.weight(1f)) {
                            Text(strings.driverMode)
                        }
                        if (isAdmin) {
                            Button(onClick = { viewModel.switchPanel(UserRole.ADMIN) }, modifier = Modifier.weight(1f)) {
                                Text(strings.adminPanel)
                            }
                        }
                    }
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.SupportAgent, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(strings.reportProblem, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    OutlinedTextField(value = ticketSubject, onValueChange = { ticketSubject = it }, label = { Text("Subject") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = ticketDesc, onValueChange = { ticketDesc = it }, label = { Text("Describe issue or question") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            viewModel.submitSupportTicket(ticketSubject, ticketDesc)
                            ticketSubject = ""
                            ticketDesc = ""
                        },
                        enabled = ticketSubject.trim().length >= 3 && ticketDesc.trim().length >= 5,
                        modifier = Modifier.fillMaxWidth().testTag("submit_ticket_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(strings.submitTicket)
                    }
                    tickets.forEach { t ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(t.subject, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    StatusPill(t.status, statusColorFor(t.status))
                                }
                                Text(t.description, style = MaterialTheme.typography.bodySmall)
                                if (t.adminReply.isNotBlank()) {
                                    Text("Admin Reply: ${t.adminReply}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
        item { PublicInfoShowcase(strings = strings, settings = website) }
        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusError),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("sign_out_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(strings.signOut, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
