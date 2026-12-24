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
import com.example.data.local.BillEntity
import com.example.data.local.BillItemEntity
import com.example.domain.PaymentMode
import com.example.ui.BbfViewModel
import com.example.ui.components.BbfEmptyState
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch

@Composable
fun BillsReturnsScreen(
    viewModel: BbfViewModel,
    isOwnerUnlocked: Boolean,
    onRequestOwnerUnlock: () -> Unit,
    onEditBillInPos: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val scope = rememberCoroutineScope()
    val bills by viewModel.bills.collectAsStateWithLifecycle()
    val returns by viewModel.returns.collectAsStateWithLifecycle()
    val creditNotes by viewModel.creditNotes.collectAsStateWithLifecycle()

    var tab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var payModeBill by remember { mutableStateOf<BillEntity?>(null) }
    var returnDialogState by remember { mutableStateOf<Pair<BillEntity, List<BillItemEntity>>?>(null) }

    val filteredBills = remember(bills, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) bills else bills.filter {
            it.invoiceNumber.lowercase().contains(q) || it.customerName.lowercase().contains(q) || it.customerMobile.contains(q)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("Bills, Returns & Credit Notes", style = MaterialTheme.typography.titleLarge)
        }

        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Bills (${bills.size})") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Returns (${returns.size})") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Credits (${creditNotes.size})") })
        }

        when (tab) {
            0 -> {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search invoice #, customer or mobile...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(12.dp)
                )
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (filteredBills.isEmpty()) {
                        item { BbfEmptyState(Icons.Filled.ReceiptLong, "No Bills Yet", "Completed POS invoices will appear here.") }
                    } else {
                        items(filteredBills, key = { it.billId }) { bill ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(bill.invoiceNumber, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                                            Text("${bill.customerName} • ${Formatters.dateTime(bill.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(Formatters.inr(bill.grandTotal, true), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                            Text("${bill.paymentMode} • ${bill.status}", style = MaterialTheme.typography.labelSmall, color = if (bill.dueAmount > 0) AmberWarn else EmeraldProfit)
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TextButton(onClick = { viewModel.openReceipt(bill) }) { Text("Receipt") }
                                        TextButton(onClick = { payModeBill = bill }) { Text("Pay Mode") }
                                        TextButton(onClick = {
                                            scope.launch {
                                                val items = viewModel.getBillItems(bill.billId)
                                                returnDialogState = bill to items
                                            }
                                        }) { Text("Return") }
                                        TextButton(onClick = {
                                            if (!isOwnerUnlocked) onRequestOwnerUnlock()
                                            else {
                                                viewModel.loadBillForEdit(bill)
                                                onEditBillInPos()
                                            }
                                        }) { Text("Edit") }
                                        IconButton(onClick = {
                                            if (!isOwnerUnlocked) onRequestOwnerUnlock()
                                            else viewModel.deleteBill(bill)
                                        }) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete bill", tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            1 -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (returns.isEmpty()) item { BbfEmptyState(Icons.Filled.AssignmentReturn, "No Returns", "Processed partial or full returns appear here.") }
                items(returns, key = { it.returnId }) { r ->
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("${r.productName} (x${r.qty})", fontWeight = FontWeight.SemiBold)
                                Text("${r.invoiceNumber} • ${r.refundMode} • ${Formatters.dateTime(r.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("-${Formatters.inr(r.refundAmount)}", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = CrimsonAlert)
                        }
                    }
                }
            }
            2 -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (creditNotes.isEmpty()) item { BbfEmptyState(Icons.Filled.CardGiftcard, "No Credit Notes", "Credit notes issued on returns appear here.") }
                items(creditNotes, key = { it.noteId }) { cn ->
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(cn.noteNumber, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                                Text("${cn.customerName} • ${cn.status}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(Formatters.inr(cn.amount), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = EmeraldProfit)
                        }
                    }
                }
            }
        }
    }

    payModeBill?.let { b ->
        AlertDialog(
            onDismissRequest = { payModeBill = null },
            title = { Text("Change Payment Mode (${b.invoiceNumber})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentMode.entries.forEach { pm ->
                        FilledTonalButton(
                            onClick = { viewModel.changePaymentMode(b, pm); payModeBill = null },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(pm.label) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { payModeBill = null }) { Text("Cancel") } }
        )
    }

    returnDialogState?.let { (bill, items) ->
        var selectedItem by remember { mutableStateOf(items.firstOrNull { it.qty > it.returnedQty }) }
        var qtyStr by remember { mutableStateOf("1") }
        var refundStr by remember { mutableStateOf(selectedItem?.unitPrice?.toString() ?: "") }
        var refundMode by remember { mutableStateOf("CASH") }
        var reason by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { returnDialogState = null },
            title = { Text("Return Item • ${bill.invoiceNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (selectedItem == null) {
                        Text("All items on this bill are already returned.")
                    } else {
                        items.filter { it.qty > it.returnedQty }.forEach { bi ->
                            FilterChip(
                                selected = selectedItem?.billItemId == bi.billItemId,
                                onClick = { selectedItem = bi; refundStr = bi.unitPrice.toString() },
                                label = { Text("${bi.productName} (max ${bi.qty - bi.returnedQty})") }
                            )
                        }
                        OutlinedTextField(value = qtyStr, onValueChange = { qtyStr = it }, label = { Text("Return Qty") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = refundStr, onValueChange = { refundStr = it }, label = { Text("Refund Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("CASH", "UPI", "CREDIT_NOTE").forEach { m ->
                                FilterChip(selected = refundMode == m, onClick = { refundMode = m }, label = { Text(m.replace('_', ' ')) })
                            }
                        }
                        OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                if (selectedItem != null) {
                    Button(onClick = {
                        viewModel.processReturn(
                            bill, selectedItem!!, qtyStr.toIntOrNull() ?: 1,
                            refundStr.toDoubleOrNull() ?: selectedItem!!.unitPrice,
                            refundMode, reason
                        )
                        returnDialogState = null
                    }) { Text("Process Return") }
                }
            },
            dismissButton = { TextButton(onClick = { returnDialogState = null }) { Text("Close") } }
        )
    }
}
