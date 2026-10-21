package com.example.expensetracker.domain.receipt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReceiptParserTest {

    @Test
    fun restaurantBillWithTaxes() {
        val r = ReceiptParser.parse(
            listOf(
                "Spice Garden Restaurant",
                "GSTIN 27ABCDE1234F1Z5",
                "Bill No 1234   Table 5",
                "Paneer Tikka 2 x 180.00 360.00",
                "Butter Naan x3 120",
                "Masala Chai 2 @ 30 60.00",
                "Sub Total 540.00",
                "CGST 2.5% 13.50",
                "SGST 2.5% 13.50",
                "Discount 27.00",
                "Grand Total ₹ 540.00",
                "Paid by UPI 540.00",
            )
        )
        assertEquals("Spice Garden Restaurant", r.merchant)
        assertEquals(listOf("Paneer Tikka" to 36000L, "Butter Naan" to 12000L, "Masala Chai" to 6000L), r.items)
        assertEquals(0L, r.extraMinor) // 13.50 + 13.50 - 27.00
        assertEquals(54000L, r.totalMinor)
    }

    @Test
    fun unlabelledGapBecomesExtraCharges() {
        val r = ReceiptParser.parse(listOf("Cafe", "Coffee 150", "Sandwich 200", "Total 1,050.00", "x", "Pizza 600"))
        assertEquals(95000L, r.itemsMinor)
        assertEquals(10000L, r.extraMinor) // 1050 - 950 treated as charges
        assertEquals(105000L, r.totalMinor)
    }

    @Test
    fun ignoresLinesWithoutPricesAndContactNumbers() {
        val r = ReceiptParser.parse(listOf("Shop", "Thank you!", "Phone 9876543210", "Rice 1kg 72.50"))
        assertEquals(listOf("Rice 1kg" to 7250L), r.items)
        assertNull(r.totalMinor)
    }
}
