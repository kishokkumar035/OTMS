package com.otms.employee.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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

@Composable
fun AppLockScreen(
    session: SessionManager,
    api: OtmsApiClient,
    onUnlocked: () -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val isAdmin = session.activeRole == SessionManager.ROLE_ADMIN
    val biometricAvailable = remember { BiometricHelper.isAvailable(context) }
    val canFingerprint = biometricAvailable && if (isAdmin) session.isAdminBiometricEnabled() else session.isEmployeeBiometricEnabled()

    // Account display
    val accountLabel = if (isAdmin) {
        session.getLastAdminIdentity() ?: session.getAdminUser()?.username ?: "Admin"
    } else {
        val identity = session.getLastEmployeeIdentity()
        identity?.first ?: session.getUser()?.fullName ?: "Employee"
    }
    val roleLabel = if (isAdmin) "Administrator" else "Employee"

    var showPasswordForm by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun doFingerprintUnlock() {
        BiometricHelper.authenticate(
            context = context,
            title = "Unlock OTMS",
            subtitle = if (isAdmin) session.getAdminBiometricLabel() else session.getEmployeeBiometricLabel(),
            negativeButtonText = "Use Password",
            onSuccess = {
                loading = true
                errorMsg = null
                scope.launch {
                    runCatching {
                        if (isAdmin) api.loginAdminWithBiometricToken()
                        else api.loginEmployeeWithBiometricToken()
                    }
                        .onSuccess { onUnlocked() }
                        .onFailure { e ->
                            errorMsg = e.message ?: "Fingerprint unlock failed."
                            showPasswordForm = true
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

    fun doPasswordUnlock() {
        if (password.isBlank()) { errorMsg = "Please enter your password."; return }
        loading = true; errorMsg = null
        scope.launch {
            runCatching {
                if (isAdmin) {
                    val username = session.getLastAdminIdentity()
                        ?: session.getAdminUser()?.username
                        ?: throw Exception("No saved admin identity.")
                    api.adminLogin(username, password)
                } else {
                    val identity = session.getLastEmployeeIdentity()
                        ?: throw Exception("No saved employee identity.")
                    api.login(identity.second, identity.first, password)
                }
            }
                .onSuccess { onUnlocked() }
                .onFailure { e -> errorMsg = e.message ?: "Unlock failed." }
            loading = false
        }
    }

    // Auto-trigger fingerprint on first composition if available
    LaunchedEffect(Unit) {
        if (canFingerprint) doFingerprintUnlock()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050911))
    ) {
        // Background glow blobs
        Box(
            modifier = Modifier
                .size(380.dp)
                .align(Alignment.TopCenter)
                .offset(y = (-100).dp)
                .background(
                    Brush.radialGradient(listOf(Emerald.copy(alpha = 0.08f), Color.Transparent)),
                    CircleShape
                )
        )
        Box(
            modifier = Modifier
                .size(280.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 80.dp, y = 80.dp)
                .background(
                    Brush.radialGradient(listOf(Indigo.copy(alpha = 0.06f), Color.Transparent)),
                    CircleShape
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Logo
            OtmsLogoIcon(size = 72.dp)

            Spacer(Modifier.height(20.dp))

            Text(
                "OTMS",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
            Text(
                "App Locked",
                fontSize = 14.sp,
                color = TextSub,
                letterSpacing = 2.sp
            )

            Spacer(Modifier.height(28.dp))

            // Account chip
            Surface(
                shape = RoundedCornerShape(50.dp),
                color = Color(0xFF0D1526),
                modifier = Modifier
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (isAdmin) Indigo.copy(alpha = 0.2f) else Emerald.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isAdmin) Icons.Default.AdminPanelSettings else Icons.Default.Person,
                            contentDescription = null,
                            tint = if (isAdmin) Indigo else Emerald,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Column {
                        Text(accountLabel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                        Text(roleLabel, fontSize = 11.sp, color = TextSub)
                    }
                }
            }

            Spacer(Modifier.height(32.dp))

            // Error message
            if (errorMsg != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Rose.copy(alpha = 0.1f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.ErrorOutline, null, tint = Rose, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(errorMsg!!, color = Rose, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { errorMsg = null }, modifier = Modifier.size(20.dp)) {
                        Icon(Icons.Default.Close, null, tint = Rose, modifier = Modifier.size(13.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            // Fingerprint button
            if (canFingerprint) {
                Button(
                    onClick = { doFingerprintUnlock() },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isAdmin) Indigo else Emerald,
                        contentColor = Color.White
                    )
                ) {
                    if (loading && !showPasswordForm) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Icon(Icons.Default.Fingerprint, null, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Unlock with Fingerprint", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }

                Spacer(Modifier.height(12.dp))
            }

            // Use Password button / form
            AnimatedVisibility(
                visible = !showPasswordForm,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                OutlinedButton(
                    onClick = { showPasswordForm = true; errorMsg = null },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Lock, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Use Password", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }

            AnimatedVisibility(
                visible = showPasswordForm,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { doPasswordUnlock() }),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = { doPasswordUnlock() },
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(13.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isAdmin) Indigo else Emerald,
                            contentColor = Color.White
                        )
                    ) {
                        if (loading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.Default.LockOpen, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Unlock", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }
            }

            Spacer(Modifier.height(32.dp))

            // Sign out link
            TextButton(onClick = { onLogout() }) {
                Icon(Icons.Default.Logout, null, modifier = Modifier.size(16.dp), tint = TextSub)
                Spacer(Modifier.width(6.dp))
                Text("Sign Out", color = TextSub, fontSize = 13.sp)
            }
        }
    }
}
