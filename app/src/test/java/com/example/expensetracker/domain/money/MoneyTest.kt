package com.example.expensetracker.domain.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal

class MoneyTest {

    @Test
    fun parse_acceptsValidAmounts() {
        assertEquals(123450L, Money.parse("1,234.5", "INR"))
        assertEquals(50L, Money.parse(".5", "INR"))
        assertEquals(100L, Money.parse("1.", "INR"))
        assertEquals(0L, Money.parse("0", "INR"))
        assertEquals(1500L, Money.parse("1500", "JPY"))
        assertEquals(30L, Money.parse("0.30", "USD"))
    }

    @Test
    fun parse_rejectsInvalidAmounts() {
        assertNull(Money.parse("", "INR"))
        assertNull(Money.parse(".", "INR"))
        assertNull(Money.parse("-5", "INR"))
        assertNull(Money.parse("1.234", "INR"))
        assertNull(Money.parse("1.5", "JPY"))
        assertNull(Money.parse("1.2.3", "INR"))
        assertNull(Money.parse("abc", "INR"))
        assertNull(Money.parse("99999999999999999999", "INR"))
    }

    @Test
    fun format_usesIndianGroupingForRupees() {
        assertEquals("₹ 1,23,456.50", Money.format(12345650, "INR"))
        assertEquals("₹ 999.00", Money.format(99900, "INR"))
        assertEquals("-₹ 0.05", Money.format(-5, "INR"))
        assertEquals("$ 1,234,567.89", Money.format(123456789, "USD"))
        assertEquals("¥ 1,500", Money.format(1500, "JPY"))
        assertEquals("12.30", Money.format(1230, "EUR", withSymbol = false))
    }

    @Test
    fun toPlain_roundTripsWithParse() {
        assertEquals("1234.50", Money.toPlain(123450, "INR"))
        assertEquals(123450L, Money.parse(Money.toPlain(123450, "INR"), "INR"))
    }

    @Test
    fun allocate_alwaysSumsToTotal() {
        assertEquals(listOf(3334L, 3333L, 3333L), allocate(10000, listOf(1L, 1L, 1L)))
        assertEquals(listOf(1L, 1L, 0L), allocate(2, listOf(1L, 1L, 1L)))
        assertEquals(listOf(0L, 100L), allocate(100, listOf(0L, 5L)))
        // Largest remainder gets the extra unit, not simply the first person.
        assertEquals(listOf(33L, 67L), allocate(100, listOf(1L, 2L)))
        val big = allocate(Long.MAX_VALUE / 2, listOf(3L, 7L, 11L))
        assertEquals(Long.MAX_VALUE / 2, big.sum())
    }

    @Test
    fun convert_withManualRates() {
        val rates = listOf(ExchangeRate("USD", "INR", "83.25", 0))
        assertEquals(832500L, CurrencyConverter.convert(10000, "USD", "INR", rates))
        assertEquals(10000L, CurrencyConverter.convert(832500, "INR", "USD", rates))
        assertNull(CurrencyConverter.convert(100, "EUR", "INR", rates))
        assertEquals(100L, CurrencyConverter.convert(100, "EUR", "EUR", rates))
        // $1.00 × 1.5 = ¥1.5, rounded half-even to whole yen.
        assertEquals(2L, CurrencyConverter.convert(100, "USD", "JPY", BigDecimal("1.5")))
    }
}
