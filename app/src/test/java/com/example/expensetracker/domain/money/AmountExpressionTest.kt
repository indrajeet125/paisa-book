package com.example.expensetracker.domain.money

import com.example.expensetracker.ui.common.applyPadKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountExpressionTest {
    private fun eval(text: String, decimals: Int = 2) = AmountExpression.evaluate(text, decimals)

    @Test
    fun plainNumbersStayAsTheyAre() {
        assertEquals("120", eval("120"))
        assertEquals("45.5", eval("45.50"))
    }

    @Test
    fun multiplyAndDivideBeforeAddAndSubtract() {
        assertEquals("211", eval("120+45.5×2"))
        assertEquals("90", eval("100−20÷2"))
        assertEquals("0.1", eval("0.3−0.2")) // exact, unlike Double
    }

    @Test
    fun roundsHalfUpToTheCurrencyDigits() {
        assertEquals("33.33", eval("100÷3"))
        assertEquals("66.67", eval("200÷3"))
        assertEquals("33", eval("100÷3", decimals = 0))
    }

    @Test
    fun incompleteOrInvalidSumsGiveNull() {
        assertNull(eval("12+"))
        assertNull(eval("5÷0"))
        assertNull(eval(""))
    }

    @Test
    fun detectsOperators() {
        assertTrue(AmountExpression.hasOperator("12+3"))
        assertFalse(AmountExpression.hasOperator("12.5"))
    }

    @Test
    fun padBuildsSumsAndReplacesADoubleOperator() {
        var text = "0"
        for (key in listOf("1", "2", "+", "×", "3", ".", "5", "5", "5")) text = applyPadKey(text, key, decimals = 2)
        assertEquals("12×3.55", text) // second operator replaced the first; third decimal ignored
        assertEquals("12×3.5", applyPadKey(text, "⌫", 2))
        assertEquals("0", applyPadKey(text, "C", 2))
        assertEquals("0", applyPadKey("0", "+", 2)) // no operator before a number
    }
}
