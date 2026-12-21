package com.otms.employee.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.otms.employee.data.OtmsApiClient
import com.otms.employee.data.SessionManager
import com.otms.employee.security.BiometricHelper
import com.otms.employee.ui.components.OtmsLogoIcon
import com.otms.employee.ui.theme.*
import kotlinx.coroutines.launch

// ─────────────────────────────────────────────────────────────────────────────
// LoginScreen
//
// Two distinct modes per role (computed from SessionManager on each role switch):
//
//   RETURNING  – a saved identity exists for this role.
//                Shows: account chip, [Fingerprint] button (if biometric enabled),
//                        [Use Password] toggle that expands a password field inline.
//                "Not you?" link resets to NEW mode and clears saved identity.
//
//   NEW        – no saved identity (first use, or user chose "Not you?").
//                Shows: full credential form (Tenant/Employee ID or Admin Username
//                        + Password field) — same as before.
//
// After every successful password login the identity is auto-saved and biometric
// enrollment is offered (unchanged). On subsequent launches the user goes
// straight to RETURNING mode.
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun LoginScreen(
    session: SessionManager,
    api: OtmsApiClient,
    onLoginSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope   = rememberCoroutineScope()
    val biometricAvailable = remember { BiometricHelper.isAvailable(context) }

    // ── Shared state ──────────────────────────────────────────────────────────
    var loginRole    by remember { mutableStateOf(SessionManager.ROLE_EMPLOYEE) }
    var serverUrl    by remember { mutableStateOf(session.baseUrl) }
    var showServerBox by remember { mutableStateOf(false) }
    var loading      by remember { mutableStateOf(false) }
    var errorMsg     by remember { mutableStateOf<String?>(null) }

    // Biometric enrollment dialog (shown once after first successful password login)
    var showEnableBioDialog by remember { mutableStateOf(false) }
    var pendingBioRole      by remember { mutableStateOf(SessionManager.ROLE_EMPLOYEE) }

    // Forgot-password OTP flow (employee only)
    var showForgot      by remember { mutableStateOf(false) }
    var forgotIdentifier by remember { mutableStateOf("") }
    var otpCode         by remember { mutableStateOf("") }
    var verifyToken     by remember { mutableStateOf<String?>(null) }
    var resetNewPw      by remember { mutableStateOf("") }
    var forgotStep      by remember { mutableStateOf(1) }
    var forgotInfo      by remember { mutableStateOf<String?>(null) }

    // ── Per-role state (recomputed when role tab switches) ────────────────────
    val isAdmin = loginRole == SessionManager.ROLE_ADMIN

    // Returning-user detection — re-evaluated each time loginRole changes
    val savedEmpIdentity   = remember(loginRole) { session.getLastEmployeeIdentity() }
    val savedAdminIdentity = remember(loginRole) { session.getLastAdminIdentity() }
    val hasSavedIdentity   = if (isAdmin) savedAdminIdentity != null else savedEmpIdentity != null

    // 'returning' starts true if there is a saved identity; user can flip to false
    // via "Not you?" — tracked per role so switching tabs doesn't clobber each other
    var returningEmp   by remember { mutableStateOf(session.hasLastEmployeeIdentity()) }
    var returningAdmin by remember { mutableStateOf(session.hasLastAdminIdentity()) }
    val returning      = if (isAdmin) returningAdmin else returningEmp

    // Password-expand toggle (only used in RETURNING mode)
    var showPasswordForm by remember(loginRole) { mutableStateOf(false) }
    var showPassword     by remember { mutableStateOf(false) }
    var password         by remember(loginRole) { mutableStateOf("") }

    // NEW-mode credential fields
    var tenantId     by remember { mutableStateOf(savedEmpIdentity?.second ?: session.tenantId) }
    var employeeId   by remember { mutableStateOf(savedEmpIdentity?.first ?: "") }
    var adminUsername by remember { mutableStateOf(savedAdminIdentity ?: "") }

    // Keep NEW-mode fields in sync when role tab switches
    LaunchedEffect(loginRole) {
        errorMsg = null
        password = ""
        showPassword = false
        showPasswordForm = false
        if (!isAdmin) {
            tenantId   = session.getLastEmployeeIdentity()?.second ?: session.tenantId
            employeeId = session.getLastEmployeeIdentity()?.first  ?: ""
        } else {
            adminUsername = session.getLastAdminIdentity() ?: ""
        }
    }

    val canFingerprintEmp   = biometricAvailable && session.isEmployeeBiometricEnabled()
    val canFingerprintAdmin = biometricAvailable && session.isAdminBiometricEnabled()
    val canFingerprint      = if (isAdmin) canFingerprintAdmin else canFingerprintEmp

    // ── Fingerprint login helper ──────────────────────────────────────────────
    fun triggerFingerprintLogin() {
        session.baseUrl = serverUrl
        BiometricHelper.authenticate(
            context           = context,
            title             = if (isAdmin) "Admin Fingerprint Login" else "Employee Fingerprint Login",
            subtitle          = if (isAdmin) session.getAdminBiometricLabel() else session.getEmployeeBiometricLabel(),
            negativeButtonText = "Use Password",
            onSuccess = {
                loading = true; errorMsg = null
                scope.launch {
                    runCatching {
                        if (isAdmin) api.loginAdminWithBiometricToken()
                        else         api.loginEmployeeWithBiometricToken()
                    }
                        .onSuccess { onLoginSuccess() }
                        .onFailure { e ->
                            errorMsg = e.message ?: "Fingerprint login failed."
                            // If token is gone, drop back to returning+password mode
                            if (!(if (isAdmin) session.isAdminBiometricEnabled() else session.isEmployeeBiometricEnabled())) {
                                showPasswordForm = true
                            }
                        }
                    loading = false
                }
            },
            onError = { msg ->
                if (!msg.contains("Cancel", ignoreCase = true) &&
                    !msg.contains("Password", ignoreCase = true)
                ) errorMsg = msg
            }
        )
    }

    // ── Password sign-in helper (shared by both modes) ────────────────────────
    fun doPasswordLogin() {
        val empId = if (returning) (savedEmpIdentity?.first ?: employeeId) else employeeId
        val tId   = if (returning) (savedEmpIdentity?.second ?: tenantId)  else tenantId
        val uname = if (returning) (savedAdminIdentity ?: adminUsername)   else adminUsername

        if ((isAdmin && uname.isBlank()) || (!isAdmin && empId.isBlank()) || password.isBlank()) {
            errorMsg = "Please fill in all required fields."; return
        }
        session.baseUrl = serverUrl; loading = true; errorMsg = null
        scope.launch {
            runCatching {
                if (isAdmin) api.adminLogin(uname, password)
                else         api.login(tId, empId, password)
            }
                .onSuccess {
                    // Save identity for next launch
                    if (isAdmin) session.saveLastAdminIdentity(uname)
                    else         session.saveLastEmployeeIdentity(empId, tId)

                    val alreadyEnabled = if (isAdmin) session.isAdminBiometricEnabled() else session.isEmployeeBiometricEnabled()
                    if (biometricAvailable && !alreadyEnabled) {
                        pendingBioRole = loginRole; showEnableBioDialog = true
                    } else {
                        onLoginSuccess()
                    }
                }
                .onFailure { errorMsg = it.message ?: "Login failed" }
            loading = false
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // UI
    // ─────────────────────────────────────────────────────────────────────────
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Background glow blobs
        Box(
            modifier = Modifier
                .size(320.dp)
                .offset(x = (-80).dp, y = (-80).dp)
                .background(
                    Brush.radialGradient(listOf(Emerald.copy(alpha = 0.07f), Color.Transparent)),
                    CircleShape
                )
        )
        Box(
            modifier = Modifier
                .size(260.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 70.dp, y = 70.dp)
                .background(
                    Brush.radialGradient(listOf(Cyan.copy(alpha = 0.05f), Color.Transparent)),
                    CircleShape
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(Modifier.height(52.dp))

            // ── App icon ──────────────────────────────────────────────────────
            OtmsLogoIcon(size = 72.dp)

            Spacer(Modifier.height(18.dp))
            Text("OTMS", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Office Time Management",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(28.dp))

            // ── Role selector tab ─────────────────────────────────────────────
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(4.dp)) {
                    listOf(
                        SessionManager.ROLE_EMPLOYEE to Pair(Icons.Default.Badge, "Employee"),
                        SessionManager.ROLE_ADMIN    to Pair(Icons.Default.AdminPanelSettings, "Admin")
                    ).forEach { (role, pair) ->
                        val (icon, label) = pair
                        val sel = loginRole == role
                        Surface(
                            onClick = { loginRole = role },
                            shape = RoundedCornerShape(10.dp),
                            color = if (sel) MaterialTheme.colorScheme.primary else Color.Transparent,
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    icon, null,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (sel) MaterialTheme.colorScheme.onPrimary
                                           else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    label,
                                    fontSize = 13.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                    color = if (sel) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // ── Main card ─────────────────────────────────────────────────────
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {

                    // Error banner
                    if (errorMsg != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.ErrorOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                errorMsg!!, color = MaterialTheme.colorScheme.error,
                                fontSize = 12.sp, modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { errorMsg = null }, modifier = Modifier.size(20.dp)) {
                                Icon(Icons.Default.Close, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(14.dp))
                            }
                        }
                    }

                    if (returning) {
                        // ══════════════════════════════════════════════════════
                        // RETURNING USER MODE
                        // ══════════════════════════════════════════════════════
                        ReturningSectionHeader(
                            isAdmin       = isAdmin,
                            empIdentity   = savedEmpIdentity,
                            adminIdentity = savedAdminIdentity,
                            onNotYou      = {
                                // Clear saved identity and drop to NEW mode
                                if (isAdmin) {
                                    session.clearLastAdminIdentity()
                                    session.disableAdminBiometric()
                                    returningAdmin = false
                                    adminUsername  = ""
                                } else {
                                    session.clearLastEmployeeIdentity()
                                    session.disableEmployeeBiometric()
                                    returningEmp = false
                                    employeeId   = ""
                                    tenantId     = session.tenantId
                                }
                                showPasswordForm = false
                                errorMsg = null
                            }
                        )

                        // Fingerprint button
                        if (canFingerprint) {
                            Button(
                                onClick = { triggerFingerprintLogin() },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                shape = RoundedCornerShape(13.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isAdmin) Indigo else Emerald,
                                    contentColor   = Color.White
                                )
                            ) {
                                if (loading && !showPasswordForm) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                                } else {
                                    Icon(Icons.Default.Fingerprint, null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        if (isAdmin) "Sign in with Fingerprint" else "Sign in with Fingerprint",
                                        fontWeight = FontWeight.Bold, fontSize = 15.sp
                                    )
                                }
                            }

                            // "or" divider
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
                                Text("  or  ", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }

                        // "Use Password" toggle button
                        if (!showPasswordForm) {
                            OutlinedButton(
                                onClick  = { showPasswordForm = true },
                                enabled  = !loading,
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                shape    = RoundedCornerShape(13.dp)
                            ) {
                                Icon(Icons.Default.Lock, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Use Password", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }
                        }

                        // Password field + sign-in (animated expand)
                        AnimatedVisibility(
                            visible = showPasswordForm,
                            enter   = expandVertically(),
                            exit    = shrinkVertically()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = { Text("Password") },
                                    leadingIcon = {
                                        Icon(Icons.Default.Lock, null, modifier = Modifier.size(18.dp))
                                    },
                                    trailingIcon = {
                                        IconButton(onClick = { showPassword = !showPassword }) {
                                            Icon(
                                                if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                null, modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    },
                                    visualTransformation = if (showPassword) VisualTransformation.None
                                                           else PasswordVisualTransformation(),
                                    singleLine  = true,
                                    shape       = RoundedCornerShape(12.dp),
                                    modifier    = Modifier.fillMaxWidth()
                                )

                                // Forgot password row (employee only)
                                if (!isAdmin) {
                                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                                        TextButton(
                                            onClick = {
                                                forgotIdentifier = savedEmpIdentity?.first ?: employeeId
                                                forgotStep = 1; forgotInfo = null; otpCode = ""
                                                verifyToken = null; resetNewPw = ""
                                                showForgot = true
                                            },
                                            contentPadding = PaddingValues(0.dp)
                                        ) { Text("Forgot password?", fontSize = 12.sp) }
                                    }
                                }

                                ServerUrlRow(
                                    show        = showServerBox,
                                    onToggle    = { showServerBox = !showServerBox },
                                    serverUrl   = serverUrl,
                                    onUrlChange = { serverUrl = it }
                                )

                                Button(
                                    onClick  = { doPasswordLogin() },
                                    enabled  = !loading,
                                    modifier = Modifier.fillMaxWidth().height(52.dp),
                                    shape    = RoundedCornerShape(13.dp),
                                    colors   = ButtonDefaults.buttonColors(
                                        containerColor = if (isAdmin) Indigo else Emerald,
                                        contentColor   = Color.White
                                    )
                                ) {
                                    if (loading) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                                    } else {
                                        Icon(Icons.Default.Login, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            if (isAdmin) "Admin Sign In" else "Employee Sign In",
                                            fontWeight = FontWeight.Bold, fontSize = 15.sp
                                        )
                                    }
                                }
                            }
                        }

                        // If no fingerprint AND password form not yet visible, show sign-in directly
                        if (!canFingerprint && !showPasswordForm) {
                            Button(
                                onClick  = { showPasswordForm = true },
                                enabled  = !loading,
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                shape    = RoundedCornerShape(13.dp),
                                colors   = ButtonDefaults.buttonColors(
                                    containerColor = if (isAdmin) Indigo else Emerald,
                                    contentColor   = Color.White
                                )
                            ) {
                                Icon(Icons.Default.Login, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (isAdmin) "Admin Sign In" else "Employee Sign In",
                                    fontWeight = FontWeight.Bold, fontSize = 15.sp
                                )
                            }
                        }

                    } else {
                        // ══════════════════════════════════════════════════════
                        // NEW USER MODE  (full credential form)
                        // ══════════════════════════════════════════════════════

                        if (!isAdmin) {
                            OutlinedTextField(
                                value = tenantId,
                                onValueChange = { tenantId = it },
                                label = { Text("Company / Tenant ID") },
                                placeholder = { Text("TNT-DEFAULT (optional)") },
                                leadingIcon = { Icon(Icons.Default.Business, null, modifier = Modifier.size(18.dp)) },
                                singleLine = true, shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = employeeId,
                                onValueChange = { employeeId = it },
                                label = { Text("Employee ID") },
                                placeholder = { Text("EMP-00001") },
                                leadingIcon = { Icon(Icons.Default.Badge, null, modifier = Modifier.size(18.dp)) },
                                singleLine = true, shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            OutlinedTextField(
                                value = adminUsername,
                                onValueChange = { adminUsername = it },
                                label = { Text("Admin Username") },
                                placeholder = { Text("Enter username") },
                                leadingIcon = { Icon(Icons.Default.Person, null, modifier = Modifier.size(18.dp)) },
                                singleLine = true, shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            leadingIcon = { Icon(Icons.Default.Lock, null, modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        null, modifier = Modifier.size(18.dp)
                                    )
                                }
                            },
                            visualTransformation = if (showPassword) VisualTransformation.None
                                                   else PasswordVisualTransformation(),
                            singleLine = true, shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ServerUrlRow(
                                show        = showServerBox,
                                onToggle    = { showServerBox = !showServerBox },
                                serverUrl   = serverUrl,
                                onUrlChange = { serverUrl = it },
                                inline      = false
                            )
                            if (!isAdmin) {
                                TextButton(
                                    onClick = {
                                        forgotIdentifier = employeeId; forgotStep = 1
                                        forgotInfo = null; otpCode = ""; verifyToken = null
                                        resetNewPw = ""; showForgot = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                ) { Text("Forgot password?", fontSize = 12.sp) }
                            }
                        }

                        if (showServerBox) {
                            OutlinedTextField(
                                value = serverUrl, onValueChange = { serverUrl = it },
                                label = { Text("Backend URL") },
                                supportingText = {
                                    Text("Emulator: http://10.0.2.2:8081  •  Real device: http://<PC-IP>:8081", fontSize = 11.sp)
                                },
                                singleLine = true, shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Button(
                            onClick  = { doPasswordLogin() },
                            enabled  = !loading,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape    = RoundedCornerShape(13.dp),
                            colors   = ButtonDefaults.buttonColors(
                                containerColor = if (isAdmin) Indigo else Emerald,
                                contentColor   = Color.White
                            )
                        ) {
                            if (loading) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                            } else {
                                Icon(if (isAdmin) Icons.Default.AdminPanelSettings else Icons.Default.Login, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (isAdmin) "Admin Sign In" else "Employee Sign In",
                                    fontWeight = FontWeight.Bold, fontSize = 15.sp
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(36.dp))
        }
    }

    // ── Enable biometric dialog ───────────────────────────────────────────────
    if (showEnableBioDialog) {
        AlertDialog(
            onDismissRequest = { showEnableBioDialog = false; onLoginSuccess() },
            icon  = { Icon(Icons.Default.Fingerprint, null, tint = Emerald, modifier = Modifier.size(32.dp)) },
            title = { Text("Enable Fingerprint Login?", textAlign = TextAlign.Center) },
            text  = {
                Text(
                    "Use your device fingerprint for faster logins and to approve computer QR sign-ins. " +
                    "Your fingerprint stays on this device — only an encrypted token is stored.",
                    fontSize = 13.sp, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(onClick = {
                    BiometricHelper.authenticate(
                        context  = context,
                        title    = "Confirm Fingerprint",
                        subtitle = "Verify to enable biometric login",
                        onSuccess = {
                            if (pendingBioRole == SessionManager.ROLE_ADMIN) session.enableAdminBiometric()
                            else session.enableEmployeeBiometric()
                            showEnableBioDialog = false; onLoginSuccess()
                        },
                        onError = { showEnableBioDialog = false; onLoginSuccess() }
                    )
                }) { Text("Enable") }
            },
            dismissButton = {
                TextButton(onClick = { showEnableBioDialog = false; onLoginSuccess() }) { Text("Not Now") }
            }
        )
    }

    // ── Forgot password dialog ────────────────────────────────────────────────
    if (showForgot) {
        val currentTenantId = if (returning) (savedEmpIdentity?.second ?: tenantId) else tenantId
        AlertDialog(
            onDismissRequest = { showForgot = false },
            title = { Text("Reset Password") },
            text  = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (forgotInfo != null)
                        Text(forgotInfo!!, fontSize = 12.sp, color = MaterialTheme.colorScheme.secondary)
                    when (forgotStep) {
                        1 -> OutlinedTextField(
                            value = forgotIdentifier, onValueChange = { forgotIdentifier = it },
                            label = { Text("Employee ID or Email") }, singleLine = true,
                            shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()
                        )
                        2 -> OutlinedTextField(
                            value = otpCode, onValueChange = { otpCode = it.filter { c -> c.isDigit() }.take(6) },
                            label = { Text("6-Digit OTP") }, singleLine = true,
                            shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()
                        )
                        else -> OutlinedTextField(
                            value = resetNewPw, onValueChange = { resetNewPw = it },
                            label = { Text("New Password (8+ chars)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true, shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    session.baseUrl = serverUrl
                    scope.launch {
                        when (forgotStep) {
                            1 -> runCatching { api.forgotPasswordRequestOtp(currentTenantId, forgotIdentifier) }
                                    .onSuccess { res ->
                                        forgotInfo = res["message"]?.toString() ?: "OTP sent."
                                        if (res["otpSent"] == true) forgotStep = 2
                                    }
                                    .onFailure { forgotInfo = it.message }
                            2 -> runCatching { api.forgotPasswordVerifyOtp(currentTenantId, forgotIdentifier, otpCode) }
                                    .onSuccess { res ->
                                        verifyToken = res["verificationToken"]?.toString()
                                        forgotInfo  = "OTP verified! Enter new password."
                                        forgotStep  = 3
                                    }
                                    .onFailure { forgotInfo = it.message }
                            else -> runCatching {
                                        api.forgotPasswordReset(currentTenantId, forgotIdentifier, otpCode, verifyToken, resetNewPw)
                                    }
                                    .onSuccess { showForgot = false; errorMsg = null }
                                    .onFailure { forgotInfo = it.message }
                        }
                    }
                }) {
                    Text(when (forgotStep) { 1 -> "Send OTP"; 2 -> "Verify OTP"; else -> "Reset Password" })
                }
            },
            dismissButton = { TextButton(onClick = { showForgot = false }) { Text("Cancel") } }
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Returning-user header  — shows the saved account chip + "Not you?" link
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun ReturningSectionHeader(
    isAdmin:       Boolean,
    empIdentity:   Pair<String, String>?,   // (employeeId, tenantId)
    adminIdentity: String?,
    onNotYou:      () -> Unit
) {
    val accentColor = if (isAdmin) Indigo else Emerald
    val displayName = if (isAdmin) adminIdentity ?: "" else empIdentity?.first ?: ""
    val subtitle    = if (isAdmin) "Admin account" else empIdentity?.second?.takeIf { it.isNotBlank() }?.let { "Tenant: $it" } ?: "Employee account"

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Welcome back",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Account chip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(accentColor.copy(alpha = 0.08f))
                .border(1.dp, accentColor.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar circle
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    displayName.take(1).uppercase(),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(displayName, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = TextPrimary)
                Text(subtitle, fontSize = 11.sp, color = TextSub)
            }
            Icon(Icons.Default.CheckCircle, null, tint = accentColor, modifier = Modifier.size(18.dp))
        }

        // "Not you?" link
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Not you? ", fontSize = 12.sp, color = TextSub)
            Text(
                "Switch account",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                modifier = Modifier.clickable(onClick = onNotYou)
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Server-URL row (compact toggle button)
// When inline = true renders only the TextButton; caller places the expanded
// field separately. When inline = false the row + field are self-contained.
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun ServerUrlRow(
    show:        Boolean,
    onToggle:    () -> Unit,
    serverUrl:   String,
    onUrlChange: (String) -> Unit,
    inline:      Boolean = true
) {
    TextButton(
        onClick = onToggle,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
    ) {
        Icon(Icons.Default.SettingsEthernet, null, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text("Server", fontSize = 12.sp)
    }
    if (inline && show) {
        OutlinedTextField(
            value = serverUrl, onValueChange = onUrlChange,
            label = { Text("Backend URL") },
            supportingText = {
                Text("Emulator: http://10.0.2.2:8081  •  Real device: http://<PC-IP>:8081", fontSize = 11.sp)
            },
            singleLine = true, shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
