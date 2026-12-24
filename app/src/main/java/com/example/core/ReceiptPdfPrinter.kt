package com.example.core

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.data.local.BillEntity
import com.example.data.local.BillItemEntity
import com.example.data.local.ProductEntity
import com.example.data.local.StoreEntity
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URLEncoder
import kotlin.math.ceil

object ReceiptPdfPrinter {

    fun generateBillPdf(
        context: Context,
        store: StoreEntity,
        bill: BillEntity,
        items: List<BillItemEntity>,
        receiptSize: String = "80MM",
        hindiLabels: Boolean = false,
        upiId: String = ""
    ): File {
        val pageWidth = when (receiptSize) {
            "58MM" -> 220
            "A4" -> 595
            else -> 310 // 80MM
        }
        val estimatedHeight = when (receiptSize) {
            "A4" -> 842
            else -> (360 + items.size * 34 + if (upiId.isNotBlank()) 130 else 40).coerceAtLeast(480)
        }

        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, estimatedHeight, 1).create()
        val page = doc.startPage(pageInfo)
        val c = page.canvas
        c.drawColor(Color.WHITE)

        val margin = if (receiptSize == "A4") 36f else 12f
        val contentW = pageWidth - margin * 2f
        val center = pageWidth / 2f

        val titlePaint = Paint().apply {
            color = Color.BLACK
            textSize = if (receiptSize == "A4") 18f else if (receiptSize == "58MM") 11f else 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.BLACK
            textSize = if (receiptSize == "A4") 10f else if (receiptSize == "58MM") 7.5f else 8.5f
            typeface = Typeface.MONOSPACE
            isAntiAlias = true
        }
        val boldPaint = Paint(bodyPaint).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val rightPaint = Paint(bodyPaint).apply {
            textAlign = Paint.Align.RIGHT
        }
        val rightBoldPaint = Paint(boldPaint).apply {
            textAlign = Paint.Align.RIGHT
        }
        val linePaint = Paint().apply {
            color = Color.DKGRAY
            strokeWidth = 0.8f
        }

        var y = if (receiptSize == "A4") 42f else 22f
        val step = if (receiptSize == "A4") 15f else 11.5f

        c.drawText(store.storeName, center, y, titlePaint); y += step * 1.15f
        if (store.address.isNotBlank()) {
            c.drawText(store.address.take(42), center, y, Paint(bodyPaint).apply { textAlign = Paint.Align.CENTER })
            y += step
        }
        if (store.mobile.isNotBlank()) {
            c.drawText("Mob: ${store.mobile}", center, y, Paint(bodyPaint).apply { textAlign = Paint.Align.CENTER })
            y += step
        }
        if (store.gstin.isNotBlank()) {
            c.drawText("GSTIN: ${store.gstin}", center, y, Paint(boldPaint).apply { textAlign = Paint.Align.CENTER })
            y += step
        }
        c.drawText(
            if (bill.billType == "QUOTATION") (if (hindiLabels) "कोटेशन / एस्टिमेट" else "QUOTATION / ESTIMATE")
            else if (bill.billType.startsWith("RETAIL")) (if (hindiLabels) "खुदरा बिल" else "RETAIL BILL")
            else (if (hindiLabels) "टैक्स इनवॉइस (GST)" else "TAX INVOICE"),
            center, y, Paint(boldPaint).apply { textAlign = Paint.Align.CENTER }
        )
        y += step * 0.6f
        c.drawLine(margin, y, pageWidth - margin, y, linePaint); y += step

        c.drawText("Bill: ${bill.invoiceNumber}", margin, y, boldPaint)
        c.drawText(Formatters.date(bill.createdAt), pageWidth - margin, y, rightPaint); y += step
        c.drawText("Cust: ${bill.customerName.take(22)}", margin, y, bodyPaint)
        if (bill.customerMobile.isNotBlank()) {
            c.drawText(bill.customerMobile, pageWidth - margin, y, rightPaint)
        }
        y += step
        if (bill.salesmanName.isNotBlank()) {
            c.drawText("Salesman: ${bill.salesmanName.take(20)}", margin, y, bodyPaint); y += step
        }
        c.drawLine(margin, y, pageWidth - margin, y, linePaint); y += step

        val hItem = if (hindiLabels) "आइटम" else "ITEM"
        val hQty = if (hindiLabels) "मात्रा" else "QTY"
        val hAmt = if (hindiLabels) "राशि" else "AMT"
        c.drawText(hItem, margin, y, boldPaint)
        c.drawText(hQty, pageWidth - margin - contentW * 0.28f, y, boldPaint)
        c.drawText(hAmt, pageWidth - margin, y, rightBoldPaint); y += step * 0.5f
        c.drawLine(margin, y, pageWidth - margin, y, linePaint); y += step

        items.forEach { item ->
            val maxName = if (receiptSize == "A4") 36 else if (receiptSize == "58MM") 14 else 20
            c.drawText(item.productName.take(maxName), margin, y, bodyPaint)
            c.drawText("${item.qty}x", pageWidth - margin - contentW * 0.26f, y, bodyPaint)
            c.drawText(Formatters.inr(item.lineTotal), pageWidth - margin, y, rightPaint)
            y += step
            val meta = "  ${item.size}/${item.color} @ ${Formatters.inr(item.unitPrice)}" +
                if (item.itemDiscountAmount > 0) " (-${Formatters.inr(item.itemDiscountAmount)})" else ""
            c.drawText(meta.take(maxName + 18), margin, y, Paint(bodyPaint).apply { textSize = bodyPaint.textSize - 1f; color = Color.DKGRAY })
            y += step
        }

        c.drawLine(margin, y, pageWidth - margin, y, linePaint); y += step
        c.drawText(if (hindiLabels) "उप-योग" else "Subtotal", margin, y, bodyPaint)
        c.drawText(Formatters.inr(bill.subtotal), pageWidth - margin, y, rightPaint); y += step

        val totalDisc = bill.itemDiscountTotal + bill.billDiscountTotal + bill.promoDiscount + bill.loyaltyDiscount
        if (totalDisc > 0.0) {
            c.drawText(if (hindiLabels) "कुल छूट" else "Discount", margin, y, bodyPaint)
            c.drawText("-${Formatters.inr(totalDisc)}", pageWidth - margin, y, rightPaint); y += step
        }
        if (bill.cgstAmount > 0.0) {
            c.drawText("CGST", margin, y, bodyPaint)
            c.drawText(Formatters.inr(bill.cgstAmount), pageWidth - margin, y, rightPaint); y += step
            c.drawText("SGST", margin, y, bodyPaint)
            c.drawText(Formatters.inr(bill.sgstAmount), pageWidth - margin, y, rightPaint); y += step
        }
        if (bill.igstAmount > 0.0) {
            c.drawText("IGST", margin, y, bodyPaint)
            c.drawText(Formatters.inr(bill.igstAmount), pageWidth - margin, y, rightPaint); y += step
        }

        c.drawLine(margin, y, pageWidth - margin, y, linePaint); y += step * 1.15f
        val gtPaint = Paint(boldPaint).apply { textSize = bodyPaint.textSize + 2.5f }
        c.drawText(if (hindiLabels) "कुल राशि" else "GRAND TOTAL", margin, y, gtPaint)
        c.drawText(Formatters.inr(bill.grandTotal, decimals = true), pageWidth - margin, y, Paint(gtPaint).apply { textAlign = Paint.Align.RIGHT }); y += step * 1.2f

        c.drawText("Paid (${bill.paymentMode}): ${Formatters.inr(bill.paidAmount)}", margin, y, bodyPaint); y += step
        if (bill.dueAmount > 0.0) {
            c.drawText("Udhaar Due: ${Formatters.inr(bill.dueAmount)}", margin, y, boldPaint); y += step
        }
        if (bill.changeReturn > 0.0) {
            c.drawText("Change Return: ${Formatters.inr(bill.changeReturn)}", margin, y, bodyPaint); y += step
        }
        if (bill.loyaltyPointsEarned > 0) {
            c.drawText("VIP Points Earned: +${bill.loyaltyPointsEarned}", margin, y, bodyPaint); y += step
        }

        y += step * 0.5f
        val qrPayload = if (upiId.isNotBlank()) {
            "upi://pay?pa=$upiId&pn=${store.storeName}&am=${bill.grandTotal}&cu=INR&tn=${bill.invoiceNumber}"
        } else {
            "BBF|${bill.invoiceNumber}|${bill.grandTotal}"
        }
        val qrSize = if (receiptSize == "58MM") 64 else 82
        val qrBmp = BarcodeGenerator.createReceiptQrBitmap(qrPayload, qrSize)
        c.drawBitmap(qrBmp, center - qrSize / 2f, y, null)
        y += qrSize + step

        if (store.exchangePolicy.isNotBlank()) {
            c.drawText(store.exchangePolicy.take(44), center, y, Paint(bodyPaint).apply { textAlign = Paint.Align.CENTER; textSize = bodyPaint.textSize - 1f })
            y += step
        }
        if (store.receiptFooter.isNotBlank()) {
            c.drawText(store.receiptFooter.take(44), center, y, Paint(boldPaint).apply { textAlign = Paint.Align.CENTER })
        }

        doc.finishPage(page)
        val outFile = File(context.cacheDir, "receipt_${bill.invoiceNumber.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun generateBarcodeSheetPdf(
        context: Context,
        storeName: String,
        products: List<ProductEntity>
    ): File {
        val doc = PdfDocument()
        val pageW = 595
        val pageH = 842
        val cols = 3
        val labelW = 175f
        val labelH = 104f
        val marginX = 25f
        val marginY = 30f
        val labels = products.ifEmpty { emptyList() }
        val perPage = 21
        val pageCount = maxOf(1, ceil(labels.size / perPage.toDouble()).toInt())

        for (p in 0 until pageCount) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, p + 1).create())
            val c = page.canvas
            c.drawColor(Color.WHITE)
            val borderPaint = Paint().apply { color = Color.LTGRAY; style = Paint.Style.STROKE; strokeWidth = 0.8f }
            val textPaint = Paint().apply { color = Color.BLACK; textSize = 9f; isAntiAlias = true; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
            val subPaint = Paint().apply { color = Color.DKGRAY; textSize = 8f; isAntiAlias = true }

            val slice = labels.drop(p * perPage).take(perPage)
            slice.forEachIndexed { idx, prod ->
                val col = idx % cols
                val row = idx / cols
                val x = marginX + col * (labelW + 8f)
                val y = marginY + row * (labelH + 6f)
                c.drawRect(x, y, x + labelW, y + labelH, borderPaint)
                c.drawText(storeName.take(22), x + 8f, y + 13f, subPaint)
                c.drawText(prod.name.take(22), x + 8f, y + 25f, textPaint)
                c.drawText("${prod.size} | ${prod.color} | ${Formatters.inr(prod.sellingPrice)}", x + 8f, y + 36f, subPaint)
                val barcode = BarcodeGenerator.createBarcodeBitmap(prod.barcode.ifEmpty { prod.sku }, 320, 96, showText = true)
                val scaled = android.graphics.Bitmap.createScaledBitmap(barcode, (labelW - 16f).toInt(), 56, false)
                c.drawBitmap(scaled, x + 8f, y + 42f, null)
            }
            doc.finishPage(page)
        }
        val outFile = File(context.cacheDir, "bbf_barcodes_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun generateSimpleReportPdf(
        context: Context,
        title: String,
        lines: List<String>,
        fileNamePrefix: String = "bbf_report"
    ): File {
        val doc = PdfDocument()
        val pageW = 595
        val pageH = 842
        val perPage = 44
        val pages = maxOf(1, ceil(lines.size / perPage.toDouble()).toInt())
        val titlePaint = Paint().apply {
            color = Color.BLACK
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.BLACK
            textSize = 10f
            typeface = Typeface.MONOSPACE
            isAntiAlias = true
        }

        for (p in 0 until pages) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, p + 1).create())
            val c = page.canvas
            c.drawColor(Color.WHITE)
            var y = 40f
            c.drawText(title, 32f, y, titlePaint); y += 22f
            c.drawText("Generated: ${Formatters.dateTime(System.currentTimeMillis())} | Page ${p + 1}/$pages", 32f, y, linePaint); y += 20f
            c.drawLine(32f, y - 6f, pageW - 32f, y - 6f, linePaint)
            lines.drop(p * perPage).take(perPage).forEach { ln ->
                c.drawText(ln.take(86), 32f, y, linePaint)
                y += 16f
            }
            doc.finishPage(page)
        }
        val outFile = File(context.cacheDir, "${fileNamePrefix}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun printPdfFile(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(jobName)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                if (destination == null) {
                    callback?.onWriteFailed("Print destination missing")
                    return
                }
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    fun shareWhatsAppText(context: Context, mobile: String, message: String) {
        val cleanPhone = mobile.filter { it.isDigit() }.let {
            when {
                it.length == 10 -> "91$it"
                else -> it
            }
        }
        val url = if (cleanPhone.isNotBlank()) {
            "https://wa.me/$cleanPhone?text=${URLEncoder.encode(message, "UTF-8")}"
        } else {
            "https://wa.me/?text=${URLEncoder.encode(message, "UTF-8")}"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            context.startActivity(Intent.createChooser(fallback, "Share via"))
        }
    }

    fun buildBillTextSummary(store: StoreEntity, bill: BillEntity, items: List<BillItemEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("*${store.storeName}*")
        if (store.gstin.isNotBlank()) sb.appendLine("GSTIN: ${store.gstin}")
        sb.appendLine("Invoice: ${bill.invoiceNumber}")
        sb.appendLine("Date: ${Formatters.dateTime(bill.createdAt)}")
        sb.appendLine("Customer: ${bill.customerName}")
        sb.appendLine("--------------------")
        items.forEach {
            sb.appendLine("${it.productName} (${it.size}) x${it.qty} = ${Formatters.inr(it.lineTotal)}")
        }
        sb.appendLine("--------------------")
        if (bill.gstTotal > 0) sb.appendLine("GST: ${Formatters.inr(bill.gstTotal)}")
        sb.appendLine("*Grand Total: ${Formatters.inr(bill.grandTotal, true)}*")
        sb.appendLine("Paid (${bill.paymentMode}): ${Formatters.inr(bill.paidAmount)}")
        if (bill.dueAmount > 0) sb.appendLine("*Balance Due: ${Formatters.inr(bill.dueAmount)}*")
        if (store.receiptFooter.isNotBlank()) sb.appendLine(store.receiptFooter)
        return sb.toString()
    }
}
