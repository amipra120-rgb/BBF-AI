package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppLanguage
import com.example.core.Formatters
import com.example.data.BbfRepository
import com.example.data.local.*
import com.example.data.remote.AiGarmentSearchService
import com.example.data.remote.AiPhotoSearchResult
import com.example.data.remote.CloudAuditLog
import com.example.data.remote.CloudDevice
import com.example.domain.BillType
import com.example.domain.BillingEngine
import com.example.domain.CartItem
import com.example.domain.PaymentMode
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface AiSearchUiState {
    data object Idle : AiSearchUiState
    data object Loading : AiSearchUiState
    data class Success(val result: AiPhotoSearchResult) : AiSearchUiState
    data class Error(val message: String) : AiSearchUiState
}

data class CartSession(
    val items: List<CartItem> = emptyList(),
    val billType: BillType = BillType.RETAIL_0,
    val flatDiscount: Double = 0.0,
    val percentDiscount: Double = 0.0,
    val promoCode: String = "",
    val appliedPromo: PromoCodeEntity? = null,
    val loyaltyPointsToRedeem: Int = 0,
    val customerName: String = "",
    val customerMobile: String = "",
    val selectedSalesmanId: String = "",
    val editingBillId: String? = null,
    val notes: String = ""
)

class BbfViewModel(
    private val app: Application,
    val repository: BbfRepository,
    val currentUserId: String,
    private val userEmail: String,
    private val userDisplayName: String
) : ViewModel() {

    private val aiService = AiGarmentSearchService()

    // Core reactive flows
    val prefs: StateFlow<PosPreferences> = repository.prefs.prefs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), PosPreferences())

    val store: StateFlow<StoreEntity?> = repository.storeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val products: StateFlow<List<ProductEntity>> = repository.productsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val deletedProducts: StateFlow<List<ProductEntity>> = repository.deletedProductsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val categories: StateFlow<List<CategoryEntity>> = repository.categoriesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val bills: StateFlow<List<BillEntity>> = repository.billsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val heldBills: StateFlow<List<BillEntity>> = repository.heldBillsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val deletedBills: StateFlow<List<BillEntity>> = repository.deletedBillsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allBillItems: StateFlow<List<BillItemEntity>> = repository.allBillItemsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val payments: StateFlow<List<PaymentEntity>> = repository.paymentsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val returns: StateFlow<List<ReturnRecordEntity>> = repository.returnsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val creditNotes: StateFlow<List<CreditNoteEntity>> = repository.creditNotesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val customers: StateFlow<List<CustomerEntity>> = repository.customersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val khataEntries: StateFlow<List<KhataEntryEntity>> = repository.khataFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val expenses: StateFlow<List<ExpenseEntity>> = repository.expensesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val deletedExpenses: StateFlow<List<ExpenseEntity>> = repository.deletedExpensesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val staff: StateFlow<List<StaffMemberEntity>> = repository.staffFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val salaries: StateFlow<List<SalaryPaymentEntity>> = repository.salariesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val commissions: StateFlow<List<CommissionEntryEntity>> = repository.commissionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val attendance: StateFlow<List<AttendanceEntity>> = repository.attendanceFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val promos: StateFlow<List<PromoCodeEntity>> = repository.promosFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val cashLedger: StateFlow<List<CashLedgerEntity>> = repository.cashLedgerFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val auditLogs: StateFlow<List<AuditLogEntity>> = repository.auditLogsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val devices: StateFlow<List<ConnectedDeviceEntity>> = repository.devicesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val pendingSyncCount: StateFlow<Int> = repository.pendingSyncCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val cloudDevices: StateFlow<List<CloudDevice>> = repository.cloud.observeDevices(currentUserId)
        .catch { error ->
            val fs = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fs == null && error is CancellationException) throw error
            Log.w("BbfVM", "Cloud devices observe error", fs ?: error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val cloudAuditLogs: StateFlow<List<CloudAuditLog>> = repository.cloud.observeAuditLogs(currentUserId)
        .catch { error ->
            val fs = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fs == null && error is CancellationException) throw error
            Log.w("BbfVM", "Cloud audit observe error", fs ?: error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // UI transient state
    private val _isOwnerUnlocked = MutableStateFlow(false)
    val isOwnerUnlocked: StateFlow<Boolean> = _isOwnerUnlocked.asStateFlow()

    private val _activeCartIndex = MutableStateFlow(0)
    val activeCartIndex: StateFlow<Int> = _activeCartIndex.asStateFlow()

    private val _carts = MutableStateFlow(listOf(CartSession(), CartSession()))
    val carts: StateFlow<List<CartSession>> = _carts.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    private val _aiState = MutableStateFlow<AiSearchUiState>(AiSearchUiState.Idle)
    val aiState: StateFlow<AiSearchUiState> = _aiState.asStateFlow()

    private val _lastReceipt = MutableStateFlow<Pair<BillEntity, List<BillItemEntity>>?>(null)
    val lastReceipt: StateFlow<Pair<BillEntity, List<BillItemEntity>>?> = _lastReceipt.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureInitialized(
                uid = currentUserId,
                email = userEmail,
                displayName = userDisplayName,
                counterName = prefs.value.counterName
            )
            triggerSync()
        }
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun clearMessage() {
        _snackbarMessage.value = null
    }

    fun clearLastReceipt() {
        _lastReceipt.value = null
    }

    fun openReceipt(bill: BillEntity) {
        viewModelScope.launch {
            val items = repository.dao.getBillItemsOnce(bill.billId)
            _lastReceipt.value = bill to items
        }
    }

    // --- OWNER AUTH & PIN LOCKOUT ---
    fun setOwnerPin(pin: String) {
        if (pin.length < 4) {
            showMessage("PIN must be at least 4 digits.")
            return
        }
        viewModelScope.launch {
            repository.prefs.setOwnerPinHash(Formatters.hashPin(pin))
            _isOwnerUnlocked.value = true
            showMessage("Owner PIN updated securely.")
        }
    }

    fun verifyOwnerPin(pin: String): Boolean {
        val p = prefs.value
        val now = System.currentTimeMillis()
        if (p.pinLockedUntil > now) {
            val secs = ((p.pinLockedUntil - now) / 1000L).coerceAtLeast(1)
            showMessage("PIN locked for ${secs}s due to repeated failures.")
            return false
        }
        if (p.ownerPinHash.isBlank()) {
            // No PIN set yet -> let owner unlock & prompt to set one
            _isOwnerUnlocked.value = true
            return true
        }
        val match = Formatters.hashPin(pin) == p.ownerPinHash
        viewModelScope.launch {
            if (match) {
                repository.prefs.resetPinFailures()
                _isOwnerUnlocked.value = true
                repository.recordOwnerUnlockAudit(p.counterName)
            } else {
                val fails = p.pinFailCount + 1
                val lockUntil = if (fails >= 5) now + 60_000L * (fails - 4) else 0L
                repository.prefs.recordPinFailure(fails, lockUntil)
                showMessage(
                    if (lockUntil > 0L) "Too many failed attempts! Locked for ${(lockUntil - now) / 1000}s."
                    else "Wrong Owner PIN (${fails}/5 attempts)."
                )
            }
        }
        return match
    }

    fun lockOwnerMode() {
        _isOwnerUnlocked.value = false
    }

    // --- TWO INDEPENDENT CARTS ---
    fun selectCart(index: Int) {
        _activeCartIndex.value = index.coerceIn(0, 1)
    }

    private fun updateCurrentCart(transform: (CartSession) -> CartSession) {
        val idx = _activeCartIndex.value
        _carts.update { list ->
            list.mapIndexed { i, c -> if (i == idx) transform(c) else c }
        }
    }

    fun addProductToCart(product: ProductEntity) {
        if (product.stockQty <= 0) {
            showMessage("${product.name} is OUT OF STOCK.")
            return
        }
        val idx = _activeCartIndex.value
        val existing = _carts.value[idx].items.firstOrNull { it.product.productId == product.productId }
        if (existing != null && existing.qty >= product.stockQty) {
            showMessage("Only ${product.stockQty} in stock for ${product.name}.")
            return
        }
        updateCurrentCart { cart ->
            val updated = if (existing == null) {
                cart.items + CartItem(product = product, qty = 1)
            } else {
                cart.items.map {
                    if (it.product.productId == product.productId) it.copy(product = product, qty = it.qty + 1) else it
                }
            }
            cart.copy(items = updated)
        }
    }

    fun updateCartItemQty(productId: String, delta: Int) {
        updateCurrentCart { cart ->
            val updated = cart.items.mapNotNull { item ->
                if (item.product.productId != productId) return@mapNotNull item
                val next = item.qty + delta
                when {
                    next <= 0 -> null
                    next > item.product.stockQty -> {
                        showMessage("Max stock (${item.product.stockQty}) reached for ${item.product.name}.")
                        item
                    }
                    else -> item.copy(qty = next)
                }
            }
            cart.copy(items = updated)
        }
    }

    fun updateCartItemDiscount(productId: String, type: String, value: Double) {
        updateCurrentCart { cart ->
            cart.copy(
                items = cart.items.map {
                    if (it.product.productId == productId) it.copy(discountType = type, discountValue = value.coerceAtLeast(0.0))
                    else it
                }
            )
        }
    }

    fun updateCartMeta(
        billType: BillType? = null,
        flatDiscount: Double? = null,
        percentDiscount: Double? = null,
        customerName: String? = null,
        customerMobile: String? = null,
        salesmanId: String? = null,
        loyaltyRedeem: Int? = null,
        notes: String? = null
    ) {
        updateCurrentCart { c ->
            c.copy(
                billType = billType ?: c.billType,
                flatDiscount = flatDiscount ?: c.flatDiscount,
                percentDiscount = percentDiscount ?: c.percentDiscount,
                customerName = customerName ?: c.customerName,
                customerMobile = customerMobile ?: c.customerMobile,
                selectedSalesmanId = salesmanId ?: c.selectedSalesmanId,
                loyaltyPointsToRedeem = loyaltyRedeem ?: c.loyaltyPointsToRedeem,
                notes = notes ?: c.notes
            )
        }
    }

    fun applyPromoCode(code: String) {
        val clean = code.trim().uppercase()
        if (clean.isEmpty()) {
            updateCurrentCart { it.copy(promoCode = "", appliedPromo = null) }
            return
        }
        viewModelScope.launch {
            val promo = repository.dao.getPromoByCode(clean)
            when {
                promo == null -> showMessage("Promo code '$clean' not found.")
                !promo.active || promo.expiresAt < System.currentTimeMillis() -> showMessage("Promo code '$clean' has expired.")
                else -> {
                    val cart = _carts.value[_activeCartIndex.value]
                    val prelim = BillingEngine.calculate(cart.items, cart.billType, cart.flatDiscount, cart.percentDiscount)
                    if (prelim.subtotal < promo.minBillValue) {
                        showMessage("Minimum bill ${Formatters.inr(promo.minBillValue)} required for $clean.")
                    } else {
                        updateCurrentCart { it.copy(promoCode = clean, appliedPromo = promo) }
                        showMessage("Applied promo $clean!")
                    }
                }
            }
        }
    }

    fun clearCurrentCart() {
        updateCurrentCart { CartSession() }
    }

    fun holdCurrentBill() {
        val cart = _carts.value[_activeCartIndex.value]
        if (cart.items.isEmpty()) {
            showMessage("Cart is empty.")
            return
        }
        viewModelScope.launch {
            repository.holdBill(cart.items, cart.customerName, cart.customerMobile, prefs.value.counterName)
                .onSuccess {
                    clearCurrentCart()
                    showMessage("Bill held (${it.invoiceNumber}).")
                }
                .onFailure { showMessage(it.message ?: "Failed to hold bill.") }
        }
    }

    fun restoreHeldBill(billId: String) {
        viewModelScope.launch {
            val restored = repository.restoreHeldBill(billId)
            updateCurrentCart { it.copy(items = restored) }
            showMessage("Held bill restored to Cart ${_activeCartIndex.value + 1}.")
        }
    }

    fun loadBillForEdit(bill: BillEntity) {
        viewModelScope.launch {
            val items = repository.dao.getBillItemsOnce(bill.billId)
            val cartItems = items.mapNotNull { bi ->
                val prod = repository.dao.getProductById(bi.productId) ?: return@mapNotNull null
                // Allow editing up to stockQty + previously sold qty
                val adjustedProd = prod.copy(stockQty = prod.stockQty + (bi.qty - bi.returnedQty))
                CartItem(adjustedProd, bi.qty, bi.itemDiscountType, bi.itemDiscountValue)
            }
            val bType = BillType.entries.firstOrNull { it.name == bill.billType } ?: BillType.RETAIL_0
            updateCurrentCart {
                CartSession(
                    items = cartItems,
                    billType = bType,
                    flatDiscount = bill.billDiscountFlat,
                    percentDiscount = bill.billDiscountPercent,
                    customerName = bill.customerName,
                    customerMobile = bill.customerMobile,
                    selectedSalesmanId = bill.salesmanId,
                    editingBillId = bill.billId,
                    notes = bill.notes
                )
            }
            showMessage("Editing ${bill.invoiceNumber} in Cart ${_activeCartIndex.value + 1}.")
        }
    }

    fun checkoutCurrentCart(
        paymentMode: PaymentMode,
        cashAmount: Double,
        upiAmount: Double,
        cardAmount: Double,
        cashReceived: Double
    ) {
        val cart = _carts.value[_activeCartIndex.value]
        val p = prefs.value
        val salesman = staff.value.firstOrNull { it.staffId == cart.selectedSalesmanId }
        viewModelScope.launch {
            repository.completeCheckout(
                items = cart.items,
                billType = cart.billType,
                flatDiscount = cart.flatDiscount,
                percentDiscount = cart.percentDiscount,
                promo = cart.appliedPromo,
                loyaltyPointsToRedeem = cart.loyaltyPointsToRedeem,
                loyaltyPointValueInr = p.loyaltyPointValueInr,
                loyaltyEarnPer100 = p.loyaltyEarnPer100,
                paymentMode = paymentMode,
                cashAmount = cashAmount,
                upiAmount = upiAmount,
                cardAmount = cardAmount,
                cashReceived = cashReceived,
                customerName = cart.customerName,
                customerMobile = cart.customerMobile,
                salesman = salesman,
                counterName = p.counterName,
                notes = cart.notes,
                editingBillId = cart.editingBillId,
                actorRole = if (_isOwnerUnlocked.value) "OWNER" else "STAFF"
            ).onSuccess { pair ->
                clearCurrentCart()
                _lastReceipt.value = pair
                showMessage("Bill ${pair.first.invoiceNumber} saved! ${Formatters.inr(pair.first.grandTotal)}")
                triggerSync()
            }.onFailure {
                showMessage(it.message ?: "Checkout failed.")
            }
        }
    }

    // --- PRODUCT & INVENTORY ---
    fun saveProduct(product: ProductEntity, isNew: Boolean) {
        viewModelScope.launch {
            repository.saveProduct(
                product = product,
                actorRole = if (_isOwnerUnlocked.value) "OWNER" else "STAFF",
                counterName = prefs.value.counterName,
                isNew = isNew
            ).onSuccess {
                showMessage("Saved ${it.name} (${it.sku})")
                triggerSync()
            }.onFailure { showMessage(it.message ?: "Failed to save product.") }
        }
    }

    fun bulkSaveProducts(rows: List<ProductEntity>) {
        viewModelScope.launch {
            repository.bulkSaveProducts(rows, if (_isOwnerUnlocked.value) "OWNER" else "STAFF", prefs.value.counterName)
                .onSuccess {
                    showMessage("Added $it garments to inventory.")
                    triggerSync()
                }
                .onFailure { showMessage(it.message ?: "Bulk entry failed.") }
        }
    }

    fun deleteProduct(product: ProductEntity) {
        viewModelScope.launch {
            repository.softDeleteProduct(product, if (_isOwnerUnlocked.value) "OWNER" else "STAFF", prefs.value.counterName)
            showMessage("${product.name} moved to Recycle Bin.")
            triggerSync()
        }
    }

    fun restoreProduct(id: String) {
        viewModelScope.launch {
            repository.restoreProduct(id, prefs.value.counterName)
            showMessage("Product restored.")
        }
    }

    fun purgeProduct(id: String) {
        viewModelScope.launch {
            repository.hardDeleteProduct(id, prefs.value.counterName)
            showMessage("Product permanently deleted.")
        }
    }

    // --- BILLS, RETURNS, KHATA, EXPENSES ---
    fun changePaymentMode(bill: BillEntity, mode: PaymentMode) {
        viewModelScope.launch {
            repository.changeBillPaymentMode(bill, mode, if (_isOwnerUnlocked.value) "OWNER" else "STAFF", prefs.value.counterName)
                .onSuccess { showMessage("Updated payment mode to ${mode.label}."); triggerSync() }
                .onFailure { showMessage(it.message ?: "Update failed.") }
        }
    }

    fun processReturn(bill: BillEntity, item: BillItemEntity, qty: Int, refundAmt: Double, mode: String, reason: String) {
        viewModelScope.launch {
            repository.processPartialReturn(bill, item, qty, refundAmt, mode, reason, if (_isOwnerUnlocked.value) "OWNER" else "STAFF", prefs.value.counterName)
                .onSuccess { showMessage("Return processed & stock restored."); triggerSync() }
                .onFailure { showMessage(it.message ?: "Return failed.") }
        }
    }

    fun deleteBill(bill: BillEntity) {
        viewModelScope.launch {
            repository.softDeleteBill(bill, if (_isOwnerUnlocked.value) "OWNER" else "STAFF", prefs.value.counterName)
            showMessage("Bill ${bill.invoiceNumber} moved to Recycle Bin.")
            triggerSync()
        }
    }

    fun restoreBill(id: String) {
        viewModelScope.launch {
            repository.restoreBill(id, prefs.value.counterName)
            showMessage("Bill restored.")
        }
    }

    fun purgeBill(id: String) {
        viewModelScope.launch {
            repository.hardDeleteBill(id, prefs.value.counterName)
            showMessage("Bill permanently deleted.")
        }
    }

    fun collectKhata(customer: CustomerEntity, amount: Double, mode: String, note: String) {
        viewModelScope.launch {
            repository.recordKhataPayment(customer, amount, mode, note, prefs.value.counterName)
                .onSuccess { showMessage("Collected ${Formatters.inr(amount)} from ${customer.name}"); triggerSync() }
                .onFailure { showMessage(it.message ?: "Failed to record payment.") }
        }
    }

    fun saveCustomer(name: String, mobile: String, address: String) {
        viewModelScope.launch {
            repository.saveCustomer(CustomerEntity("cust_${UUID.randomUUID()}", name.trim(), mobile.trim(), address.trim()))
            showMessage("Customer $name saved.")
        }
    }

    fun updateCustomerPoints(customer: CustomerEntity, pts: Int, note: String) {
        viewModelScope.launch {
            repository.adjustCustomerPoints(customer, pts, note)
            showMessage("Updated VIP points to $pts.")
        }
    }

    fun saveExpense(expense: ExpenseEntity, isNew: Boolean) {
        viewModelScope.launch {
            repository.saveExpense(expense, if (_isOwnerUnlocked.value) "OWNER" else "STAFF", prefs.value.counterName, isNew)
                .onSuccess { showMessage("Expense saved."); triggerSync() }
                .onFailure { showMessage(it.message ?: "Failed to save expense.") }
        }
    }

    fun deleteExpense(exp: ExpenseEntity) {
        viewModelScope.launch {
            repository.softDeleteExpense(exp, if (_isOwnerUnlocked.value) "OWNER" else "STAFF", prefs.value.counterName)
            showMessage("Expense moved to Recycle Bin.")
        }
    }

    fun restoreExpense(id: String) = viewModelScope.launch { repository.restoreExpense(id) }
    fun purgeExpense(id: String) = viewModelScope.launch { repository.hardDeleteExpense(id) }

    // --- STAFF, SALARY, ATTENDANCE, PROMO ---
    fun saveStaff(staffMember: StaffMemberEntity) = viewModelScope.launch {
        repository.saveStaff(staffMember)
        showMessage("Saved salesman ${staffMember.name}.")
    }

    fun deleteStaff(staffMember: StaffMemberEntity) = viewModelScope.launch {
        repository.deleteStaff(staffMember, prefs.value.counterName)
        showMessage("Removed ${staffMember.name}.")
    }

    fun paySalary(staffMember: StaffMemberEntity, type: String, amount: Double, mode: String, monthKey: String, note: String) {
        viewModelScope.launch {
            repository.recordSalaryPayment(staffMember, type, amount, mode, monthKey, note, prefs.value.counterName)
                .onSuccess { showMessage("Recorded $type payout ${Formatters.inr(amount)}."); triggerSync() }
                .onFailure { showMessage(it.message ?: "Payout failed.") }
        }
    }

    fun markAttendance(record: AttendanceEntity) = viewModelScope.launch {
        repository.recordAttendance(record)
        showMessage("Attendance verified for ${record.staffName} (${record.status}).")
        triggerSync()
    }

    fun savePromo(code: String, type: String, value: Double, minBill: Double, validityDays: Int) = viewModelScope.launch {
        val now = System.currentTimeMillis()
        repository.savePromo(
            PromoCodeEntity(
                promoId = "promo_${UUID.randomUUID()}",
                code = code.trim().uppercase(),
                discountType = type,
                discountValue = value,
                minBillValue = minBill,
                validityDays = validityDays,
                expiresAt = now + validityDays * 86_400_000L,
                active = true,
                createdAt = now
            )
        )
        showMessage("Promo code ${code.uppercase()} created.")
    }

    fun deletePromo(id: String) = viewModelScope.launch { repository.deletePromo(id) }

    // --- CASH DRAWER & Z-REPORT ---
    fun saveZReport(openingCash: Double, expectedCash: Double, physicalCash: Double, denomJson: String, note: String) {
        viewModelScope.launch {
            repository.saveZReport(openingCash, expectedCash, physicalCash, denomJson, note)
            showMessage("Day-End Z-Report saved! Variance: ${Formatters.inr(physicalCash - expectedCash)}")
        }
    }

    // --- AI PHOTO GARMENT SEARCH & BARCODE PHOTO SCAN ---
    fun runAiPhotoSearch(bitmap: Bitmap) {
        viewModelScope.launch {
            _aiState.value = AiSearchUiState.Loading
            aiService.searchByPhoto(bitmap, products.value)
                .onSuccess { _aiState.value = AiSearchUiState.Success(it) }
                .onFailure { _aiState.value = AiSearchUiState.Error(it.message ?: "AI Photo Search failed.") }
        }
    }

    fun resetAiState() {
        _aiState.value = AiSearchUiState.Idle
    }

    fun scanBarcodeFromPhoto(bitmap: Bitmap, onCodeFound: (String) -> Unit) {
        viewModelScope.launch {
            showMessage("Scanning barcode...")
            aiService.readBarcodeFromPhoto(bitmap)
                .onSuccess { code ->
                    onCodeFound(code)
                    val match = repository.dao.getProductByBarcodeOrSku(code)
                    if (match != null) {
                        addProductToCart(match)
                        showMessage("Added ${match.name} ($code) to cart!")
                    } else {
                        showMessage("Scanned '$code' (no matching product in stock).")
                    }
                }
                .onFailure { showMessage(it.message ?: "Could not read barcode.") }
        }
    }

    // --- SETTINGS & SYNC ---
    fun setDarkTheme(dark: Boolean) = viewModelScope.launch { repository.prefs.updateDarkTheme(dark) }
    fun setLanguage(lang: AppLanguage) = viewModelScope.launch { repository.prefs.updateLanguage(lang) }
    fun setCounterName(name: String) = viewModelScope.launch { repository.prefs.updateCounterName(name) }
    fun saveStore(updated: StoreEntity) = viewModelScope.launch {
        repository.saveStore(updated)
        showMessage("Store details saved & synced.")
    }

    fun savePrinterConfig(size: String, lang: String, darkness: Int, logoSize: Int, cutter: Boolean, drawer: Boolean) = viewModelScope.launch {
        repository.prefs.updatePrinterConfig(size, lang, darkness, logoSize, cutter, drawer)
        showMessage("Printer configuration saved.")
    }

    fun saveLoyaltyRules(earnPer100: Int, pointValue: Double) = viewModelScope.launch {
        repository.prefs.updateLoyaltyRules(earnPer100, pointValue)
        showMessage("VIP loyalty rules updated.")
    }

    fun saveUpiId(upi: String) = viewModelScope.launch {
        repository.prefs.updateUpiId(upi)
        showMessage("UPI QR ID saved.")
    }

    fun saveOpeningCash(amount: Double) = viewModelScope.launch {
        repository.prefs.updateOpeningCash(amount)
    }

    fun markPermissionsPromptShown() = viewModelScope.launch {
        repository.prefs.markPermissionsPromptShown()
    }

    fun revokeAllOtherDevices() = viewModelScope.launch {
        repository.revokeOtherDevices()
        showMessage("Revoked all other staff devices.")
    }

    fun triggerSync() {
        if (_syncing.value) return
        viewModelScope.launch {
            _syncing.value = true
            repository.syncPendingQueue(prefs.value.counterName)
                .onSuccess { count ->
                    if (count > 0) showMessage("Synced $count records to cloud.")
                }
            _syncing.value = false
        }
    }

    suspend fun getBillItems(billId: String): List<BillItemEntity> = repository.dao.getBillItemsOnce(billId)
}
