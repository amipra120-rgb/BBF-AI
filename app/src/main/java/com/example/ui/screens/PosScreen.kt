package com.example.ui.screens

import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.Formatters
import com.example.core.LocalAppStrings
import com.example.core.PermissionsHelper
import com.example.data.local.ProductEntity
import com.example.domain.BillType
import com.example.domain.BillingEngine
import com.example.domain.CartItem
import com.example.domain.PaymentMode
import com.example.ui.BbfViewModel
import com.example.ui.components.BbfEmptyState
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosScreen(
    viewModel: BbfViewModel,
    onOpenAiSearch: () -> Unit,
    onOpenAddStock: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val products by viewModel.products.collectAsStateWithLifecycle()
    val carts by viewModel.carts.collectAsStateWithLifecycle()
    val activeCartIdx by viewModel.activeCartIndex.collectAsStateWithLifecycle()
    val heldBills by viewModel.heldBills.collectAsStateWithLifecycle()
    val staff by viewModel.staff.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()

    val cart = carts[activeCartIdx]
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var showCheckoutSheet by remember { mutableStateOf(false) }
    var showHeldSheet by remember { mutableStateOf(false) }
    var editingDiscountItem by remember { mutableStateOf<CartItem?>(null) }

    val barcodeCameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bmp: Bitmap? ->
        if (bmp != null) {
            viewModel.scanBarcodeFromPhoto(bmp) { code -> searchQuery = code }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            barcodeCameraLauncher.launch(null)
        } else {
            viewModel.showMessage("Camera permission is required to scan barcodes. Allow it in App Settings.")
        }
    }

    val totals = remember(cart, prefs) {
        BillingEngine.calculate(
            items = cart.items,
            billType = cart.billType,
            flatDiscount = cart.flatDiscount,
            percentDiscount = cart.percentDiscount,
            promo = cart.appliedPromo,
            loyaltyPointsToRedeem = cart.loyaltyPointsToRedeem,
            loyaltyPointValueInr = prefs.loyaltyPointValueInr,
            loyaltyEarnPer100 = prefs.loyaltyEarnPer100
        )
    }

    val categoriesList = remember(products) {
        listOf("All") + products.map { it.category }.distinct().sorted()
    }

    val filteredProducts = remember(products, searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        products.filter { p ->
            val catOk = selectedCategory == "All" || p.category == selectedCategory
            val qOk = q.isEmpty() ||
                p.name.lowercase().contains(q) ||
                p.sku.lowercase().contains(q) ||
                p.barcode.lowercase().contains(q) ||
                p.color.lowercase().contains(q) ||
                p.size.lowercase().contains(q)
            catOk && qOk
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Dual Independent Cart Switcher + Hold Queue
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0 to strings.cart1, 1 to strings.cart2).forEach { (idx, label) ->
                    val count = carts[idx].items.sumOf { it.qty }
                    val selected = activeCartIdx == idx
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.selectCart(idx) },
                        label = {
                            Text(
                                if (count > 0) "$label ($count)" else label,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Filled.ShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.testTag("cart_tab_${idx + 1}")
                    )
                }
                Spacer(Modifier.weight(1f))
                if (cart.items.isNotEmpty()) {
                    TextButton(onClick = { viewModel.holdCurrentBill() }) {
                        Icon(Icons.Filled.PauseCircle, contentDescription = strings.holdBill, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.holdBill)
                    }
                }
                BadgedBox(
                    badge = {
                        if (heldBills.isNotEmpty()) {
                            Badge { Text("${heldBills.size}") }
                        }
                    }
                ) {
                    IconButton(onClick = { showHeldSheet = true }, modifier = Modifier.testTag("held_bills_button")) {
                        Icon(Icons.Filled.Queue, contentDescription = strings.heldBills)
                    }
                }
            }
        }

        AnimatedVisibility(visible = cart.editingBillId != null) {
            Surface(
                color = AmberWarn.copy(alpha = 0.2f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Editing existing invoice. Checkout updates stock & totals.", style = MaterialTheme.typography.bodySmall, color = AmberWarn)
                    TextButton(onClick = { viewModel.clearCurrentCart() }) { Text("Cancel") }
                }
            }
        }

        // Search + Camera Scan + AI Photo Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(strings.searchProductHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).testTag("pos_search_input")
            )
            FilledTonalIconButton(
                onClick = {
                    if (PermissionsHelper.hasCamera(context)) {
                        barcodeCameraLauncher.launch(null)
                    } else {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                modifier = Modifier.size(50.dp).testTag("pos_scan_barcode_button")
            ) {
                Icon(Icons.Filled.QrCodeScanner, contentDescription = strings.scanBarcode)
            }
            FilledTonalIconButton(
                onClick = onOpenAiSearch,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                    contentColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.size(50.dp).testTag("pos_ai_search_button")
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = strings.aiPhotoSearch)
            }
        }

        // Category Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 6.dp)
        ) {
            items(categoriesList) { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat) }
                )
            }
        }

        // Main Split Content: Products Catalog + Compact Active Cart Preview
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (cart.items.isNotEmpty()) {
                item(key = "active_cart_header") {
                    Text(
                        "ACTIVE CART (${cart.items.sumOf { it.qty }} pcs)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                    )
                }
                items(cart.items, key = { "ci_${it.product.productId}" }) { item ->
                    CartLineRow(
                        item = item,
                        onInc = { viewModel.updateCartItemQty(item.product.productId, 1) },
                        onDec = { viewModel.updateCartItemQty(item.product.productId, -1) },
                        onEditDiscount = { editingDiscountItem = item }
                    )
                }
                item(key = "catalog_divider") {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Text(
                        "GARMENT CATALOG (${filteredProducts.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (filteredProducts.isEmpty()) {
                item(key = "empty_catalog") {
                    BbfEmptyState(
                        icon = Icons.Filled.Checkroom,
                        title = if (products.isEmpty()) "No Garments Yet" else "No Matches",
                        subtitle = if (products.isEmpty()) "Add your shop garments in Stock to start fast POS billing."
                        else "Try another name, SKU, barcode or AI photo search.",
                        actionLabel = if (products.isEmpty()) strings.addProduct else null,
                        onAction = if (products.isEmpty()) onOpenAddStock else null
                    )
                }
            } else {
                items(filteredProducts, key = { it.productId }) { product ->
                    PosProductRow(
                        product = product,
                        inCartQty = cart.items.firstOrNull { it.product.productId == product.productId }?.qty ?: 0,
                        onAdd = { viewModel.addProductToCart(product) }
                    )
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }

        // Sticky Bottom Checkout Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${cart.billType.label} • ${cart.items.sumOf { it.qty }} items",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        Formatters.inr(totals.grandTotal, decimals = totals.gstTotal > 0),
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Button(
                    onClick = { showCheckoutSheet = true },
                    enabled = cart.items.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(52.dp).testTag("pos_checkout_button")
                ) {
                    Icon(Icons.Filled.PointOfSale, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.checkout, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // Item-wise discount dialog
    editingDiscountItem?.let { item ->
        var type by remember { mutableStateOf(item.discountType) }
        var valStr by remember { mutableStateOf(if (item.discountValue > 0) item.discountValue.toString() else "") }
        AlertDialog(
            onDismissRequest = { editingDiscountItem = null },
            title = { Text("Discount: ${item.product.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = type == "FLAT", onClick = { type = "FLAT" }, label = { Text("₹ Flat") })
                        FilterChip(selected = type == "PERCENT", onClick = { type = "PERCENT" }, label = { Text("% Percent") })
                    }
                    OutlinedTextField(
                        value = valStr,
                        onValueChange = { valStr = it },
                        label = { Text(if (type == "PERCENT") "Percent (0-100)" else "Rupees (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateCartItemDiscount(item.product.productId, type, valStr.toDoubleOrNull() ?: 0.0)
                    editingDiscountItem = null
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { editingDiscountItem = null }) { Text("Cancel") } }
        )
    }

    // Held Bills Sheet
    if (showHeldSheet) {
        ModalBottomSheet(onDismissRequest = { showHeldSheet = false }) {
            Column(Modifier.padding(16.dp).fillMaxWidth()) {
                Text("Held Bills Queue (${heldBills.size})", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(10.dp))
                if (heldBills.isEmpty()) {
                    Text("No held bills right now.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
                } else {
                    heldBills.forEach { hb ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${hb.invoiceNumber} • ${hb.customerName}", fontWeight = FontWeight.SemiBold)
                                    Text("${Formatters.inr(hb.grandTotal)} • ${Formatters.time(hb.createdAt)}", style = MaterialTheme.typography.bodySmall)
                                }
                                Button(onClick = {
                                    viewModel.restoreHeldBill(hb.billId)
                                    showHeldSheet = false
                                }) { Text("Restore") }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    // Checkout & Payment Sheet
    if (showCheckoutSheet) {
        ModalBottomSheet(onDismissRequest = { showCheckoutSheet = false }) {
            CheckoutBottomSheetContent(
                viewModel = viewModel,
                onDismiss = { showCheckoutSheet = false }
            )
        }
    }
}

@Composable
private fun PosProductRow(
    product: ProductEntity,
    inCartQty: Int,
    onAdd: () -> Unit
) {
    val outOfStock = product.stockQty <= 0
    val lowStock = !outOfStock && product.stockQty <= product.lowStockThreshold
    val price = if (product.deadStock && product.clearancePrice > 0) product.clearancePrice else product.sellingPrice

    Surface(
        onClick = onAdd,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = if (inCartQty > 0) 1.5.dp else 1.dp,
            color = if (inCartQty > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth().testTag("pos_product_${product.sku}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                if (product.photoPath.isNotBlank() && File(product.photoPath).exists()) {
                    AsyncImage(
                        model = File(product.photoPath),
                        contentDescription = product.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Filled.Checkroom, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(product.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${product.size} • ${product.color} • ${product.sku}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val stockColor = when {
                        outOfStock -> CrimsonAlert
                        lowStock -> AmberWarn
                        else -> EmeraldProfit
                    }
                    Text(
                        if (outOfStock) "OUT OF STOCK" else "Stock: ${product.stockQty}",
                        style = MaterialTheme.typography.labelSmall,
                        color = stockColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (product.deadStock) {
                        Text("• CLEARANCE", style = MaterialTheme.typography.labelSmall, color = AmberWarn, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    Formatters.inr(price),
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (inCartQty > 0) {
                    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primary) {
                        Text(
                            "+$inCartQty",
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CartLineRow(
    item: CartItem,
    onInc: () -> Unit,
    onDec: () -> Unit,
    onEditDiscount: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(item.product.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${Formatters.inr(item.effectiveUnitPrice)} • ${item.product.size}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        if (item.itemDiscountAmount > 0) "-${Formatters.inr(item.itemDiscountAmount)}" else "Disc",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(onClick = onEditDiscount).padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDec) { Icon(Icons.Filled.RemoveCircleOutline, contentDescription = "Decrease quantity") }
                Text("${item.qty}", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                IconButton(onClick = onInc) { Icon(Icons.Filled.AddCircleOutline, contentDescription = "Increase quantity") }
            }
            Text(
                Formatters.inr(item.netAfterItemDiscount),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall
            )
        }
    }
}

@Composable
private fun CheckoutBottomSheetContent(
    viewModel: BbfViewModel,
    onDismiss: () -> Unit
) {
    val carts by viewModel.carts.collectAsStateWithLifecycle()
    val idx by viewModel.activeCartIndex.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val staff by viewModel.staff.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val cart = carts[idx]

    var paymentMode by remember { mutableStateOf(PaymentMode.CASH) }
    var flatDiscText by remember { mutableStateOf(if (cart.flatDiscount > 0) cart.flatDiscount.toString() else "") }
    var pctDiscText by remember { mutableStateOf(if (cart.percentDiscount > 0) cart.percentDiscount.toString() else "") }
    var promoInput by remember { mutableStateOf(cart.promoCode) }
    var redeemPtsText by remember { mutableStateOf(if (cart.loyaltyPointsToRedeem > 0) cart.loyaltyPointsToRedeem.toString() else "") }
    var cashRecText by remember { mutableStateOf("") }
    var splitCashText by remember { mutableStateOf("") }
    var splitUpiText by remember { mutableStateOf("") }
    var splitCardText by remember { mutableStateOf("") }

    val matchedCustomer = remember(cart.customerMobile, customers) {
        customers.firstOrNull { it.mobile.isNotBlank() && it.mobile == cart.customerMobile.trim() }
    }

    val totals = remember(cart, prefs) {
        BillingEngine.calculate(
            cart.items, cart.billType, cart.flatDiscount, cart.percentDiscount,
            cart.appliedPromo, cart.loyaltyPointsToRedeem, prefs.loyaltyPointValueInr, prefs.loyaltyEarnPer100
        )
    }

    val cashRec = cashRecText.toDoubleOrNull() ?: 0.0
    val changeReturn = if (paymentMode == PaymentMode.CASH && cashRec > totals.grandTotal) {
        Formatters.round2(cashRec - totals.grandTotal)
    } else 0.0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Checkout & Tax Invoice", style = MaterialTheme.typography.headlineMedium)

        // Billing Type Chips
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BillType.entries.forEach { bt ->
                FilterChip(
                    selected = cart.billType == bt,
                    onClick = { viewModel.updateCartMeta(billType = bt) },
                    label = { Text(bt.label) }
                )
            }
        }

        // Customer Details
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = cart.customerName,
                onValueChange = { viewModel.updateCartMeta(customerName = it) },
                label = { Text("Customer Name") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = cart.customerMobile,
                onValueChange = { viewModel.updateCartMeta(customerMobile = it) },
                label = { Text("Mobile") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        if (matchedCustomer != null) {
            Text(
                "VIP Points: ${matchedCustomer.loyaltyPoints} • Existing Udhaar: ${Formatters.inr(matchedCustomer.outstandingBalance)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        // Salesman selection
        if (staff.isNotEmpty()) {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Salesman:", style = MaterialTheme.typography.labelMedium, modifier = Modifier.align(Alignment.CenterVertically))
                staff.forEach { s ->
                    FilterChip(
                        selected = cart.selectedSalesmanId == s.staffId,
                        onClick = { viewModel.updateCartMeta(salesmanId = s.staffId) },
                        label = { Text(s.name) }
                    )
                }
            }
        }

        // Discounts, Promo, VIP Points
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = flatDiscText,
                onValueChange = {
                    flatDiscText = it
                    viewModel.updateCartMeta(flatDiscount = it.toDoubleOrNull() ?: 0.0)
                },
                label = { Text("Flat ₹ Disc") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = pctDiscText,
                onValueChange = {
                    pctDiscText = it
                    viewModel.updateCartMeta(percentDiscount = it.toDoubleOrNull() ?: 0.0)
                },
                label = { Text("% Disc") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = promoInput,
                onValueChange = { promoInput = it.uppercase() },
                label = { Text("Promo Code") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(onClick = { viewModel.applyPromoCode(promoInput) }, modifier = Modifier.height(52.dp)) {
                Text("Apply")
            }
            if (matchedCustomer != null && matchedCustomer.loyaltyPoints > 0) {
                OutlinedTextField(
                    value = redeemPtsText,
                    onValueChange = {
                        redeemPtsText = it
                        val pts = (it.toIntOrNull() ?: 0).coerceIn(0, matchedCustomer.loyaltyPoints)
                        viewModel.updateCartMeta(loyaltyRedeem = pts)
                    },
                    label = { Text("VIP Pts") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.width(96.dp)
                )
            }
        }

        // Payment Mode Selector
        Text("Payment Mode", style = MaterialTheme.typography.titleSmall)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaymentMode.entries.forEach { pm ->
                FilterChip(
                    selected = paymentMode == pm,
                    onClick = { paymentMode = pm },
                    label = { Text(pm.label) }
                )
            }
        }

        when (paymentMode) {
            PaymentMode.CASH -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = cashRecText,
                        onValueChange = { cashRecText = it },
                        label = { Text("Cash Received (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    if (changeReturn > 0) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Change Return", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Formatters.inr(changeReturn, true), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = EmeraldProfit)
                        }
                    }
                }
            }
            PaymentMode.SPLIT, PaymentMode.UDHAAR -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = splitCashText, onValueChange = { splitCashText = it },
                        label = { Text("Cash ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = splitUpiText, onValueChange = { splitUpiText = it },
                        label = { Text("UPI ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = splitCardText, onValueChange = { splitCardText = it },
                        label = { Text("Card ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                }
            }
            else -> Unit
        }

        // Summary Box
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SummaryLine("Subtotal", Formatters.inr(totals.subtotal))
                if (totals.itemDiscountTotal > 0) SummaryLine("Item Discount", "-${Formatters.inr(totals.itemDiscountTotal)}", EmeraldProfit)
                if (totals.billDiscountTotal > 0) SummaryLine("Bill Discount", "-${Formatters.inr(totals.billDiscountTotal)}", EmeraldProfit)
                if (totals.promoDiscount > 0) SummaryLine("Promo (${cart.promoCode})", "-${Formatters.inr(totals.promoDiscount)}", EmeraldProfit)
                if (totals.loyaltyDiscount > 0) SummaryLine("VIP Redeem", "-${Formatters.inr(totals.loyaltyDiscount)}", EmeraldProfit)
                if (totals.cgstAmount > 0) {
                    SummaryLine("CGST (${cart.billType.gstPercent / 2}%)", Formatters.inr(totals.cgstAmount, true))
                    SummaryLine("SGST (${cart.billType.gstPercent / 2}%)", Formatters.inr(totals.sgstAmount, true))
                }
                if (totals.igstAmount > 0) SummaryLine("IGST (${cart.billType.gstPercent}%)", Formatters.inr(totals.igstAmount, true))
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Grand Total", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(Formatters.inr(totals.grandTotal, true), style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        Button(
            onClick = {
                viewModel.checkoutCurrentCart(
                    paymentMode = paymentMode,
                    cashAmount = if (paymentMode == PaymentMode.CASH) totals.grandTotal else (splitCashText.toDoubleOrNull() ?: 0.0),
                    upiAmount = if (paymentMode == PaymentMode.UPI) totals.grandTotal else (splitUpiText.toDoubleOrNull() ?: 0.0),
                    cardAmount = if (paymentMode == PaymentMode.CARD) totals.grandTotal else (splitCardText.toDoubleOrNull() ?: 0.0),
                    cashReceived = cashRec
                )
                onDismiss()
            },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().height(54.dp).testTag("confirm_checkout_button")
        ) {
            Text(
                if (cart.billType == BillType.QUOTATION) "Save Quotation" else "Complete Bill & Print",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SummaryLine(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily), color = valueColor, fontWeight = FontWeight.Medium)
    }
}
