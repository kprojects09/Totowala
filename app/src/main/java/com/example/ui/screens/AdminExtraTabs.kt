package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AdminLog
import com.example.data.model.FareCalculator
import com.example.data.model.FareSetting
import com.example.data.model.TicketStatus
import com.example.data.model.WebsiteSettings
import com.example.localization.TotoStrings
import com.example.ui.components.EmptyStateIllustrationCard
import com.example.ui.components.FareBreakdownCard
import com.example.ui.components.StatusPill
import com.example.ui.components.statusColorFor
import com.example.ui.viewmodel.AdminDashboardData
import com.example.ui.viewmodel.TotoViewModel
import com.example.ui.viewmodel.UiState

@Composable
fun AdminFareSettingsSection(
    viewModel: TotoViewModel,
    strings: TotoStrings
) {
    val fareListState by viewModel.fareSettingsState.collectAsStateWithLifecycle()
    val current = (fareListState as? UiState.Success)?.data?.firstOrNull() ?: FareSetting()

    var areaName by remember(current.areaName) { mutableStateOf(current.areaName) }
    var baseFare by remember(current.baseFareInr) { mutableStateOf(current.baseFareInr.toString()) }
    var perKm by remember(current.perKmRateInr) { mutableStateOf(current.perKmRateInr.toString()) }
    var minDist by remember(current.minDistanceKm) { mutableStateOf(current.minDistanceKm.toString()) }
    var waitingRate by remember(current.waitingChargePerMinInr) { mutableStateOf(current.waitingChargePerMinInr.toString()) }
    var serviceCharge by remember(current.serviceChargeInr) { mutableStateOf(current.serviceChargeInr.toString()) }
    var nightPercent by remember(current.nightChargePercent) { mutableStateOf(current.nightChargePercent.toString()) }
    var nightEnabled by remember(current.nightChargeEnabled) { mutableStateOf(current.nightChargeEnabled) }
    var waitingEnabled by remember(current.waitingChargeEnabled) { mutableStateOf(current.waitingChargeEnabled) }
    var serviceEnabled by remember(current.serviceChargeEnabled) { mutableStateOf(current.serviceChargeEnabled) }

    val draftSetting = FareSetting(
        id = "default",
        areaName = areaName.ifBlank { "West Bengal Standard" },
        baseFareInr = baseFare.toDoubleOrNull() ?: 20.0,
        perKmRateInr = perKm.toDoubleOrNull() ?: 12.0,
        minDistanceKm = minDist.toDoubleOrNull() ?: 1.0,
        waitingChargePerMinInr = waitingRate.toDoubleOrNull() ?: 2.0,
        serviceChargeInr = serviceCharge.toDoubleOrNull() ?: 5.0,
        nightChargePercent = nightPercent.toDoubleOrNull() ?: 20.0,
        nightChargeEnabled = nightEnabled,
        waitingChargeEnabled = waitingEnabled,
        serviceChargeEnabled = serviceEnabled,
        active = true
    )
    val preview = FareCalculator.calculate(22.5839, 88.3426, 22.5646, 88.3522, draftSetting)

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text(strings.fareSettings, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = areaName, onValueChange = { areaName = it }, label = { Text("Zone / Area Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = baseFare, onValueChange = { baseFare = it }, label = { Text("Base Fare (₹)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = perKm, onValueChange = { perKm = it }, label = { Text("Per KM (₹)") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = minDist, onValueChange = { minDist = it }, label = { Text("Min Dist (km)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = serviceCharge, onValueChange = { serviceCharge = it }, label = { Text("Service Fee (₹)") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = waitingRate, onValueChange = { waitingRate = it }, label = { Text("Wait / min (₹)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = nightPercent, onValueChange = { nightPercent = it }, label = { Text("Night Surge (%)") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    ToggleLine("Enable Service Charge", serviceEnabled) { serviceEnabled = it }
                    ToggleLine("Enable Waiting Charge", waitingEnabled) { waitingEnabled = it }
                    ToggleLine("Enable Night Charge (10 PM - 5 AM)", nightEnabled) { nightEnabled = it }
                    Button(
                        onClick = { viewModel.adminSaveFareSetting(draftSetting) },
                        modifier = Modifier.fillMaxWidth().testTag("admin_save_fare_button")
                    ) {
                        Text(strings.saveChanges)
                    }
                }
            }
        }
        item { Text("Live Preview (Howrah → Esplanade)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
        item { FareBreakdownCard(fare = preview, strings = strings) }
    }
}

@Composable
private fun ToggleLine(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun AdminPaymentsSection(
    data: AdminDashboardData,
    viewModel: TotoViewModel,
    strings: TotoStrings
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Text(strings.payments, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        item {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Text(strings.cashOnlyNotice, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
            }
        }
        if (data.payments.isEmpty()) {
            item { EmptyStateIllustrationCard(strings.noDataYet, "Completed ride payment records appear here.") }
        } else {
            items(data.payments, key = { it.id }) { p ->
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${p.transactionRef} · ₹${p.amountInr.toInt()}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            StatusPill(p.status, statusColorFor(p.status))
                        }
                        Text("Driver Earnings: ₹${p.driverEarningsInr.toInt()} · Platform Commission: ₹${p.platformCommissionInr.toInt()}", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (p.status != "CASH_CONFIRMED") {
                                Button(onClick = { viewModel.adminUpdatePaymentStatus(p.id, "CASH_CONFIRMED") }) {
                                    Text("Confirm Cash")
                                }
                            }
                            if (p.status != "REFUNDED") {
                                OutlinedButton(onClick = { viewModel.adminUpdatePaymentStatus(p.id, "REFUNDED") }) {
                                    Text("Mark Refunded")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminTicketsAndReviewsSection(
    data: AdminDashboardData,
    viewModel: TotoViewModel,
    strings: TotoStrings
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text(strings.supportTickets, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        if (data.tickets.isEmpty()) {
            item { EmptyStateIllustrationCard(strings.noDataYet, "Passenger and driver support tickets appear here.") }
        } else {
            items(data.tickets, key = { it.id }) { ticket ->
                var replyText by remember(ticket.id, ticket.adminReply) { mutableStateOf(ticket.adminReply) }
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${ticket.subject} (${ticket.userRole})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            StatusPill(ticket.status, statusColorFor(ticket.status))
                        }
                        Text("${ticket.userName}: ${ticket.description}", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(
                            value = replyText,
                            onValueChange = { replyText = it },
                            label = { Text("Admin Reply") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { viewModel.adminReplyTicket(ticket.id, TicketStatus.IN_PROGRESS, replyText) }) {
                                Text("In Progress")
                            }
                            Button(onClick = { viewModel.adminReplyTicket(ticket.id, TicketStatus.RESOLVED, replyText.ifBlank { "Resolved" }) }) {
                                Text("Resolve")
                            }
                        }
                    }
                }
            }
        }

        item { Text(strings.reviews, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        if (data.reviews.isEmpty()) {
            item { Text(strings.noDataYet, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(data.reviews, key = { it.id }) { rev ->
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(12.dp)) {
                        Text("${rev.passengerName} · ${rev.rating} ★", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (rev.comment.isNotBlank()) Text(rev.comment, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun AdminWebsiteSettingsSection(
    viewModel: TotoViewModel,
    strings: TotoStrings
) {
    val wsState by viewModel.websiteSettingsState.collectAsStateWithLifecycle()
    val current = (wsState as? UiState.Success)?.data ?: WebsiteSettings()

    var appName by remember(current.appName) { mutableStateOf(current.appName) }
    var tagline by remember(current.tagline) { mutableStateOf(current.tagline) }
    var email by remember(current.contactEmail) { mutableStateOf(current.contactEmail) }
    var phone by remember(current.contactPhone) { mutableStateOf(current.contactPhone) }
    var hours by remember(current.supportHours) { mutableStateOf(current.supportHours) }
    var about by remember(current.aboutText) { mutableStateOf(current.aboutText) }
    var terms by remember(current.termsText) { mutableStateOf(current.termsText) }
    var privacy by remember(current.privacyText) { mutableStateOf(current.privacyText) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Text(strings.websiteSettings, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = appName, onValueChange = { appName = it }, label = { Text("Brand Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = tagline, onValueChange = { tagline = it }, label = { Text("Tagline") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Support Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Support Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = hours, onValueChange = { hours = it }, label = { Text("Support Hours") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = about, onValueChange = { about = it }, label = { Text("About Us") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = terms, onValueChange = { terms = it }, label = { Text("Terms & Conditions") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = privacy, onValueChange = { privacy = it }, label = { Text("Privacy Policy") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            viewModel.adminSaveWebsiteSettings(
                                WebsiteSettings(
                                    appName = appName,
                                    tagline = tagline,
                                    contactEmail = email,
                                    contactPhone = phone,
                                    supportHours = hours,
                                    aboutText = about,
                                    termsText = terms,
                                    privacyText = privacy
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.saveChanges)
                    }
                }
            }
        }
    }
}

@Composable
fun AdminAuditLogsSection(
    logs: List<AdminLog>,
    strings: TotoStrings
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { Text(strings.auditLogs, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        if (logs.isEmpty()) {
            item { EmptyStateIllustrationCard(strings.noDataYet, "Admin actions are recorded immutably here.") }
        } else {
            items(logs, key = { it.id }) { log ->
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${log.action} · ${log.targetType}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(log.details, style = MaterialTheme.typography.bodySmall)
                        Text("By ${log.adminEmail} · Target: ${log.targetId}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
