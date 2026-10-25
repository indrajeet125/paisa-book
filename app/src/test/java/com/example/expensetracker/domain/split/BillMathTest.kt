package com.example.expensetracker.domain.split

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BillMathTest {

    @Test
    fun itemAmountTakesQuantityTimesPrice() {
        assertEquals(12_000L, BillMath.itemAmount("120", "INR"))
        assertEquals(9_000L, BillMath.itemAmount("2x45", "INR"))
        assertEquals(9_000L, BillMath.itemAmount("2 * 45", "INR"))
        assertEquals(3_750L, BillMath.itemAmount("3 × 12.50", "INR"))
        assertNull(BillMath.itemAmount("", "INR"))
        assertNull(BillMath.itemAmount("0", "INR"))
        assertNull(BillMath.itemAmount("abc", "INR"))
    }

    @Test
    fun taxTipAndDiscountMakeTheExtra() {
        // 5 % tax of ₹1,000 = 50, 10 % tip = 100, discount 30 → +120.
        assertEquals(12_000L, BillMath.extra(100_000, "5", "10%", "30", "INR"))
        // 18 % of ₹333.33 = 59.9994 → 60.00 (half-up to the paisa).
        assertEquals(6_000L, BillMath.extra(33_333, "18", "", "", "INR"))
        assertEquals(-5_000L, BillMath.extra(100_000, "", "", "50", "INR"))
        assertEquals(0L, BillMath.extra(100_000, "", "", "", "INR"))
        assertNull(BillMath.extra(100_000, "five", "", "", "INR"))
        assertNull(BillMath.extra(100_000, "-5", "", "", "INR"))
    }
}
