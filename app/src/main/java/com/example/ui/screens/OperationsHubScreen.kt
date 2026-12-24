package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.*

enum class OpsDestination {
    HUB, BILLS, KHATA_EXPENSES, STAFF, ATTENDANCE, CASH_DRAWER, AI_SEARCH
}

@Composable
fun OperationsHubScreen(
    onOpen: (OpsDestination) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Store ERP & Operations", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Manage invoices, returns, khata, staff payroll, live attendance & day-end Z-reports.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
        }
        item {
            OpsTile(
                "Bills, Returns & Credit Notes",
                "View invoices, edit bills, change payment mode, partial refunds & WhatsApp receipts",
                Icons.Filled.ReceiptLong,
                BbfGold,
                "ops_bills"
            ) { onOpen(OpsDestination.BILLS) }
        }
        item {
            OpsTile(
                "Customer Khata, Expenses & Promos",
                "Collect Udhaar with reminders, track daily expenses, manage VIP points & promo codes",
                Icons.Filled.MenuBook,
                TealUpi,
                "ops_khata"
            ) { onOpen(OpsDestination.KHATA_EXPENSES) }
        }
        item {
            OpsTile(
                "Salesmen, Salaries & Commission",
                "Monthly/daily wages, attendance-based salary, advances, commission payouts & sales tracking",
                Icons.Filled.Groups,
                BlueCard,
                "ops_staff"
            ) { onOpen(OpsDestination.STAFF) }
        }
        item {
            OpsTile(
                "Live Camera Attendance & GPS",
                "Timestamped front/rear photo check-in with configurable shop geofence radius",
                Icons.Filled.PhotoCameraFront,
                EmeraldProfit,
                "ops_attendance"
            ) { onOpen(OpsDestination.ATTENDANCE) }
        }
        item {
            OpsTile(
                "Cash Drawer & Day-End Z-Report",
                "Denomination counter (₹500–₹10 + coins), short/excess variance & printable Z-Report",
                Icons.Filled.PointOfSale,
                AmberWarn,
                "ops_cash_drawer"
            ) { onOpen(OpsDestination.CASH_DRAWER) }
        }
        item {
            OpsTile(
                "AI Photo Garment Search",
                "Capture or upload garment photo to match inventory visually via Gemini AI Logic",
                Icons.Filled.AutoAwesome,
                BbfGold,
                "ops_ai_search"
            ) { onOpen(OpsDestination.AI_SEARCH) }
        }
    }
}

@Composable
private fun OpsTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(26.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
