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
import androidx.compose.material.icons.filled.Print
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
import com.example.ui.BbfViewModel
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.JetBrainsMonoFontFamily
import org.json.JSONObject

@Composable
fun CashDrawerScreen(
    viewModel: BbfViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val ledger by viewModel.cashLedger.collectAsStateWithLifecycle()
    val bills by viewModel.bills.collectAsStateWithLifecycle()
    val todayKey = remember { Formatters.dayKey() }

    var openingText by remember(prefs.openingCashToday) {
        mutableStateOf(if (prefs.openingCashToday > 0) prefs.openingCashToday.toInt().toString() else "0")
    }
    var n500 by remember { mutableStateOf("") }
    var n200 by remember { mutableStateOf("") }
    var n100 by remember { mutableStateOf("") }
    var n50 by remember { mutableStateOf("") }
    var n20 by remember { mutableStateOf("") }
    var n10 by remember { mutableStateOf("") }
    var coins by remember { mutableStateOf("") }

    val todayLedger = remember(ledger, todayKey) { ledger.filter { it.dayKey == todayKey } }
    val cashSales = todayLedger.filter { it.type == "CASH_SALE" }.sumOf { it.amount }
    val cashKhata = todayLedger.filter { it.type == "CASH_KHATA" }.sumOf { it.amount }
    val cashExpenses = -todayLedger.filter { it.type == "CASH_EXPENSE" }.sumOf { it.amount }
    val cashRefunds = -todayLedger.filter { it.type == "CASH_REFUND" }.sumOf { it.amount }
    val cashSalaries = -todayLedger.filter { it.type == "CASH_SALARY" }.sumOf { it.amount }
    val opening = openingText.toDoubleOrNull() ?: 0.0
    val expected = Formatters.round2(opening + cashSales + cashKhata - cashExpenses - cashRefunds - cashSalaries)

    val physical = (n500.toIntOrNull() ?: 0) * 500.0 +
        (n200.toIntOrNull() ?: 0) * 200.0 +
        (n100.toIntOrNull() ?: 0) * 100.0 +
        (n50.toIntOrNull() ?: 0) * 50.0 +
        (n20.toIntOrNull() ?: 0) * 20.0 +
        (n10.toIntOrNull() ?: 0) * 10.0 +
        (coins.toDoubleOrNull() ?: 0.0)
    val variance = Formatters.round2(physical - expected)
    val zReports = remember(ledger) { ledger.filter { it.type == "Z_REPORT" } }
    val todayBills = remember(bills, todayKey) { bills.filter { it.dayKey == todayKey && it.status != "QUOTATION" } }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("Cash Drawer & Z-Report", style = MaterialTheme.typography.titleLarge)
        }

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                OutlinedTextField(
                    value = openingText,
                    onValueChange = {
                        openingText = it
                        viewModel.saveOpeningCash(it.toDoubleOrNull() ?: 0.0)
                    },
                    label = { Text("Opening Cash (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        DrawerLine("Opening Cash", Formatters.inr(opening))
                        DrawerLine("+ Cash Sales", Formatters.inr(cashSales), EmeraldProfit)
                        DrawerLine("+ Cash Khata Collected", Formatters.inr(cashKhata), EmeraldProfit)
                        DrawerLine("- Cash Expenses", Formatters.inr(cashExpenses), CrimsonAlert)
                        DrawerLine("- Cash Refunds", Formatters.inr(cashRefunds), CrimsonAlert)
                        DrawerLine("- Cash Salary Payouts", Formatters.inr(cashSalaries), CrimsonAlert)
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Expected Drawer Cash", fontWeight = FontWeight.Bold)
                            Text(Formatters.inr(expected, true), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            item {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Currency Denomination Counter", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DenomField("₹500 x", n500, { n500 = it }, Modifier.weight(1f))
                            DenomField("₹200 x", n200, { n200 = it }, Modifier.weight(1f))
                            DenomField("₹100 x", n100, { n100 = it }, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DenomField("₹50 x", n50, { n50 = it }, Modifier.weight(1f))
                            DenomField("₹20 x", n20, { n20 = it }, Modifier.weight(1f))
                            DenomField("₹10 x", n10, { n10 = it }, Modifier.weight(1f))
                        }
                        OutlinedTextField(
                            value = coins, onValueChange = { coins = it },
                            label = { Text("Coins / Extra Amount (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Physical Cash Counted", fontWeight = FontWeight.SemiBold)
                            Text(Formatters.inr(physical, true), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (variance < 0) "Short Cash" else if (variance > 0) "Excess Cash" else "Balanced", fontWeight = FontWeight.Bold)
                            Text(
                                Formatters.inr(variance, true),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = if (variance == 0.0) EmeraldProfit else if (variance < 0) CrimsonAlert else AmberWarn
                            )
                        }
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val dJson = JSONObject().apply {
                                put("500", n500.toIntOrNull() ?: 0); put("200", n200.toIntOrNull() ?: 0)
                                put("100", n100.toIntOrNull() ?: 0); put("50", n50.toIntOrNull() ?: 0)
                                put("20", n20.toIntOrNull() ?: 0); put("10", n10.toIntOrNull() ?: 0)
                                put("coins", coins.toDoubleOrNull() ?: 0.0)
                            }.toString()
                            viewModel.saveZReport(opening, expected, physical, dJson, "Closing Z-Report $todayKey")
                        },
                        modifier = Modifier.weight(1f).height(52.dp)
                    ) { Text("Save Z-Report") }
                    OutlinedButton(
                        onClick = {
                            val lines = listOf(
                                "Date: $todayKey",
                                "Total Sales: ${Formatters.inr(todayBills.sumOf { it.grandTotal }, true)} (${todayBills.size} bills)",
                                "Cash: ${Formatters.inr(todayBills.sumOf { it.cashAmount })} | UPI: ${Formatters.inr(todayBills.sumOf { it.upiAmount })} | Card: ${Formatters.inr(todayBills.sumOf { it.cardAmount })}",
                                "Opening Cash: ${Formatters.inr(opening)}",
                                "Cash Expenses: ${Formatters.inr(cashExpenses)} | Refunds: ${Formatters.inr(cashRefunds)} | Salaries: ${Formatters.inr(cashSalaries)}",
                                "Expected Cash: ${Formatters.inr(expected, true)}",
                                "Physical Cash: ${Formatters.inr(physical, true)}",
                                "Short/Excess Variance: ${Formatters.inr(variance, true)}"
                            )
                            val pdf = ReceiptPdfPrinter.generateSimpleReportPdf(context, "BBF Day-End Z-Report ($todayKey)", lines, "bbf_zreport")
                            ReceiptPdfPrinter.printPdfFile(context, pdf, "BBF_ZReport_$todayKey")
                        },
                        modifier = Modifier.weight(1f).height(52.dp)
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Print Z-PDF")
                    }
                }
            }

            if (zReports.isNotEmpty()) {
                item { Text("PREVIOUS Z-REPORTS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
                items(zReports.take(10), key = { it.entryId }) { z ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${z.dayKey} • Exp ${Formatters.inr(z.expectedCash)}", style = MaterialTheme.typography.bodySmall)
                        Text("Phy ${Formatters.inr(z.physicalCash)} (${Formatters.inr(z.variance)})", fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall, color = if (z.variance < 0) CrimsonAlert else EmeraldProfit)
                    }
                }
            }
        }
    }
}

@Composable
private fun DenomField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier) {
    OutlinedTextField(
        value = value, onValueChange = { if (it.all(Char::isDigit)) onChange(it) },
        label = { Text(label) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true, modifier = modifier
    )
}

@Composable
private fun DrawerLine(label: String, value: String, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall, color = color, fontWeight = FontWeight.Medium)
    }
}
