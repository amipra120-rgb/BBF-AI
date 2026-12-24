package com.example

import com.example.core.Formatters
import com.example.data.local.ProductEntity
import com.example.data.local.PromoCodeEntity
import com.example.domain.BillType
import com.example.domain.BillingEngine
import com.example.domain.CartItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BillingEngineTest {

    private fun sampleShirt(
        sellingPrice: Double = 1000.0,
        purchasePrice: Double = 600.0,
        deadStock: Boolean = false,
        clearancePrice: Double = 0.0
    ) = ProductEntity(
        productId = "p1",
        name = "Slim Fit Shirt",
        sku = "BBF-SHI-SLI-001",
        purchasePrice = purchasePrice,
        sellingPrice = sellingPrice,
        stockQty = 10,
        deadStock = deadStock,
        clearancePrice = clearancePrice
    )

    @Test
    fun retailBill_zeroGst_computesSubtotalAndProfit() {
        val totals = BillingEngine.calculate(
            items = listOf(CartItem(sampleShirt(sellingPrice = 1000.0, purchasePrice = 600.0), qty = 2)),
            billType = BillType.RETAIL_0
        )
        assertEquals(2000.0, totals.subtotal, 0.001)
        assertEquals(0.0, totals.gstTotal, 0.001)
        assertEquals(2000.0, totals.grandTotal, 0.001)
        assertEquals(1200.0, totals.purchaseCostTotal, 0.001)
        assertEquals(800.0, totals.grossProfit, 0.001)
        assertEquals(40, totals.loyaltyPointsEarned)
    }

    @Test
    fun gstInvoices_splitCgstSgstEqually_andIgstForInterState() {
        val items = listOf(CartItem(sampleShirt(sellingPrice = 1000.0), qty = 1))

        val gst5 = BillingEngine.calculate(items, BillType.GST_5)
        assertEquals(50.0, gst5.gstTotal, 0.001)
        assertEquals(25.0, gst5.cgstAmount, 0.001)
        assertEquals(25.0, gst5.sgstAmount, 0.001)
        assertEquals(0.0, gst5.igstAmount, 0.001)
        assertEquals(1050.0, gst5.grandTotal, 0.001)

        val gst12 = BillingEngine.calculate(items, BillType.GST_12)
        assertEquals(120.0, gst12.gstTotal, 0.001)
        assertEquals(1120.0, gst12.grandTotal, 0.001)

        val gst18 = BillingEngine.calculate(items, BillType.GST_18)
        assertEquals(180.0, gst18.gstTotal, 0.001)
        assertEquals(1180.0, gst18.grandTotal, 0.001)

        val igst12 = BillingEngine.calculate(items, BillType.IGST_12)
        assertEquals(0.0, igst12.cgstAmount, 0.001)
        assertEquals(0.0, igst12.sgstAmount, 0.001)
        assertEquals(120.0, igst12.igstAmount, 0.001)
        assertEquals(1120.0, igst12.grandTotal, 0.001)
    }

    @Test
    fun discounts_promo_andVipLoyalty_stackAccurately() {
        val activePromo = PromoCodeEntity(
            promoId = "pr1",
            code = "BBF10",
            discountType = "PERCENT",
            discountValue = 10.0,
            minBillValue = 500.0,
            expiresAt = System.currentTimeMillis() + 86_400_000L,
            active = true
        )
        val totals = BillingEngine.calculate(
            items = listOf(CartItem(sampleShirt(1000.0, 500.0), qty = 2, discountType = "PERCENT", discountValue = 10.0)),
            billType = BillType.GST_5,
            flatDiscount = 100.0,
            percentDiscount = 10.0,
            promo = activePromo,
            loyaltyPointsToRedeem = 50,
            loyaltyPointValueInr = 2.0
        )
        // Gross = 2000, item disc 10% = 200 -> 1800
        // Bill disc = 100 + 180 = 280 -> 1520
        // Promo 10% = 152 -> 1368
        // VIP 50 * 2 = 100 -> taxable 1268
        // GST 5% = 63.40 -> grandTotal 1331.40
        assertEquals(2000.0, totals.subtotal, 0.001)
        assertEquals(200.0, totals.itemDiscountTotal, 0.001)
        assertEquals(280.0, totals.billDiscountTotal, 0.001)
        assertEquals(152.0, totals.promoDiscount, 0.001)
        assertEquals(100.0, totals.loyaltyDiscount, 0.001)
        assertEquals(1268.0, totals.taxableAmount, 0.001)
        assertEquals(63.40, totals.gstTotal, 0.001)
        assertEquals(1331.40, totals.grandTotal, 0.001)
        assertEquals(268.0, totals.grossProfit, 0.001)
    }

    @Test
    fun expiredPromo_andMinBillNotMet_areIgnored() {
        val expiredPromo = PromoCodeEntity(
            promoId = "pr2",
            code = "OLD",
            discountType = "FLAT",
            discountValue = 200.0,
            minBillValue = 100.0,
            expiresAt = System.currentTimeMillis() - 1_000L,
            active = true
        )
        val totals = BillingEngine.calculate(
            items = listOf(CartItem(sampleShirt(500.0), qty = 1)),
            billType = BillType.RETAIL_0,
            promo = expiredPromo
        )
        assertEquals(0.0, totals.promoDiscount, 0.001)

        val highMinPromo = expiredPromo.copy(expiresAt = System.currentTimeMillis() + 86_400_000L, minBillValue = 1000.0)
        val totals2 = BillingEngine.calculate(
            items = listOf(CartItem(sampleShirt(500.0), qty = 1)),
            billType = BillType.RETAIL_0,
            promo = highMinPromo
        )
        assertEquals(0.0, totals2.promoDiscount, 0.001)
    }

    @Test
    fun deadStockClearancePrice_andQuotationZeroLoyalty() {
        val clearanceItem = CartItem(sampleShirt(sellingPrice = 1500.0, purchasePrice = 700.0, deadStock = true, clearancePrice = 900.0), qty = 1)
        val totals = BillingEngine.calculate(listOf(clearanceItem), BillType.QUOTATION)
        assertEquals(900.0, totals.grandTotal, 0.001)
        assertEquals(200.0, totals.grossProfit, 0.001)
        assertEquals(0, totals.loyaltyPointsEarned)
    }

    @Test
    fun generateEan13_hasValidLengthAndCheckDigit() {
        val code = Formatters.generateEan13(123456789L)
        assertEquals(13, code.length)
        assertTrue(code.all(Char::isDigit))
        val sum = code.dropLast(1).mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 1 else 3 }.sum()
        val expectedCheck = (10 - (sum % 10)) % 10
        assertEquals(expectedCheck, code.last() - '0')
    }
}
