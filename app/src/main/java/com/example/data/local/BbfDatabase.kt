package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserProfileEntity::class,
        StoreEntity::class,
        StaffMemberEntity::class,
        ConnectedDeviceEntity::class,
        ProductEntity::class,
        CategoryEntity::class,
        BillEntity::class,
        BillItemEntity::class,
        PaymentEntity::class,
        ReturnRecordEntity::class,
        CreditNoteEntity::class,
        CustomerEntity::class,
        KhataEntryEntity::class,
        ExpenseEntity::class,
        SalaryPaymentEntity::class,
        CommissionEntryEntity::class,
        AttendanceEntity::class,
        LoyaltyTransactionEntity::class,
        PromoCodeEntity::class,
        StockMovementEntity::class,
        CashLedgerEntity::class,
        AuditLogEntity::class,
        SettingEntity::class,
        SyncQueueEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class BbfDatabase : RoomDatabase() {
    abstract fun bbfDao(): BbfDao

    companion object {
        @Volatile
        private var INSTANCE: BbfDatabase? = null

        fun getInstance(context: Context, dbSuffix: String = "default"): BbfDatabase {
            val safeSuffix = dbSuffix.replace(Regex("[^a-zA-Z0-9_]"), "_").take(24).ifEmpty { "default" }
            val name = "bbf_pos_$safeSuffix.db"
            return INSTANCE?.takeIf { it.openHelper.databaseName == name } ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    BbfDatabase::class.java,
                    name
                )
                    .fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
