package com.example.expensetracker.domain.capture

import com.example.expensetracker.domain.model.TransactionType.EXPENSE
import com.example.expensetracker.domain.model.TransactionType.INCOME
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Bank SMS and UPI notification wording as Indian banks and apps send it (numbers made up). */
class AlertParserTest {

    private fun parse(text: String) = AlertParser.parse(text)

    @Test
    fun upiDebitSms() {
        val p = parse("Rs.250.00 debited from A/c XX1234 on 12-05-26 to VPA swiggy@icici (UPI Ref No 412345678901). Not you? Call 1800")!!
        assertEquals(EXPENSE, p.type)
        assertEquals(25_000L, p.amountMinor)
        assertEquals("INR", p.currency)
        assertEquals("Swiggy", p.merchant)
        assertEquals("412345678901", p.reference)
        assertEquals("1234", p.accountHint)
    }

    @Test
    fun googlePayNotification() {
        val p = parse("₹1,499 paid to Ravi Kumar. ")!!
        assertEquals(EXPENSE, p.type)
        assertEquals(149_900L, p.amountMinor)
        assertEquals("Ravi Kumar", p.merchant)
    }

    @Test
    fun cardSpendAtMerchant() {
        val p = parse("INR 2,345.50 spent on HDFC Bank Card x9876 at AMAZON PAY on 2026-05-12:10:11:12. Avl Lmt: INR 45,000.00")!!
        assertEquals(EXPENSE, p.type)
        assertEquals(234_550L, p.amountMinor)
        assertEquals("Amazon Pay", p.merchant)
        assertEquals("9876", p.accountHint)
    }

    @Test
    fun creditFromPerson() {
        val p = parse("Rs 5000 credited to your A/c XX5678 from RAMESH SHARMA. UTR 512398765432")!!
        assertEquals(INCOME, p.type)
        assertEquals(500_000L, p.amountMinor)
        assertEquals("Ramesh Sharma", p.merchant)
        assertEquals("512398765432", p.reference)
    }

    @Test
    fun receivedInApp() {
        val p = parse("You received ₹300 from Priya")!!
        assertEquals(INCOME, p.type)
        assertEquals(30_000L, p.amountMinor)
        assertEquals("Priya", p.merchant)
    }

    @Test
    fun firstWordDecidesWhenBothAppear() {
        val p = parse("Your a/c no. XXXXXXXX1234 is debited for Rs.120.00 on 01-05-26 and credited to a/c no. XXXXXXXX9999 (UPI Ref no 612312312312)")!!
        assertEquals(EXPENSE, p.type)
        assertEquals(12_000L, p.amountMinor)
    }

    @Test
    fun balanceIsNotTheAmount() {
        val p = parse("Avl Bal Rs 12,000.00. Rs 75 debited from A/c XX1111 to blinkit")!!
        assertEquals(7_500L, p.amountMinor)
        assertEquals("Blinkit", p.merchant)
    }

    @Test
    fun salaryCreditWithoutName() {
        val p = parse("INR 45,000.00 credited to A/c no. XX4321 on 01-05-26. Avl Bal INR 52,310.00")!!
        assertEquals(INCOME, p.type)
        assertEquals(4_500_000L, p.amountMinor)
        assertEquals("", p.merchant)
    }

    @Test
    fun refundIsIncome() {
        val p = parse("Refund of Rs 199 from Flipkart has been credited to your account")!!
        assertEquals(INCOME, p.type)
        assertEquals(19_900L, p.amountMinor)
        assertEquals("Flipkart", p.merchant)
    }

    @Test
    fun otpIsIgnored() = assertNull(parse("123456 is your OTP for a txn of Rs 500 at Amazon. Do not share it with anyone."))

    @Test
    fun failedPaymentIsIgnored() = assertNull(parse("Your payment of Rs 250 to Swiggy has failed. Any amount debited will be refunded."))

    @Test
    fun collectRequestIsIgnored() = assertNull(parse("Ravi has requested ₹500 from you on Google Pay"))

    @Test
    fun billIsIgnored() = assertNull(parse("Your credit card bill of Rs 12,345 is due on 15-05-26. Minimum due Rs 600."))

    @Test
    fun offerIsIgnored() = assertNull(parse("Congratulations! You are eligible for a pre-approved loan of Rs 2,00,000. Apply now"))

    @Test
    fun futureDebitIsIgnored() = assertNull(parse("Rs 999 will be debited from your account on 05-06 for Netflix"))

    @Test
    fun noAmountIsIgnored() = assertNull(parse("Money sent successfully to Ravi"))

    @Test
    fun plainChatIsIgnored() = assertNull(parse("Hi, are we meeting at 5?"))

    @Test
    fun tooManyDecimalsAreIgnored() = assertNull(parse("Rs 10.505 debited"))

    @Test
    fun cleanRejectsAccountsAndMasks() {
        assertNull(AlertParser.clean("your account"))
        assertNull(AlertParser.clean("XX1234"))
        assertNull(AlertParser.clean("12345"))
        assertEquals("Zomato", AlertParser.clean("zomato@paytm"))
    }
}
