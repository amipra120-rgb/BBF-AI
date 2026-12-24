package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.Formatters
import com.example.core.ReceiptPdfPrinter
import com.example.ui.BbfViewModel
import com.example.ui.components.BbfKpiCard
import com.example.ui.theme.*
import java.io.File

private enum class ReportPeriod(val label: String) {
    TODAY("Today"), MONTH("This Month"), ALL("All Time")
}

@Composable
fun OwnerDashboardScreen(
    viewModel: BbfViewModel,
    isOwnerUnlocked: Boolean,
    onRequestUnlock: () -> Unit
) {
    if (!isOwnerUnlocked) {
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(64.dp))
            Spacer(Modifier.height(14.dp))
            Text("Owner Dashboard Locked", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("Protected financials, profit/loss, stock valuation & business analytics require Owner PIN unlock.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(18.dp))
            Button(onClick = onRequestUnlock, modifier = Modifier.height(52.dp).testTag("unlock_owner_dashboard_button")) {
                Icon(Icons.Filled.LockOpen, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Unlock Owner Dashboard")
            }
        }
        return
    }

    val context = LocalContext.current
    val bills by viewModel.bills.collectAsStateWithLifecycle()
    val allItems by viewModel.allBillItems.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    val salaries by viewModel.salaries.collectAsStateWithLifecycle()
    val commissions by viewModel.commissions.collectAsStateWithLifecycle()

    var period by remember { mutableStateOf(ReportPeriod.TODAY) }
    val todayKey = remember { Formatters.dayKey() }
    val monthKey = remember { Formatters.monthKey() }

    val filteredBills = remember(bills, period, todayKey, monthKey) {
        bills.filter { b ->
            b.status != "QUOTATION" && when (period) {
                ReportPeriod.TODAY -> b.dayKey == todayKey
                ReportPeriod.MONTH -> b.monthKey == monthKey
                ReportPeriod.ALL -> true
            }
        }
    }
    val filteredBillIds = remember(filteredBills) { filteredBills.map { it.billId }.toSet() }
    val filteredItemsSold = remember(allItems, filteredBillIds) {
        allItems.filter { it.billId in filteredBillIds }.sumOf { (it.qty - it.returnedQty).coerceAtLeast(0) }
    }
    val filteredExpenses = remember(expenses, period, todayKey, monthKey) {
        expenses.filter { e ->
            when (period) {
                ReportPeriod.TODAY -> e.dayKey == todayKey
                ReportPeriod.MONTH -> e.monthKey == monthKey
                ReportPeriod.ALL -> true
            }
        }.sumOf { it.amount }
    }
    val filteredSalary = remember(salaries, period, todayKey, monthKey) {
        salaries.filter { s ->
            when (period) {
                ReportPeriod.TODAY -> s.dayKey == todayKey
                ReportPeriod.MONTH -> s.monthKey == monthKey
                ReportPeriod.ALL -> true
            }
        }.sumOf { it.amount }
    }
    val filteredComm = remember(commissions, period, todayKey, monthKey) {
        commissions.filter { c ->
            when (period) {
                ReportPeriod.TODAY -> c.dayKey == todayKey
                ReportPeriod.MONTH -> c.monthKey == monthKey
                ReportPeriod.ALL -> true
            }
        }.sumOf { it.commissionAmount }
    }

    val totalSales = filteredBills.sumOf { it.grandTotal }
    val todaySales = bills.filter { it.dayKey == todayKey && it.status != "QUOTATION" }.sumOf { it.grandTotal }
    val monthlySales = bills.filter { it.monthKey == monthKey && it.status != "QUOTATION" }.sumOf { it.grandTotal }
    val cashCol = filteredBills.sumOf { it.cashAmount }
    val upiCol = filteredBills.sumOf { it.upiAmount }
    val cardCol = filteredBills.sumOf { it.cardAmount }
    val udhaarTotal = customers.sumOf { it.outstandingBalance }
    val purchaseStockVal = products.sumOf { it.purchasePrice * it.stockQty }
    val retailStockVal = products.sumOf { it.sellingPrice * it.stockQty }
    val deadStockVal = products.filter { it.deadStock }.sumOf { it.purchasePrice * it.stockQty }
    val lowStockCount = products.count { it.stockQty <= it.lowStockThreshold }
    val grossProfit = filteredBills.sumOf { it.grossProfit }
    val netProfit = grossProfit - filteredExpenses - filteredSalary

    val salesmanBreakdown = remember(filteredBills) {
        filteredBills.groupBy { it.salesmanName.ifBlank { "Counter / Direct" } }
            .mapValues { (_, list) -> list.sumOf { it.grandTotal } to list.sumOf { it.grossProfit } }
            .entries.sortedByDescending { it.value.first }
    }

    fun buildReportLines(): List<String> = listOf(
        "Period: ${period.label}",
        "Total Sales: ${Formatters.inr(totalSales, true)}",
        "Today's Sales: ${Formatters.inr(todaySales, true)}",
        "Monthly Sales: ${Formatters.inr(monthlySales, true)}",
        "Total Bills: ${filteredBills.size} | Items Sold: $filteredItemsSold",
        "Cash: ${Formatters.inr(cashCol)} | UPI: ${Formatters.inr(upiCol)} | Card: ${Formatters.inr(cardCol)}",
        "Udhaar Outstanding: ${Formatters.inr(udhaarTotal)}",
        "Purchase Stock Value: ${Formatters.inr(purchaseStockVal)}",
        "Selling Stock Valuation: ${Formatters.inr(retailStockVal)}",
        "Dead Stock Valuation: ${Formatters.inr(deadStockVal)} | Low Stock SKUs: $lowStockCount",
        "Gross Profit: ${Formatters.inr(grossProfit, true)}",
        "Expenses: ${Formatters.inr(filteredExpenses)} | Salaries Paid: ${Formatters.inr(filteredSalary)}",
        "Commission Accrued: ${Formatters.inr(filteredComm)}",
        "Net Profit: ${Formatters.inr(netProfit, true)}",
        "--- SALESMAN BREAKDOWN ---"
    ) + salesmanBreakdown.map { "${it.key}: Sales ${Formatters.inr(it.value.first)} | Profit ${Formatters.inr(it.value.second)}" }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReportPeriod.entries.forEach { rp ->
                    FilterChip(selected = period == rp, onClick = { period = rp }, label = { Text(rp.label) })
                }
                Spacer(Modifier.width(4.dp))
                OutlinedButton(onClick = {
                    val pdf = ReceiptPdfPrinter.generateSimpleReportPdf(context, "BBF Owner Analytics (${period.label})", buildReportLines(), "bbf_owner_report")
                    ReceiptPdfPrinter.printPdfFile(context, pdf, "BBF_Report_${period.name}")
                }) {
                    Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF / Print")
                }
                OutlinedButton(onClick = {
                    val f = File(context.cacheDir, "bbf_owner_${Formatters.dayKey()}.csv")
                    f.writeText(buildReportLines().joinToString("\n"))
                    ReceiptPdfPrinter.shareFile(context, f, "text/csv", "Export Report CSV")
                }) {
                    Text("Excel/CSV")
                }
            }
        }

        // Primary Profit & Sales Grid
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BbfKpiCard("Total Sales", Formatters.inr(totalSales), "${filteredBills.size} bills • $filteredItemsSold pcs", Icons.Filled.TrendingUp, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                BbfKpiCard("Net Profit", Formatters.inr(netProfit), "Gross ${Formatters.inr(grossProfit)}", Icons.Filled.AccountBalanceWallet, if (netProfit >= 0) EmeraldProfit else CrimsonAlert, Modifier.weight(1f))
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BbfKpiCard("Today's Sales", Formatters.inr(todaySales), "Month: ${Formatters.inr(monthlySales)}", Icons.Filled.Today, TealUpi, Modifier.weight(1f))
                BbfKpiCard("Udhaar Due", Formatters.inr(udhaarTotal), "Total customer credit", Icons.Filled.ReceiptLong, AmberWarn, Modifier.weight(1f))
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BbfKpiCard("Stock Cost", Formatters.inr(purchaseStockVal), "Retail: ${Formatters.inr(retailStockVal)}", Icons.Filled.Inventory, BlueCard, Modifier.weight(1f))
                BbfKpiCard("Expenses + Pay", Formatters.inr(filteredExpenses + filteredSalary), "Exp ${Formatters.inr(filteredExpenses)} • Sal ${Formatters.inr(filteredSalary)}", Icons.Filled.Payments, CrimsonAlert, Modifier.weight(1f))
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BbfKpiCard("Old / Dead Stock", Formatters.inr(deadStockVal), "At purchase cost", Icons.Filled.WarningAmber, AmberWarn, Modifier.weight(1f))
                BbfKpiCard("Low-Stock Alerts", "$lowStockCount SKUs", "Comm: ${Formatters.inr(filteredComm)}", Icons.Filled.NotificationImportant, CrimsonAlert, Modifier.weight(1f))
            }
        }

        // Pure Compose Canvas Payment Breakdown Chart
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Payment Mode Breakdown", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val maxVal = maxOf(cashCol, upiCol, cardCol, 1.0)
                    PaymentBarRow("Cash", cashCol, maxVal, EmeraldProfit)
                    PaymentBarRow("UPI", upiCol, maxVal, TealUpi)
                    PaymentBarRow("Card", cardCol, maxVal, BlueCard)
                }
            }
        }

        // Salesman-wise Breakdown
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Salesman-wise Sales & Profit", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (salesmanBreakdown.isEmpty()) {
                        Text("No completed bills in this period yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        salesmanBreakdown.forEach { (name, pair) ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    "${Formatters.inr(pair.first)}  (Profit ${Formatters.inr(pair.second)})",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmeraldProfit
                                )
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun PaymentBarRow(label: String, value: Double, maxVal: Double, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            Text(Formatters.inr(value, true), fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(10.dp)) {
            drawRoundRect(
                color = Color(0xFF283A5E).copy(alpha = 0.45f),
                cornerRadius = CornerRadius(8f, 8f),
                size = size
            )
            val fraction = (value / maxVal).toFloat().coerceIn(0f, 1f)
            if (fraction > 0f) {
                drawRoundRect(
                    color = color,
                    cornerRadius = CornerRadius(8f, 8f),
                    size = Size(size.width * fraction, size.height)
                )
            }
        }
    }
}
