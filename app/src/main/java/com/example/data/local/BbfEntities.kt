package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// 1. Users
@Entity(tableName = "users")
data class UserProfileEntity(
    @PrimaryKey val uid: String,
    val email: String = "",
    val displayName: String = "",
    val role: String = "OWNER", // OWNER | STAFF
    val recoveryHint: String = "",
    val recoveryMobile: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

// 2. Stores
@Entity(tableName = "stores")
data class StoreEntity(
    @PrimaryKey val storeId: String,
    val ownerUid: String = "",
    val storeName: String = "BBF – Big Boy's Fashion",
    val mobile: String = "",
    val address: String = "",
    val gstin: String = "",
    val stateName: String = "",
    val syncCode: String = "",
    val logoPath: String = "",
    val receiptHeader: String = "Thank you for shopping at BBF!",
    val exchangePolicy: String = "Exchange within 7 days with tag & bill. No cash refund.",
    val receiptFooter: String = "Visit Again! Follow us for new arrivals.",
    val shopLat: Double = 0.0,
    val shopLng: Double = 0.0,
    val geofenceRadiusMeters: Double = 150.0,
    val updatedAt: Long = System.currentTimeMillis()
)

// 3. Staff / Salesmen
@Entity(tableName = "staff")
data class StaffMemberEntity(
    @PrimaryKey val staffId: String,
    val name: String,
    val mobile: String = "",
    val salaryType: String = "MONTHLY", // MONTHLY | DAILY
    val fixedMonthlySalary: Double = 0.0,
    val dailyWage: Double = 0.0,
    val commissionPercent: Double = 0.0,
    val joiningMonth: String = "",
    val carryForward: Double = 0.0,
    val active: Boolean = true,
    val deleted: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

// 4. Connected Devices
@Entity(tableName = "devices")
data class ConnectedDeviceEntity(
    @PrimaryKey val deviceId: String,
    val deviceName: String,
    val counterName: String = "Main Counter",
    val platform: String = "Android",
    val revoked: Boolean = false,
    val lastSeenAt: Long = System.currentTimeMillis()
)

// 5. Products (Garments)
@Entity(
    tableName = "products",
    indices = [Index(value = ["sku"]), Index(value = ["barcode"])]
)
data class ProductEntity(
    @PrimaryKey val productId: String,
    val name: String,
    val sku: String,
    val barcode: String = "",
    val category: String = "Shirts",
    val size: String = "M",
    val color: String = "Black",
    val hsnCode: String = "6205",
    val gstPercent: Double = 5.0,
    val purchasePrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val stockQty: Int = 0,
    val lowStockThreshold: Int = 3,
    val photoPath: String = "",
    val deadStock: Boolean = false,
    val clearancePrice: Double = 0.0,
    val deleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

// 6. Categories
@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val categoryId: String,
    val name: String,
    val defaultHsn: String = "6205",
    val defaultGst: Double = 5.0
)

// 7. Bills (Invoices / Quotations / Held Bills)
@Entity(tableName = "bills", indices = [Index(value = ["invoiceNumber"]), Index(value = ["dayKey"])])
data class BillEntity(
    @PrimaryKey val billId: String,
    val invoiceNumber: String,
    val billType: String = "RETAIL_0", // RETAIL_0 | GST_5 | GST_12 | GST_18 | IGST_5 | IGST_12 | IGST_18 | QUOTATION
    val status: String = "COMPLETED", // COMPLETED | HELD | RETURNED | PARTIAL_RETURN | EDITED | QUOTATION
    val customerId: String = "",
    val customerName: String = "Walk-in Customer",
    val customerMobile: String = "",
    val salesmanId: String = "",
    val salesmanName: String = "",
    val subtotal: Double = 0.0,
    val itemDiscountTotal: Double = 0.0,
    val billDiscountFlat: Double = 0.0,
    val billDiscountPercent: Double = 0.0,
    val billDiscountTotal: Double = 0.0,
    val promoCode: String = "",
    val promoDiscount: Double = 0.0,
    val loyaltyPointsRedeemed: Int = 0,
    val loyaltyDiscount: Double = 0.0,
    val loyaltyPointsEarned: Int = 0,
    val taxableAmount: Double = 0.0,
    val cgstAmount: Double = 0.0,
    val sgstAmount: Double = 0.0,
    val igstAmount: Double = 0.0,
    val gstTotal: Double = 0.0,
    val grandTotal: Double = 0.0,
    val purchaseCostTotal: Double = 0.0,
    val grossProfit: Double = 0.0,
    val paymentMode: String = "CASH", // CASH | UPI | CARD | SPLIT | UDHAAR
    val cashAmount: Double = 0.0,
    val upiAmount: Double = 0.0,
    val cardAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val dueAmount: Double = 0.0,
    val cashReceived: Double = 0.0,
    val changeReturn: Double = 0.0,
    val counterName: String = "Main Counter",
    val notes: String = "",
    val dayKey: String = "",
    val monthKey: String = "",
    val deleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

// 8. Bill Items
@Entity(
    tableName = "bill_items",
    foreignKeys = [ForeignKey(
        entity = BillEntity::class,
        parentColumns = ["billId"],
        childColumns = ["billId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index(value = ["billId"]), Index(value = ["productId"])]
)
data class BillItemEntity(
    @PrimaryKey val billItemId: String,
    val billId: String,
    val productId: String,
    val productName: String,
    val sku: String = "",
    val size: String = "",
    val color: String = "",
    val hsnCode: String = "",
    val qty: Int,
    val returnedQty: Int = 0,
    val unitPrice: Double,
    val purchasePrice: Double,
    val itemDiscountType: String = "FLAT", // FLAT | PERCENT
    val itemDiscountValue: Double = 0.0,
    val itemDiscountAmount: Double = 0.0,
    val gstPercent: Double = 0.0,
    val gstAmount: Double = 0.0,
    val lineTotal: Double = 0.0,
    val deadStockSale: Boolean = false
)

// 9. Payments
@Entity(tableName = "payments", indices = [Index(value = ["billId"]), Index(value = ["dayKey"])])
data class PaymentEntity(
    @PrimaryKey val paymentId: String,
    val billId: String = "",
    val customerId: String = "",
    val mode: String, // CASH | UPI | CARD
    val amount: Double,
    val purpose: String = "BILL", // BILL | KHATA_COLLECTION | REFUND
    val note: String = "",
    val dayKey: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

// 10. Returns
@Entity(tableName = "returns", indices = [Index(value = ["billId"]), Index(value = ["dayKey"])])
data class ReturnRecordEntity(
    @PrimaryKey val returnId: String,
    val billId: String,
    val invoiceNumber: String = "",
    val productId: String,
    val productName: String,
    val qty: Int,
    val refundAmount: Double,
    val refundMode: String = "CASH", // CASH | UPI | CARD | CREDIT_NOTE
    val reason: String = "",
    val dayKey: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

// 11. Credit Notes
@Entity(tableName = "credit_notes")
data class CreditNoteEntity(
    @PrimaryKey val noteId: String,
    val noteNumber: String,
    val billId: String,
    val customerId: String = "",
    val customerName: String = "",
    val amount: Double,
    val redeemedAmount: Double = 0.0,
    val status: String = "ACTIVE", // ACTIVE | REDEEMED
    val createdAt: Long = System.currentTimeMillis()
)

// 12. Customers
@Entity(tableName = "customers", indices = [Index(value = ["mobile"])])
data class CustomerEntity(
    @PrimaryKey val customerId: String,
    val name: String,
    val mobile: String = "",
    val address: String = "",
    val outstandingBalance: Double = 0.0,
    val loyaltyPoints: Int = 0,
    val totalPurchases: Double = 0.0,
    val deleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

// 13. Customer Khata Entries
@Entity(tableName = "customer_khata", indices = [Index(value = ["customerId"])])
data class KhataEntryEntity(
    @PrimaryKey val entryId: String,
    val customerId: String,
    val customerName: String,
    val billId: String = "",
    val type: String, // DEBIT_UDHAAR | CREDIT_PAYMENT | RETURN_ADJUST
    val amount: Double,
    val paymentMode: String = "UDHAAR", // CASH | UPI | CARD | UDHAAR
    val balanceAfter: Double = 0.0,
    val note: String = "",
    val dayKey: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

// 14. Daily Expenses
@Entity(tableName = "expenses", indices = [Index(value = ["dayKey"])])
data class ExpenseEntity(
    @PrimaryKey val expenseId: String,
    val title: String,
    val category: String = "Shop Expense",
    val amount: Double,
    val paymentMode: String = "CASH", // CASH | UPI | CARD
    val note: String = "",
    val dayKey: String = "",
    val monthKey: String = "",
    val deleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

// 15. Salesman Salary Payments
@Entity(tableName = "salesman_salary", indices = [Index(value = ["staffId"]), Index(value = ["monthKey"])])
data class SalaryPaymentEntity(
    @PrimaryKey val salaryId: String,
    val staffId: String,
    val staffName: String,
    val type: String, // SALARY | ADVANCE | COMMISSION
    val amount: Double,
    val paymentMode: String = "CASH", // CASH | UPI | BANK
    val monthKey: String,
    val dayKey: String,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

// 16. Commission Ledger
@Entity(tableName = "commissions", indices = [Index(value = ["staffId"]), Index(value = ["billId"])])
data class CommissionEntryEntity(
    @PrimaryKey val commissionId: String,
    val staffId: String,
    val staffName: String,
    val billId: String,
    val invoiceNumber: String = "",
    val saleAmount: Double,
    val commissionPercent: Double,
    val commissionAmount: Double,
    val monthKey: String,
    val dayKey: String,
    val createdAt: Long = System.currentTimeMillis()
)

// 17. Live Camera Attendance
@Entity(tableName = "attendance", indices = [Index(value = ["staffId"]), Index(value = ["dayKey"])])
data class AttendanceEntity(
    @PrimaryKey val attendanceId: String,
    val staffId: String,
    val staffName: String,
    val dayKey: String,
    val monthKey: String,
    val status: String, // FULL_DAY | HALF_DAY | ABSENT
    val photoPath: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val distanceMeters: Double = -1.0,
    val insideGeofence: Boolean = false,
    val verifiedAt: Long = System.currentTimeMillis()
)

// 18. Loyalty Points Ledger
@Entity(tableName = "loyalty_points", indices = [Index(value = ["customerId"])])
data class LoyaltyTransactionEntity(
    @PrimaryKey val txId: String,
    val customerId: String,
    val billId: String = "",
    val type: String, // EARN | REDEEM | ADJUST
    val points: Int,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

// 19. Promo Codes
@Entity(tableName = "promo_codes")
data class PromoCodeEntity(
    @PrimaryKey val promoId: String,
    val code: String,
    val discountType: String = "PERCENT", // PERCENT | FLAT
    val discountValue: Double,
    val minBillValue: Double = 0.0,
    val validityDays: Int = 30,
    val expiresAt: Long,
    val active: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

// 20. Stock Movements
@Entity(tableName = "stock_movements", indices = [Index(value = ["productId"])])
data class StockMovementEntity(
    @PrimaryKey val movementId: String,
    val productId: String,
    val productName: String,
    val changeQty: Int,
    val reason: String, // SALE | RETURN | BILL_EDIT_REVERSE | RESTOCK | BULK_ENTRY | MANUAL_ADJUST
    val referenceId: String = "",
    val stockAfter: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

// 21. Cash Ledger & Z-Reports
@Entity(tableName = "cash_ledger", indices = [Index(value = ["dayKey"])])
data class CashLedgerEntity(
    @PrimaryKey val entryId: String,
    val dayKey: String,
    val type: String, // OPENING_CASH | CASH_SALE | CASH_KHATA | CASH_EXPENSE | CASH_REFUND | CASH_SALARY | Z_REPORT
    val amount: Double, // Positive = inflow, Negative = outflow
    val note: String = "",
    val physicalCash: Double = 0.0,
    val expectedCash: Double = 0.0,
    val variance: Double = 0.0,
    val denominationJson: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

// 22. Audit Logs (Local mirror; synced append-only to Firestore)
@Entity(tableName = "audit_logs", indices = [Index(value = ["createdAt"])])
data class AuditLogEntity(
    @PrimaryKey val logId: String,
    val action: String,
    val entityType: String,
    val entityId: String,
    val actorRole: String = "OWNER",
    val summary: String,
    val deviceName: String = "Main Counter",
    val synced: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

// 23. App Settings
@Entity(tableName = "settings")
data class SettingEntity(
    @PrimaryKey val settingKey: String,
    val settingValue: String,
    val updatedAt: Long = System.currentTimeMillis()
)

// 24. Offline Sync Queue
@Entity(tableName = "sync_queue", indices = [Index(value = ["status"])])
data class SyncQueueEntity(
    @PrimaryKey val queueId: String,
    val entityType: String,
    val entityId: String,
    val operation: String, // UPSERT | DELETE | AUDIT
    val payloadJson: String,
    val status: String = "PENDING", // PENDING | SYNCING | SYNCED | FAILED
    val retryCount: Int = 0,
    val lastError: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
