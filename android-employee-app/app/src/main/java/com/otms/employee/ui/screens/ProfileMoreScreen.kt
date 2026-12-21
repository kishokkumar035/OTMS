package com.otms.employee.ui.screens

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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.otms.employee.data.*
import com.otms.employee.security.BiometricHelper
import com.otms.employee.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun ProfileMoreScreen(
    api: OtmsApiClient,
    session: SessionManager,
    onLoggedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope   = rememberCoroutineScope()
    val biometricAvailable = remember { BiometricHelper.isAvailable(context) }

    var profile   by remember { mutableStateOf<ProfileFullResponse?>(null) }
    var notifRes  by remember { mutableStateOf<NotificationsResponse?>(null) }
    var salary    by remember { mutableStateOf<SalaryResponse?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var bioEnabled by remember { mutableStateOf(session.isEmployeeBiometricEnabled()) }

    var showChangePw  by remember { mutableStateOf(false) }
    var pwOtp         by remember { mutableStateOf("") }
    var pwVerifyToken by remember { mutableStateOf<String?>(null) }
    var curPw         by remember { mutableStateOf("") }
    var newPw         by remember { mutableStateOf("") }
    var otpStatus     by remember { mutableStateOf<String?>(null) }

    fun load() {
        scope.launch {
            runCatching { api.getProfile() }.onSuccess { profile = it }
            runCatching { api.getNotifications() }.onSuccess { notifRes = it }
            runCatching { api.getSalary() }.onSuccess { salary = it }
        }
    }
    LaunchedEffect(Unit) { load() }

    val emp = profile?.employee

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Profile & Settings", style = MaterialTheme.typography.headlineSmall)

        if (statusMsg != null) {
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(Emerald.copy(alpha = 0.1f)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.CheckCircle, null, tint = Emerald, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(8.dp))
                Text(statusMsg!!, color = Emerald, fontSize = 12.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = { statusMsg = null }, modifier = Modifier.size(18.dp)) {
                    Icon(Icons.Default.Close, null, tint = Emerald, modifier = Modifier.size(12.dp))
                }
            }
        }

        // ── Profile hero ──────────────────────────────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF0D2B1F), BgCard),
                        start = Offset(0f, 0f), end = Offset(1000f, 400f)
                    )
                )
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(Emerald.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            emp?.fullName?.take(1)?.uppercase() ?: "E",
                            fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Emerald
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(emp?.fullName ?: "Employee", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextPrimary)
                        Text(
                            listOfNotNull(emp?.designation, emp?.department).joinToString(" · "),
                            fontSize = 12.sp, color = TextSub
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = Emerald.copy(alpha = 0.15f))
                Spacer(Modifier.height(8.dp))

                ProfileInfoRow(Icons.Default.Badge, "${emp?.employeeCode ?: "-"}  ·  ${emp?.tenantId ?: "-"}")
                ProfileInfoRow(Icons.Default.Email, profile?.personal?.personalEmail?.ifBlank { null } ?: emp?.email ?: "—")
                ProfileInfoRow(Icons.Default.Phone, profile?.personal?.personalPhone?.ifBlank { null } ?: emp?.phone ?: "—")
            }
        }

        // ── Action buttons ────────────────────────────────────────────────────
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (biometricAvailable) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(Emerald.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Fingerprint, null, tint = Emerald, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Fingerprint Login", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text("Quick sign-in & web approvals", fontSize = 11.sp, color = TextSub)
                            }
                        }
                        Switch(
                            checked = bioEnabled,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    BiometricHelper.authenticate(
                                        context = context,
                                        title = "Enable Fingerprint",
                                        subtitle = "Verify to enable",
                                        onSuccess = {
                                            session.enableEmployeeBiometric()
                                            bioEnabled = true
                                            statusMsg = "Fingerprint login enabled."
                                        },
                                        onError = { statusMsg = it }
                                    )
                                } else {
                                    session.disableEmployeeBiometric(); bioEnabled = false
                                    statusMsg = "Fingerprint login disabled."
                                }
                            }
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { otpStatus = null; pwOtp = ""; pwVerifyToken = null; showChangePw = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Key, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Change Password", fontSize = 13.sp)
                    }
                    Button(
                        onClick = {
                            scope.launch { api.logout(); onLoggedOut() }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Rose.copy(alpha = 0.85f), contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.Logout, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sign Out", fontSize = 13.sp)
                    }
                }
            }
        }

        // ── Notifications ─────────────────────────────────────────────────────
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Notifications, null, tint = Amber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Notifications", style = MaterialTheme.typography.titleSmall)
                        if ((notifRes?.unreadCount ?: 0) > 0) {
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier.clip(CircleShape).background(Rose).padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("${notifRes?.unreadCount}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                    IconButton(onClick = { load() }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Refresh, null, tint = Emerald, modifier = Modifier.size(16.dp))
                    }
                }

                val list = notifRes?.notifications.orEmpty().take(15)
                if (list.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text("No notifications.", color = TextSub, fontSize = 13.sp)
                    }
                } else {
                    list.forEach { n ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (!n.read) Amber.copy(alpha = 0.06f) else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (!n.read) {
                                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(Amber))
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text(n.title ?: "Notification", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                }
                                if (!n.description.isNullOrBlank()) {
                                    Text(n.description, fontSize = 12.sp, color = TextSub)
                                }
                                if (!n.read) {
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                runCatching { api.markNotificationRead(n.id) }.onSuccess { load() }
                                            }
                                        },
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Text("Mark as read", fontSize = 11.sp, color = Cyan)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── Salary placeholder ────────────────────────────────────────────────
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(Cyan.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.AccountBalanceWallet, null, tint = Cyan, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Salary & Payroll", style = MaterialTheme.typography.titleSmall)
                    Text(salary?.message ?: "Detailed payroll info coming soon.", fontSize = 12.sp, color = TextSub)
                    salary?.placeholders?.forEach { p ->
                        Text("· ${p.title}: ${p.status}", fontSize = 12.sp, color = TextDim)
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }

    // ── Change Password Dialog ────────────────────────────────────────────────
    if (showChangePw) {
        AlertDialog(
            onDismissRequest = { showChangePw = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Key, null, tint = Emerald, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Change Password")
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (otpStatus != null) {
                        Text(otpStatus!!, fontSize = 12.sp, color = Cyan)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    runCatching { api.requestChangePasswordOtp() }
                                        .onSuccess { otpStatus = it["message"]?.toString() ?: "OTP sent." }
                                        .onFailure { otpStatus = it.message }
                                }
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) { Text("Send OTP", fontSize = 12.sp) }
                        OutlinedButton(
                            enabled = pwOtp.length == 6,
                            onClick = {
                                scope.launch {
                                    runCatching { api.verifyChangePasswordOtp(pwOtp) }
                                        .onSuccess { pwVerifyToken = it["verificationToken"]?.toString(); otpStatus = "OTP verified!" }
                                        .onFailure { otpStatus = it.message }
                                }
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) { Text("Verify OTP", fontSize = 12.sp) }
                    }
                    OutlinedTextField(
                        value = pwOtp, onValueChange = { pwOtp = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("6-Digit OTP") }, singleLine = true,
                        shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = curPw, onValueChange = { curPw = it },
                        label = { Text("Current Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true, shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPw, onValueChange = { newPw = it },
                        label = { Text("New Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true, shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            runCatching { api.changePassword(curPw, newPw, pwOtp.ifBlank { null }, pwVerifyToken) }
                                .onSuccess {
                                    statusMsg = "Password updated."; showChangePw = false
                                    curPw = ""; newPw = ""; pwOtp = ""; pwVerifyToken = null
                                }
                                .onFailure { otpStatus = it.message }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald, contentColor = Color(0xFF022C22))
                ) { Text("Save Password") }
            },
            dismissButton = {
                TextButton(onClick = { showChangePw = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ProfileInfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = TextSub, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = 12.sp, color = TextSub)
    }
}
