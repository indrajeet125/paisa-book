package com.example.expensetracker.domain.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AmountWordsTest {

    @Test
    fun smallAmounts() {
        assertEquals("Twenty rupees", AmountWords.inr(2_000))
        assertEquals("One rupee", AmountWords.inr(100))
        assertEquals("Fifty paise", AmountWords.inr(50))
        assertEquals("One paisa", AmountWords.inr(1))
        assertEquals("Ninety-nine rupees and one paisa", AmountWords.inr(9_901))
    }

    @Test
    fun indianGrouping() {
        assertEquals("One thousand two hundred fifty rupees and fifty paise", AmountWords.inr(125_050))
        assertEquals("One lakh rupees", AmountWords.inr(10_000_000))
        assertEquals("Twelve lakh thirty-four thousand five hundred sixty-seven rupees", AmountWords.inr(123_456_700))
        assertEquals("Two crore five lakh rupees", AmountWords.inr(2_050_000_000))
        assertEquals("One hundred crore rupees", AmountWords.inr(100_000_000_000))
        assertEquals("Ten thousand eleven rupees", AmountWords.inr(1_001_100))
    }

    @Test
    fun hindi() {
        assertEquals("बीस रुपये", AmountWords.inrHindi(2_000))
        assertEquals("एक रुपया", AmountWords.inrHindi(100))
        assertEquals("एक हज़ार दो सौ पचास रुपये और पचास पैसे", AmountWords.inrHindi(125_050))
        assertEquals("बारह लाख चौंतीस हज़ार पाँच सौ सड़सठ रुपये", AmountWords.inrHindi(123_456_700))
        assertEquals("दो करोड़ पाँच लाख रुपये", AmountWords.inrHindi(2_050_000_000))
        assertEquals("निन्यानवे रुपये और एक पैसा", AmountWords.inrHindi(9_901))
        assertNull(AmountWords.inrHindi(2_000, "USD"))
    }

    @Test
    fun nothingForZeroOrOtherCurrencies() {
        assertNull(AmountWords.inr(0))
        assertNull(AmountWords.inr(-500))
        assertNull(AmountWords.inr(2_000, "USD"))
    }
}
