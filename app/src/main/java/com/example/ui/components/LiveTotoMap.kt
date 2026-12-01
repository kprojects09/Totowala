package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ElectricRickshaw
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.DriverLocation
import com.example.data.model.FareCalculator
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.StarGold
import com.example.ui.theme.StatusBusy
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusOffline
import com.example.ui.theme.StatusOnline
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot

@Composable
fun LiveTotoMap(
    centerLat: Double,
    centerLng: Double,
    radiusKm: Double,
    drivers: List<DriverLocation>,
    destinationLat: Double? = null,
    destinationLng: Double? = null,
    destinationLabel: String? = null,
    mapHeight: Dp = 290.dp,
    onRefreshLocation: () -> Unit,
    modifier: Modifier = Modifier
) {
    var zoomFactor by remember { mutableFloatStateOf(1.0f) }
    var selectedDriver by remember { mutableStateOf<DriverLocation?>(null) }
    var markerPositions by remember { mutableStateOf<List<Pair<DriverLocation, Offset>>>(emptyList()) }

    val pulse by rememberInfiniteTransition(label = "gps_pulse").animateFloat(
        initialValue = 12f,
        targetValue = 32f,
        animationSpec = infiniteRepeatable(tween(1500), RepeatMode.Restart),
        label = "pulse_radius"
    )
    val pulseAlpha by rememberInfiniteTransition(label = "gps_alpha").animateFloat(
        initialValue = 0.45f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(1500), RepeatMode.Restart),
        label = "pulse_alpha"
    )

    val isDark = MaterialTheme.colorScheme.background.red < 0.2f
    val mapBgTop = if (isDark) Color(0xFF0E221D) else Color(0xFFEAF6F1)
    val mapBgBottom = if (isDark) Color(0xFF091714) else Color(0xFFD9EFE6)
    val roadColor = if (isDark) Color(0xFF1F3E36) else Color(0xFFFFFFFF)
    val riverColor = if (isDark) Color(0xFF0F2F3C) else Color(0xFFCDEBF7)
    val ringColor = if (isDark) EmeraldBright.copy(alpha = 0.35f) else EmeraldPrimary.copy(alpha = 0.3f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(mapHeight)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(mapBgTop, mapBgBottom)))
            .testTag("live_toto_map")
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(drivers, centerLat, centerLng, radiusKm, zoomFactor) {
                    detectTapGestures { tapOffset ->
                        val hit = markerPositions.minByOrNull { (_, pos) ->
                            hypot(tapOffset.x - pos.x, tapOffset.y - pos.y)
                        }
                        selectedDriver = if (hit != null && hypot(tapOffset.x - hit.second.x, tapOffset.y - hit.second.y) < 52f) {
                            hit.first
                        } else null
                    }
                }
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val effectiveKm = (radiusKm / zoomFactor).coerceIn(0.4, 30.0)
            val pxPerKm = (minOf(size.width, size.height) * 0.42f) / effectiveKm.toFloat()

            fun project(lat: Double, lng: Double): Offset {
                val dLatKm = (lat - centerLat) * 111.0
                val dLngKm = (lng - centerLng) * 111.0 * cos(Math.toRadians(centerLat))
                return Offset(
                    x = cx + (dLngKm * pxPerKm).toFloat(),
                    y = cy - (dLatKm * pxPerKm).toFloat()
                )
            }

            // Stylized Hooghly river & arterial grid cues
            drawLine(
                color = riverColor,
                start = Offset(size.width * 0.12f, 0f),
                end = Offset(size.width * 0.24f, size.height),
                strokeWidth = 28f
            )
            val gridStep = 56f
            var x = 0f
            while (x < size.width) {
                drawLine(roadColor.copy(alpha = 0.55f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.5f)
                x += gridStep
            }
            var y = 0f
            while (y < size.height) {
                drawLine(roadColor.copy(alpha = 0.55f), Offset(0f, y), Offset(size.width, y), strokeWidth = 2.5f)
                y += gridStep
            }
            // Major arterial diagonals
            drawLine(roadColor, Offset(0f, cy * 0.72f), Offset(size.width, cy * 1.18f), strokeWidth = 6f)
            drawLine(roadColor, Offset(cx * 0.6f, 0f), Offset(cx * 1.45f, size.height), strokeWidth = 5f)

            // Search radius concentric rings
            val outerR = (radiusKm * pxPerKm).toFloat().coerceAtMost(minOf(size.width, size.height) * 0.46f)
            drawCircle(
                color = ringColor,
                radius = outerR,
                center = Offset(cx, cy),
                style = Stroke(width = 2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
            )
            drawCircle(
                color = ringColor.copy(alpha = 0.2f),
                radius = outerR * 0.5f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.5f)
            )

            // Route line if destination set
            if (destinationLat != null && destinationLng != null) {
                val destOffset = project(destinationLat, destinationLng)
                val clampedDest = Offset(
                    destOffset.x.coerceIn(28f, size.width - 28f),
                    destOffset.y.coerceIn(28f, size.height - 28f)
                )
                drawLine(
                    color = EmeraldDark,
                    start = Offset(cx, cy),
                    end = clampedDest,
                    strokeWidth = 6f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 10f))
                )
                drawCircle(color = StatusInfo, radius = 14f, center = clampedDest)
                drawCircle(color = Color.White, radius = 6f, center = clampedDest)
            }

            // Center user GPS pulse
            drawCircle(
                color = EmeraldPrimary.copy(alpha = pulseAlpha),
                radius = pulse,
                center = Offset(cx, cy)
            )
            drawCircle(color = Color.White, radius = 12f, center = Offset(cx, cy))
            drawCircle(color = EmeraldPrimary, radius = 8f, center = Offset(cx, cy))

            // Real Firestore driver markers
            val computed = mutableListOf<Pair<DriverLocation, Offset>>()
            drivers.forEach { d ->
                val rawPos = project(d.latitude, d.longitude)
                val pos = Offset(
                    rawPos.x.coerceIn(22f, size.width - 22f),
                    rawPos.y.coerceIn(22f, size.height - 22f)
                )
                computed += d to pos
                val pinColor = when {
                    !d.online -> StatusOffline
                    d.busy -> StatusBusy
                    else -> StatusOnline
                }
                val isSelected = selectedDriver?.driverId == d.driverId
                if (isSelected) {
                    drawCircle(color = pinColor.copy(alpha = 0.28f), radius = 26f, center = pos)
                }
                drawCircle(color = Color.White, radius = 15f, center = pos)
                drawCircle(color = pinColor, radius = 11f, center = pos)
                drawCircle(color = Color.White, radius = 3.5f, center = pos)
            }
            markerPositions = computed
        }

        // Top-left coordinate & radius badge
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            tonalElevation = 4.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(StatusOnline)
                )
                Text(
                    text = String.format(Locale.US, "%.4f, %.4f · %.0f km", centerLat, centerLng, radiusKm),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Destination pill if present
        if (!destinationLabel.isNullOrBlank()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp),
                shape = RoundedCornerShape(12.dp),
                color = EmeraldDark.copy(alpha = 0.9f)
            ) {
                Text(
                    text = "→ $destinationLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        // Right-side map zoom & recenter controls
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                tonalElevation = 4.dp
            ) {
                Column {
                    IconButton(
                        onClick = { zoomFactor = (zoomFactor * 1.35f).coerceAtMost(4f) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Zoom in", modifier = Modifier.size(20.dp))
                    }
                    IconButton(
                        onClick = { zoomFactor = (zoomFactor / 1.35f).coerceAtLeast(0.4f) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Zoom out", modifier = Modifier.size(20.dp))
                    }
                }
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                tonalElevation = 4.dp
            ) {
                IconButton(
                    onClick = {
                        zoomFactor = 1.0f
                        onRefreshLocation()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("map_recenter_button")
                ) {
                    Icon(
                        Icons.Default.MyLocation,
                        contentDescription = "Refresh GPS location",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Selected driver overlay card
        selectedDriver?.let { driver ->
            val distKm = FareCalculator.haversineKm(centerLat, centerLng, driver.latitude, driver.longitude)
            Card(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.ElectricRickshaw,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(driver.driverName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${driver.vehicleNumber} · ${driver.area}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.2f km away", distKm),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (driver.rating > 0.0) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Star, contentDescription = null, tint = StarGold, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = String.format(Locale.US, "%.1f", driver.rating),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                            Text(
                                text = when {
                                    !driver.online -> "OFFLINE"
                                    driver.busy -> "BUSY"
                                    else -> "AVAILABLE"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    !driver.online -> StatusOffline
                                    driver.busy -> StatusBusy
                                    else -> StatusOnline
                                }
                            )
                        }
                    }
                    IconButton(onClick = { selectedDriver = null }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close driver info")
                    }
                }
            }
        }
    }
}
