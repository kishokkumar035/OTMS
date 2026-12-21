package com.otms.employee.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.otms.employee.data.DashboardResponse
import com.otms.employee.data.OtmsApiClient
import com.otms.employee.data.QrLoginInspectResponse
import com.otms.employee.data.SessionManager
import com.otms.employee.location.GpsReading
import com.otms.employee.location.LocationHelper
import com.otms.employee.security.BiometricHelper
import com.otms.employee.ui.components.QrScannerDialog
import com.otms.employee.ui.theme.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    api: OtmsApiClient,
    session: SessionManager,
    onSessionExpired: () -> Unit
) {
    val context = LocalContext.current
    val scope   = rememberCoroutineScope()

    var dashboard   by remember { mutableStateOf<DashboardResponse?>(null) }
    var gpsReading  by remember { mutableStateOf<GpsReading?>(null) }
    var loading     by remember { mutableStateOf(true) }
    var busy        by remember { mutableStateOf(false) }
    var actionMsg   by remember { mutableStateOf<String?>(null) }
    var errorMsg    by remember { mutableStateOf<String?>(null) }

    var activeScannerMode  by remember { mutableStateOf<String?>(null) }
    var pendingLoginQrToken by remember { mutableStateOf<String?>(null) }
    var inspectedLogin      by remember { mutableStateOf<QrLoginInspectResponse?>(null) }

    fun loadDashboard() {
        scope.launch {
            loading = true
            runCatching { api.getDashboard() }
                .onSuccess { dashboard = it; errorMsg = null }
                .onFailure { ex ->
                    if (ex.message?.contains("Session expired", ignoreCase = true) == true) onSessionExpired()
                    else errorMsg = ex.message
                }
            loading = false
        }
    }

    fun refreshGpsAndRun(afterGps: (suspend (GpsReading) -> Unit)? = null) {
        scope.launch {
            busy = true; errorMsg = null
            val reading = LocationHelper.getCurrentGps(context)
            if (reading == null) {
                errorMsg = "GPS fix unavailable. Enable High-Accuracy location and retry."
                busy = false; return@launch
            }
            gpsReading = reading
            afterGps?.invoke(reading)
            busy = false
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true || grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true)
            refreshGpsAndRun()
        else errorMsg = "Location permission required for GPS Check-In."
    }

    fun hasLocationPerm() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    LaunchedEffect(Unit) {
        loadDashboard()
        if (hasLocationPerm()) refreshGpsAndRun()
    }

    val emp       = dashboard?.employee
    val wp        = emp?.assignedWorkplace
    val today     = dashboard?.todayAttendance
    val cards     = dashboard?.cards
    val shiftInfo = dashboard?.shiftInfo
    val shift     = shiftInfo?.shift
    val checkedIn  = today?.checkInTime != null
    val checkedOut = today?.checkOutTime != null

    val distMeters = if (gpsReading != null && wp != null)
        LocationHelper.haversineMeters(gpsReading!!.latitude, gpsReading!!.longitude, wp.latitude, wp.longitude)
    else null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ── Hero Header ───────────────────────────────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF0D2B1F), Color(0xFF0D1F3A)),
                        start = Offset(0f, 0f), end = Offset(1000f, 400f)
                    )
                )
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        emp?.companyName ?: "OTMS Workspace",
                        fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                        color = Cyan
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        emp?.fullName ?: "Employee",
                        fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary
                    )
                    Text(
                        listOfNotNull(emp?.employeeCode, emp?.department).joinToString(" · "),
                        fontSize = 12.sp, color = TextSub
                    )
                }
                IconButton(
                    onClick = { loadDashboard() },
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Emerald.copy(alpha = 0.15f))
                ) {
                    Icon(Icons.Default.Refresh, "Refresh", tint = Emerald, modifier = Modifier.size(18.dp))
                }
            }
        }

        if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Emerald, trackColor = BgVariant)

        // ── Feedback banners ──────────────────────────────────────────────────
        if (actionMsg != null) {
            FeedbackBanner(message = actionMsg!!, isError = false, onDismiss = { actionMsg = null })
        }
        if (errorMsg != null) {
            FeedbackBanner(message = errorMsg!!, isError = true, onDismiss = { errorMsg = null })
        }

        // ── Attendance card ───────────────────────────────────────────────────
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Emerald.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.CheckCircle, null, tint = Emerald, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text("Attendance", style = MaterialTheme.typography.titleMedium)
                }

                // GPS status pill
                if (gpsReading != null) {
                    val inside = distMeters != null && wp != null && distMeters <= wp.radiusMeters
                    val pillColor = if (inside) Emerald else Amber
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(pillColor.copy(alpha = 0.12f))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(pillColor))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (inside) "Inside geofence · ${distMeters!!.roundToInt()}m from ${wp!!.name}"
                            else "Outside zone" + (distMeters?.let { " · ${it.roundToInt()}m" } ?: "") +
                                 " · Acc ${gpsReading!!.accuracyMeters.roundToInt()}m",
                            fontSize = 11.sp, color = pillColor
                        )
                    }
                } else if (wp != null) {
                    Text("Acquiring GPS…", fontSize = 11.sp, color = TextSub)
                } else {
                    Text("No GPS workplace assigned — QR check-in still available.", fontSize = 12.sp, color = TextSub)
                }

                // Check-in buttons
                if (!checkedIn) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                if (!hasLocationPerm()) {
                                    permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                    return@Button
                                }
                                refreshGpsAndRun { gps ->
                                    runCatching { api.gpsCheckIn(gps.latitude, gps.longitude, gps.accuracyMeters) }
                                        .onSuccess { res -> actionMsg = res.message; errorMsg = null; loadDashboard() }
                                        .onFailure { errorMsg = it.message }
                                }
                            },
                            enabled = !busy && wp != null,
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Emerald, contentColor = Color.White)
                        ) {
                            Icon(Icons.Default.LocationOn, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("GPS Check-In", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }

                        Button(
                            onClick = { errorMsg = null; actionMsg = null; activeScannerMode = "ATTENDANCE" },
                            enabled = !busy,
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color(0xFF083344))
                        ) {
                            Icon(Icons.Default.QrCodeScanner, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("QR Check-In", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Button(
                    onClick = {
                        scope.launch {
                            busy = true; errorMsg = null
                            runCatching { api.commonCheckOut() }
                                .onSuccess { res -> actionMsg = res.message ?: "Checked out!"; loadDashboard() }
                                .onFailure { errorMsg = it.message }
                            busy = false
                        }
                    },
                    enabled = !busy && checkedIn && !checkedOut,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = when {
                            checkedOut -> BgVariant
                            checkedIn  -> Rose
                            else       -> BgVariant
                        },
                        contentColor = when {
                            checkedOut -> TextSub
                            checkedIn  -> Color.White
                            else       -> TextSub
                        }
                    )
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Icon(
                            if (checkedOut) Icons.Default.CheckCircle else Icons.Default.Logout,
                            null, modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                checkedOut -> "Completed for Today"
                                checkedIn  -> "Check Out"
                                else       -> "Check Out  (check in first)"
                            },
                            fontWeight = FontWeight.SemiBold, fontSize = 13.sp
                        )
                    }
                }
            }
        }

        // ── Web Login QR ──────────────────────────────────────────────────────
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(Cyan.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.QrCodeScanner, null, tint = Cyan, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Computer Web Login", style = MaterialTheme.typography.titleSmall)
                    Text("Scan QR on OTMS website to sign in", fontSize = 12.sp, color = TextSub)
                }
                OutlinedButton(
                    onClick = { errorMsg = null; actionMsg = null; activeScannerMode = "WEB_LOGIN" },
                    enabled = !busy,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Fingerprint, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Scan", fontSize = 12.sp)
                }
            }
        }

        // ── Shift info ────────────────────────────────────────────────────────
        if (shift != null) {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Schedule, null, tint = Cyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Shift: ${shift.name}", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        "${shift.startTime} — ${shift.endTime}" +
                        (if (shift.overnight) " (Overnight)" else "") +
                        (shiftInfo.timezone?.let { " · $it" } ?: ""),
                        fontSize = 12.sp, color = Emerald
                    )
                    shiftInfo.upcomingReminders.forEach { rem ->
                        Text("· ${rem.title} at ${rem.localTime}: ${rem.message}", fontSize = 11.sp, color = TextSub)
                    }
                }
            }
        }

        // ── Today's status ────────────────────────────────────────────────────
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Today  ${dashboard?.today ?: ""}", style = MaterialTheme.typography.titleSmall)

                val statusText = (cards?.todayStatus ?: "NOT_MARKED").uppercase()
                val statusColor = when (statusText) {
                    "PRESENT" -> Emerald
                    "ABSENT"  -> Rose
                    "LATE"    -> Amber
                    else      -> TextSub
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(statusColor))
                    Spacer(Modifier.width(8.dp))
                    Text(statusText + (today?.source?.let { " · $it" } ?: ""), fontSize = 13.sp, color = statusColor, fontWeight = FontWeight.SemiBold)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    AttendanceTimeChip("IN", today?.checkInTime?.take(16)?.replace("T", " ") ?: "—", Emerald)
                    AttendanceTimeChip("OUT", today?.checkOutTime?.take(16)?.replace("T", " ") ?: "—", Rose)
                }
                today?.totalWorkingMinutes?.let { mins ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Timer, null, tint = Cyan, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Worked ${mins / 60}h ${mins % 60}m", fontSize = 12.sp, color = Cyan)
                    }
                }
            }
        }

        // ── Monthly KPI Grid ──────────────────────────────────────────────────
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            KpiCard("Present",    "${cards?.totalPresentDays ?: 0}",        Emerald, Modifier.weight(1f))
            KpiCard("Absent",     "${cards?.totalAbsentDays ?: 0}",         Rose,    Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            KpiCard("Approved",   "${cards?.approvedLeaves ?: 0} leaves",   Cyan,    Modifier.weight(1f))
            KpiCard("Pending",    "${cards?.pendingLeaveRequests ?: 0}",    Amber,   Modifier.weight(1f))
        }

        Spacer(Modifier.height(8.dp))
    }

    // ── QR Scanner ────────────────────────────────────────────────────────────
    if (activeScannerMode != null) {
        val isAtt = activeScannerMode == "ATTENDANCE"
        QrScannerDialog(
            title    = if (isAtt) "Company QR Check-In" else "Scan Web Login QR",
            subtitle = if (isAtt) "Scan the active company attendance QR" else "Scan QR on the Employee Web Portal",
            onScanned = { token ->
                activeScannerMode = null; busy = true
                scope.launch {
                    if (isAtt) {
                        runCatching { api.qrCheckIn(token) }
                            .onSuccess { res -> actionMsg = res.message ?: "QR Check-In recorded!"; errorMsg = null; loadDashboard() }
                            .onFailure { errorMsg = it.message }
                    } else {
                        pendingLoginQrToken = token
                        runCatching { api.inspectWebLoginQr(token) }
                            .onSuccess { inspectedLogin = it; errorMsg = null }
                            .onFailure { errorMsg = it.message; pendingLoginQrToken = null }
                    }
                    busy = false
                }
            },
            onDismiss = { activeScannerMode = null }
        )
    }

    // ── Web login confirmation dialog ─────────────────────────────────────────
    if (inspectedLogin != null && pendingLoginQrToken != null) {
        val info = inspectedLogin!!
        AlertDialog(
            onDismissRequest = { inspectedLogin = null; pendingLoginQrToken = null },
            icon = { Icon(Icons.Default.Security, null, tint = Emerald, modifier = Modifier.size(28.dp)) },
            title = { Text("Approve ${info.portalType} Login?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${info.accountName} (${info.accountCode})", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("Workspace: ${info.tenantId}", fontSize = 12.sp, color = TextSub)
                    Text("From IP: ${info.requesterIp}", fontSize = 12.sp, color = TextSub)
                    Spacer(Modifier.height(2.dp))
                    Text("Verify your fingerprint to approve this computer login.", fontSize = 12.sp, color = Emerald)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val tok = pendingLoginQrToken!!
                    BiometricHelper.authenticate(
                        context = context,
                        title = "Approve Web Login",
                        subtitle = "Confirm fingerprint to authorize",
                        onSuccess = {
                            inspectedLogin = null; pendingLoginQrToken = null; busy = true
                            scope.launch {
                                runCatching { api.approveWebLoginQr(tok) }
                                    .onSuccess { actionMsg = "Web login approved!"; errorMsg = null }
                                    .onFailure { errorMsg = it.message }
                                busy = false
                            }
                        },
                        onError = { errorMsg = it }
                    )
                }) {
                    Icon(Icons.Default.Fingerprint, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Fingerprint & Approve")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    val tok = pendingLoginQrToken!!
                    inspectedLogin = null; pendingLoginQrToken = null
                    scope.launch {
                        runCatching { api.rejectWebLoginQr(tok) }
                            .onSuccess { actionMsg = "Login request rejected." }
                            .onFailure { errorMsg = it.message }
                    }
                }) { Text("Reject", color = Rose) }
            }
        )
    }
}

// ── Helpers ───────────────────────────────────────────────────────────────────

@Composable
private fun FeedbackBanner(message: String, isError: Boolean, onDismiss: () -> Unit) {
    val bg   = if (isError) Rose.copy(alpha = 0.12f) else Emerald.copy(alpha = 0.12f)
    val fg   = if (isError) Rose else Emerald
    val icon = if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(message, fontSize = 12.sp, color = fg, modifier = Modifier.weight(1f))
        IconButton(onClick = onDismiss, modifier = Modifier.size(20.dp)) {
            Icon(Icons.Default.Close, null, tint = fg, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun AttendanceTimeChip(label: String, time: String, color: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.1f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = color)
        Spacer(Modifier.width(5.dp))
        Text(time, fontSize = 12.sp, color = TextPrimary)
    }
}

@Composable
private fun KpiCard(title: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, fontSize = 11.sp, color = TextSub)
            Spacer(Modifier.height(6.dp))
            Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = accent)
        }
    }
}
