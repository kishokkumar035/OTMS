package com.otms.employee.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.otms.employee.data.AdminLeaveDto
import com.otms.employee.data.AdminUnifiedEmployeeDto
import com.otms.employee.data.AttendanceRecordDto
import com.otms.employee.data.OtmsApiClient
import com.otms.employee.data.QrLoginInspectResponse
import com.otms.employee.data.SessionManager
import com.otms.employee.security.BiometricHelper
import com.otms.employee.ui.components.QrScannerDialog
import com.otms.employee.ui.theme.*
import kotlinx.coroutines.launch

// ── Tab model ─────────────────────────────────────────────────────────────────
private data class AdminNavItem(val label: String, val icon: ImageVector)

private val adminNavItems = listOf(
    AdminNavItem("Overview",   Icons.Default.Home),
    AdminNavItem("Attendance", Icons.Default.CalendarToday),   // Fixed: CalendarMonth → CalendarToday
    AdminNavItem("Leaves",     Icons.Default.EventNote),
    AdminNavItem("Employees",  Icons.Default.Group),           // Fixed: People → Group
)

// ── Root composable ───────────────────────────────────────────────────────────
@Composable
fun AdminMobileScreen(
    session: SessionManager,
    api: OtmsApiClient,
    onLoggedOut: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp
            ) {
                adminNavItems.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick  = { selectedTab = index },
                        icon     = { Icon(item.icon, contentDescription = item.label) },
                        label    = { Text(item.label, fontSize = 11.sp) },
                        colors   = NavigationBarItemDefaults.colors(
                            selectedIconColor   = Indigo,
                            selectedTextColor   = Indigo,
                            indicatorColor      = Indigo.copy(alpha = 0.12f),
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> AdminOverviewTab(session = session, api = api, onLoggedOut = onLoggedOut)
                1 -> AdminAttendanceTab(api = api)
                2 -> AdminLeavesTab(api = api)
                3 -> AdminEmployeesTab(api = api)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Tab 0 — Overview
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun AdminOverviewTab(
    session: SessionManager,
    api: OtmsApiClient,
    onLoggedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope   = rememberCoroutineScope()
    val admin   = remember { session.getAdminUser() }
    val biometricAvailable = remember { BiometricHelper.isAvailable(context) }

    var bioEnabled     by remember { mutableStateOf(session.isAdminBiometricEnabled()) }
    var showQrScanner  by remember { mutableStateOf(false) }
    var pendingQrToken by remember { mutableStateOf<String?>(null) }
    var inspectedLogin by remember { mutableStateOf<QrLoginInspectResponse?>(null) }
    var statusMsg      by remember { mutableStateOf<String?>(null) }
    var errorMsg       by remember { mutableStateOf<String?>(null) }
    var busy           by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF1A1040), Color(0xFF0D1526)),
                        Offset(0f, 0f), Offset(1000f, 400f)
                    )
                )
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(54.dp).clip(CircleShape).background(Indigo.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.AdminPanelSettings, null, tint = Indigo, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(admin?.companyName ?: "OTMS Admin", fontSize = 11.sp, color = Indigo, fontWeight = FontWeight.SemiBold)
                    Text(
                        admin?.fullName ?: admin?.username ?: "Administrator",
                        fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPrimary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text("${admin?.username ?: "-"}  ·  ${admin?.role ?: "admin"}", fontSize = 12.sp, color = TextSub)
                    Text("Tenant: ${admin?.tenantId ?: "-"}", fontSize = 11.sp, color = Indigo.copy(alpha = 0.8f))
                }
            }
        }

        // Feedback banners
        if (statusMsg != null) {
            AdminBanner(message = statusMsg!!, isError = false, onDismiss = { statusMsg = null })
        }
        if (errorMsg != null) {
            AdminBanner(message = errorMsg!!, isError = true, onDismiss = { errorMsg = null })
        }

        // QR login card
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Indigo.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.QrCodeScanner, null, tint = Indigo, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Computer Web Login", style = MaterialTheme.typography.titleMedium)
                        Text("Approve sign-in with QR + fingerprint", fontSize = 12.sp, color = TextSub)
                    }
                }
                Text(
                    "Scan the Admin Web Login QR on your computer browser. Verify your fingerprint to authorize the session instantly.",
                    fontSize = 12.sp, color = TextSub, lineHeight = 18.sp
                )
                Button(
                    onClick = { errorMsg = null; statusMsg = null; showQrScanner = true },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Indigo, contentColor = Color.White)
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Icon(Icons.Default.QrCodeScanner, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Scan Login QR", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            }
        }

        // Fingerprint toggle
        if (biometricAvailable) {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Emerald.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Fingerprint, null, tint = Emerald, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Fingerprint Login", style = MaterialTheme.typography.titleSmall)
                            Text("Sign in to mobile app biometrically", fontSize = 12.sp, color = TextSub)
                        }
                    }
                    Switch(
                        checked = bioEnabled,
                        onCheckedChange = { wantEnable ->
                            if (wantEnable) {
                                BiometricHelper.authenticate(
                                    context = context,
                                    title = "Enable Admin Fingerprint",
                                    subtitle = "Verify to enable",
                                    onSuccess = { session.enableAdminBiometric(); bioEnabled = true; statusMsg = "Fingerprint enabled." },
                                    onError   = { errorMsg = it }
                                )
                            } else {
                                session.disableAdminBiometric(); bioEnabled = false; statusMsg = "Fingerprint disabled."
                            }
                        }
                    )
                }
            }
        }

        // Sign out
        Button(
            onClick = { scope.launch { api.logout(); onLoggedOut() } },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Rose.copy(alpha = 0.85f), contentColor = Color.White)
        ) {
            Icon(Icons.Default.Logout, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Sign Out", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }

        Spacer(Modifier.height(8.dp))
    }

    // QR Scanner dialog
    if (showQrScanner) {
        QrScannerDialog(
            title    = "Scan Admin Web Login QR",
            subtitle = "Point camera at QR on the OTMS Admin login page",
            onScanned = { token ->
                showQrScanner = false; pendingQrToken = token; busy = true
                scope.launch {
                    runCatching { api.inspectWebLoginQr(token) }
                        .onSuccess { inspectedLogin = it; errorMsg = null }
                        .onFailure { errorMsg = it.message }
                    busy = false
                }
            },
            onDismiss = { showQrScanner = false }
        )
    }

    // Web login confirmation dialog
    if (inspectedLogin != null && pendingQrToken != null) {
        val info = inspectedLogin!!
        AlertDialog(
            onDismissRequest = { inspectedLogin = null; pendingQrToken = null },
            icon  = { Icon(Icons.Default.Security, null, tint = Indigo, modifier = Modifier.size(28.dp)) },
            title = { Text("Approve ${info.portalType} Login?") },
            text  = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${info.accountName} (${info.accountCode})", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("Workspace: ${info.tenantId}", fontSize = 12.sp, color = TextSub)
                    Text("From IP: ${info.requesterIp}", fontSize = 12.sp, color = TextSub)
                    Spacer(Modifier.height(4.dp))
                    Text("Verify fingerprint to authorize this session on your computer.", fontSize = 12.sp, color = Indigo)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val tok = pendingQrToken!!
                        BiometricHelper.authenticate(
                            context  = context,
                            title    = "Approve Admin Web Login",
                            subtitle = "Confirm fingerprint to sign in",
                            onSuccess = {
                                inspectedLogin = null; pendingQrToken = null; busy = true
                                scope.launch {
                                    runCatching { api.approveWebLoginQr(tok) }
                                        .onSuccess { statusMsg = "Admin web login approved!"; errorMsg = null }
                                        .onFailure { errorMsg = it.message }
                                    busy = false
                                }
                            },
                            onError = { errorMsg = it }
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Indigo, contentColor = Color.White)
                ) {
                    Icon(Icons.Default.Fingerprint, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Fingerprint & Approve")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    val tok = pendingQrToken!!
                    inspectedLogin = null; pendingQrToken = null
                    scope.launch {
                        runCatching { api.rejectWebLoginQr(tok) }
                            .onSuccess { statusMsg = "Login request rejected." }
                            .onFailure { errorMsg = it.message }
                    }
                }) { Text("Reject", color = Rose) }
            }
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Tab 1 — Attendance
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun AdminAttendanceTab(api: OtmsApiClient) {
    val scope    = rememberCoroutineScope()
    var records  by remember { mutableStateOf<List<AttendanceRecordDto>>(emptyList()) }
    var loading  by remember { mutableStateOf(true) }   // Fix: start true so spinner shows immediately
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Fix: load is a suspend lambda inside scope.launch — state changes happen on main thread
    fun load() {
        scope.launch {
            loading = true
            errorMsg = null
            runCatching { api.adminGetTodayAttendance() }
                .onSuccess { records = it }                 // Fixed: api now returns List directly
                .onFailure { errorMsg = it.message ?: "Failed to load attendance" }
            loading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Today's Attendance", style = MaterialTheme.typography.titleLarge)
                if (!loading) {
                    Text("${records.size} records", fontSize = 12.sp, color = TextSub)
                }
            }
            IconButton(
                onClick = { load() },
                enabled = !loading
            ) {
                Icon(Icons.Default.Refresh, "Refresh", tint = Indigo)
            }
        }

        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                color = Indigo,
                trackColor = BgVariant
            )
            Spacer(Modifier.height(16.dp))
        }

        if (errorMsg != null) {
            AdminBanner(
                message  = errorMsg!!,
                isError  = true,
                onDismiss = { errorMsg = null },
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(8.dp))
        }

        // Summary strip
        if (!loading && records.isNotEmpty()) {
            val presentCount = records.count {
                it.status?.uppercase() == "PRESENT" ||
                (!it.checkInTime.isNullOrBlank() && it.status?.uppercase() != "ABSENT")
            }
            val absentCount = records.size - presentCount
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                AttendanceSummaryChip("Total",   records.size.toString(),  Indigo)
                Box(modifier = Modifier.width(1.dp).height(32.dp).background(BgVariant))
                AttendanceSummaryChip("Present", presentCount.toString(),  Emerald)
                Box(modifier = Modifier.width(1.dp).height(32.dp).background(BgVariant))
                AttendanceSummaryChip("Absent",  absentCount.toString(),   Rose)
            }
            Spacer(Modifier.height(10.dp))
        }

        if (!loading && records.isEmpty() && errorMsg == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.EventBusy, null, tint = TextDim, modifier = Modifier.size(48.dp))
                    Text("No attendance records for today.", color = TextSub, fontSize = 13.sp)
                }
            }
        } else if (!loading) {
            LazyColumn(
                contentPadding    = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(records, key = { it.id ?: it.hashCode() }) { rec ->
                    AttendanceRecordCard(rec)
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}

@Composable
private fun AttendanceSummaryChip(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = color)
        Text(label, fontSize = 11.sp, color = TextSub)
    }
}

// Fix: proper time extraction from both "HH:mm:ss" and "yyyy-MM-ddTHH:mm:ss" formats
private fun formatTime(raw: String?): String {
    if (raw.isNullOrBlank()) return "—"
    // ISO datetime: "2024-12-03T09:30:00" → take after "T", then first 5 chars → "09:30"
    return if (raw.contains('T')) {
        raw.substringAfter('T').take(5)
    } else {
        // Plain time "09:30:00" → first 5 chars → "09:30"
        raw.take(5)
    }
}

@Composable
private fun AttendanceRecordCard(rec: AttendanceRecordDto) {
    val isPresent  = !rec.checkInTime.isNullOrBlank()
    val statusText = when (rec.status?.uppercase()) {
        "PRESENT" -> "Present"
        "ABSENT"  -> "Absent"
        "LATE"    -> "Late"
        "HALF_DAY" -> "Half Day"
        else       -> if (isPresent) "Present" else "Absent"
    }
    val statusColor = when (rec.status?.uppercase()) {
        "PRESENT"  -> Emerald
        "ABSENT"   -> Rose
        "LATE"     -> Amber
        "HALF_DAY" -> Cyan
        else        -> if (isPresent) Emerald else Rose
    }
    val initial = rec.employeeName?.firstOrNull()?.uppercaseChar()?.toString() ?: "?"

    Surface(
        shape    = RoundedCornerShape(14.dp),
        color    = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Text(initial, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = statusColor)
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    rec.employeeName ?: "Unknown",
                    fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOfNotNull(rec.subjectId, rec.department).joinToString(" · ").ifBlank { "-" },
                    fontSize = 11.sp, color = TextSub, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                // Fix: use formatTime() for correct extraction
                if (isPresent) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Login,  null, tint = Emerald, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(formatTime(rec.checkInTime), fontSize = 12.sp, color = Emerald)
                        }
                        if (!rec.checkOutTime.isNullOrBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Logout, null, tint = Cyan, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(3.dp))
                                Text(formatTime(rec.checkOutTime), fontSize = 12.sp, color = Cyan)
                            }
                        }
                        rec.totalWorkingMinutes?.let { mins ->
                            if (mins > 0) {
                                Text("${mins / 60}h ${mins % 60}m", fontSize = 11.sp, color = TextSub)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.width(8.dp))

            // Status chip
            Surface(
                shape = RoundedCornerShape(50.dp),
                color = statusColor.copy(alpha = 0.12f)
            ) {
                Text(
                    statusText,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = statusColor
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Tab 2 — Leaves
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun AdminLeavesTab(api: OtmsApiClient) {
    val scope     = rememberCoroutineScope()
    var leaves    by remember { mutableStateOf<List<AdminLeaveDto>>(emptyList()) }
    var loading   by remember { mutableStateOf(true) }
    var errorMsg  by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    var dialogLeave by remember { mutableStateOf<AdminLeaveDto?>(null) }
    var dialogMode  by remember { mutableStateOf("approve") }
    var remarksText by remember { mutableStateOf("") }
    var dialogBusy  by remember { mutableStateOf(false) }

    fun load() {
        scope.launch {
            loading = true
            errorMsg = null
            runCatching { api.adminGetPendingLeaves() }
                .onSuccess { leaves = it }
                .onFailure { errorMsg = it.message ?: "Failed to load leave requests" }
            loading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Leave Requests", style = MaterialTheme.typography.titleLarge)
                if (!loading) {
                    Text(
                        if (leaves.isEmpty()) "No pending requests"
                        else "${leaves.size} pending",
                        fontSize = 12.sp, color = TextSub
                    )
                }
            }
            IconButton(onClick = { load() }, enabled = !loading) {
                Icon(Icons.Default.Refresh, "Refresh", tint = Indigo)
            }
        }

        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                color = Indigo, trackColor = BgVariant
            )
            Spacer(Modifier.height(16.dp))
        }

        if (statusMsg != null) {
            AdminBanner(
                message  = statusMsg!!,
                isError  = false,
                onDismiss = { statusMsg = null },
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(4.dp))
        }

        if (errorMsg != null) {
            AdminBanner(
                message  = errorMsg!!,
                isError  = true,
                onDismiss = { errorMsg = null },
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(8.dp))
        }

        if (!loading && leaves.isEmpty() && errorMsg == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.CheckCircle, null, tint = Emerald, modifier = Modifier.size(48.dp))
                    Text("No pending leave requests.", color = TextSub, fontSize = 13.sp)
                    Text("All caught up!", color = TextDim, fontSize = 12.sp)
                }
            }
        } else if (!loading) {
            LazyColumn(
                contentPadding    = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(leaves, key = { it.id }) { leave ->
                    LeaveRequestCard(
                        leave     = leave,
                        onApprove = { dialogLeave = leave; dialogMode = "approve"; remarksText = "" },
                        onReject  = { dialogLeave = leave; dialogMode = "reject";  remarksText = "" }
                    )
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }

    // Approve / Reject dialog
    if (dialogLeave != null) {
        val isApprove = dialogMode == "approve"
        val leave     = dialogLeave!!

        AlertDialog(
            onDismissRequest = { if (!dialogBusy) dialogLeave = null },
            icon = {
                Icon(
                    if (isApprove) Icons.Default.CheckCircle else Icons.Default.DoNotDisturb,
                    null,
                    tint     = if (isApprove) Emerald else Rose,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = { Text(if (isApprove) "Approve Leave?" else "Reject Leave?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(leave.employeeName ?: "Unknown", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(leave.leaveType ?: "Leave", fontSize = 12.sp, color = Amber)
                            Text(
                                "${leave.startDate ?: "?"} → ${leave.endDate ?: "?"}" +
                                " (${leave.totalDays} day${if (leave.totalDays != 1) "s" else ""})",
                                fontSize = 12.sp, color = TextSub
                            )
                            if (!leave.reason.isNullOrBlank()) {
                                Text(leave.reason, fontSize = 12.sp, color = TextSub, maxLines = 2)
                            }
                        }
                    }
                    OutlinedTextField(
                        value         = remarksText,
                        onValueChange = { remarksText = it },
                        label         = { Text(if (isApprove) "Remarks (optional)" else "Reason for rejection *") },
                        minLines      = 2,
                        maxLines      = 3,
                        shape         = RoundedCornerShape(10.dp),
                        modifier      = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !dialogBusy && (isApprove || remarksText.isNotBlank()),
                    onClick = {
                        dialogBusy = true
                        val leaveId  = leave.id
                        val remarks  = remarksText.trim()
                        val approving = isApprove
                        dialogLeave  = null
                        scope.launch {
                            runCatching {
                                if (approving) api.adminApproveLeave(leaveId, remarks)
                                else           api.adminRejectLeave(leaveId, remarks)
                            }
                                .onSuccess {
                                    statusMsg = if (approving) "Leave approved successfully." else "Leave rejected."
                                    load()
                                }
                                .onFailure { errorMsg = it.message }
                            dialogBusy = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isApprove) Emerald else Rose,
                        contentColor   = Color.White
                    )
                ) {
                    if (dialogBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Text(if (isApprove) "Approve" else "Reject", fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!dialogBusy) dialogLeave = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LeaveRequestCard(
    leave: AdminLeaveDto,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    Surface(
        shape    = RoundedCornerShape(14.dp),
        color    = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        leave.employeeName ?: "Unknown",
                        fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                        color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(leave.employeeCode ?: "-", fontSize = 11.sp, color = TextSub)
                }
                Spacer(Modifier.width(8.dp))
                Surface(shape = RoundedCornerShape(50.dp), color = Amber.copy(alpha = 0.15f)) {
                    Text(
                        leave.leaveType ?: "Leave",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Amber
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.DateRange, null, tint = TextSub, modifier = Modifier.size(13.dp))
                Text(
                    "${leave.startDate ?: "?"} → ${leave.endDate ?: "?"}  ·  ${leave.totalDays}d",
                    fontSize = 12.sp, color = TextSub
                )
            }

            if (!leave.reason.isNullOrBlank()) {
                Text(
                    leave.reason, fontSize = 12.sp, color = TextSub,
                    lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onApprove,
                    modifier = Modifier.weight(1f).height(40.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald, contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Approve", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onReject,
                    modifier = Modifier.weight(1f).height(40.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Rose),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Default.Close, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Reject", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Tab 3 — Employees
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun AdminEmployeesTab(api: OtmsApiClient) {
    val scope     = rememberCoroutineScope()
    var employees by remember { mutableStateOf<List<AdminUnifiedEmployeeDto>>(emptyList()) }
    var loading   by remember { mutableStateOf(true) }
    var errorMsg  by remember { mutableStateOf<String?>(null) }

    fun load() {
        scope.launch {
            loading = true
            errorMsg = null
            runCatching { api.adminGetEmployees() }
                .onSuccess { employees = it }
                .onFailure { errorMsg = it.message ?: "Failed to load employees" }
            loading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Employees", style = MaterialTheme.typography.titleLarge)
                if (!loading) {
                    Text("${employees.size} total", fontSize = 12.sp, color = TextSub)
                }
            }
            IconButton(onClick = { load() }, enabled = !loading) {
                Icon(Icons.Default.Refresh, "Refresh", tint = Indigo)
            }
        }

        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                color = Indigo, trackColor = BgVariant
            )
            Spacer(Modifier.height(16.dp))
        }

        if (errorMsg != null) {
            AdminBanner(
                message   = errorMsg!!,
                isError   = true,
                onDismiss = { errorMsg = null },
                modifier  = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(8.dp))
        }

        if (!loading && employees.isEmpty() && errorMsg == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Group, null, tint = TextDim, modifier = Modifier.size(48.dp))
                    Text("No employees found.", color = TextSub, fontSize = 13.sp)
                }
            }
        } else if (!loading) {
            LazyColumn(
                contentPadding      = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(employees, key = { it.externalEmployeeId ?: it.hashCode() }) { emp ->
                    EmployeeListCard(emp)
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}

@Composable
private fun EmployeeListCard(emp: AdminUnifiedEmployeeDto) {
    // accountStatus: "ACTIVE" / "DEACTIVATED" / "NOT_PROVISIONED"
    // employmentStatus: from core directory
    val isActive = emp.accountStatus?.uppercase() == "ACTIVE"
    val isNotProvisioned = emp.accountStatus?.uppercase() == "NOT_PROVISIONED" ||
                           !emp.hasPortalAccount

    // Display name from "name" field (not "fullName")
    val displayName = emp.name?.takeIf { it.isNotBlank() } ?: "Unknown"

    // Best employee code: portalEmployeeId first, then canonicalEmpCode
    val empCode = emp.portalEmployeeId?.takeIf { it.isNotBlank() }
        ?: emp.canonicalEmpCode?.takeIf { it.isNotBlank() }
        ?: "-"

    // Initials from display name
    val initials = displayName
        .split(" ")
        .take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar()?.toString() }
        .joinToString("")
        .ifBlank { "?" }

    // Chip color and label
    val (chipColor, chipLabel) = when {
        isNotProvisioned -> Amber  to "No Account"
        isActive         -> Emerald to "Active"
        else             -> Rose   to "Inactive"
    }

    Surface(
        shape    = RoundedCornerShape(14.dp),
        color    = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Gradient avatar
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF059669), Color(0xFF10B981)),
                            Offset(0f, 0f), Offset(46f, 46f)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(initials, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // Full name
                Text(
                    displayName,
                    fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                // Employee code
                Text(empCode, fontSize = 12.sp, color = TextSub)
                // Department · Designation
                val roleInfo = listOfNotNull(
                    emp.designation?.takeIf { it.isNotBlank() },
                    emp.department?.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                if (roleInfo.isNotBlank()) {
                    Text(
                        roleInfo, fontSize = 11.sp, color = TextDim,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                // Email
                if (!emp.email.isNullOrBlank()) {
                    Text(
                        emp.email, fontSize = 11.sp, color = TextDim,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            // Status chip
            Surface(
                shape = RoundedCornerShape(50.dp),
                color = chipColor.copy(alpha = 0.12f)
            ) {
                Text(
                    chipLabel,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    fontSize  = 11.sp, fontWeight = FontWeight.SemiBold,
                    color     = chipColor
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Shared helpers
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun AdminBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg    = if (isError) Rose.copy(alpha = 0.1f)   else Emerald.copy(alpha = 0.1f)
    val tint  = if (isError) Rose                       else Emerald
    val icon  = if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(8.dp))
        Text(message, color = tint, fontSize = 12.sp, modifier = Modifier.weight(1f))
        IconButton(onClick = onDismiss, modifier = Modifier.size(20.dp)) {
            Icon(Icons.Default.Close, null, tint = tint, modifier = Modifier.size(13.dp))
        }
    }
}
