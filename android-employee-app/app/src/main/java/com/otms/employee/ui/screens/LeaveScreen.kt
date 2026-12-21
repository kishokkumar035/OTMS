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
import com.otms.employee.data.LeaveApplicationDto
import com.otms.employee.data.OtmsApiClient
import com.otms.employee.ui.theme.*
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun LeaveScreen(api: OtmsApiClient) {
    val scope = rememberCoroutineScope()
    var leaves   by remember { mutableStateOf<List<LeaveApplicationDto>>(emptyList()) }
    var loading  by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showApply by remember { mutableStateOf(false) }

    val leaveTypes = listOf("Casual Leave", "Sick Leave", "Emergency Leave", "Paid Leave", "Unpaid Leave")
    var selectedType by remember { mutableStateOf(leaveTypes[0]) }
    var startDate    by remember { mutableStateOf(LocalDate.now().toString()) }
    var endDate      by remember { mutableStateOf(LocalDate.now().toString()) }
    var reason       by remember { mutableStateOf("") }

    fun load() {
        scope.launch {
            loading = true
            runCatching { api.getLeaveHistory() }
                .onSuccess { leaves = it; errorMsg = null }
                .onFailure { errorMsg = it.message }
            loading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showApply = true },
                containerColor = Emerald,
                contentColor = Color(0xFF022C22),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Default.Add, "Apply Leave", modifier = Modifier.size(22.dp))
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ── Header ────────────────────────────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("My Leave Requests", style = MaterialTheme.typography.headlineSmall)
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

            if (!loading && leaves.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.BeachAccess, null, tint = TextDim, modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("No leave requests yet.", color = TextSub, fontSize = 14.sp)
                        Spacer(Modifier.height(4.dp))
                        Text("Tap + to apply for leave.", color = TextDim, fontSize = 12.sp)
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(leaves) { item ->
                        val statusColor = when (item.status?.uppercase()) {
                            "APPROVED" -> Emerald
                            "REJECTED" -> Rose
                            else       -> Amber
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier.size(8.dp).clip(CircleShape).background(statusColor)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(item.leaveType ?: "Leave", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(statusColor.copy(alpha = 0.12f))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            item.status ?: "PENDING",
                                            fontSize = 11.sp, fontWeight = FontWeight.Bold, color = statusColor
                                        )
                                    }
                                }

                                Text(
                                    "${item.startDate} → ${item.endDate}  (${item.totalDays} day${if ((item.totalDays ?: 1) != 1) "s" else ""})",
                                    fontSize = 12.sp, color = TextSub
                                )
                                if (!item.reason.isNullOrBlank()) {
                                    Text(item.reason, fontSize = 12.sp, color = TextSub)
                                }
                                if (!item.adminRemarks.isNullOrBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Comment, null, tint = Cyan, modifier = Modifier.size(12.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("${item.adminRemarks}", fontSize = 11.sp, color = Cyan)
                                    }
                                }
                                if ("PENDING".equals(item.status, ignoreCase = true)) {
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                runCatching { api.cancelLeave(item.id) }
                                                    .onSuccess { load() }
                                                    .onFailure { errorMsg = it.message }
                                            }
                                        },
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Icon(Icons.Default.Cancel, null, tint = Rose, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Cancel Request", color = Rose, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ── Apply Leave Dialog ────────────────────────────────────────────────────
    if (showApply) {
        AlertDialog(
            onDismissRequest = { showApply = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.EventNote, null, tint = Emerald, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Apply for Leave")
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Leave Type", fontSize = 12.sp, color = TextSub)
                    leaveTypes.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { t ->
                                FilterChip(
                                    selected = selectedType == t,
                                    onClick = { selectedType = t },
                                    label = { Text(t.replace(" Leave", ""), fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Emerald,
                                        selectedLabelColor = Color(0xFF022C22)
                                    )
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = startDate, onValueChange = { startDate = it },
                        label = { Text("Start Date") },
                        placeholder = { Text("YYYY-MM-DD") },
                        leadingIcon = { Icon(Icons.Default.CalendarToday, null, modifier = Modifier.size(16.dp)) },
                        singleLine = true, shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = endDate, onValueChange = { endDate = it },
                        label = { Text("End Date") },
                        placeholder = { Text("YYYY-MM-DD") },
                        leadingIcon = { Icon(Icons.Default.CalendarMonth, null, modifier = Modifier.size(16.dp)) },
                        singleLine = true, shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reason, onValueChange = { reason = it },
                        label = { Text("Reason") },
                        leadingIcon = { Icon(Icons.Default.Edit, null, modifier = Modifier.size(16.dp)) },
                        minLines = 2, shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            runCatching { api.applyLeave(selectedType, startDate, endDate, reason) }
                                .onSuccess { showApply = false; reason = ""; load() }
                                .onFailure { errorMsg = it.message }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald, contentColor = Color(0xFF022C22))
                ) {
                    Text("Submit Request", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showApply = false }) { Text("Cancel") }
            }
        )
    }
}
