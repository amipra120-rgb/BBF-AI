package com.example.core

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import java.security.MessageDigest
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object Formatters {
    private val indianSymbols = DecimalFormatSymbols(Locale("en", "IN"))
    private val inrDecimal = DecimalFormat("₹#,##,##0.00", indianSymbols)
    private val inrWhole = DecimalFormat("₹#,##,##0", indianSymbols)
    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale("en", "IN"))
    private val dateTimeFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale("en", "IN"))
    private val timeFormat = SimpleDateFormat("hh:mm a", Locale("en", "IN"))
    private val dayKeyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val monthKeyFormat = SimpleDateFormat("yyyy-MM", Locale.US)

    fun inr(amount: Double, decimals: Boolean = false): String {
        val safe = if (amount.isNaN() || amount.isInfinite()) 0.0 else amount
        return if (decimals || abs(safe - safe.roundToInt()) > 0.004) {
            inrDecimal.format(safe)
        } else {
            inrWhole.format(safe)
        }
    }

    fun round2(value: Double): Double = ((value * 100.0).roundToInt()) / 100.0

    fun date(millis: Long): String = dateFormat.format(Date(millis))
    fun dateTime(millis: Long): String = dateTimeFormat.format(Date(millis))
    fun time(millis: Long): String = timeFormat.format(Date(millis))
    fun dayKey(millis: Long = System.currentTimeMillis()): String = dayKeyFormat.format(Date(millis))
    fun monthKey(millis: Long = System.currentTimeMillis()): String = monthKeyFormat.format(Date(millis))

    fun hashPin(pin: String, salt: String = "BBF_POS_SALT_V1"): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun generateEan13(seed: Long): String {
        val base = "890" + (abs(seed) % 1_000_000_000L).toString().padStart(9, '0')
        var sum = 0
        for (i in base.indices) {
            val d = base[i] - '0'
            sum += if (i % 2 == 0) d else d * 3
        }
        val check = (10 - (sum % 10)) % 10
        return base + check
    }

    fun generateSku(category: String, name: String, seq: Int): String {
        val cat = category.uppercase().filter { it.isLetter() }.take(3).ifEmpty { "GRM" }
        val nm = name.uppercase().filter { it.isLetter() }.take(3).ifEmpty { "ITM" }
        return "BBF-$cat-$nm-${seq.toString().padStart(3, '0')}"
    }
}

/**
 * Pure Kotlin deterministic Code-39/128-style visual barcode & matrix QR bitmap generator
 * so labels and thermal/A4 receipts render crisply 100% offline with zero external dependencies.
 */
object BarcodeGenerator {
    // Code 39 patterns (n=narrow, w=wide; alternating bar/space starting with bar)
    private val CODE39 = mapOf(
        '0' to "nnnwwnwnn", '1' to "wnnwnnnnw", '2' to "nnwwnnnnw", '3' to "wnwwnnnnn",
        '4' to "nnnwwnnnw", '5' to "wnnwwnnnn", '6' to "nnwwwnnnn", '7' to "nnnwnnwnw",
        '8' to "wnnwnnwnn", '9' to "nnwwnnwnn", 'A' to "wnnnnwnnw", 'B' to "nnwnnwnnw",
        'C' to "wnwnnwnnn", 'D' to "nnnnwwnnw", 'E' to "wnnnwwnnn", 'F' to "nnwnwwnnn",
        'G' to "nnnnnwwnw", 'H' to "wnnnnwwnn", 'I' to "nnwnnwwnn", 'J' to "nnnnwwwnn",
        'K' to "wnnnnnnww", 'L' to "nnwnnnnww", 'M' to "wnwnnnnwn", 'N' to "nnnnwnnww",
        'O' to "wnnnwnnwn", 'P' to "nnwnwnnwn", 'Q' to "nnnnnnwww", 'R' to "wnnnnnwwn",
        'S' to "nnwnnnwwn", 'T' to "nnnnwnwwn", 'U' to "wwnnnnnnw", 'V' to "nwwnnnnnw",
        'W' to "wwwnnnnnn", 'X' to "nwnnwnnnw", 'Y' to "wwnnwnnnn", 'Z' to "nwwnwnnnn",
        '-' to "nwnnnnwnw", '.' to "wwnnnnwnn", ' ' to "nwwnnnwnn", '$' to "nwnwnwnnn",
        '/' to "nwnwnnnwn", '+' to "nwnnnwnwn", '%' to "nnnwnwnwn", '*' to "nwnnwnwnn"
    )

    fun createBarcodeBitmap(
        code: String,
        width: Int = 480,
        height: Int = 140,
        showText: Boolean = true
    ): Bitmap {
        val clean = code.uppercase().filter { it in CODE39.keys && it != '*' }.ifEmpty { "BBF0001" }
        val encoded = "*$clean*"
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val paint = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.FILL
            isAntiAlias = false
        }

        val narrow = 1
        val wide = 3
        val totalModules = encoded.sumOf { ch ->
            val p = CODE39[ch] ?: CODE39['0']!!
            p.sumOf { if (it == 'w') wide else narrow } + narrow
        }
        val quiet = 12f
        val barAreaW = (width - quiet * 2f).coerceAtLeast(10f)
        val moduleW = barAreaW / totalModules.toFloat()
        val barBottom = if (showText) (height * 0.76f) else (height - 8f)

        var x = quiet
        for (ch in encoded) {
            val pattern = CODE39[ch] ?: CODE39['0']!!
            for (i in pattern.indices) {
                val w = (if (pattern[i] == 'w') wide else narrow) * moduleW
                if (i % 2 == 0) {
                    canvas.drawRect(x, 8f, x + w, barBottom, paint)
                }
                x += w
            }
            x += narrow * moduleW
        }

        if (showText) {
            val textPaint = Paint().apply {
                color = Color.BLACK
                textSize = (height * 0.16f).coerceIn(14f, 24f)
                textAlign = Paint.Align.CENTER
                isAntiAlias = true
                typeface = android.graphics.Typeface.MONOSPACE
            }
            val bounds = Rect()
            textPaint.getTextBounds(clean, 0, clean.length, bounds)
            canvas.drawText(clean, width / 2f, height - 8f, textPaint)
        }
        return bmp
    }

    /**
     * Generates a high-contrast structured QR-style payment/invoice code bitmap with finder patterns.
     */
    fun createReceiptQrBitmap(payload: String, sizePx: Int = 220): Bitmap {
        val grid = 25
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val paint = Paint().apply { color = Color.BLACK; style = Paint.Style.FILL }
        val cell = sizePx / (grid + 2f)
        val offset = cell

        fun drawFinder(gx: Int, gy: Int) {
            for (r in 0..6) for (c in 0..6) {
                val on = r == 0 || r == 6 || c == 0 || c == 6 || (r in 2..4 && c in 2..4)
                if (on) {
                    val left = offset + (gx + c) * cell
                    val top = offset + (gy + r) * cell
                    canvas.drawRect(left, top, left + cell, top + cell, paint)
                }
            }
        }

        drawFinder(0, 0)
        drawFinder(grid - 7, 0)
        drawFinder(0, grid - 7)

        val hash = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        for (r in 0 until grid) {
            for (c in 0 until grid) {
                val inFinder = (r < 8 && c < 8) || (r < 8 && c >= grid - 8) || (r >= grid - 8 && c < 8)
                if (inFinder) continue
                val bitIndex = (r * grid + c)
                val b = hash[bitIndex % hash.size].toInt() and 0xFF
                val mask = ((r * 7 + c * 13 + b) and 1) == 0
                if (mask) {
                    val left = offset + c * cell
                    val top = offset + r * cell
                    canvas.drawRect(left, top, left + cell, top + cell, paint)
                }
            }
        }
        return bmp
    }
}
