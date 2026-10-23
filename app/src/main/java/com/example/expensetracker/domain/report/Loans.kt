package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Settlement
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

enum class LoanStatus { NO_DUE_DATE, ON_TIME, DUE_SOON, OVERDUE, REPAID }

/** A loan recorded through Lend / Borrow: what was paid back, interest so far and how it stands against its due date. */
data class LoanInfo(
    val loan: Settlement,
    /** True when the owner lent the money (the friend owes it back). */
    val lent: Boolean,
    /** Principal paid back so far. */
    val repaidMinor: Long,
    /** Interest already covered by repayments. */
    val interestPaidMinor: Long,
    /** Interest built up and not yet paid, up to now. */
    val interestDueMinor: Long,
    val status: LoanStatus,
) {
    val outstandingMinor get() = loan.amountMinor - repaidMinor
    /** All interest so far, paid or not. */
    val interestMinor get() = interestPaidMinor + interestDueMinor
    /** What it takes to close the loan today. */
    val totalDueMinor get() = outstandingMinor + interestDueMinor
}

/**
 * Loans with simple yearly interest. Interest accrues continuously on the principal still
 * outstanding (a 365-day year) and is kept as an exact fraction; it is rounded half-up to the
 * minor unit only when shown or paid, so splitting time into pieces never adds rounding errors.
 *
 * Repayments are the ordinary payments (not loans, not inside a group) from the borrower back to
 * the lender in the same currency. Each goes to the oldest open loan first, paying its interest
 * before its principal, then on to the next loan; anything beyond all loans is a normal settle-up.
 */
object Loans {
    private const val DAY = 24L * 60 * 60 * 1000
    /** A loan counts as "due soon" this many days before its due date. */
    const val DUE_SOON_DAYS = 7
    /** Highest rate accepted: 100 % a year. */
    const val MAX_RATE_BP = 10_000

    /** Interest numerators are in minor units × basis points × milliseconds; this turns them into minor units. */
    private val DENOMINATOR: BigInteger = BigInteger.valueOf(10_000L * 365 * DAY)

    /** Simple yearly interest on [principalMinor] at [interestBp] (1250 = 12.5 %) from [from] to [until], rounded half-up. */
    fun interest(principalMinor: Long, interestBp: Int, from: Long, until: Long): Long {
        if (interestBp <= 0 || until <= from) return 0
        return toMinor(accrual(principalMinor, interestBp, until - from))
    }

    private fun accrual(principalMinor: Long, interestBp: Int, millis: Long): BigInteger =
        BigInteger.valueOf(principalMinor) * BigInteger.valueOf(interestBp.toLong()) * BigInteger.valueOf(millis)

    private fun toMinor(numerator: BigInteger): Long =
        BigDecimal(numerator).divide(BigDecimal(DENOMINATOR), 0, RoundingMode.HALF_UP).longValueExact()

    fun status(dueAt: Long?, now: Long): LoanStatus = when {
        dueAt == null -> LoanStatus.NO_DUE_DATE
        now > dueAt -> LoanStatus.OVERDUE
        dueAt - now <= DUE_SOON_DAYS * DAY -> LoanStatus.DUE_SOON
        else -> LoanStatus.ON_TIME
    }

    /** Running state of one loan while repayments are applied in date order. */
    private class Open(val loan: Settlement) {
        var principal = loan.amountMinor
        var interest: BigInteger = BigInteger.ZERO // exact, see DENOMINATOR
        var interestPaid = 0L
        var accruedTo = loan.date

        fun accrueTo(time: Long) {
            if (time > accruedTo && principal > 0 && loan.interestBp > 0) interest += accrual(principal, loan.interestBp, time - accruedTo)
            if (time > accruedTo) accruedTo = time
        }

        /** Pays interest first, then principal; returns what is left of [amount]. */
        fun pay(amount: Long): Long {
            var left = amount
            val interestNow = toMinor(interest)
            val toInterest = minOf(left, interestNow)
            interest = (interest - BigInteger.valueOf(toInterest) * DENOMINATOR).max(BigInteger.ZERO)
            interestPaid += toInterest
            left -= toInterest
            val toPrincipal = minOf(left, principal)
            principal -= toPrincipal
            return left - toPrincipal
        }

        val closed get() = principal == 0L && toMinor(interest) == 0L
    }

    /** Loans between the owner ([selfId]) and [personId], repayments applied, interest up to [now]; open and overdue first. */
    fun withPerson(settlements: List<Settlement>, selfId: String, personId: String, now: Long): List<LoanInfo> {
        val live = settlements.filter { it.deletedAt == null }
        fun between(from: String, to: String) = live.filter { it.fromPersonId == from && it.toPersonId == to }
        val result = ArrayList<LoanInfo>()
        // Lent: the friend pays back to the owner. Borrowed: the owner pays back to the friend.
        for ((lender, borrower) in listOf(selfId to personId, personId to selfId)) {
            val loans = between(lender, borrower).filter { it.isLoan }
            val repayments = between(borrower, lender).filter { !it.isLoan && it.groupId == null }
            for ((currency, inCurrency) in loans.groupBy { it.currency }) {
                result += settle(inCurrency, repayments.filter { it.currency == currency }, now).map { open ->
                    LoanInfo(
                        loan = open.loan,
                        lent = lender == selfId,
                        repaidMinor = open.loan.amountMinor - open.principal,
                        interestPaidMinor = open.interestPaid,
                        interestDueMinor = toMinor(open.interest),
                        status = if (open.closed) LoanStatus.REPAID else status(open.loan.dueAt, now),
                    )
                }
            }
        }
        return result.sortedWith(
            compareBy<LoanInfo>({ it.status == LoanStatus.REPAID }, { it.status != LoanStatus.OVERDUE }, { it.loan.dueAt ?: Long.MAX_VALUE }, { it.loan.date })
        )
    }

    private fun settle(loans: List<Settlement>, repayments: List<Settlement>, now: Long): List<Open> {
        val open = loans.sortedWith(compareBy({ it.date }, { it.createdAt }, { it.id })).map(::Open)
        for (payment in repayments.sortedWith(compareBy({ it.date }, { it.createdAt }, { it.id }))) {
            var left = payment.amountMinor
            for (loan in open) {
                if (left == 0L) break
                if (loan.loan.date > payment.date || loan.closed) continue
                loan.accrueTo(payment.date)
                left = loan.pay(left)
            }
        }
        open.forEach { it.accrueTo(now) }
        return open
    }

    /**
     * Reads a rate typed as a percentage ("12", "12.5", "1.75") into basis points, exactly.
     * [perMonth] rates are turned into the yearly rate (× 12, as simple interest). Null for
     * malformed input, more than two decimals, or a yearly rate outside 0–100 %.
     */
    fun parseRateBp(text: String, perMonth: Boolean = false): Int? {
        val cleaned = text.trim().replace(',', '.').removeSuffix("%").trim()
        if (cleaned.isEmpty()) return 0
        if (!cleaned.matches(Regex("""\d*\.?\d*""")) || cleaned == ".") return null
        val percent = BigDecimal(if (cleaned.startsWith(".")) "0$cleaned" else cleaned)
        if (percent.stripTrailingZeros().scale() > 2) return null
        val bp = percent.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).toBigIntegerExact()
            .multiply(BigInteger.valueOf(if (perMonth) 12L else 1L))
        return if (bp > BigInteger.valueOf(MAX_RATE_BP.toLong())) null else bp.toInt()
    }

    /** 1250 → "12.5", 1200 → "12", 75 → "0.75". */
    fun formatRate(bp: Int): String = BigDecimal.valueOf(bp.toLong(), 2).stripTrailingZeros().toPlainString()
}
