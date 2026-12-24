package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.BarcodeGenerator
import com.example.core.Formatters
import com.example.core.ReceiptPdfPrinter
import com.example.data.local.BillEntity
import com.example.data.local.BillItemEntity
import com.example.data.local.PosPreferences
import com.example.data.local.ProductEntity
import com.example.data.local.StoreEntity
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun BbfKpiCard(
    title: String,
    value: String,
    subtitle: String = "",
    icon: ImageVector? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (icon != null) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun BbfEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        }
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Button(
                onClick = onAction,
                modifier = Modifier.padding(top = 6.dp).heightIn(min = 48.dp)
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun OwnerPinDialog(
    hasExistingPin: Boolean,
    onDismiss: () -> Unit,
    onVerify: (String) -> Boolean,
    onSetPin: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Lock, contentDescription = "Owner Lock", tint = MaterialTheme.colorScheme.primary) },
        title = {
            Text(if (hasExistingPin) "Unlock Owner Mode" else "Set Owner PIN")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (hasExistingPin) "Enter your Owner PIN to access dashboard, stock edits & financial controls."
                    else "Create a 4-6 digit Owner PIN to protect financials and inventory edits.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { pin = it; error = null } },
                    label = { Text(if (hasExistingPin) "Owner PIN" else "New PIN (4-6 digits)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("owner_pin_input")
                )
                if (!hasExistingPin) {
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { confirmPin = it; error = null } },
                        label = { Text("Confirm PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (hasExistingPin) {
                        if (onVerify(pin)) onDismiss() else error = "Invalid PIN or locked."
                    } else {
                        when {
                            pin.length < 4 -> error = "Enter at least 4 digits."
                            pin != confirmPin -> error = "PINs do not match."
                            else -> { onSetPin(pin); onDismiss() }
                        }
                    }
                },
                modifier = Modifier.testTag("owner_pin_submit")
            ) {
                Text(if (hasExistingPin) "Unlock" else "Save PIN")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ReceiptPreviewDialog(
    store: StoreEntity,
    bill: BillEntity,
    items: List<BillItemEntity>,
    prefs: PosPreferences,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedSize by remember { mutableStateOf(prefs.receiptSize) }
    var hindi by remember { mutableStateOf(prefs.receiptLanguage == "HI") }
    val qrBitmap: Bitmap = remember(bill.invoiceNumber, bill.grandTotal, prefs.upiId) {
        val payload = if (prefs.upiId.isNotBlank()) {
            "upi://pay?pa=${prefs.upiId}&pn=${store.storeName}&am=${bill.grandTotal}&cu=INR&tn=${bill.invoiceNumber}"
        } else {
            "BBF|${bill.invoiceNumber}|${bill.grandTotal}"
        }
        BarcodeGenerator.createReceiptQrBitmap(payload, 200)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Receipt Preview", style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close receipt")
                    }
                }

                // Paper size & language toggles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("58MM", "80MM", "A4").forEach { sz ->
                        FilterChip(
                            selected = selectedSize == sz,
                            onClick = { selectedSize = sz },
                            label = { Text(sz) }
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    FilterChip(
                        selected = hindi,
                        onClick = { hindi = !hindi },
                        label = { Text(if (hindi) "हिन्दी" else "EN") }
                    )
                }

                Spacer(Modifier.height(10.dp))

                // Paper-styled thermal receipt
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFD9DCE3))
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(store.storeName, color = Color.Black, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        if (store.address.isNotBlank()) Text(store.address, color = Color.DarkGray, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                        if (store.gstin.isNotBlank()) Text("GSTIN: ${store.gstin}", color = Color.Black, style = MaterialTheme.typography.labelSmall)
                        HorizontalDivider(color = Color.LightGray, modifier = Modifier.padding(vertical = 4.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(bill.invoiceNumber, color = Color.Black, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text(Formatters.dateTime(bill.createdAt), color = Color.DarkGray, style = MaterialTheme.typography.bodySmall)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${if (hindi) "ग्राहक" else "Cust"}: ${bill.customerName}", color = Color.Black, style = MaterialTheme.typography.bodySmall)
                            if (bill.customerMobile.isNotBlank()) Text(bill.customerMobile, color = Color.DarkGray, style = MaterialTheme.typography.bodySmall)
                        }
                        HorizontalDivider(color = Color.LightGray, modifier = Modifier.padding(vertical = 4.dp))
                        items.forEach { item ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${item.productName} (${item.size}) x${item.qty}", color = Color.Black, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(Formatters.inr(item.lineTotal), color = Color.Black, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        HorizontalDivider(color = Color.LightGray, modifier = Modifier.padding(vertical = 4.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (hindi) "उप-योग" else "Subtotal", color = Color.DarkGray, style = MaterialTheme.typography.bodySmall)
                            Text(Formatters.inr(bill.subtotal), color = Color.Black, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall)
                        }
                        val disc = bill.itemDiscountTotal + bill.billDiscountTotal + bill.promoDiscount + bill.loyaltyDiscount
                        if (disc > 0) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(if (hindi) "छूट" else "Discount", color = Color.DarkGray, style = MaterialTheme.typography.bodySmall)
                                Text("-${Formatters.inr(disc)}", color = Color(0xFF15803D), fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (bill.gstTotal > 0) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("GST", color = Color.DarkGray, style = MaterialTheme.typography.bodySmall)
                                Text(Formatters.inr(bill.gstTotal), color = Color.Black, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (hindi) "कुल राशि" else "GRAND TOTAL", color = Color.Black, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            Text(Formatters.inr(bill.grandTotal, true), color = Color.Black, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily, style = MaterialTheme.typography.titleSmall)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Paid (${bill.paymentMode}): ${Formatters.inr(bill.paidAmount)}", color = Color.DarkGray, style = MaterialTheme.typography.bodySmall)
                            if (bill.dueAmount > 0) Text("Due: ${Formatters.inr(bill.dueAmount)}", color = Color(0xFFB91C1C), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.height(6.dp))
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "Receipt QR",
                            modifier = Modifier.size(96.dp),
                            contentScale = ContentScale.Fit
                        )
                        if (store.exchangePolicy.isNotBlank()) {
                            Text(store.exchangePolicy, color = Color.DarkGray, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                        }
                        Text(store.receiptFooter, color = Color.Black, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val pdf = ReceiptPdfPrinter.generateBillPdf(context, store, bill, items, selectedSize, hindi, prefs.upiId)
                            ReceiptPdfPrinter.printPdfFile(context, pdf, "BBF_${bill.invoiceNumber}")
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("receipt_print_button")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Print")
                    }
                    OutlinedButton(
                        onClick = {
                            val pdf = ReceiptPdfPrinter.generateBillPdf(context, store, bill, items, selectedSize, hindi, prefs.upiId)
                            ReceiptPdfPrinter.shareFile(context, pdf, "application/pdf", "Share PDF Receipt")
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("PDF")
                    }
                    OutlinedButton(
                        onClick = {
                            val msg = ReceiptPdfPrinter.buildBillTextSummary(store, bill, items)
                            ReceiptPdfPrinter.shareWhatsAppText(context, bill.customerMobile, msg)
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("WA")
                    }
                }
            }
        }
    }
}

@Composable
fun BarcodeLabelDialog(
    storeName: String,
    product: ProductEntity,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val code = product.barcode.ifBlank { product.sku }
    val bmp = remember(code) { BarcodeGenerator.createBarcodeBitmap(code, 520, 160, showText = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Barcode Label") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, Color.LightGray)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(storeName, color = Color.DarkGray, style = MaterialTheme.typography.labelSmall)
                        Text(product.name, color = Color.Black, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                        Text("${product.size} • ${product.color} • ${Formatters.inr(product.sellingPrice)}", color = Color.DarkGray, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(6.dp))
                        Image(bitmap = bmp.asImageBitmap(), contentDescription = "Barcode $code", modifier = Modifier.fillMaxWidth().height(80.dp))
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val pdf = ReceiptPdfPrinter.generateBarcodeSheetPdf(context, storeName, listOf(product))
                ReceiptPdfPrinter.printPdfFile(context, pdf, "Label_${product.sku}")
            }) {
                Text("Print Label")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
