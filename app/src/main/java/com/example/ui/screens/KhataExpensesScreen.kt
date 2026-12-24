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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.Formatters
import com.example.core.ReceiptPdfPrinter
import com.example.data.local.CustomerEntity
import com.example.data.local.ExpenseEntity
import com.example.ui.BbfViewModel
import com.example.ui.components.BbfEmptyState
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.UUID

@Composable
fun KhataExpensesScreen(
    viewModel: BbfViewModel,
    isOwnerUnlocked: Boolean,
    onRequestOwnerUnlock: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val khata by viewModel.khataEntries.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val promos by viewModel.promos.collectAsStateWithLifecycle()
    val store by viewModel.store.collectAsStateWithLifecycle()

    var tab by remember { mutableIntStateOf(0) }
    var collectCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var showAddCustomer by remember { mutableStateOf(false) }
    var editPtsCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var showExpenseDialog by remember { mutableStateOf<ExpenseEntity?>(null) }
    var isNewExpense by remember { mutableStateOf(true) }
    var showPromoDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("Khata, Expenses & Promos", style = MaterialTheme.typography.titleLarge)
        }

        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Khata") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Expenses") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Promos") })
        }

        when (tab) {
            0 -> {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Total Udhaar: ${Formatters.inr(customers.sumOf { it.outstandingBalance })}", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = AmberWarn)
                    Button(onClick = { showAddCustomer = true }) { Text("+ Customer") }
                }
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (customers.isEmpty()) item { BbfEmptyState(Icons.Filled.People, "No Customers Yet", "Add customers or bill with a mobile number to track Udhaar & VIP points.") }
                    items(customers, key = { it.customerId }) { c ->
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text(c.name, fontWeight = FontWeight.SemiBold)
                                        Text("${c.mobile} • VIP Pts: ${c.loyaltyPoints}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(Formatters.inr(c.outstandingBalance), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = if (c.outstandingBalance > 0) AmberWarn else EmeraldProfit)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (c.outstandingBalance > 0) {
                                        FilledTonalButton(onClick = { collectCustomer = c }) { Text("Collect") }
                                        OutlinedButton(onClick = {
                                            val msg = "Namaste ${c.name}, gentle reminder from ${store?.storeName ?: "BBF – Big Boy's Fashion"}: pending balance is ${Formatters.inr(c.outstandingBalance, true)}. Thank you!"
                                            ReceiptPdfPrinter.shareWhatsAppText(context, c.mobile, msg)
                                        }) { Text("WA Remind") }
                                    }
                                    TextButton(onClick = { editPtsCustomer = c }) { Text("VIP Pts") }
                                }
                            }
                        }
                    }
                    if (khata.isNotEmpty()) {
                        item { Text("RECENT KHATA ENTRIES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp)) }
                        items(khata.take(20), key = { it.entryId }) { k ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${k.customerName} • ${k.type} (${k.paymentMode})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(Formatters.inr(k.amount), fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall, color = if (k.type == "CREDIT_PAYMENT") EmeraldProfit else AmberWarn)
                            }
                        }
                    }
                }
            }
            1 -> {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Total: ${Formatters.inr(expenses.sumOf { it.amount })}", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = CrimsonAlert)
                    Button(onClick = {
                        isNewExpense = true
                        showExpenseDialog = ExpenseEntity(expenseId = "exp_${UUID.randomUUID()}", title = "", amount = 0.0)
                    }) { Text("+ Expense") }
                }
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (expenses.isEmpty()) item { BbfEmptyState(Icons.Filled.Receipt, "No Expenses", "Track tea, rent, electricity, transport and shop expenses.") }
                    items(expenses, key = { it.expenseId }) { e ->
                        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(e.title, fontWeight = FontWeight.SemiBold)
                                    Text("${e.paymentMode} • ${Formatters.date(e.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(Formatters.inr(e.amount), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = CrimsonAlert)
                                IconButton(onClick = {
                                    if (!isOwnerUnlocked) onRequestOwnerUnlock()
                                    else { isNewExpense = false; showExpenseDialog = e }
                                }) { Icon(Icons.Filled.Edit, contentDescription = "Edit expense", modifier = Modifier.size(18.dp)) }
                                IconButton(onClick = {
                                    if (!isOwnerUnlocked) onRequestOwnerUnlock()
                                    else viewModel.deleteExpense(e)
                                }) { Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete expense", tint = CrimsonAlert, modifier = Modifier.size(18.dp)) }
                            }
                        }
                    }
                }
            }
            2 -> {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                    Button(onClick = { showPromoDialog = true }) { Text("+ Promo Code") }
                }
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (promos.isEmpty()) item { BbfEmptyState(Icons.Filled.LocalOffer, "No Promo Codes", "Create flat or percentage offers with expiry & minimum bill rules.") }
                    items(promos, key = { it.promoId }) { p ->
                        val expired = p.expiresAt < System.currentTimeMillis()
                        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(p.code, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = if (expired) CrimsonAlert else MaterialTheme.colorScheme.primary)
                                    Text(
                                        "${if (p.discountType == "PERCENT") "${p.discountValue}%" else Formatters.inr(p.discountValue)} off • Min ${Formatters.inr(p.minBillValue)} • ${if (expired) "EXPIRED" else "Valid till ${Formatters.date(p.expiresAt)}"}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                IconButton(onClick = { viewModel.deletePromo(p.promoId) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete promo", tint = CrimsonAlert)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    collectCustomer?.let { c ->
        var amt by remember { mutableStateOf(c.outstandingBalance.toString()) }
        var mode by remember { mutableStateOf("CASH") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { collectCustomer = null },
            title = { Text("Collect Udhaar: ${c.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Outstanding: ${Formatters.inr(c.outstandingBalance)}", color = AmberWarn)
                    OutlinedTextField(value = amt, onValueChange = { amt = it }, label = { Text("Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CASH", "UPI", "CARD").forEach { m -> FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m) }) }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    val v = amt.toDoubleOrNull() ?: 0.0
                    if (v > 0) viewModel.collectKhata(c, v, mode, note)
                    collectCustomer = null
                }) { Text("Save Payment") }
            },
            dismissButton = { TextButton(onClick = { collectCustomer = null }) { Text("Cancel") } }
        )
    }

    if (showAddCustomer) {
        var name by remember { mutableStateOf("") }
        var mob by remember { mutableStateOf("") }
        var addr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCustomer = false },
            title = { Text("Add Customer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer Name*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = mob, onValueChange = { mob = it }, label = { Text("Mobile") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = addr, onValueChange = { addr = it }, label = { Text("Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = { if (name.isNotBlank()) { viewModel.saveCustomer(name, mob, addr); showAddCustomer = false } }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddCustomer = false }) { Text("Cancel") } }
        )
    }

    editPtsCustomer?.let { c ->
        var pts by remember { mutableStateOf(c.loyaltyPoints.toString()) }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { editPtsCustomer = null },
            title = { Text("VIP Points: ${c.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = pts, onValueChange = { pts = it }, label = { Text("Total Points") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Reason") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.updateCustomerPoints(c, pts.toIntOrNull() ?: 0, note); editPtsCustomer = null }) { Text("Update") }
            },
            dismissButton = { TextButton(onClick = { editPtsCustomer = null }) { Text("Cancel") } }
        )
    }

    showExpenseDialog?.let { exp ->
        var title by remember { mutableStateOf(exp.title) }
        var amount by remember { mutableStateOf(if (exp.amount > 0) exp.amount.toString() else "") }
        var mode by remember { mutableStateOf(exp.paymentMode) }
        AlertDialog(
            onDismissRequest = { showExpenseDialog = null },
            title = { Text(if (isNewExpense) "Add Daily Expense" else "Edit Expense") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Expense Title*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Amount (₹)*") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CASH", "UPI", "CARD").forEach { m -> FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m) }) }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val v = amount.toDoubleOrNull() ?: 0.0
                    if (title.isNotBlank() && v > 0) {
                        viewModel.saveExpense(exp.copy(title = title.trim(), amount = v, paymentMode = mode), isNewExpense)
                        showExpenseDialog = null
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showExpenseDialog = null }) { Text("Cancel") } }
        )
    }

    if (showPromoDialog) {
        var code by remember { mutableStateOf("") }
        var type by remember { mutableStateOf("PERCENT") }
        var value by remember { mutableStateOf("") }
        var minBill by remember { mutableStateOf("0") }
        var days by remember { mutableStateOf("30") }
        AlertDialog(
            onDismissRequest = { showPromoDialog = false },
            title = { Text("Create Promo Code") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = code, onValueChange = { code = it.uppercase() }, label = { Text("Code (e.g. BBF10)*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = type == "PERCENT", onClick = { type = "PERCENT" }, label = { Text("% Off") })
                        FilterChip(selected = type == "FLAT", onClick = { type = "FLAT" }, label = { Text("₹ Flat") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text("Value") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = minBill, onValueChange = { minBill = it }, label = { Text("Min ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = days, onValueChange = { days = it }, label = { Text("Days") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(0.8f))
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val v = value.toDoubleOrNull() ?: 0.0
                    if (code.isNotBlank() && v > 0) {
                        viewModel.savePromo(code, type, v, minBill.toDoubleOrNull() ?: 0.0, (days.toIntOrNull() ?: 30).coerceAtLeast(1))
                        showPromoDialog = false
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showPromoDialog = false }) { Text("Cancel") } }
        )
    }
}
