package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ElectricRickshaw
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AccountStatus
import com.example.data.model.DriverVerificationStatus
import com.example.data.model.RideStatus
import com.example.data.model.WestBengalLocations
import com.example.localization.TotoStrings
import com.example.ui.components.EmptyStateIllustrationCard
import com.example.ui.components.HorizontalBarAnalyticsChart
import com.example.ui.components.LiveTotoMap
import com.example.ui.components.MetricStatCard
import com.example.ui.components.StatusPill
import com.example.ui.components.statusColorFor
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.NumericFontFamily
import com.example.ui.theme.StatusBusy
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusOffline
import com.example.ui.theme.StatusOnline
import com.example.ui.viewmodel.TotoViewModel

enum class AdminSection {
    OVERVIEW, LIVE_MAP, DRIVERS, PASSENGERS, RIDES, FARES, PAYMENTS, TICKETS, WEBSITE, LOGS
}

@Composable
fun AdminPanel(
    viewModel: TotoViewModel,
    strings: TotoStrings,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val data by viewModel.adminData.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var section by remember { mutableStateOf(AdminSection.OVERVIEW) }

    val sectionTabs = listOf(
        AdminSection.OVERVIEW to strings.overview,
        AdminSection.LIVE_MAP to strings.liveTotoMap,
        AdminSection.DRIVERS to "${strings.drivers} (${data.drivers.size})",
        AdminSection.PASSENGERS to "${strings.passengers} (${data.users.size})",
        AdminSection.RIDES to "${strings.rides} (${data.rides.size})",
        AdminSection.FARES to strings.fareSettings,
        AdminSection.PAYMENTS to strings.payments,
        AdminSection.TICKETS to "${strings.supportTickets} (${data.tickets.count { it.status == "OPEN" }})",
        AdminSection.WEBSITE to strings.websiteSettings,
        AdminSection.LOGS to strings.auditLogs
    )

    fun shareCsv(title: String, csvBody: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, csvBody)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Collapsible-style Horizontal Admin Navigation Strip
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            LazyRow(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sectionTabs) { (sec, label) ->
                    FilterChip(
                        selected = section == sec,
                        onClick = { section = sec },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("admin_tab_${sec.name.lowercase()}")
                    )
                }
            }
        }

        when (section) {
            AdminSection.OVERVIEW -> {
                val verifiedDrivers = data.drivers.count { it.verificationEnum() == DriverVerificationStatus.APPROVED }
                val pendingDrivers = data.drivers.count { it.verificationEnum() == DriverVerificationStatus.PENDING }
                val onlineTotos = data.drivers.count { it.online }
                val offlineDrivers = data.drivers.count { !it.online }
                val completedRides = data.rides.count { it.statusEnum() == RideStatus.COMPLETED }
                val cancelledRides = data.rides.count { it.statusEnum() == RideStatus.CANCELLED }
                val totalRideValue = data.rides.filter { it.statusEnum() == RideStatus.COMPLETED }.sumOf { it.finalFareInr }
                val areaCounts = data.rides.groupingBy { it.area.ifBlank { "West Bengal" } }.eachCount()

                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Text("Admin Operations Overview", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricStatCard(strings.passengers, data.users.size.toString(), Icons.Default.People, StatusInfo, Modifier.weight(1f))
                            MetricStatCard(strings.drivers, data.drivers.size.toString(), Icons.Default.ElectricRickshaw, EmeraldPrimary, Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricStatCard(strings.verifiedLabel, verifiedDrivers.toString(), Icons.Default.VerifiedUser, StatusOnline, Modifier.weight(1f))
                            MetricStatCard(strings.pendingLabel, pendingDrivers.toString(), Icons.Default.Assessment, StatusBusy, Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricStatCard("Online / Offline", "$onlineTotos / $offlineDrivers", Icons.Default.DirectionsCar, StatusOnline, Modifier.weight(1f))
                            MetricStatCard("Ride Value (INR)", "₹${totalRideValue.toInt()}", Icons.Default.AccountBalanceWallet, EmeraldPrimary, Modifier.weight(1f))
                        }
                    }
                    item {
                        HorizontalBarAnalyticsChart(
                            title = "Ride Status Analytics",
                            entries = listOf(
                                Triple("Requested", data.rides.count { it.statusEnum() == RideStatus.REQUESTED }, StatusBusy),
                                Triple("Active / Accepted", data.rides.count { it.statusEnum() in listOf(RideStatus.ACCEPTED, RideStatus.ARRIVING, RideStatus.ARRIVED, RideStatus.STARTED) }, StatusInfo),
                                Triple("Completed", completedRides, StatusOnline),
                                Triple("Cancelled", cancelledRides, StatusError)
                            ),
                            emptyMessage = strings.noDataYet
                        )
                    }
                    item {
                        HorizontalBarAnalyticsChart(
                            title = "Area Demand (West Bengal)",
                            entries = areaCounts.entries.sortedByDescending { it.value }.take(6).map {
                                Triple(it.key, it.value, EmeraldPrimary)
                            },
                            emptyMessage = strings.noDataYet
                        )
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

            AdminSection.LIVE_MAP -> {
                var filter by remember { mutableStateOf("ALL") }
                val filteredLocations = data.locations.filter { loc ->
                    when (filter) {
                        "ONLINE" -> loc.online
                        "OFFLINE" -> !loc.online
                        "AVAILABLE" -> loc.online && !loc.busy
                        "BUSY" -> loc.online && loc.busy
                        "VERIFIED" -> loc.verified
                        else -> true
                    }
                }
                val centerLat = filteredLocations.firstOrNull()?.latitude ?: WestBengalLocations.hubs[0].latitude
                val centerLng = filteredLocations.firstOrNull()?.longitude ?: WestBengalLocations.hubs[0].longitude

                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf("ALL", "ONLINE", "OFFLINE", "AVAILABLE", "BUSY", "VERIFIED")) { f ->
                                FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f) })
                            }
                        }
                    }
                    item {
                        LiveTotoMap(
                            centerLat = centerLat,
                            centerLng = centerLng,
                            radiusKm = 10.0,
                            drivers = filteredLocations,
                            mapHeight = 340.dp,
                            onRefreshLocation = {}
                        )
                    }
                    if (filteredLocations.isEmpty()) {
                        item { EmptyStateIllustrationCard(strings.noDataYet, "No matching driver locations in Firestore.") }
                    } else {
                        items(filteredLocations, key = { it.driverId }) { loc ->
                            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text(loc.driverName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("${loc.vehicleNumber} · ${loc.area}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    StatusPill(
                                        text = if (!loc.online) "OFFLINE" else if (loc.busy) "BUSY" else "AVAILABLE",
                                        color = if (!loc.online) StatusOffline else if (loc.busy) StatusBusy else StatusOnline
                                    )
                                }
                            }
                        }
                    }
                }
            }

            AdminSection.DRIVERS -> {
                var query by remember { mutableStateOf("") }
                var statusFilter by remember { mutableStateOf("ALL") }
                val filteredDrivers = data.drivers.filter { d ->
                    (statusFilter == "ALL" || d.verificationStatus == statusFilter) &&
                        (query.isBlank() || d.fullName.contains(query, true) || d.vehicleNumber.contains(query, true) || d.area.contains(query, true))
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Drivers & Verification", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            OutlinedButton(onClick = {
                                val csv = buildString {
                                    appendLine("DriverId,Name,Phone,Vehicle,Area,Verification,AccountStatus,CompletedRides")
                                    filteredDrivers.forEach {
                                        appendLine("${it.driverId},\"${it.fullName}\",${it.phone},${it.vehicleNumber},\"${it.area}\",${it.verificationStatus},${it.accountStatus},${it.completedRides}")
                                    }
                                }
                                shareCsv("TotoFinder_Drivers.csv", csv)
                            }) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.exportCsv)
                            }
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { Text("Search name, vehicle, or area") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf("ALL", "PENDING", "APPROVED", "REJECTED", "RESUBMIT_REQUIRED")) { sf ->
                                FilterChip(selected = statusFilter == sf, onClick = { statusFilter = sf }, label = { Text(sf) })
                            }
                        }
                    }
                    if (filteredDrivers.isEmpty()) {
                        item { EmptyStateIllustrationCard(strings.noDataYet, "Driver applications will appear here for Admin verification.") }
                    } else {
                        items(filteredDrivers, key = { it.driverId }) { drv ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(drv.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        StatusPill(drv.verificationStatus, statusColorFor(drv.verificationStatus))
                                    }
                                    Text("${drv.vehicleNumber} (${drv.vehicleModel}) · ${drv.area}", style = MaterialTheme.typography.bodySmall)
                                    Text("Phone: ${drv.phone} · License: ${drv.licenseNumber}", style = MaterialTheme.typography.bodySmall)
                                    Text("Docs: ${drv.documentSummary}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Rides: ${drv.completedRides} · Earnings: ₹${drv.totalEarningsInr.toInt()} · Account: ${drv.accountStatus}", style = MaterialTheme.typography.labelSmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Button(
                                            onClick = { viewModel.adminVerifyDriver(drv.driverId, DriverVerificationStatus.APPROVED, "Verified by Admin") },
                                            modifier = Modifier.weight(1f).testTag("admin_approve_${drv.driverId}")
                                        ) {
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(strings.approve, maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.adminVerifyDriver(drv.driverId, DriverVerificationStatus.REJECTED, "Documents unclear or invalid") },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(strings.reject, maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val next = if (drv.accountStatusEnum() == AccountStatus.ACTIVE) AccountStatus.SUSPENDED else AccountStatus.ACTIVE
                                                viewModel.adminSetDriverAccountStatus(drv.driverId, next)
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(if (drv.accountStatusEnum() == AccountStatus.ACTIVE) strings.suspend else strings.reactivate, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AdminSection.PASSENGERS -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item { Text("Registered Passengers", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                    if (data.users.isEmpty()) {
                        item { EmptyStateIllustrationCard(strings.noDataYet, "Registered passengers appear here.") }
                    } else {
                        items(data.users, key = { it.userId }) { u ->
                            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(u.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("${u.email} · ${u.area}", style = MaterialTheme.typography.bodySmall)
                                        StatusPill(u.accountStatus, statusColorFor(u.accountStatus))
                                    }
                                    OutlinedButton(onClick = {
                                        val next = if (u.statusEnum() == AccountStatus.ACTIVE) AccountStatus.SUSPENDED else AccountStatus.ACTIVE
                                        viewModel.adminSetUserAccountStatus(u.userId, next)
                                    }) {
                                        Text(if (u.statusEnum() == AccountStatus.ACTIVE) strings.suspend else strings.reactivate)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AdminSection.RIDES -> {
                var statusFilter by remember { mutableStateOf("ALL") }
                val filteredRides = data.rides.filter { statusFilter == "ALL" || it.status == statusFilter }

                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Ride Management", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            OutlinedButton(onClick = {
                                val csv = buildString {
                                    appendLine("RideId,Passenger,Driver,Pickup,Destination,DistanceKm,FareInr,Status")
                                    filteredRides.forEach {
                                        appendLine("${it.id},\"${it.passengerName}\",\"${it.driverName}\",\"${it.pickupAddress}\",\"${it.destinationAddress}\",${it.distanceKm},${it.finalFareInr},${it.status}")
                                    }
                                }
                                shareCsv("TotoFinder_Rides.csv", csv)
                            }) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.exportCsv)
                            }
                        }
                    }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf("ALL", "REQUESTED", "ACCEPTED", "STARTED", "COMPLETED", "CANCELLED")) { sf ->
                                FilterChip(selected = statusFilter == sf, onClick = { statusFilter = sf }, label = { Text(sf) })
                            }
                        }
                    }
                    if (filteredRides.isEmpty()) {
                        item { EmptyStateIllustrationCard(strings.noDataYet, "Rides recorded in Firestore will appear here.") }
                    } else {
                        items(filteredRides, key = { it.id }) { ride ->
                            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        StatusPill(ride.status, statusColorFor(ride.status))
                                        Text("₹${ride.finalFareInr.toInt()}", style = MaterialTheme.typography.titleMedium.copy(fontFamily = NumericFontFamily), fontWeight = FontWeight.Bold)
                                    }
                                    Text("${ride.pickupAddress} → ${ride.destinationAddress}", style = MaterialTheme.typography.titleSmall)
                                    Text("Passenger: ${ride.passengerName} · Driver: ${ride.driverName.ifBlank { "Unassigned" }}", style = MaterialTheme.typography.bodySmall)
                                    if (ride.statusEnum().isActive()) {
                                        OutlinedButton(onClick = { viewModel.adminCancelRide(ride.id, "Admin intervention") }) {
                                            Text("Cancel Ride")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AdminSection.FARES -> AdminFareSettingsSection(viewModel = viewModel, strings = strings)
            AdminSection.PAYMENTS -> AdminPaymentsSection(data = data, viewModel = viewModel, strings = strings)
            AdminSection.TICKETS -> AdminTicketsAndReviewsSection(data = data, viewModel = viewModel, strings = strings)
            AdminSection.WEBSITE -> AdminWebsiteSettingsSection(viewModel = viewModel, strings = strings)
            AdminSection.LOGS -> AdminAuditLogsSection(logs = data.logs, strings = strings)
        }
    }
}
