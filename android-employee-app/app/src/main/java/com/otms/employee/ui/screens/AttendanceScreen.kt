package com.otms.employee.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.otms.employee.data.AttendanceHistoryResponse
import com.otms.employee.data.OtmsApiClient
import com.otms.employee.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun AttendanceScreen(api: OtmsApiClient) {
    val scope = rememberCoroutineScope()
    var history  by remember { mutableStateOf<AttendanceHistoryResponse?>(null) }
    var loading  by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun load() {
        scope.launch {
            loading = true
            runCatching { api.getAttendanceHistory() }
                .onSuccess { history = it; errorMsg = null }
                .onFailure { errorMsg = it.message }
            loading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ── Header ────────────────────────────────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Attendance History", style = MaterialTheme.typography.headlineSmall)
            IconButton(
                onClick = { load() },
                modifier = Modifier.size(38.dp).clip(CircleShape).background(Emerald.copy(alpha = 0.12f))
            ) {
                Icon(Icons.Default.Refresh, "Refresh", tint = Emerald, modifier = Modifier.size(18.dp))
            }
        }

        if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Emerald, trackColor = BgVariant)

        if (errorMsg != null) {
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(Rose.copy(alpha = 0.1f)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.ErrorOutline, null, tint = Rose, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(8.dp))
                Text(errorMsg!!, color = Rose, fontSize = 12.sp)
            }
        }

        // ── Summary card ──────────────────────────────────────────────────────
        history?.summary?.let { s ->
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SummaryStat("Present",      "${s.presentDays}",                       Emerald)
                    StatDivider()
                    SummaryStat("GPS Verified", "${s.gpsVerifiedCount}",                  Cyan)
                    StatDivider()
                    SummaryStat("Hours",        "${s.totalWorkingMinutes / 60}h ${s.totalWorkingMinutes % 60}m", Amber)
                }
            }
        }

        val list = history?.records.orEmpty()

        if (!loading && list.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.EventBusy, null, tint = TextDim, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("No attendance records yet.", color = TextSub, fontSize = 14.sp)
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list) { rec ->
                    val isPresent = rec.status?.lowercase() == "present"
                    val isAbsent  = rec.status?.lowercase() == "absent"
                    val statusColor = when {
                        isPresent -> Emerald
                        isAbsent  -> Rose
                        else      -> Amber
                    }

                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                            // Color accent strip
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(50.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(statusColor)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(rec.attendanceDate ?: "-", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    StatusChip(text = (rec.status ?: "-").uppercase(), color = statusColor)
                                }
                                Text(
                                    "In  ${rec.checkInTime?.take(16)?.replace("T", " ") ?: "—"}   ·   Out  ${rec.checkOutTime?.take(16)?.replace("T", " ") ?: "—"}",
                                    fontSize = 12.sp, color = TextSub
                                )
                                Text(
                                    listOfNotNull(rec.workplaceName ?: rec.source, if (rec.gpsVerified) "GPS ✓" else rec.verificationStatus).joinToString(" · "),
                                    fontSize = 11.sp, color = TextDim
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatDivider() {
    Box(modifier = Modifier.width(1.dp).height(36.dp).background(BgVariant))
}

@Composable
private fun SummaryStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = color)
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 11.sp, color = TextSub)
    }
}

@Composable
private fun StatusChip(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = color)
    }
}
