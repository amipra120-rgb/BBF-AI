package com.example.data

import android.content.Context
import android.os.Build
import androidx.room.withTransaction
import com.example.core.Formatters
import com.example.data.local.*
import com.example.data.remote.CloudSyncRepository
import com.example.domain.BillTotals
import com.example.domain.BillType
import com.example.domain.BillingEngine
import com.example.domain.CartItem
import com.example.domain.PaymentMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class BbfRepository(
    val db: BbfDatabase,
    val cloud: CloudSyncRepository,
    val prefs: AppPreferences,
    private val context: Context
) {
    val dao: BbfDao = db.bbfDao()
    val deviceId: String = "dev_${Build.MODEL}_${Build.ID}".replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64)

    // Reactive streams
    val storeFlow: Flow<StoreEntity?> = dao.observeStore()
    val productsFlow: Flow<List<ProductEntity>> = dao.observeActiveProducts()
    val deletedProductsFlow: Flow<List<ProductEntity>> = dao.observeDeletedProducts()
    val categoriesFlow: Flow<List<CategoryEntity>> = dao.observeCategories()
    val billsFlow: Flow<List<BillEntity>> = dao.observeBills()
    val heldBillsFlow: Flow<List<BillEntity>> = dao.observeHeldBills()
    val deletedBillsFlow: Flow<List<BillEntity>> = dao.observeDeletedBills()
    val allBillItemsFlow: Flow<List<BillItemEntity>> = dao.observeAllBillItems()
    val paymentsFlow: Flow<List<PaymentEntity>> = dao.observePayments()
    val returnsFlow: Flow<List<ReturnRecordEntity>> = dao.observeReturns()
    val creditNotesFlow: Flow<List<CreditNoteEntity>> = dao.observeCreditNotes()
    val customersFlow: Flow<List<CustomerEntity>> = dao.observeCustomers()
    val khataFlow: Flow<List<KhataEntryEntity>> = dao.observeKhataEntries()
    val expensesFlow: Flow<List<ExpenseEntity>> = dao.observeExpenses()
    val deletedExpensesFlow: Flow<List<ExpenseEntity>> = dao.observeDeletedExpenses()
    val staffFlow: Flow<List<StaffMemberEntity>> = dao.observeStaff()
    val salariesFlow: Flow<List<SalaryPaymentEntity>> = dao.observeSalaryPayments()
    val commissionsFlow: Flow<List<CommissionEntryEntity>> = dao.observeCommissions()
    val attendanceFlow: Flow<List<AttendanceEntity>> = dao.observeAttendance()
    val promosFlow: Flow<List<PromoCodeEntity>> = dao.observePromoCodes()
    val loyaltyFlow: Flow<List<LoyaltyTransactionEntity>> = dao.observeLoyaltyTransactions()
    val stockMovementsFlow: Flow<List<StockMovementEntity>> = dao.observeStockMovements()
    val cashLedgerFlow: Flow<List<CashLedgerEntity>> = dao.observeCashLedger()
    val auditLogsFlow: Flow<List<AuditLogEntity>> = dao.observeAuditLogs()
    val devicesFlow: Flow<List<ConnectedDeviceEntity>> = dao.observeDevices()
    val pendingSyncCountFlow: Flow<Int> = dao.observePendingSyncCount()

    suspend fun ensureInitialized(uid: String, email: String, displayName: String, counterName: String) {
        val now = System.currentTimeMillis()
        dao.upsertUser(
            UserProfileEntity(
                uid = uid,
                email = email,
                displayName = displayName,
                role = "OWNER",
                updatedAt = now
            )
        )
        var store = dao.getStoreOnce()
        if (store == null) {
            store = StoreEntity(
                storeId = "store_$uid",
                ownerUid = uid,
                storeName = "BBF – Big Boy's Fashion",
                syncCode = "BBF-${uid.take(6).uppercase()}",
                updatedAt = now
            )
            dao.upsertStore(store)
        }
        val defaultCategories = listOf(
            CategoryEntity("cat_shirts", "Shirts", "6205", 5.0),
            CategoryEntity("cat_tshirts", "T-Shirts", "6109", 5.0),
            CategoryEntity("cat_jeans", "Jeans", "6203", 12.0),
            CategoryEntity("cat_trousers", "Trousers", "6203", 12.0),
            CategoryEntity("cat_blazers", "Blazers", "6203", 12.0),
            CategoryEntity("cat_jackets", "Jackets", "6201", 12.0),
            CategoryEntity("cat_ethnic", "Ethnic / Kurta", "6205", 5.0),
            CategoryEntity("cat_access", "Accessories", "6217", 18.0)
        )
        dao.upsertCategories(defaultCategories)

        val dev = ConnectedDeviceEntity(
            deviceId = deviceId,
            deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            counterName = counterName,
            platform = "Android",
            revoked = false,
            lastSeenAt = now
        )
        dao.upsertDevice(dev)

        // Best-effort cloud profile & device registration (never blocks offline launch)
        runCatching {
            cloud.ensureOwnerProfile(store.storeName, store.syncCode)
            cloud.registerDevice(dev)
        }
    }

    private suspend fun queueSync(entityType: String, entityId: String, op: String, json: JSONObject) {
        dao.enqueueSync(
            SyncQueueEntity(
                queueId = UUID.randomUUID().toString(),
                entityType = entityType,
                entityId = entityId,
                operation = op,
                payloadJson = json.toString(),
                status = "PENDING",
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private suspend fun logAudit(
        action: String,
        entityType: String,
        entityId: String,
        actorRole: String,
        summary: String,
        counterName: String
    ) {
        val log = AuditLogEntity(
            logId = "log_${UUID.randomUUID()}",
            action = action,
            entityType = entityType,
            entityId = entityId,
            actorRole = actorRole,
            summary = summary,
            deviceName = counterName,
            synced = false,
            createdAt = System.currentTimeMillis()
        )
        dao.insertAuditLog(log)
        queueSync(
            "AUDIT", log.logId, "AUDIT",
            JSONObject().apply {
                put("action", log.action)
                put("entityType", log.entityType)
                put("entityId", log.entityId)
                put("actorRole", log.actorRole)
                put("summary", log.summary)
                put("deviceName", log.deviceName)
            }
        )
    }

    // --- PRODUCTS ---
    suspend fun saveProduct(
        product: ProductEntity,
        actorRole: String,
        counterName: String,
        isNew: Boolean
    ): Result<ProductEntity> = try {
        val now = System.currentTimeMillis()
        val finalBarcode = product.barcode.ifBlank { Formatters.generateEan13(now % 1_000_000_000L) }
        val finalSku = product.sku.ifBlank {
            Formatters.generateSku(product.category, product.name, ((now % 900) + 100).toInt())
        }
        val toSave = product.copy(
            sku = finalSku,
            barcode = finalBarcode,
            stockQty = product.stockQty.coerceAtLeast(0),
            purchasePrice = product.purchasePrice.coerceAtLeast(0.0),
            sellingPrice = product.sellingPrice.coerceAtLeast(0.0),
            clearancePrice = product.clearancePrice.coerceAtLeast(0.0),
            updatedAt = now
        )
        db.withTransaction {
            val prev = dao.getProductById(toSave.productId)
            dao.upsertProduct(toSave)
            val delta = toSave.stockQty - (prev?.stockQty ?: 0)
            if (delta != 0 || isNew) {
                dao.insertStockMovement(
                    StockMovementEntity(
                        movementId = UUID.randomUUID().toString(),
                        productId = toSave.productId,
                        productName = toSave.name,
                        changeQty = delta,
                        reason = if (isNew) "RESTOCK" else "MANUAL_ADJUST",
                        referenceId = toSave.sku,
                        stockAfter = toSave.stockQty,
                        createdAt = now
                    )
                )
            }
            logAudit(
                action = if (isNew) "PRODUCT_ADD" else "PRODUCT_EDIT",
                entityType = "PRODUCT",
                entityId = toSave.productId,
                actorRole = actorRole,
                summary = "${if (isNew) "Added" else "Updated"} ${toSave.name} (${toSave.sku}) qty=${toSave.stockQty}",
                counterName = counterName
            )
            queueSync("PRODUCT", toSave.productId, "UPSERT", productToJson(toSave))
        }
        runCatching { cloud.pushProduct(toSave) }
        Result.success(toSave)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun bulkSaveProducts(rows: List<ProductEntity>, actorRole: String, counterName: String): Result<Int> = try {
        val now = System.currentTimeMillis()
        val valid = rows.filter { it.name.isNotBlank() }.mapIndexed { idx, p ->
            p.copy(
                productId = p.productId.ifBlank { "prod_${UUID.randomUUID()}" },
                sku = p.sku.ifBlank { Formatters.generateSku(p.category, p.name, idx + 1) },
                barcode = p.barcode.ifBlank { Formatters.generateEan13(now + idx) },
                stockQty = p.stockQty.coerceAtLeast(0),
                createdAt = now,
                updatedAt = now
            )
        }
        db.withTransaction {
            dao.upsertProducts(valid)
            valid.forEach { p ->
                dao.insertStockMovement(
                    StockMovementEntity(
                        movementId = UUID.randomUUID().toString(),
                        productId = p.productId,
                        productName = p.name,
                        changeQty = p.stockQty,
                        reason = "BULK_ENTRY",
                        referenceId = p.sku,
                        stockAfter = p.stockQty,
                        createdAt = now
                    )
                )
                queueSync("PRODUCT", p.productId, "UPSERT", productToJson(p))
            }
            logAudit(
                action = "BULK_STOCK_ENTRY",
                entityType = "PRODUCT",
                entityId = "bulk_${now}",
                actorRole = actorRole,
                summary = "Bulk added ${valid.size} garment rows",
                counterName = counterName
            )
        }
        Result.success(valid.size)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun softDeleteProduct(product: ProductEntity, actorRole: String, counterName: String) {
        db.withTransaction {
            dao.softDeleteProduct(product.productId)
            logAudit("PRODUCT_DELETE", "PRODUCT", product.productId, actorRole, "Moved ${product.name} to Recycle Bin", counterName)
            queueSync("PRODUCT", product.productId, "DELETE", productToJson(product.copy(deleted = true)))
        }
        runCatching { cloud.pushProduct(product.copy(deleted = true)) }
    }

    suspend fun restoreProduct(productId: String, counterName: String) {
        db.withTransaction {
            dao.restoreProduct(productId)
            logAudit("PRODUCT_RESTORE", "PRODUCT", productId, "OWNER", "Restored product from Recycle Bin", counterName)
        }
        dao.getProductById(productId)?.let { runCatching { cloud.pushProduct(it) } }
    }

    suspend fun hardDeleteProduct(productId: String, counterName: String) {
        db.withTransaction {
            dao.hardDeleteProduct(productId)
            logAudit("PRODUCT_PURGE", "PRODUCT", productId, "OWNER", "Permanently deleted product $productId", counterName)
        }
    }

    // --- ATOMIC CHECKOUT ---
    suspend fun completeCheckout(
        items: List<CartItem>,
        billType: BillType,
        flatDiscount: Double,
        percentDiscount: Double,
        promo: PromoCodeEntity?,
        loyaltyPointsToRedeem: Int,
        loyaltyPointValueInr: Double,
        loyaltyEarnPer100: Int,
        paymentMode: PaymentMode,
        cashAmount: Double,
        upiAmount: Double,
        cardAmount: Double,
        cashReceived: Double,
        customerName: String,
        customerMobile: String,
        salesman: StaffMemberEntity?,
        counterName: String,
        notes: String,
        editingBillId: String? = null,
        actorRole: String = "STAFF"
    ): Result<Pair<BillEntity, List<BillItemEntity>>> = try {
        if (items.isEmpty()) return Result.failure(IllegalArgumentException("Cart is empty."))
        val totals: BillTotals = BillingEngine.calculate(
            items = items,
            billType = billType,
            flatDiscount = flatDiscount,
            percentDiscount = percentDiscount,
            promo = promo,
            loyaltyPointsToRedeem = loyaltyPointsToRedeem,
            loyaltyPointValueInr = loyaltyPointValueInr,
            loyaltyEarnPer100 = loyaltyEarnPer100
        )

        val now = System.currentTimeMillis()
        val dayKey = Formatters.dayKey(now)
        val monthKey = Formatters.monthKey(now)
        val isQuotation = billType == BillType.QUOTATION

        val paidCash = when (paymentMode) {
            PaymentMode.CASH -> if (cashAmount > 0) cashAmount else totals.grandTotal
            PaymentMode.SPLIT -> cashAmount.coerceAtLeast(0.0)
            else -> 0.0
        }
        val paidUpi = when (paymentMode) {
            PaymentMode.UPI -> if (upiAmount > 0) upiAmount else totals.grandTotal
            PaymentMode.SPLIT -> upiAmount.coerceAtLeast(0.0)
            else -> 0.0
        }
        val paidCard = when (paymentMode) {
            PaymentMode.CARD -> if (cardAmount > 0) cardAmount else totals.grandTotal
            PaymentMode.SPLIT -> cardAmount.coerceAtLeast(0.0)
            else -> 0.0
        }
        val rawPaid = if (paymentMode == PaymentMode.UDHAAR) (cashAmount + upiAmount + cardAmount).coerceAtLeast(0.0)
        else (paidCash + paidUpi + paidCard)
        val effectivePaid = Formatters.round2(minOf(rawPaid, totals.grandTotal))
        val dueAmount = if (isQuotation) 0.0 else Formatters.round2((totals.grandTotal - effectivePaid).coerceAtLeast(0.0))
        val changeReturn = if (paymentMode == PaymentMode.CASH && cashReceived > totals.grandTotal) {
            Formatters.round2(cashReceived - totals.grandTotal)
        } else 0.0

        val savedPair = db.withTransaction {
            // If editing an existing bill, reverse previous stock, payments, and commission first
            if (editingBillId != null) {
                val oldBill = dao.getBillById(editingBillId)
                if (oldBill != null && oldBill.status != "QUOTATION" && oldBill.status != "HELD") {
                    val oldItems = dao.getBillItemsOnce(editingBillId)
                    oldItems.forEach { oldItem ->
                        val prod = dao.getProductById(oldItem.productId)
                        if (prod != null) {
                            val restoredQty = prod.stockQty + (oldItem.qty - oldItem.returnedQty)
                            dao.updateProductStock(prod.productId, restoredQty, now)
                            dao.insertStockMovement(
                                StockMovementEntity(
                                    movementId = UUID.randomUUID().toString(),
                                    productId = prod.productId,
                                    productName = prod.name,
                                    changeQty = (oldItem.qty - oldItem.returnedQty),
                                    reason = "BILL_EDIT_REVERSE",
                                    referenceId = oldBill.invoiceNumber,
                                    stockAfter = restoredQty,
                                    createdAt = now
                                )
                            )
                        }
                    }
                    dao.deleteBillItemsForBill(editingBillId)
                    dao.deleteBillPayments(editingBillId)
                    dao.deleteCommissionsForBill(editingBillId)
                }
            }

            // Validate stock strictly before deducting (NEVER negative!)
            if (!isQuotation) {
                for (ci in items) {
                    val fresh = dao.getProductById(ci.product.productId)
                        ?: throw IllegalStateException("Product ${ci.product.name} no longer exists.")
                    if (ci.qty > fresh.stockQty) {
                        throw IllegalStateException("Insufficient stock for ${fresh.name}. Available: ${fresh.stockQty}, Requested: ${ci.qty}")
                    }
                }
            }

            // Customer upsert / lookup
            val cleanName = customerName.trim().ifEmpty { "Walk-in Customer" }
            val cleanMob = customerMobile.trim()
            val customer = if (cleanMob.isNotBlank()) {
                dao.getCustomerByMobile(cleanMob)?.let {
                    it.copy(
                        name = cleanName,
                        outstandingBalance = Formatters.round2(it.outstandingBalance + dueAmount),
                        loyaltyPoints = (it.loyaltyPoints - loyaltyPointsToRedeem + totals.loyaltyPointsEarned).coerceAtLeast(0),
                        totalPurchases = Formatters.round2(it.totalPurchases + if (isQuotation) 0.0 else totals.grandTotal),
                        updatedAt = now
                    )
                } ?: CustomerEntity(
                    customerId = "cust_${UUID.randomUUID()}",
                    name = cleanName,
                    mobile = cleanMob,
                    outstandingBalance = dueAmount,
                    loyaltyPoints = totals.loyaltyPointsEarned,
                    totalPurchases = if (isQuotation) 0.0 else totals.grandTotal,
                    createdAt = now,
                    updatedAt = now
                )
            } else null

            if (customer != null && !isQuotation) {
                dao.upsertCustomer(customer)
            }

            val seq = dao.getBillCount() + 1
            val billId = editingBillId ?: "bill_${UUID.randomUUID()}"
            val invNo = editingBillId?.let { dao.getBillById(it)?.invoiceNumber }
                ?: if (isQuotation) "QTN-${dayKey.replace("-", "")}-${seq.toString().padStart(3, '0')}"
                else "BBF-${dayKey.replace("-", "")}-${seq.toString().padStart(4, '0')}"

            val bill = BillEntity(
                billId = billId,
                invoiceNumber = invNo,
                billType = billType.name,
                status = when {
                    isQuotation -> "QUOTATION"
                    editingBillId != null -> "EDITED"
                    else -> "COMPLETED"
                },
                customerId = customer?.customerId.orEmpty(),
                customerName = cleanName,
                customerMobile = cleanMob,
                salesmanId = salesman?.staffId.orEmpty(),
                salesmanName = salesman?.name.orEmpty(),
                subtotal = totals.subtotal,
                itemDiscountTotal = totals.itemDiscountTotal,
                billDiscountFlat = flatDiscount,
                billDiscountPercent = percentDiscount,
                billDiscountTotal = totals.billDiscountTotal,
                promoCode = promo?.code.orEmpty(),
                promoDiscount = totals.promoDiscount,
                loyaltyPointsRedeemed = loyaltyPointsToRedeem,
                loyaltyDiscount = totals.loyaltyDiscount,
                loyaltyPointsEarned = totals.loyaltyPointsEarned,
                taxableAmount = totals.taxableAmount,
                cgstAmount = totals.cgstAmount,
                sgstAmount = totals.sgstAmount,
                igstAmount = totals.igstAmount,
                gstTotal = totals.gstTotal,
                grandTotal = totals.grandTotal,
                purchaseCostTotal = totals.purchaseCostTotal,
                grossProfit = totals.grossProfit,
                paymentMode = paymentMode.name,
                cashAmount = paidCash,
                upiAmount = paidUpi,
                cardAmount = paidCard,
                paidAmount = effectivePaid,
                dueAmount = dueAmount,
                cashReceived = cashReceived,
                changeReturn = changeReturn,
                counterName = counterName,
                notes = notes,
                dayKey = dayKey,
                monthKey = monthKey,
                createdAt = now,
                updatedAt = now
            )

            val billItems = items.map { ci ->
                val gstAmt = if (billType == BillType.RETAIL_0 || isQuotation) 0.0
                else Formatters.round2(ci.netAfterItemDiscount * (billType.gstPercent / 100.0))
                BillItemEntity(
                    billItemId = "bi_${UUID.randomUUID()}",
                    billId = billId,
                    productId = ci.product.productId,
                    productName = ci.product.name,
                    sku = ci.product.sku,
                    size = ci.product.size,
                    color = ci.product.color,
                    hsnCode = ci.product.hsnCode,
                    qty = ci.qty,
                    returnedQty = 0,
                    unitPrice = ci.effectiveUnitPrice,
                    purchasePrice = ci.product.purchasePrice,
                    itemDiscountType = ci.discountType,
                    itemDiscountValue = ci.discountValue,
                    itemDiscountAmount = ci.itemDiscountAmount,
                    gstPercent = if (isQuotation) 0.0 else billType.gstPercent,
                    gstAmount = gstAmt,
                    lineTotal = Formatters.round2(ci.netAfterItemDiscount + gstAmt),
                    deadStockSale = ci.product.deadStock
                )
            }

            dao.upsertBill(bill)
            dao.upsertBillItems(billItems)

            if (!isQuotation) {
                // Deduct stock + log movement
                items.forEach { ci ->
                    val fresh = dao.getProductById(ci.product.productId)!!
                    val newQty = (fresh.stockQty - ci.qty).coerceAtLeast(0)
                    dao.updateProductStock(fresh.productId, newQty, now)
                    dao.insertStockMovement(
                        StockMovementEntity(
                            movementId = UUID.randomUUID().toString(),
                            productId = fresh.productId,
                            productName = fresh.name,
                            changeQty = -ci.qty,
                            reason = "SALE",
                            referenceId = invNo,
                            stockAfter = newQty,
                            createdAt = now
                        )
                    )
                }

                // Record payment rows + cash ledger
                if (paidCash > 0.0) {
                    val actualCashKept = minOf(paidCash, totals.grandTotal)
                    dao.insertPayment(PaymentEntity(UUID.randomUUID().toString(), billId, customer?.customerId.orEmpty(), "CASH", actualCashKept, "BILL", invNo, dayKey, now))
                    dao.insertCashLedgerEntry(CashLedgerEntity(UUID.randomUUID().toString(), dayKey, "CASH_SALE", actualCashKept, "Bill $invNo", createdAt = now))
                }
                if (paidUpi > 0.0) {
                    dao.insertPayment(PaymentEntity(UUID.randomUUID().toString(), billId, customer?.customerId.orEmpty(), "UPI", paidUpi, "BILL", invNo, dayKey, now))
                }
                if (paidCard > 0.0) {
                    dao.insertPayment(PaymentEntity(UUID.randomUUID().toString(), billId, customer?.customerId.orEmpty(), "CARD", paidCard, "BILL", invNo, dayKey, now))
                }

                // Udhaar entry in Khata
                if (dueAmount > 0.0 && customer != null) {
                    dao.insertKhataEntry(
                        KhataEntryEntity(
                            entryId = UUID.randomUUID().toString(),
                            customerId = customer.customerId,
                            customerName = customer.name,
                            billId = billId,
                            type = "DEBIT_UDHAAR",
                            amount = dueAmount,
                            paymentMode = "UDHAAR",
                            balanceAfter = customer.outstandingBalance,
                            note = "Invoice $invNo",
                            dayKey = dayKey,
                            createdAt = now
                        )
                    )
                }

                // Loyalty points transactions
                if (customer != null && loyaltyPointsToRedeem > 0) {
                    dao.insertLoyaltyTx(LoyaltyTransactionEntity(UUID.randomUUID().toString(), customer.customerId, billId, "REDEEM", -loyaltyPointsToRedeem, "Redeemed on $invNo", now))
                }
                if (customer != null && totals.loyaltyPointsEarned > 0) {
                    dao.insertLoyaltyTx(LoyaltyTransactionEntity(UUID.randomUUID().toString(), customer.customerId, billId, "EARN", totals.loyaltyPointsEarned, "Earned on $invNo", now))
                }

                // Salesman commission
                if (salesman != null && salesman.commissionPercent > 0.0) {
                    val commAmt = Formatters.round2(totals.taxableAmount * (salesman.commissionPercent / 100.0))
                    if (commAmt > 0.0) {
                        dao.insertCommission(
                            CommissionEntryEntity(
                                commissionId = UUID.randomUUID().toString(),
                                staffId = salesman.staffId,
                                staffName = salesman.name,
                                billId = billId,
                                invoiceNumber = invNo,
                                saleAmount = totals.taxableAmount,
                                commissionPercent = salesman.commissionPercent,
                                commissionAmount = commAmt,
                                monthKey = monthKey,
                                dayKey = dayKey,
                                createdAt = now
                            )
                        )
                    }
                }
            }

            if (editingBillId != null) {
                logAudit("BILL_EDIT", "BILL", billId, actorRole, "Edited bill $invNo total=${Formatters.inr(totals.grandTotal)}", counterName)
            }
            queueSync("BILL", billId, "UPSERT", billToJson(bill))
            bill to billItems
        }

        runCatching { cloud.pushBill(savedPair.first) }
        Result.success(savedPair)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun holdBill(
        items: List<CartItem>,
        customerName: String,
        customerMobile: String,
        counterName: String
    ): Result<BillEntity> = try {
        val now = System.currentTimeMillis()
        val totals = BillingEngine.calculate(items, BillType.RETAIL_0)
        val billId = "hold_${UUID.randomUUID()}"
        val inv = "HOLD-${(now % 10000).toString().padStart(4, '0')}"
        val bill = BillEntity(
            billId = billId,
            invoiceNumber = inv,
            billType = BillType.RETAIL_0.name,
            status = "HELD",
            customerName = customerName.ifBlank { "Held Customer" },
            customerMobile = customerMobile,
            subtotal = totals.subtotal,
            grandTotal = totals.grandTotal,
            counterName = counterName,
            dayKey = Formatters.dayKey(now),
            monthKey = Formatters.monthKey(now),
            createdAt = now,
            updatedAt = now
        )
        val billItems = items.map { ci ->
            BillItemEntity(
                billItemId = UUID.randomUUID().toString(),
                billId = billId,
                productId = ci.product.productId,
                productName = ci.product.name,
                sku = ci.product.sku,
                size = ci.product.size,
                color = ci.product.color,
                hsnCode = ci.product.hsnCode,
                qty = ci.qty,
                unitPrice = ci.effectiveUnitPrice,
                purchasePrice = ci.product.purchasePrice,
                itemDiscountType = ci.discountType,
                itemDiscountValue = ci.discountValue,
                itemDiscountAmount = ci.itemDiscountAmount,
                lineTotal = ci.netAfterItemDiscount
            )
        }
        db.withTransaction {
            dao.upsertBill(bill)
            dao.upsertBillItems(billItems)
        }
        Result.success(bill)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun restoreHeldBill(billId: String): List<CartItem> {
        val items = dao.getBillItemsOnce(billId)
        val restored = items.mapNotNull { bi ->
            val p = dao.getProductById(bi.productId) ?: return@mapNotNull null
            CartItem(product = p, qty = bi.qty.coerceAtMost(p.stockQty.coerceAtLeast(1)), discountType = bi.itemDiscountType, discountValue = bi.itemDiscountValue)
        }
        dao.hardDeleteBill(billId)
        return restored
    }

    suspend fun changeBillPaymentMode(
        bill: BillEntity,
        newMode: PaymentMode,
        actorRole: String,
        counterName: String
    ): Result<Unit> = try {
        val updated = bill.copy(
            paymentMode = newMode.name,
            cashAmount = if (newMode == PaymentMode.CASH) bill.grandTotal else 0.0,
            upiAmount = if (newMode == PaymentMode.UPI) bill.grandTotal else 0.0,
            cardAmount = if (newMode == PaymentMode.CARD) bill.grandTotal else 0.0,
            paidAmount = if (newMode == PaymentMode.UDHAAR) 0.0 else bill.grandTotal,
            dueAmount = if (newMode == PaymentMode.UDHAAR) bill.grandTotal else 0.0,
            updatedAt = System.currentTimeMillis()
        )
        db.withTransaction {
            dao.upsertBill(updated)
            logAudit(
                "PAYMENT_MODE_CHANGE",
                "BILL",
                bill.billId,
                actorRole,
                "Changed ${bill.invoiceNumber} from ${bill.paymentMode} to ${newMode.name}",
                counterName
            )
            queueSync("BILL", bill.billId, "UPSERT", billToJson(updated))
        }
        runCatching { cloud.pushBill(updated) }
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun processPartialReturn(
        bill: BillEntity,
        billItem: BillItemEntity,
        returnQty: Int,
        refundAmount: Double,
        refundMode: String, // CASH | UPI | CARD | CREDIT_NOTE
        reason: String,
        actorRole: String,
        counterName: String
    ): Result<Unit> = try {
        val maxReturnable = billItem.qty - billItem.returnedQty
        if (returnQty <= 0 || returnQty > maxReturnable) {
            return Result.failure(IllegalArgumentException("Return qty must be between 1 and $maxReturnable."))
        }
        val now = System.currentTimeMillis()
        val dayKey = Formatters.dayKey(now)
        db.withTransaction {
            val prod = dao.getProductById(billItem.productId)
            if (prod != null) {
                val newStock = prod.stockQty + returnQty
                dao.updateProductStock(prod.productId, newStock, now)
                dao.insertStockMovement(
                    StockMovementEntity(
                        movementId = UUID.randomUUID().toString(),
                        productId = prod.productId,
                        productName = prod.name,
                        changeQty = returnQty,
                        reason = "RETURN",
                        referenceId = bill.invoiceNumber,
                        stockAfter = newStock,
                        createdAt = now
                    )
                )
            }
            dao.updateBillItemReturnedQty(billItem.billItemId, billItem.returnedQty + returnQty)
            dao.insertReturn(
                ReturnRecordEntity(
                    returnId = UUID.randomUUID().toString(),
                    billId = bill.billId,
                    invoiceNumber = bill.invoiceNumber,
                    productId = billItem.productId,
                    productName = billItem.productName,
                    qty = returnQty,
                    refundAmount = refundAmount,
                    refundMode = refundMode,
                    reason = reason,
                    dayKey = dayKey,
                    createdAt = now
                )
            )
            if (refundMode == "CASH") {
                dao.insertCashLedgerEntry(
                    CashLedgerEntity(
                        entryId = UUID.randomUUID().toString(),
                        dayKey = dayKey,
                        type = "CASH_REFUND",
                        amount = -refundAmount,
                        note = "Refund ${bill.invoiceNumber}: ${billItem.productName}",
                        createdAt = now
                    )
                )
            } else if (refundMode == "CREDIT_NOTE") {
                dao.upsertCreditNote(
                    CreditNoteEntity(
                        noteId = UUID.randomUUID().toString(),
                        noteNumber = "CN-${dayKey.replace("-", "")}-${(now % 999).toString().padStart(3, '0')}",
                        billId = bill.billId,
                        customerId = bill.customerId,
                        customerName = bill.customerName,
                        amount = refundAmount,
                        status = "ACTIVE",
                        createdAt = now
                    )
                )
            }
            val updatedItems = dao.getBillItemsOnce(bill.billId)
            val allReturned = updatedItems.all { it.returnedQty >= it.qty }
            val updatedBill = bill.copy(
                status = if (allReturned) "RETURNED" else "PARTIAL_RETURN",
                updatedAt = now
            )
            dao.upsertBill(updatedBill)
            logAudit(
                "BILL_RETURN",
                "BILL",
                bill.billId,
                actorRole,
                "Returned ${returnQty}x ${billItem.productName} (${Formatters.inr(refundAmount)} via $refundMode) on ${bill.invoiceNumber}",
                counterName
            )
        }
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun softDeleteBill(bill: BillEntity, actorRole: String, counterName: String) {
        db.withTransaction {
            dao.softDeleteBill(bill.billId)
            logAudit("BILL_DELETE", "BILL", bill.billId, actorRole, "Moved bill ${bill.invoiceNumber} to Recycle Bin", counterName)
            queueSync("BILL", bill.billId, "DELETE", billToJson(bill.copy(deleted = true)))
        }
        runCatching { cloud.pushBill(bill.copy(deleted = true)) }
    }

    suspend fun restoreBill(billId: String, counterName: String) {
        db.withTransaction {
            dao.restoreBill(billId)
            logAudit("BILL_RESTORE", "BILL", billId, "OWNER", "Restored bill from Recycle Bin", counterName)
        }
    }

    suspend fun hardDeleteBill(billId: String, counterName: String) {
        db.withTransaction {
            dao.hardDeleteBill(billId)
            logAudit("BILL_PURGE", "BILL", billId, "OWNER", "Permanently deleted bill $billId", counterName)
        }
    }

    // --- KHATA & CUSTOMERS ---
    suspend fun recordKhataPayment(
        customer: CustomerEntity,
        amount: Double,
        mode: String, // CASH | UPI | CARD
        note: String,
        counterName: String
    ): Result<Unit> = try {
        if (amount <= 0.0) return Result.failure(IllegalArgumentException("Amount must be > 0"))
        val now = System.currentTimeMillis()
        val dayKey = Formatters.dayKey(now)
        db.withTransaction {
            val newBal = Formatters.round2((customer.outstandingBalance - amount).coerceAtLeast(0.0))
            dao.upsertCustomer(customer.copy(outstandingBalance = newBal, updatedAt = now))
            dao.insertKhataEntry(
                KhataEntryEntity(
                    entryId = UUID.randomUUID().toString(),
                    customerId = customer.customerId,
                    customerName = customer.name,
                    type = "CREDIT_PAYMENT",
                    amount = amount,
                    paymentMode = mode,
                    balanceAfter = newBal,
                    note = note.ifBlank { "Udhaar collected ($mode)" },
                    dayKey = dayKey,
                    createdAt = now
                )
            )
            dao.insertPayment(
                PaymentEntity(UUID.randomUUID().toString(), "", customer.customerId, mode, amount, "KHATA_COLLECTION", note, dayKey, now)
            )
            if (mode == "CASH") {
                dao.insertCashLedgerEntry(
                    CashLedgerEntity(UUID.randomUUID().toString(), dayKey, "CASH_KHATA", amount, "Khata: ${customer.name}", createdAt = now)
                )
            }
            logAudit("KHATA_COLLECT", "CUSTOMER", customer.customerId, "OWNER", "Collected ${Formatters.inr(amount)} via $mode from ${customer.name}", counterName)
        }
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun adjustCustomerPoints(customer: CustomerEntity, newPoints: Int, note: String) {
        val delta = newPoints.coerceAtLeast(0) - customer.loyaltyPoints
        db.withTransaction {
            dao.upsertCustomer(customer.copy(loyaltyPoints = newPoints.coerceAtLeast(0), updatedAt = System.currentTimeMillis()))
            dao.insertLoyaltyTx(LoyaltyTransactionEntity(UUID.randomUUID().toString(), customer.customerId, "", "ADJUST", delta, note.ifBlank { "Owner adjustment" }))
        }
    }

    suspend fun saveCustomer(customer: CustomerEntity) {
        dao.upsertCustomer(customer.copy(updatedAt = System.currentTimeMillis()))
    }

    // --- EXPENSES ---
    suspend fun saveExpense(expense: ExpenseEntity, actorRole: String, counterName: String, isNew: Boolean): Result<Unit> = try {
        val now = System.currentTimeMillis()
        val exp = expense.copy(
            dayKey = expense.dayKey.ifBlank { Formatters.dayKey(now) },
            monthKey = expense.monthKey.ifBlank { Formatters.monthKey(now) },
            updatedAt = now
        )
        db.withTransaction {
            dao.upsertExpense(exp)
            if (isNew && exp.paymentMode == "CASH") {
                dao.insertCashLedgerEntry(
                    CashLedgerEntity(UUID.randomUUID().toString(), exp.dayKey, "CASH_EXPENSE", -exp.amount, "Exp: ${exp.title}", createdAt = now)
                )
            }
            logAudit(if (isNew) "EXPENSE_ADD" else "EXPENSE_EDIT", "EXPENSE", exp.expenseId, actorRole, "${exp.title}: ${Formatters.inr(exp.amount)} (${exp.paymentMode})", counterName)
            queueSync("EXPENSE", exp.expenseId, "UPSERT", JSONObject().apply {
                put("title", exp.title); put("amount", exp.amount); put("mode", exp.paymentMode); put("dayKey", exp.dayKey)
            })
        }
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun softDeleteExpense(exp: ExpenseEntity, actorRole: String, counterName: String) {
        db.withTransaction {
            dao.softDeleteExpense(exp.expenseId)
            logAudit("EXPENSE_DELETE", "EXPENSE", exp.expenseId, actorRole, "Moved expense ${exp.title} to Recycle Bin", counterName)
        }
    }

    suspend fun restoreExpense(id: String) = dao.restoreExpense(id)
    suspend fun hardDeleteExpense(id: String) = dao.hardDeleteExpense(id)

    // --- STAFF, SALARY & ATTENDANCE ---
    suspend fun saveStaff(staff: StaffMemberEntity) {
        dao.upsertStaff(staff.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteStaff(staff: StaffMemberEntity, counterName: String) {
        db.withTransaction {
            dao.softDeleteStaff(staff.staffId)
            logAudit("STAFF_DELETE", "STAFF", staff.staffId, "OWNER", "Removed salesman ${staff.name}", counterName)
        }
    }

    suspend fun recordSalaryPayment(
        staff: StaffMemberEntity,
        type: String, // SALARY | ADVANCE | COMMISSION
        amount: Double,
        paymentMode: String, // CASH | UPI | BANK
        monthKey: String,
        note: String,
        counterName: String
    ): Result<Unit> = try {
        if (amount <= 0.0) return Result.failure(IllegalArgumentException("Amount must be > 0"))
        val now = System.currentTimeMillis()
        val dayKey = Formatters.dayKey(now)
        db.withTransaction {
            val sp = SalaryPaymentEntity(
                salaryId = UUID.randomUUID().toString(),
                staffId = staff.staffId,
                staffName = staff.name,
                type = type,
                amount = amount,
                paymentMode = paymentMode,
                monthKey = monthKey,
                dayKey = dayKey,
                note = note,
                createdAt = now
            )
            dao.insertSalaryPayment(sp)
            // Rule: Salary is ONLY deducted from cash ledger when actual payment is recorded!
            if (paymentMode == "CASH") {
                dao.insertCashLedgerEntry(
                    CashLedgerEntity(UUID.randomUUID().toString(), dayKey, "CASH_SALARY", -amount, "$type: ${staff.name}", createdAt = now)
                )
            }
            logAudit("SALARY_PAY", "STAFF", staff.staffId, "OWNER", "Paid $type ${Formatters.inr(amount)} via $paymentMode to ${staff.name}", counterName)
        }
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun recordAttendance(record: AttendanceEntity) {
        dao.upsertAttendance(record)
        queueSync("ATTENDANCE", record.attendanceId, "UPSERT", JSONObject().apply {
            put("staffId", record.staffId); put("staffName", record.staffName); put("dayKey", record.dayKey); put("status", record.status)
        })
    }

    // --- PROMOS ---
    suspend fun savePromo(promo: PromoCodeEntity) {
        dao.upsertPromoCode(promo.copy(code = promo.code.trim().uppercase()))
    }

    suspend fun deletePromo(promoId: String) = dao.deletePromoCode(promoId)

    // --- CASH DRAWER & Z-REPORT ---
    suspend fun saveZReport(
        openingCash: Double,
        expectedCash: Double,
        physicalCash: Double,
        denominationJson: String,
        note: String
    ) {
        val now = System.currentTimeMillis()
        val dayKey = Formatters.dayKey(now)
        dao.insertCashLedgerEntry(
            CashLedgerEntity(
                entryId = "z_${dayKey}_${now}",
                dayKey = dayKey,
                type = "Z_REPORT",
                amount = physicalCash,
                note = note.ifBlank { "Day-End Z-Report" },
                physicalCash = physicalCash,
                expectedCash = expectedCash,
                variance = Formatters.round2(physicalCash - expectedCash),
                denominationJson = denominationJson,
                createdAt = now
            )
        )
        prefs.updateOpeningCash(openingCash)
    }

    // --- STORE & SECURITY ---
    suspend fun saveStore(store: StoreEntity) {
        dao.upsertStore(store.copy(updatedAt = System.currentTimeMillis()))
        runCatching { cloud.updateStoreProfile(store.storeName, store.syncCode) }
    }

    suspend fun recordOwnerUnlockAudit(counterName: String) {
        logAudit("OWNER_UNLOCK", "SECURITY", "owner_pin", "OWNER", "Owner Dashboard unlocked via PIN", counterName)
    }

    suspend fun revokeOtherDevices() {
        dao.revokeOtherDevices(deviceId)
        runCatching { cloud.revokeOtherDevices(deviceId) }
    }

    // --- CLOUD SYNC ENGINE ---
    suspend fun syncPendingQueue(counterName: String): Result<Int> = try {
        val pending = dao.getPendingSyncItems()
        var syncedCount = 0
        for (item in pending) {
            val result = when (item.entityType) {
                "AUDIT" -> {
                    val obj = runCatching { JSONObject(item.payloadJson) }.getOrDefault(JSONObject())
                    val log = AuditLogEntity(
                        logId = item.entityId,
                        action = obj.optString("action", "EVENT"),
                        entityType = obj.optString("entityType", "SYSTEM"),
                        entityId = obj.optString("entityId", item.entityId),
                        actorRole = obj.optString("actorRole", "OWNER"),
                        summary = obj.optString("summary", "Audit event"),
                        deviceName = obj.optString("deviceName", counterName),
                        createdAt = item.createdAt
                    )
                    cloud.pushAuditLog(log).also { if (it.isSuccess) dao.markAuditLogSynced(item.entityId) }
                }
                "PRODUCT" -> {
                    val p = dao.getProductById(item.entityId)
                    if (p != null) cloud.pushProduct(p) else cloud.pushSyncQueueItem(item, counterName)
                }
                "BILL" -> {
                    val b = dao.getBillById(item.entityId)
                    if (b != null) cloud.pushBill(b) else cloud.pushSyncQueueItem(item, counterName)
                }
                else -> cloud.pushSyncQueueItem(item, counterName)
            }
            if (result.isSuccess) {
                dao.updateSyncItem(item.copy(status = "SYNCED", updatedAt = System.currentTimeMillis()))
                syncedCount++
            } else {
                dao.updateSyncItem(
                    item.copy(
                        status = "FAILED",
                        retryCount = item.retryCount + 1,
                        lastError = result.exceptionOrNull()?.message.orEmpty().take(180),
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
        dao.pruneSyncedQueue(System.currentTimeMillis() - 7 * 24 * 60 * 60 * 1000L)
        Result.success(syncedCount)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    // --- BACKUP & RESTORE (JSON) ---
    suspend fun exportBackupJson(): String {
        val root = JSONObject()
        root.put("app", "BBF POS & Garment ERP")
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())

        val prods = JSONArray()
        dao.getAllProductsIncludingDeletedOnce().forEach { prods.put(productToJson(it)) }
        root.put("products", prods)

        val bills = JSONArray()
        dao.getAllBillsOnce().forEach { bills.put(billToJson(it)) }
        root.put("bills", bills)

        val customers = JSONArray()
        dao.getAllCustomersOnce().forEach { c ->
            customers.put(JSONObject().apply {
                put("customerId", c.customerId); put("name", c.name); put("mobile", c.mobile)
                put("outstandingBalance", c.outstandingBalance); put("loyaltyPoints", c.loyaltyPoints)
                put("totalPurchases", c.totalPurchases)
            })
        }
        root.put("customers", customers)

        val expenses = JSONArray()
        dao.getAllExpensesOnce().forEach { e ->
            expenses.put(JSONObject().apply {
                put("expenseId", e.expenseId); put("title", e.title); put("amount", e.amount)
                put("paymentMode", e.paymentMode); put("dayKey", e.dayKey); put("monthKey", e.monthKey); put("deleted", e.deleted)
            })
        }
        root.put("expenses", expenses)

        val staffArr = JSONArray()
        dao.getAllStaffOnce().forEach { s ->
            staffArr.put(JSONObject().apply {
                put("staffId", s.staffId); put("name", s.name); put("mobile", s.mobile)
                put("salaryType", s.salaryType); put("fixedMonthlySalary", s.fixedMonthlySalary)
                put("dailyWage", s.dailyWage); put("commissionPercent", s.commissionPercent)
                put("joiningMonth", s.joiningMonth); put("carryForward", s.carryForward); put("deleted", s.deleted)
            })
        }
        root.put("staff", staffArr)
        return root.toString(2)
    }

    suspend fun importBackupJson(jsonString: String): Result<String> = try {
        val root = JSONObject(jsonString)
        var restored = 0
        db.withTransaction {
            root.optJSONArray("products")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    dao.upsertProduct(
                        ProductEntity(
                            productId = o.optString("productId", UUID.randomUUID().toString()),
                            name = o.optString("name", "Garment"),
                            sku = o.optString("sku", "BBF-${i + 1}"),
                            barcode = o.optString("barcode", ""),
                            category = o.optString("category", "Shirts"),
                            size = o.optString("size", "M"),
                            color = o.optString("color", "Black"),
                            hsnCode = o.optString("hsnCode", "6205"),
                            gstPercent = o.optDouble("gstPercent", 5.0),
                            purchasePrice = o.optDouble("purchasePrice", 0.0),
                            sellingPrice = o.optDouble("sellingPrice", 0.0),
                            stockQty = o.optInt("stockQty", 0).coerceAtLeast(0),
                            deadStock = o.optBoolean("deadStock", false),
                            clearancePrice = o.optDouble("clearancePrice", 0.0),
                            deleted = o.optBoolean("deleted", false)
                        )
                    )
                    restored++
                }
            }
            root.optJSONArray("customers")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    dao.upsertCustomer(
                        CustomerEntity(
                            customerId = o.optString("customerId", UUID.randomUUID().toString()),
                            name = o.optString("name", "Customer"),
                            mobile = o.optString("mobile", ""),
                            outstandingBalance = o.optDouble("outstandingBalance", 0.0),
                            loyaltyPoints = o.optInt("loyaltyPoints", 0),
                            totalPurchases = o.optDouble("totalPurchases", 0.0)
                        )
                    )
                    restored++
                }
            }
            root.optJSONArray("staff")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    dao.upsertStaff(
                        StaffMemberEntity(
                            staffId = o.optString("staffId", UUID.randomUUID().toString()),
                            name = o.optString("name", "Staff"),
                            mobile = o.optString("mobile", ""),
                            salaryType = o.optString("salaryType", "MONTHLY"),
                            fixedMonthlySalary = o.optDouble("fixedMonthlySalary", 0.0),
                            dailyWage = o.optDouble("dailyWage", 0.0),
                            commissionPercent = o.optDouble("commissionPercent", 0.0),
                            joiningMonth = o.optString("joiningMonth", ""),
                            carryForward = o.optDouble("carryForward", 0.0),
                            deleted = o.optBoolean("deleted", false)
                        )
                    )
                    restored++
                }
            }
            root.optJSONArray("expenses")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    dao.upsertExpense(
                        ExpenseEntity(
                            expenseId = o.optString("expenseId", UUID.randomUUID().toString()),
                            title = o.optString("title", "Expense"),
                            amount = o.optDouble("amount", 0.0),
                            paymentMode = o.optString("paymentMode", "CASH"),
                            dayKey = o.optString("dayKey", Formatters.dayKey()),
                            monthKey = o.optString("monthKey", Formatters.monthKey()),
                            deleted = o.optBoolean("deleted", false)
                        )
                    )
                    restored++
                }
            }
        }
        Result.success("Restored $restored records from backup.")
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun exportInventoryCsv(): String {
        val sb = StringBuilder()
        sb.appendLine("SKU,Barcode,Name,Category,Size,Color,HSN,GST%,PurchasePrice,SellingPrice,StockQty,DeadStock,ClearancePrice")
        dao.getAllActiveProductsOnce().forEach { p ->
            sb.appendLine(
                "\"${p.sku}\",\"${p.barcode}\",\"${p.name.replace("\"", "\"\"")}\",\"${p.category}\",\"${p.size}\",\"${p.color}\",\"${p.hsnCode}\",${p.gstPercent},${p.purchasePrice},${p.sellingPrice},${p.stockQty},${p.deadStock},${p.clearancePrice}"
            )
        }
        return sb.toString()
    }

    suspend fun importInventoryCsv(csv: String, counterName: String): Result<Int> = try {
        val lines = csv.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.size <= 1) return Result.failure(IllegalArgumentException("CSV has no data rows."))
        val parsed = lines.drop(1).mapNotNull { line ->
            val cols = line.split(",").map { it.trim().trim('"') }
            if (cols.size < 11) return@mapNotNull null
            ProductEntity(
                productId = "prod_${UUID.randomUUID()}",
                sku = cols[0],
                barcode = cols[1],
                name = cols[2],
                category = cols[3],
                size = cols[4],
                color = cols[5],
                hsnCode = cols[6],
                gstPercent = cols[7].toDoubleOrNull() ?: 5.0,
                purchasePrice = cols[8].toDoubleOrNull() ?: 0.0,
                sellingPrice = cols[9].toDoubleOrNull() ?: 0.0,
                stockQty = cols[10].toIntOrNull()?.coerceAtLeast(0) ?: 0,
                deadStock = cols.getOrNull(11)?.toBooleanStrictOrNull() ?: false,
                clearancePrice = cols.getOrNull(12)?.toDoubleOrNull() ?: 0.0
            )
        }
        bulkSaveProducts(parsed, "OWNER", counterName)
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun productToJson(p: ProductEntity) = JSONObject().apply {
        put("productId", p.productId); put("name", p.name); put("sku", p.sku); put("barcode", p.barcode)
        put("category", p.category); put("size", p.size); put("color", p.color); put("hsnCode", p.hsnCode)
        put("gstPercent", p.gstPercent); put("purchasePrice", p.purchasePrice); put("sellingPrice", p.sellingPrice)
        put("stockQty", p.stockQty); put("deadStock", p.deadStock); put("clearancePrice", p.clearancePrice)
        put("deleted", p.deleted)
    }

    private fun billToJson(b: BillEntity) = JSONObject().apply {
        put("billId", b.billId); put("invoiceNumber", b.invoiceNumber); put("billType", b.billType)
        put("status", b.status); put("customerName", b.customerName); put("customerMobile", b.customerMobile)
        put("salesmanName", b.salesmanName); put("grandTotal", b.grandTotal); put("paidAmount", b.paidAmount)
        put("dueAmount", b.dueAmount); put("gstTotal", b.gstTotal); put("paymentMode", b.paymentMode)
        put("dayKey", b.dayKey); put("monthKey", b.monthKey); put("deleted", b.deleted)
    }
}
