package com.example.data.remote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.example.data.local.ProductEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.File
import kotlin.math.max

data class AiGarmentMatch(
    val product: ProductEntity,
    val confidencePercent: Int,
    val reason: String
)

data class AiPhotoSearchResult(
    val detectedAttributes: String,
    val matches: List<AiGarmentMatch>
)

private const val TAG = "AiGarmentSearch"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

class AiGarmentSearchService {
    private val matchSchema = Schema.obj(
        properties = mapOf(
            "detectedAttributes" to Schema.string(description = "Brief description of garment type, color, pattern, fabric, and fit visible in photo"),
            "matches" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "productId" to Schema.string(description = "Exact productId from catalog list"),
                        "confidencePercent" to Schema.integer(description = "Visual/attribute similarity score 0-100"),
                        "reason" to Schema.string(description = "Short reason for match")
                    )
                ),
                description = "Top matching products from inventory sorted best first"
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = matchSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun barcodeConfig(level: ThinkingLevel) = generationConfig {
        thinkingConfig = thinkingConfig { thinkingLevel = level }
        maxOutputTokens = 512
    }

    private val primaryBarcodeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = barcodeConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackBarcodeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = barcodeConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransient(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransient(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun downscaleBitmap(source: Bitmap, maxDim: Int = 768): Bitmap {
        val w = source.width
        val h = source.height
        val largest = max(w, h)
        if (largest <= maxDim) return source
        val scale = maxDim.toFloat() / largest.toFloat()
        return Bitmap.createScaledBitmap(
            source,
            (w * scale).toInt().coerceAtLeast(1),
            (h * scale).toInt().coerceAtLeast(1),
            true
        )
    }

    suspend fun searchByPhoto(
        queryBitmap: Bitmap,
        catalog: List<ProductEntity>
    ): Result<AiPhotoSearchResult> {
        if (catalog.isEmpty()) {
            return Result.failure(IllegalStateException("Inventory is empty. Add garments first."))
        }
        return try {
            val safeQuery = downscaleBitmap(queryBitmap, 768)
            val candidateList = catalog.take(60)
            val catalogSummary = candidateList.joinToString("\n") { p ->
                "ID=${p.productId} | Name=${p.name} | Cat=${p.category} | Color=${p.color} | Size=${p.size} | SKU=${p.sku} | Stock=${p.stockQty} | Price=₹${p.sellingPrice}"
            }

            // Include up to 4 real stored product photo thumbnails for direct visual comparison
            val refPhotos = candidateList
                .filter { it.photoPath.isNotBlank() && File(it.photoPath).exists() }
                .take(4)
                .mapNotNull { prod ->
                    val bmp = BitmapFactory.decodeFile(prod.photoPath)?.let { downscaleBitmap(it, 320) }
                    if (bmp != null) prod to bmp else null
                }

            val prompt = content {
                text(
                    "You are a garment visual matching assistant for BBF – Big Boy's Fashion menswear store. " +
                        "First image is the QUERY garment photo captured by staff. Compare it carefully against the inventory catalog below " +
                        "and any attached reference product photos. Return the top visually similar garments (up to 6) with honest confidence scores."
                )
                image(safeQuery)
                if (refPhotos.isNotEmpty()) {
                    text("Reference photos from store inventory:")
                    refPhotos.forEach { (prod, bmp) ->
                        text("Reference product ID=${prod.productId} (${prod.name}, ${prod.color}):")
                        image(bmp)
                    }
                }
                text("Store Catalog:\n$catalogSummary")
            }

            val jsonText = runWithFallback(primaryModel, fallbackModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty response."))
            }

            val obj = JSONObject(jsonText)
            val detected = obj.optString("detectedAttributes", "Garment analyzed")
            val byId = candidateList.associateBy { it.productId }
            val arr = obj.optJSONArray("matches")
            val matches = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val m = arr.optJSONObject(i) ?: continue
                        val pid = m.optString("productId")
                        val prod = byId[pid] ?: continue
                        add(
                            AiGarmentMatch(
                                product = prod,
                                confidencePercent = m.optInt("confidencePercent", 50).coerceIn(0, 100),
                                reason = m.optString("reason", "Attribute match")
                            )
                        )
                    }
                }
            }.sortedByDescending { it.confidencePercent }

            Result.success(AiPhotoSearchResult(detectedAttributes = detected, matches = matches))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI photo search timed out", e)
            Result.failure(Exception("AI photo search timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI photo search failed", e)
            Result.failure(e)
        }
    }

    suspend fun readBarcodeFromPhoto(bitmap: Bitmap): Result<String> {
        return try {
            val safeBmp = downscaleBitmap(bitmap, 896)
            val prompt = content {
                image(safeBmp)
                text(
                    "Extract ONLY the barcode digits/SKU code or product tag code visible in this photo. " +
                        "Respond with just the single code string and nothing else. If unreadable, respond NONE."
                )
            }
            val text = runWithFallback(primaryBarcodeModel, fallbackBarcodeModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString().trim()
            }
            if (text.isBlank() || text.equals("NONE", ignoreCase = true)) {
                Result.failure(IllegalStateException("No readable barcode found in photo."))
            } else {
                Result.success(text.lines().first().trim().take(64))
            }
        } catch (e: TimeoutCancellationException) {
            Result.failure(Exception("Barcode scan timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Barcode photo read failed", e)
            Result.failure(e)
        }
    }
}
