package com.example.domain

import com.example.core.Formatters
import com.example.data.local.ProductEntity
import com.example.data.local.PromoCodeEntity
import kotlin.math.max
import kotlin.math.min

enum class BillType(val label: String, val gstPercent: Double, val isInterState: Boolean) {
    RETAIL_0("Retail (0%)", 0.0, false),
    GST_5("GST 5%", 5.0, false),
    GST_12("GST 12%", 12.0, false),
    GST_18("GST 18%", 18.0, false),
    IGST_5("IGST 5%", 5.0, true),
    IGST_12("IGST 12%", 12.0, true),
    IGST_18("IGST 18%", 18.0, true),
    QUOTATION("Quotation", 0.0, false)
}

enum class PaymentMode(val label: String) {
    CASH("Cash"),
    UPI("UPI"),
    CARD("Card"),
    SPLIT("Split"),
    UDHAAR("Udhaar")
}

data class CartItem(
    val product: ProductEntity,
    val qty: Int = 1,
    val discountType: String = "FLAT", // FLAT | PERCENT
    val discountValue: Double = 0.0
) {
    val effectiveUnitPrice: Double
        get() = if (product.deadStock && product.clearancePrice > 0.0) {
            product.clearancePrice
        } else {
            product.sellingPrice
        }

    val grossAmount: Double
        get() = Formatters.round2(effectiveUnitPrice * qty)

    val itemDiscountAmount: Double
        get() {
            val raw = if (discountType == "PERCENT") {
                grossAmount * (discountValue.coerceIn(0.0, 100.0) / 100.0)
            } else {
                discountValue.coerceAtLeast(0.0)
            }
            return Formatters.round2(min(raw, grossAmount))
        }

    val netAfterItemDiscount: Double
        get() = Formatters.round2(max(0.0, grossAmount - itemDiscountAmount))
}

data class BillTotals(
    val subtotal: Double = 0.0,
    val itemDiscountTotal: Double = 0.0,
    val billDiscountTotal: Double = 0.0,
    val promoDiscount: Double = 0.0,
    val loyaltyDiscount: Double = 0.0,
    val taxableAmount: Double = 0.0,
    val cgstAmount: Double = 0.0,
    val sgstAmount: Double = 0.0,
    val igstAmount: Double = 0.0,
    val gstTotal: Double = 0.0,
    val grandTotal: Double = 0.0,
    val purchaseCostTotal: Double = 0.0,
    val grossProfit: Double = 0.0,
    val loyaltyPointsEarned: Int = 0
)

object BillingEngine {
    fun calculate(
        items: List<CartItem>,
        billType: BillType,
        flatDiscount: Double = 0.0,
        percentDiscount: Double = 0.0,
        promo: PromoCodeEntity? = null,
        loyaltyPointsToRedeem: Int = 0,
        loyaltyPointValueInr: Double = 1.0,
        loyaltyEarnPer100: Int = 2
    ): BillTotals {
        if (items.isEmpty()) return BillTotals()

        val subtotal = Formatters.round2(items.sumOf { it.grossAmount })
        val itemDiscountTotal = Formatters.round2(items.sumOf { it.itemDiscountAmount })
        val afterItems = max(0.0, subtotal - itemDiscountTotal)

        val percentDiscAmt = afterItems * (percentDiscount.coerceIn(0.0, 100.0) / 100.0)
        val billDiscountTotal = Formatters.round2(min(afterItems, flatDiscount.coerceAtLeast(0.0) + percentDiscAmt))
        val afterBillDisc = max(0.0, afterItems - billDiscountTotal)

        val now = System.currentTimeMillis()
        val promoDiscount = if (promo != null && promo.active && promo.expiresAt >= now && afterBillDisc >= promo.minBillValue) {
            val raw = if (promo.discountType == "PERCENT") {
                afterBillDisc * (promo.discountValue.coerceIn(0.0, 100.0) / 100.0)
            } else {
                promo.discountValue.coerceAtLeast(0.0)
            }
            Formatters.round2(min(afterBillDisc, raw))
        } else {
            0.0
        }
        val afterPromo = max(0.0, afterBillDisc - promoDiscount)

        val loyaltyDiscount = Formatters.round2(
            min(afterPromo, loyaltyPointsToRedeem.coerceAtLeast(0) * loyaltyPointValueInr.coerceAtLeast(0.0))
        )
        val grandTotalBeforeTaxCheck = Formatters.round2(max(0.0, afterPromo - loyaltyDiscount))

        // Tax-exclusive calculation for GST/IGST tax invoices so breakdown matches standard Indian retail invoices
        val rate = if (billType == BillType.RETAIL_0 || billType == BillType.QUOTATION) 0.0 else billType.gstPercent
        val taxableAmount = grandTotalBeforeTaxCheck
        val gstTotal = Formatters.round2(taxableAmount * (rate / 100.0))
        val cgst = if (!billType.isInterState && rate > 0.0) Formatters.round2(gstTotal / 2.0) else 0.0
        val sgst = if (!billType.isInterState && rate > 0.0) Formatters.round2(gstTotal - cgst) else 0.0
        val igst = if (billType.isInterState && rate > 0.0) gstTotal else 0.0
        val grandTotal = Formatters.round2(taxableAmount + gstTotal)

        val purchaseCostTotal = Formatters.round2(items.sumOf { it.product.purchasePrice * it.qty })
        val grossProfit = Formatters.round2(taxableAmount - purchaseCostTotal)
        val pointsEarned = if (billType == BillType.QUOTATION) 0 else ((grandTotal / 100.0).toInt() * loyaltyEarnPer100.coerceAtLeast(0))

        return BillTotals(
            subtotal = subtotal,
            itemDiscountTotal = itemDiscountTotal,
            billDiscountTotal = billDiscountTotal,
            promoDiscount = promoDiscount,
            loyaltyDiscount = loyaltyDiscount,
            taxableAmount = taxableAmount,
            cgstAmount = cgst,
            sgstAmount = sgst,
            igstAmount = igst,
            gstTotal = gstTotal,
            grandTotal = grandTotal,
            purchaseCostTotal = purchaseCostTotal,
            grossProfit = grossProfit,
            loyaltyPointsEarned = pointsEarned
        )
    }
}
