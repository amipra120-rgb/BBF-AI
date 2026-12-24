package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BbfDao {
    // --- Users & Store ---
    @Query("SELECT * FROM users WHERE uid = :uid LIMIT 1")
    fun observeUser(uid: String): Flow<UserProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: UserProfileEntity)

    @Query("SELECT * FROM stores LIMIT 1")
    fun observeStore(): Flow<StoreEntity?>

    @Query("SELECT * FROM stores LIMIT 1")
    suspend fun getStoreOnce(): StoreEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStore(store: StoreEntity)

    // --- Categories ---
    @Query("SELECT * FROM categories ORDER BY name ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    // --- Devices ---
    @Query("SELECT * FROM devices ORDER BY lastSeenAt DESC")
    fun observeDevices(): Flow<List<ConnectedDeviceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevice(device: ConnectedDeviceEntity)

    @Query("UPDATE devices SET revoked = 1 WHERE deviceId != :currentDeviceId")
    suspend fun revokeOtherDevices(currentDeviceId: String)

    // --- Products ---
    @Query("SELECT * FROM products WHERE deleted = 0 ORDER BY name ASC")
    fun observeActiveProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE deleted = 1 ORDER BY updatedAt DESC")
    fun observeDeletedProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE deleted = 0")
    suspend fun getAllActiveProductsOnce(): List<ProductEntity>

    @Query("SELECT * FROM products")
    suspend fun getAllProductsIncludingDeletedOnce(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE productId = :id LIMIT 1")
    suspend fun getProductById(id: String): ProductEntity?

    @Query("SELECT * FROM products WHERE (barcode = :code OR sku = :code) AND deleted = 0 LIMIT 1")
    suspend fun getProductByBarcodeOrSku(code: String): ProductEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProduct(product: ProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProducts(products: List<ProductEntity>)

    @Query("UPDATE products SET stockQty = :newQty, updatedAt = :ts WHERE productId = :productId")
    suspend fun updateProductStock(productId: String, newQty: Int, ts: Long = System.currentTimeMillis())

    @Query("UPDATE products SET deleted = 1, updatedAt = :ts WHERE productId = :productId")
    suspend fun softDeleteProduct(productId: String, ts: Long = System.currentTimeMillis())

    @Query("UPDATE products SET deleted = 0, updatedAt = :ts WHERE productId = :productId")
    suspend fun restoreProduct(productId: String, ts: Long = System.currentTimeMillis())

    @Query("DELETE FROM products WHERE productId = :productId")
    suspend fun hardDeleteProduct(productId: String)

    // --- Bills & Items ---
    @Query("SELECT * FROM bills WHERE deleted = 0 AND status != 'HELD' ORDER BY createdAt DESC")
    fun observeBills(): Flow<List<BillEntity>>

    @Query("SELECT * FROM bills WHERE deleted = 0 AND status = 'HELD' ORDER BY createdAt DESC")
    fun observeHeldBills(): Flow<List<BillEntity>>

    @Query("SELECT * FROM bills WHERE deleted = 1 ORDER BY updatedAt DESC")
    fun observeDeletedBills(): Flow<List<BillEntity>>

    @Query("SELECT * FROM bills WHERE billId = :billId LIMIT 1")
    suspend fun getBillById(billId: String): BillEntity?

    @Query("SELECT * FROM bills")
    suspend fun getAllBillsOnce(): List<BillEntity>

    @Query("SELECT COUNT(*) FROM bills")
    suspend fun getBillCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBill(bill: BillEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBillItems(items: List<BillItemEntity>)

    @Query("SELECT * FROM bill_items WHERE billId = :billId")
    suspend fun getBillItemsOnce(billId: String): List<BillItemEntity>

    @Query("SELECT * FROM bill_items")
    fun observeAllBillItems(): Flow<List<BillItemEntity>>

    @Query("SELECT * FROM bill_items")
    suspend fun getAllBillItemsOnce(): List<BillItemEntity>

    @Query("DELETE FROM bill_items WHERE billId = :billId")
    suspend fun deleteBillItemsForBill(billId: String)

    @Query("UPDATE bill_items SET returnedQty = :returnedQty WHERE billItemId = :billItemId")
    suspend fun updateBillItemReturnedQty(billItemId: String, returnedQty: Int)

    @Query("UPDATE bills SET deleted = 1, updatedAt = :ts WHERE billId = :billId")
    suspend fun softDeleteBill(billId: String, ts: Long = System.currentTimeMillis())

    @Query("UPDATE bills SET deleted = 0, updatedAt = :ts WHERE billId = :billId")
    suspend fun restoreBill(billId: String, ts: Long = System.currentTimeMillis())

    @Query("DELETE FROM bills WHERE billId = :billId")
    suspend fun hardDeleteBill(billId: String)

    // --- Payments, Returns, Credit Notes ---
    @Query("SELECT * FROM payments ORDER BY createdAt DESC")
    fun observePayments(): Flow<List<PaymentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: PaymentEntity)

    @Query("DELETE FROM payments WHERE billId = :billId AND purpose = 'BILL'")
    suspend fun deleteBillPayments(billId: String)

    @Query("SELECT * FROM returns ORDER BY createdAt DESC")
    fun observeReturns(): Flow<List<ReturnRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReturn(record: ReturnRecordEntity)

    @Query("SELECT * FROM credit_notes ORDER BY createdAt DESC")
    fun observeCreditNotes(): Flow<List<CreditNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCreditNote(note: CreditNoteEntity)

    // --- Customers & Khata ---
    @Query("SELECT * FROM customers WHERE deleted = 0 ORDER BY name ASC")
    fun observeCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE customerId = :id LIMIT 1")
    suspend fun getCustomerById(id: String): CustomerEntity?

    @Query("SELECT * FROM customers WHERE mobile = :mobile AND deleted = 0 LIMIT 1")
    suspend fun getCustomerByMobile(mobile: String): CustomerEntity?

    @Query("SELECT * FROM customers")
    suspend fun getAllCustomersOnce(): List<CustomerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomer(customer: CustomerEntity)

    @Query("SELECT * FROM customer_khata ORDER BY createdAt DESC")
    fun observeKhataEntries(): Flow<List<KhataEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKhataEntry(entry: KhataEntryEntity)

    // --- Expenses ---
    @Query("SELECT * FROM expenses WHERE deleted = 0 ORDER BY createdAt DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE deleted = 1 ORDER BY updatedAt DESC")
    fun observeDeletedExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses")
    suspend fun getAllExpensesOnce(): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpense(expense: ExpenseEntity)

    @Query("UPDATE expenses SET deleted = 1, updatedAt = :ts WHERE expenseId = :id")
    suspend fun softDeleteExpense(id: String, ts: Long = System.currentTimeMillis())

    @Query("UPDATE expenses SET deleted = 0, updatedAt = :ts WHERE expenseId = :id")
    suspend fun restoreExpense(id: String, ts: Long = System.currentTimeMillis())

    @Query("DELETE FROM expenses WHERE expenseId = :id")
    suspend fun hardDeleteExpense(id: String)

    // --- Staff, Salaries, Commissions, Attendance ---
    @Query("SELECT * FROM staff WHERE deleted = 0 ORDER BY name ASC")
    fun observeStaff(): Flow<List<StaffMemberEntity>>

    @Query("SELECT * FROM staff WHERE staffId = :id LIMIT 1")
    suspend fun getStaffById(id: String): StaffMemberEntity?

    @Query("SELECT * FROM staff")
    suspend fun getAllStaffOnce(): List<StaffMemberEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStaff(staff: StaffMemberEntity)

    @Query("UPDATE staff SET deleted = 1, active = 0, updatedAt = :ts WHERE staffId = :id")
    suspend fun softDeleteStaff(id: String, ts: Long = System.currentTimeMillis())

    @Query("SELECT * FROM salesman_salary ORDER BY createdAt DESC")
    fun observeSalaryPayments(): Flow<List<SalaryPaymentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSalaryPayment(payment: SalaryPaymentEntity)

    @Query("SELECT * FROM commissions ORDER BY createdAt DESC")
    fun observeCommissions(): Flow<List<CommissionEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCommission(entry: CommissionEntryEntity)

    @Query("DELETE FROM commissions WHERE billId = :billId")
    suspend fun deleteCommissionsForBill(billId: String)

    @Query("SELECT * FROM attendance ORDER BY verifiedAt DESC")
    fun observeAttendance(): Flow<List<AttendanceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttendance(attendance: AttendanceEntity)

    // --- Loyalty & Promo ---
    @Query("SELECT * FROM loyalty_points ORDER BY createdAt DESC")
    fun observeLoyaltyTransactions(): Flow<List<LoyaltyTransactionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLoyaltyTx(tx: LoyaltyTransactionEntity)

    @Query("SELECT * FROM promo_codes ORDER BY createdAt DESC")
    fun observePromoCodes(): Flow<List<PromoCodeEntity>>

    @Query("SELECT * FROM promo_codes WHERE UPPER(code) = UPPER(:code) LIMIT 1")
    suspend fun getPromoByCode(code: String): PromoCodeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPromoCode(promo: PromoCodeEntity)

    @Query("DELETE FROM promo_codes WHERE promoId = :id")
    suspend fun deletePromoCode(id: String)

    // --- Stock Movements ---
    @Query("SELECT * FROM stock_movements ORDER BY createdAt DESC LIMIT 200")
    fun observeStockMovements(): Flow<List<StockMovementEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStockMovement(movement: StockMovementEntity)

    // --- Cash Ledger ---
    @Query("SELECT * FROM cash_ledger ORDER BY createdAt DESC")
    fun observeCashLedger(): Flow<List<CashLedgerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCashLedgerEntry(entry: CashLedgerEntity)

    // --- Audit Logs ---
    @Query("SELECT * FROM audit_logs ORDER BY createdAt DESC LIMIT 300")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AuditLogEntity)

    @Query("UPDATE audit_logs SET synced = 1 WHERE logId = :logId")
    suspend fun markAuditLogSynced(logId: String)

    // --- Settings ---
    @Query("SELECT * FROM settings")
    fun observeSettings(): Flow<List<SettingEntity>>

    @Query("SELECT settingValue FROM settings WHERE settingKey = :key LIMIT 1")
    suspend fun getSetting(key: String): String?

    @Query("SELECT * FROM settings")
    suspend fun getAllSettingsOnce(): List<SettingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSetting(setting: SettingEntity)

    // --- Offline Sync Queue ---
    @Query("SELECT COUNT(*) FROM sync_queue WHERE status = 'PENDING' OR status = 'FAILED'")
    fun observePendingSyncCount(): Flow<Int>

    @Query("SELECT * FROM sync_queue WHERE status = 'PENDING' OR status = 'FAILED' ORDER BY createdAt ASC LIMIT 50")
    suspend fun getPendingSyncItems(): List<SyncQueueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueSync(item: SyncQueueEntity)

    @Update
    suspend fun updateSyncItem(item: SyncQueueEntity)

    @Query("DELETE FROM sync_queue WHERE status = 'SYNCED' AND updatedAt < :olderThan")
    suspend fun pruneSyncedQueue(olderThan: Long)
}
