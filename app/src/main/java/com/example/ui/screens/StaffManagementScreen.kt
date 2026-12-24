package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.Formatters
import com.example.data.local.StaffMemberEntity
import com.example.ui.BbfViewModel
import com.example.ui.components.BbfEmptyState
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.UUID

@Composable
fun StaffManagementScreen(
    viewModel: BbfViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val staff by viewModel.staff.collectAsStateWithLifecycle()
    val salaries by viewModel.salaries.collectAsStateWithLifecycle()
    val commissions by viewModel.commissions.collectAsStateWithLifecycle()
    val attendance by viewModel.attendance.collectAsStateWithLifecycle()
    val bills by viewModel.bills.collectAsStateWithLifecycle()
    val monthKey = remember { Formatters.monthKey() }

    var editStaff by remember { mutableStateOf<StaffMemberEntity?>(null) }
    var payStaff by remember { mutableStateOf<StaffMemberEntity?>(null) }
    var confirmDelete by remember { mutableStateOf<StaffMemberEntity?>(null) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("Salesmen & Payroll", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Button(onClick = { editStaff = StaffMemberEntity("st_${UUID.randomUUID()}", "", joiningMonth = monthKey) }) {
                Text("+ Add")
            }
        }

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (staff.isEmpty()) {
                item { BbfEmptyState(Icons.Filled.Groups, "No Salesmen Added", "Add staff with monthly/daily wages and commission rules.") }
            } else {
                items(staff, key = { it.staffId }) { s ->
                    val monthAtt = attendance.filter { it.staffId == s.staffId && it.monthKey == monthKey }
                    val presentDays = monthAtt.sumOf {
                        when (it.status) { "FULL_DAY" -> 1.0; "HALF_DAY" -> 0.5; else -> 0.0 }
                    }
                    val earnedBase = if (s.salaryType == "DAILY") s.dailyWage * presentDays else s.fixedMonthlySalary
                    val earnedComm = commissions.filter { it.staffId == s.staffId && it.monthKey == monthKey }.sumOf { it.commissionAmount }
                    val paidThisMonth = salaries.filter { it.staffId == s.staffId && it.monthKey == monthKey }.sumOf { it.amount }
                    val pending = Formatters.round2(earnedBase + earnedComm + s.carryForward - paidThisMonth)
                    val totalSales = bills.filter { it.salesmanId == s.staffId && it.status != "QUOTATION" }.sumOf { it.grandTotal }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(s.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("${s.mobile} • ${if (s.salaryType == "DAILY") "₹${s.dailyWage}/day" else "₹${s.fixedMonthlySalary}/mo"} • Comm ${s.commissionPercent}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(Formatters.inr(pending), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = if (pending > 0) AmberWarn else EmeraldProfit)
                            }
                            Text(
                                "Attendance: $presentDays d | Sales: ${Formatters.inr(totalSales)} | Comm: ${Formatters.inr(earnedComm)} | Paid: ${Formatters.inr(paidThisMonth)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilledTonalButton(onClick = { payStaff = s }) { Text("Pay Salary / Adv") }
                                TextButton(onClick = { editStaff = s }) { Text("Edit") }
                                IconButton(onClick = { confirmDelete = s }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete salesman", tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            if (salaries.isNotEmpty()) {
                item { Text("RECENT PAYOUT HISTORY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
                items(salaries.take(20), key = { it.salaryId }) { sp ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${sp.staffName} • ${sp.type} (${sp.paymentMode}) • ${Formatters.date(sp.createdAt)}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Text(Formatters.inr(sp.amount), fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    editStaff?.let { initial ->
        var name by remember { mutableStateOf(initial.name) }
        var mob by remember { mutableStateOf(initial.mobile) }
        var type by remember { mutableStateOf(initial.salaryType) }
        var monthly by remember { mutableStateOf(if (initial.fixedMonthlySalary > 0) initial.fixedMonthlySalary.toString() else "") }
        var daily by remember { mutableStateOf(if (initial.dailyWage > 0) initial.dailyWage.toString() else "") }
        var comm by remember { mutableStateOf(if (initial.commissionPercent > 0) initial.commissionPercent.toString() else "") }
        var carry by remember { mutableStateOf(if (initial.carryForward != 0.0) initial.carryForward.toString() else "") }

        AlertDialog(
            onDismissRequest = { editStaff = null },
            title = { Text(if (initial.name.isBlank()) "Add Salesman" else "Edit Salesman") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = mob, onValueChange = { mob = it }, label = { Text("Mobile") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = type == "MONTHLY", onClick = { type = "MONTHLY" }, label = { Text("Monthly Fixed") })
                        FilterChip(selected = type == "DAILY", onClick = { type = "DAILY" }, label = { Text("Daily Wage") })
                    }
                    if (type == "MONTHLY") {
                        OutlinedTextField(value = monthly, onValueChange = { monthly = it }, label = { Text("Monthly Salary (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    } else {
                        OutlinedTextField(value = daily, onValueChange = { daily = it }, label = { Text("Daily Wage (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = comm, onValueChange = { comm = it }, label = { Text("Comm %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = carry, onValueChange = { carry = it }, label = { Text("Carry Fwd ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        viewModel.saveStaff(
                            initial.copy(
                                name = name.trim(), mobile = mob.trim(), salaryType = type,
                                fixedMonthlySalary = monthly.toDoubleOrNull() ?: 0.0,
                                dailyWage = daily.toDoubleOrNull() ?: 0.0,
                                commissionPercent = comm.toDoubleOrNull() ?: 0.0,
                                carryForward = carry.toDoubleOrNull() ?: 0.0
                            )
                        )
                        editStaff = null
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editStaff = null }) { Text("Cancel") } }
        )
    }

    payStaff?.let { s ->
        var type by remember { mutableStateOf("SALARY") }
        var mode by remember { mutableStateOf("CASH") }
        var amt by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { payStaff = null },
            title = { Text("Record Payout: ${s.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Only deducted from Cash/UPI/Bank ledger when recorded here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("SALARY", "ADVANCE", "COMMISSION").forEach { t -> FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t) }) }
                    }
                    OutlinedTextField(value = amt, onValueChange = { amt = it }, label = { Text("Amount (₹)*") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CASH", "UPI", "BANK").forEach { m -> FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m) }) }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    val v = amt.toDoubleOrNull() ?: 0.0
                    if (v > 0) viewModel.paySalary(s, type, v, mode, monthKey, note)
                    payStaff = null
                }) { Text("Pay Now") }
            },
            dismissButton = { TextButton(onClick = { payStaff = null }) { Text("Cancel") } }
        )
    }

    confirmDelete?.let { s ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Remove ${s.name}?") },
            text = { Text("Historical salary and sales records will remain preserved.") },
            confirmButton = { Button(onClick = { viewModel.deleteStaff(s); confirmDelete = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } }
        )
    }
}
