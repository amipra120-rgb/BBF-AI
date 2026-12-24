package com.example.data.remote

import android.content.Context
import android.os.Build
import androidx.annotation.Keep
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.local.AuditLogEntity
import com.example.data.local.BillEntity
import com.example.data.local.ConnectedDeviceEntity
import com.example.data.local.ProductEntity
import com.example.data.local.SyncQueueEntity
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class CloudDevice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val counterName: String = "",
    val platform: String = "Android",
    val revoked: Boolean = false,
    val lastSeenAt: Timestamp? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudAuditLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val action: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val actorRole: String = "OWNER",
    val summary: String = "",
    val deviceName: String = "",
    val createdAt: Timestamp? = null
)

class CloudSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = FirebaseAuth.getInstance()
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifEmpty { UUID.randomUUID().toString() }

    suspend fun ensureOwnerProfile(storeName: String, syncCode: String): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val email = auth.currentUser?.email.orEmpty().take(160)
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "storeName" to storeName.trim().ifEmpty { "BBF – Big Boy's Fashion" }.take(100),
                    "email" to email,
                    "syncCode" to syncCode.trim().ifEmpty { "BBF-${uid.take(6).uppercase()}" }.take(32),
                    "role" to "OWNER",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStoreProfile(storeName: String, syncCode: String): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            docRef.update(
                mapOf(
                    "storeName" to storeName.trim().ifEmpty { "BBF – Big Boy's Fashion" }.take(100),
                    "syncCode" to syncCode.trim().ifEmpty { "BBF-${uid.take(6).uppercase()}" }.take(32),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun registerDevice(device: ConnectedDeviceEntity): Result<Unit> {
        var path = "users/unauthenticated/devices"
        return try {
            val uid = requireUserId()
            val docId = sanitizeId(device.deviceId)
            val docRef = db.collection("users").document(uid).collection("devices").document(docId)
            path = docRef.path
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "deviceName" to device.deviceName.take(80).ifEmpty { Build.MODEL },
                        "counterName" to device.counterName.take(80).ifEmpty { "Main Counter" },
                        "revoked" to device.revoked,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "deviceName" to device.deviceName.take(80).ifEmpty { Build.MODEL },
                        "counterName" to device.counterName.take(80).ifEmpty { "Main Counter" },
                        "platform" to device.platform.take(40).ifEmpty { "Android" },
                        "revoked" to device.revoked,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeDevices(userId: String): Flow<List<CloudDevice>> = flow {
        val path = "users/$userId/devices"
        emitAll(
            db.collection("users").document(userId).collection("devices")
                .snapshots()
                .map { snap -> snap.toObjects(CloudDevice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAuditLogs(userId: String): Flow<List<CloudAuditLog>> = flow {
        val path = "users/$userId/auditLogs"
        emitAll(
            db.collection("users").document(userId).collection("auditLogs")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CloudAuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun pushAuditLog(log: AuditLogEntity): Result<Unit> {
        var path = "users/unauthenticated/auditLogs"
        return try {
            val uid = requireUserId()
            val docId = sanitizeId(log.logId)
            val docRef = db.collection("users").document(uid).collection("auditLogs").document(docId)
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "action" to log.action.take(80).ifEmpty { "EVENT" },
                "entityType" to log.entityType.take(60).ifEmpty { "SYSTEM" },
                "entityId" to sanitizeId(log.entityId),
                "actorRole" to if (log.actorRole == "STAFF") "STAFF" else "OWNER",
                "summary" to log.summary.take(500).ifEmpty { log.action },
                "deviceName" to log.deviceName.take(80).ifEmpty { Build.MODEL },
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun pushProduct(product: ProductEntity): Result<Unit> {
        var path = "users/unauthenticated/products"
        return try {
            val uid = requireUserId()
            val docId = sanitizeId(product.productId)
            val docRef = db.collection("users").document(uid).collection("products").document(docId)
            path = docRef.path
            val existing = docRef.get().await()
            val mutable = mapOf(
                "userId" to uid,
                "name" to product.name.trim().ifEmpty { "Garment" }.take(120),
                "sku" to product.sku.trim().ifEmpty { "BBF" }.take(64),
                "barcode" to product.barcode.take(64),
                "category" to product.category.take(60),
                "size" to product.size.take(32),
                "color" to product.color.take(40),
                "hsnCode" to product.hsnCode.take(24),
                "gstPercent" to product.gstPercent.coerceIn(0.0, 28.0),
                "purchasePrice" to product.purchasePrice.coerceAtLeast(0.0),
                "sellingPrice" to product.sellingPrice.coerceAtLeast(0.0),
                "stockQty" to product.stockQty.coerceAtLeast(0),
                "deadStock" to product.deadStock,
                "clearancePrice" to product.clearancePrice.coerceAtLeast(0.0),
                "deleted" to product.deleted,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existing.exists()) {
                docRef.update(mutable - "userId").await()
            } else {
                docRef.set(mutable + ("createdAt" to FieldValue.serverTimestamp())).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun pushBill(bill: BillEntity): Result<Unit> {
        var path = "users/unauthenticated/bills"
        return try {
            val uid = requireUserId()
            val docId = sanitizeId(bill.billId)
            val docRef = db.collection("users").document(uid).collection("bills").document(docId)
            path = docRef.path
            val existing = docRef.get().await()
            val mutable = mapOf(
                "userId" to uid,
                "invoiceNumber" to bill.invoiceNumber.take(64).ifEmpty { docId },
                "billType" to bill.billType.take(40),
                "paymentMode" to bill.paymentMode.take(40),
                "customerName" to bill.customerName.take(120),
                "customerMobile" to bill.customerMobile.take(20),
                "salesmanName" to bill.salesmanName.take(80),
                "grandTotal" to bill.grandTotal.coerceAtLeast(0.0),
                "paidAmount" to bill.paidAmount.coerceAtLeast(0.0),
                "dueAmount" to bill.dueAmount.coerceAtLeast(0.0),
                "gstTotal" to bill.gstTotal.coerceAtLeast(0.0),
                "status" to bill.status.take(32),
                "deleted" to bill.deleted,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existing.exists()) {
                docRef.update(mutable - "userId").await()
            } else {
                docRef.set(mutable + ("createdAt" to FieldValue.serverTimestamp())).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun pushSyncQueueItem(item: SyncQueueEntity, deviceName: String): Result<Unit> {
        var path = "users/unauthenticated/syncRecords"
        return try {
            val uid = requireUserId()
            val docId = sanitizeId("${item.entityType}_${item.entityId}")
            val docRef = db.collection("users").document(uid).collection("syncRecords").document(docId)
            path = docRef.path
            val existing = docRef.get().await()
            val nextVersion = if (existing.exists()) {
                ((existing.getLong("version") ?: 1L) + 1L)
            } else 1L
            val mutable = mapOf(
                "userId" to uid,
                "entityType" to item.entityType.take(60),
                "entityId" to sanitizeId(item.entityId),
                "version" to nextVersion,
                "deleted" to (item.operation == "DELETE"),
                "deviceName" to deviceName.take(80).ifEmpty { Build.MODEL },
                "payload" to item.payloadJson.take(49000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existing.exists()) {
                docRef.update(mutable - "userId").await()
            } else {
                docRef.set(mutable + ("createdAt" to FieldValue.serverTimestamp())).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun pushSetting(key: String, value: String): Result<Unit> {
        var path = "users/unauthenticated/settings"
        return try {
            val uid = requireUserId()
            val docId = sanitizeId(key)
            val docRef = db.collection("users").document(uid).collection("settings").document(docId)
            path = docRef.path
            val existing = docRef.get().await()
            val mutable = mapOf(
                "userId" to uid,
                "settingKey" to key.take(80),
                "settingValue" to value.take(2000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existing.exists()) {
                docRef.update(mutable - "userId").await()
            } else {
                docRef.set(mutable + ("createdAt" to FieldValue.serverTimestamp()), SetOptions.merge()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeOtherDevices(currentDeviceId: String): Result<Unit> {
        var path = "users/unauthenticated/devices"
        return try {
            val uid = requireUserId()
            val safeCurrent = sanitizeId(currentDeviceId)
            path = "users/$uid/devices"
            val snap = db.collection("users").document(uid).collection("devices").get().await()
            val batch = db.batch()
            for (doc in snap.documents) {
                if (doc.id != safeCurrent) {
                    batch.update(
                        doc.reference,
                        mapOf(
                            "revoked" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
