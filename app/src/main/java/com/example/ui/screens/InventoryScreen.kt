package com.example.ui.screens

import android.Manifest
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import com.example.core.ReceiptPdfPrinter
import com.example.data.local.ProductEntity
import com.example.ui.BbfViewModel
import com.example.ui.components.BarcodeLabelDialog
import com.example.ui.components.BbfEmptyState
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private enum class StockFilter(val label: String) {
    ALL("All"), LOW("Low Stock"), OUT("Out"), DEAD("Old / Dead")
}

private enum class StockSort(val label: String) {
    NAME("Name"), PRICE_LOW("Price ↑"), PRICE_HIGH("Price ↓"), STOCK_LOW("Stock ↑")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryScreen(
    viewModel: BbfViewModel,
    isOwnerUnlocked: Boolean,
    onRequestOwnerUnlock: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val store by viewModel.store.collectAsStateWithLifecycle()

    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(StockFilter.ALL) }
    var sort by remember { mutableStateOf(StockSort.NAME) }
    var selectedSize by remember { mutableStateOf("All") }
    var showAddEditDialog by remember { mutableStateOf<ProductEntity?>(null) }
    var isNewProduct by remember { mutableStateOf(false) }
    var showBulkDialog by remember { mutableStateOf(false) }
    var barcodeDialogProduct by remember { mutableStateOf<ProductEntity?>(null) }

    val csvImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (!text.isNullOrBlank()) {
                    viewModel.repository.importInventoryCsv(text, viewModel.prefs.value.counterName)
                        .onSuccess { viewModel.showMessage("Imported $it garments from CSV!") }
                        .onFailure { viewModel.showMessage(it.message ?: "CSV import failed.") }
                }
            }
        }
    }

    val filtered = remember(products, search, filter, sort, selectedSize) {
        val q = search.trim().lowercase()
        val base = products.filter { p ->
            val qOk = q.isEmpty() || p.name.lowercase().contains(q) || p.sku.lowercase().contains(q) || p.barcode.lowercase().contains(q) || p.color.lowercase().contains(q)
            val szOk = selectedSize == "All" || p.size.equals(selectedSize, ignoreCase = true)
            val fOk = when (filter) {
                StockFilter.ALL -> true
                StockFilter.LOW -> p.stockQty in 1..p.lowStockThreshold
                StockFilter.OUT -> p.stockQty <= 0
                StockFilter.DEAD -> p.deadStock
            }
            qOk && szOk && fOk
        }
        when (sort) {
            StockSort.NAME -> base.sortedBy { it.name.lowercase() }
            StockSort.PRICE_LOW -> base.sortedBy { it.sellingPrice }
            StockSort.PRICE_HIGH -> base.sortedByDescending { it.sellingPrice }
            StockSort.STOCK_LOW -> base.sortedBy { it.stockQty }
        }
    }

    val deadValue = remember(products) { products.filter { it.deadStock }.sumOf { it.purchasePrice * it.stockQty } }
    val deadClearanceVal = remember(products) { products.filter { it.deadStock }.sumOf { (if (it.clearancePrice > 0) it.clearancePrice else it.sellingPrice) * it.stockQty } }
    val sizes = remember(products) { listOf("All") + products.map { it.size }.distinct().sorted() }

    Column(Modifier.fillMaxSize()) {
        // Action Bar: Add / Bulk / CSV / Barcodes / Reorder PDF
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    if (!isOwnerUnlocked) onRequestOwnerUnlock()
                    else {
                        isNewProduct = true
                        showAddEditDialog = ProductEntity(productId = "prod_${UUID.randomUUID()}", name = "", sku = "")
                    }
                },
                modifier = Modifier.testTag("add_product_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings.addProduct)
            }
            FilledTonalButton(onClick = {
                if (!isOwnerUnlocked) onRequestOwnerUnlock() else showBulkDialog = true
            }) {
                Icon(Icons.Filled.TableRows, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Bulk (10+)")
            }
            OutlinedButton(onClick = {
                if (products.isEmpty()) viewModel.showMessage("No products to export.")
                else {
                    val pdf = ReceiptPdfPrinter.generateBarcodeSheetPdf(context, store?.storeName ?: "BBF POS", products)
                    ReceiptPdfPrinter.shareFile(context, pdf, "application/pdf", "Batch Barcode Sheet PDF")
                }
            }) {
                Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Barcodes PDF")
            }
            OutlinedButton(onClick = {
                val lowList = products.filter { it.stockQty <= it.lowStockThreshold }
                val lines = listOf("SKU | NAME | SIZE | STOCK | REORDER QTY") + lowList.map {
                    "${it.sku} | ${it.name.take(24)} | ${it.size} | ${it.stockQty} | +${(it.lowStockThreshold * 3 - it.stockQty).coerceAtLeast(5)}"
                }
                val pdf = ReceiptPdfPrinter.generateSimpleReportPdf(context, "BBF Low-Stock Reorder Report", lines, "bbf_reorder")
                ReceiptPdfPrinter.shareFile(context, pdf, "application/pdf", "Share Reorder Report")
            }) {
                Text("Reorder PDF")
            }
            OutlinedButton(onClick = {
                scope.launch {
                    val csv = viewModel.repository.exportInventoryCsv()
                    val f = File(context.cacheDir, "bbf_stock_${Formatters.dayKey()}.csv")
                    f.writeText(csv)
                    ReceiptPdfPrinter.shareFile(context, f, "text/csv", "Export Stock CSV")
                }
            }) {
                Text("Export CSV")
            }
            OutlinedButton(onClick = {
                if (!isOwnerUnlocked) onRequestOwnerUnlock()
                else csvImportLauncher.launch(arrayOf("text/*", "application/vnd.ms-excel"))
            }) {
                Text("Import CSV")
            }
        }

        // Search
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search garment, SKU, barcode or color...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
        )

        // Filter & Sort Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StockFilter.entries.forEach { sf ->
                FilterChip(selected = filter == sf, onClick = { filter = sf }, label = { Text(sf.label) })
            }
            VerticalDivider(modifier = Modifier.height(28.dp).padding(horizontal = 2.dp))
            StockSort.entries.forEach { ss ->
                AssistChip(
                    onClick = { sort = ss },
                    label = { Text(ss.label, color = if (sort == ss) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
                )
            }
        }

        if (sizes.size > 1) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                sizes.forEach { sz ->
                    FilterChip(selected = selectedSize == sz, onClick = { selectedSize = sz }, label = { Text(sz) })
                }
            }
        }

        // Dead stock clearance summary banner
        if (filter == StockFilter.DEAD) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(14.dp),
                color = AmberWarn.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.4f))
            ) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Old Stock Cost Value", style = MaterialTheme.typography.labelSmall)
                        Text(Formatters.inr(deadValue), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Est. Clearance Recovery", style = MaterialTheme.typography.labelSmall)
                        Text(
                            Formatters.inr(deadClearanceVal),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = if (deadClearanceVal >= deadValue) EmeraldProfit else CrimsonAlert
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    BbfEmptyState(
                        icon = Icons.Filled.Inventory2,
                        title = "No Garments Found",
                        subtitle = if (products.isEmpty()) "Tap Add Garment or Bulk (10+) to build your real shop inventory."
                        else "Adjust filters or search text to see matching items."
                    )
                }
            } else {
                items(filtered, key = { it.productId }) { p ->
                    InventoryProductCard(
                        product = p,
                        onEdit = {
                            if (!isOwnerUnlocked) onRequestOwnerUnlock()
                            else { isNewProduct = false; showAddEditDialog = p }
                        },
                        onBarcode = { barcodeDialogProduct = p },
                        onDelete = {
                            if (!isOwnerUnlocked) onRequestOwnerUnlock()
                            else viewModel.deleteProduct(p)
                        }
                    )
                }
            }
        }
    }

    showAddEditDialog?.let { prod ->
        ProductEditorDialog(
            initial = prod,
            isNew = isNewProduct,
            onDismiss = { showAddEditDialog = null },
            onSave = { updated ->
                viewModel.saveProduct(updated, isNewProduct)
                showAddEditDialog = null
            }
        )
    }

    if (showBulkDialog) {
        BulkStockEntryDialog(
            onDismiss = { showBulkDialog = false },
            onSave = { rows ->
                viewModel.bulkSaveProducts(rows)
                showBulkDialog = false
            }
        )
    }

    barcodeDialogProduct?.let { prod ->
        BarcodeLabelDialog(
            storeName = store?.storeName ?: "BBF POS",
            product = prod,
            onDismiss = { barcodeDialogProduct = null }
        )
    }
}

@Composable
private fun InventoryProductCard(
    product: ProductEntity,
    onEdit: () -> Unit,
    onBarcode: () -> Unit,
    onDelete: () -> Unit
) {
    val stockColor = when {
        product.stockQty <= 0 -> CrimsonAlert
        product.stockQty <= product.lowStockThreshold -> AmberWarn
        else -> EmeraldProfit
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                if (product.photoPath.isNotBlank() && File(product.photoPath).exists()) {
                    AsyncImage(model = File(product.photoPath), contentDescription = product.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.Filled.Checkroom, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(product.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${product.category} • ${product.size} • ${product.color}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("SKU: ${product.sku} | HSN: ${product.hsnCode} (${product.gstPercent.toInt()}%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Buy ${Formatters.inr(product.purchasePrice)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Sell ${Formatters.inr(product.sellingPrice)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    Text("Qty ${product.stockQty}", style = MaterialTheme.typography.labelSmall, color = stockColor, fontWeight = FontWeight.Bold)
                }
                if (product.deadStock) {
                    Text("DEAD STOCK • Clearance ${Formatters.inr(product.clearancePrice)}", style = MaterialTheme.typography.labelSmall, color = AmberWarn, fontWeight = FontWeight.Bold)
                }
            }
            Column {
                IconButton(onClick = onBarcode) { Icon(Icons.Filled.QrCode2, contentDescription = "Barcode label") }
                Row {
                    IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit garment", modifier = Modifier.size(18.dp)) }
                    IconButton(onClick = onDelete) { Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete garment", tint = CrimsonAlert, modifier = Modifier.size(18.dp)) }
                }
            }
        }
    }
}

@Composable
private fun ProductEditorDialog(
    initial: ProductEntity,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (ProductEntity) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initial.name) }
    var sku by remember { mutableStateOf(initial.sku) }
    var barcode by remember { mutableStateOf(initial.barcode) }
    var category by remember { mutableStateOf(initial.category) }
    var size by remember { mutableStateOf(initial.size) }
    var color by remember { mutableStateOf(initial.color) }
    var hsn by remember { mutableStateOf(initial.hsnCode) }
    var gst by remember { mutableStateOf(initial.gstPercent.toInt().toString()) }
    var purchase by remember { mutableStateOf(if (initial.purchasePrice > 0) initial.purchasePrice.toString() else "") }
    var selling by remember { mutableStateOf(if (initial.sellingPrice > 0) initial.sellingPrice.toString() else "") }
    var qty by remember { mutableStateOf(if (initial.stockQty > 0) initial.stockQty.toString() else "") }
    var deadStock by remember { mutableStateOf(initial.deadStock) }
    var clearance by remember { mutableStateOf(if (initial.clearancePrice > 0) initial.clearancePrice.toString() else "") }
    var photoPath by remember { mutableStateOf(initial.photoPath) }

    val galleryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val dest = File(context.filesDir, "prod_${initial.productId}.jpg")
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { out -> input.copyTo(out) }
                }
                photoPath = dest.absolutePath
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bmp: Bitmap? ->
        if (bmp != null) {
            val dest = File(context.filesDir, "prod_${initial.productId}.jpg")
            runCatching {
                FileOutputStream(dest).use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 88, out) }
                photoPath = dest.absolutePath
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraLauncher.launch(null)
        } else {
            Toast.makeText(context, "Camera permission is needed to take garment photos.", Toast.LENGTH_SHORT).show()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add New Garment" else "Edit Garment") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(60.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center
                    ) {
                        if (photoPath.isNotBlank() && File(photoPath).exists()) {
                            AsyncImage(model = File(photoPath), contentDescription = "Garment photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                            Icon(Icons.Filled.Checkroom, contentDescription = null)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Gallery Photo")
                        }
                        TextButton(onClick = {
                            if (PermissionsHelper.hasCamera(context)) {
                                cameraLauncher.launch(null)
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }) {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Camera Photo")
                        }
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Garment Name*") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("product_name_input"))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("SKU (auto)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = barcode, onValueChange = { barcode = it }, label = { Text("Barcode (auto)") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = size, onValueChange = { size = it }, label = { Text("Size") }, singleLine = true, modifier = Modifier.weight(0.7f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = color, onValueChange = { color = it }, label = { Text("Color") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = hsn, onValueChange = { hsn = it }, label = { Text("HSN") }, singleLine = true, modifier = Modifier.weight(0.7f))
                    OutlinedTextField(value = gst, onValueChange = { gst = it }, label = { Text("GST%") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(0.6f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = purchase, onValueChange = { purchase = it }, label = { Text("Buy ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = selling, onValueChange = { selling = it }, label = { Text("Sell ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f).testTag("product_price_input"))
                    OutlinedTextField(value = qty, onValueChange = { qty = it }, label = { Text("Qty") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(0.8f).testTag("product_qty_input"))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Mark as Old / Dead Stock")
                    Switch(checked = deadStock, onCheckedChange = { deadStock = it })
                }
                if (deadStock) {
                    OutlinedTextField(value = clearance, onValueChange = { clearance = it }, label = { Text("Clearance Price (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(
                            initial.copy(
                                name = name.trim(),
                                sku = sku.trim(),
                                barcode = barcode.trim(),
                                category = category.trim().ifEmpty { "Shirts" },
                                size = size.trim().ifEmpty { "M" },
                                color = color.trim().ifEmpty { "Black" },
                                hsnCode = hsn.trim().ifEmpty { "6205" },
                                gstPercent = (gst.toDoubleOrNull() ?: 5.0).coerceIn(0.0, 28.0),
                                purchasePrice = purchase.toDoubleOrNull() ?: 0.0,
                                sellingPrice = selling.toDoubleOrNull() ?: 0.0,
                                stockQty = (qty.toIntOrNull() ?: 0).coerceAtLeast(0),
                                deadStock = deadStock,
                                clearancePrice = clearance.toDoubleOrNull() ?: 0.0,
                                photoPath = photoPath
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("save_product_button")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private data class BulkRow(
    var name: String = "",
    var category: String = "Shirts",
    var size: String = "L",
    var color: String = "Black",
    var buy: String = "",
    var sell: String = "",
    var qty: String = ""
)

@Composable
private fun BulkStockEntryDialog(
    onDismiss: () -> Unit,
    onSave: (List<ProductEntity>) -> Unit
) {
    val rows = remember { mutableStateListOf(*Array(10) { BulkRow() }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bulk Stock Entry (${rows.size} Rows)") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEachIndexed { idx, r ->
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Row #${idx + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            OutlinedTextField(
                                value = r.name, onValueChange = { rows[idx] = r.copy(name = it) },
                                label = { Text("Garment Name") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedTextField(value = r.size, onValueChange = { rows[idx] = r.copy(size = it) }, label = { Text("Size") }, singleLine = true, modifier = Modifier.weight(0.7f))
                                OutlinedTextField(value = r.buy, onValueChange = { rows[idx] = r.copy(buy = it) }, label = { Text("Buy ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = r.sell, onValueChange = { rows[idx] = r.copy(sell = it) }, label = { Text("Sell ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = r.qty, onValueChange = { rows[idx] = r.copy(qty = it) }, label = { Text("Qty") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(0.7f))
                            }
                        }
                    }
                }
                TextButton(onClick = { repeat(5) { rows.add(BulkRow()) } }) { Text("+ Add 5 More Rows") }
            }
        },
        confirmButton = {
            Button(onClick = {
                val list = rows.filter { it.name.isNotBlank() }.map {
                    ProductEntity(
                        productId = "prod_${UUID.randomUUID()}",
                        name = it.name.trim(),
                        sku = "",
                        category = it.category,
                        size = it.size.ifBlank { "M" },
                        color = it.color,
                        purchasePrice = it.buy.toDoubleOrNull() ?: 0.0,
                        sellingPrice = it.sell.toDoubleOrNull() ?: 0.0,
                        stockQty = (it.qty.toIntOrNull() ?: 0).coerceAtLeast(0)
                    )
                }
                if (list.isNotEmpty()) onSave(list)
            }) { Text("Save All") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
