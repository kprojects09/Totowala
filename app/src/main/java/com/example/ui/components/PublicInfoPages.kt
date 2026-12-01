package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.WebsiteSettings
import com.example.localization.TotoStrings

enum class PublicInfoSection {
    HOW_IT_WORKS, ABOUT, CONTACT, PRIVACY, TERMS, FAQ
}

@Composable
fun PublicInfoShowcase(
    strings: TotoStrings,
    settings: WebsiteSettings = WebsiteSettings(),
    modifier: Modifier = Modifier
) {
    var selected by remember { mutableStateOf(PublicInfoSection.HOW_IT_WORKS) }

    val tabs = listOf(
        PublicInfoSection.HOW_IT_WORKS to strings.howItWorks,
        PublicInfoSection.ABOUT to strings.aboutUs,
        PublicInfoSection.CONTACT to strings.contactUs,
        PublicInfoSection.PRIVACY to strings.privacyPolicy,
        PublicInfoSection.TERMS to strings.termsConditions,
        PublicInfoSection.FAQ to strings.faq
    )

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tabs) { (sec, label) ->
                FilterChip(
                    selected = selected == sec,
                    onClick = { selected = sec },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (selected) {
                    PublicInfoSection.HOW_IT_WORKS -> {
                        InfoHeader(Icons.Default.LocationOn, strings.howItWorks)
                        StepLine("1", "GPS / Pickup", "Share your real GPS location or pick a West Bengal hub (Howrah, Kolkata, Salt Lake, Barasat, Durgapur, Siliguri).")
                        StepLine("2", "Live Map & Fare", "Inspect verified online totos within 1–10 km and preview transparent INR fares before booking.")
                        StepLine("3", "Verified Dispatch", "One verified driver accepts your ride atomically with live status updates from pickup to completion.")
                        Spacer(Modifier.height(4.dp))
                        InfoHeader(Icons.Default.GppGood, strings.safetyPrivacy)
                        Text(
                            text = "Every driver passes Admin document verification before going online. Going offline immediately stops GPS sharing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    PublicInfoSection.ABOUT -> {
                        InfoHeader(Icons.Default.Info, strings.aboutUs)
                        Text(settings.aboutText, style = MaterialTheme.typography.bodyMedium)
                    }
                    PublicInfoSection.CONTACT -> {
                        InfoHeader(Icons.Default.Call, strings.contactUs)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Email, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(settings.contactEmail, style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Call, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(settings.contactPhone, style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(settings.supportHours, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    PublicInfoSection.PRIVACY -> {
                        InfoHeader(Icons.Default.Policy, strings.privacyPolicy)
                        Text(settings.privacyText, style = MaterialTheme.typography.bodyMedium)
                    }
                    PublicInfoSection.TERMS -> {
                        InfoHeader(Icons.Default.VerifiedUser, strings.termsConditions)
                        Text(settings.termsText, style = MaterialTheme.typography.bodyMedium)
                    }
                    PublicInfoSection.FAQ -> {
                        InfoHeader(Icons.AutoMirrored.Filled.HelpOutline, strings.faq)
                        FaqItem("How do drivers get verified?", "Drivers submit vehicle & license details in Driver Mode. Online duty unlocks only after Admin approval.")
                        FaqItem("Can one account be both Passenger and Driver?", "Yes! Switch roles anytime from your Profile or top role bar.")
                        FaqItem("How are fares calculated?", "Fares follow the Admin-configured West Bengal base fare, per-km rate, waiting, service, and night rules.")
                        FaqItem("Is my GPS shared when offline?", "No. Turning offline immediately stops GPS tracking and hides your coordinates.")
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoHeader(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StepLine(num: String, title: String, desc: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "$num.",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FaqItem(q: String, a: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(q, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(a, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
