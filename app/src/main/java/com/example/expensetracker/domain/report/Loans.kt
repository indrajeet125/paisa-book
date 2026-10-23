package com.example.expensetracker.domain.report

import com.example.expensetracker.domain.model.Settlement
import java.math.BigDecimal
import java.math.RoundingMode

enum class LoanStatus { NO_DUE_DATE, ON_TIME, DUE_SOON, OVERDUE }

/** A loan recorded through Lend / Borrow, with interest so far and how it stands against its due date. */
data class LoanInfo(
    val loan: Settlement,
    /** True when the owner lent the money (the friend owes it back). */
    val lent: Boolean,
    val interestMinor: Long,
    val status: LoanStatus,
) {
    val totalDueMinor get() = loan.amountMinor + interestMinor
}

object Loans {
    private const val DAY = 24L * 60 * 60 * 1000
    /** A loan counts as "due soon" this many days before its due date. */
    const val DUE_SOON_DAYS = 7

    /**
     * Simple yearly interest on [principalMinor] at [interestBp] basis points (1250 = 12.5 %) for
     * the whole days from [from] to [until], on a 365-day year, rounded half-up to the minor unit.
     */
    fun interest(principalMinor: Long, interestBp: Int, from: Long, until: Long): Long {
        if (interestBp <= 0 || until <= from) return 0
        val days = (until - from) / DAY
        return BigDecimal.valueOf(principalMinor)
            .multiply(BigDecimal.valueOf(interestBp.toLong()))
            .multiply(BigDecimal.valueOf(days))
            .divide(BigDecimal.valueOf(10_000L * 365), 0, RoundingMode.HALF_UP)
            .toLong()
    }

    fun status(dueAt: Long?, now: Long): LoanStatus = when {
        dueAt == null -> LoanStatus.NO_DUE_DATE
        now > dueAt -> LoanStatus.OVERDUE
        dueAt - now <= DUE_SOON_DAYS * DAY -> LoanStatus.DUE_SOON
        else -> LoanStatus.ON_TIME
    }

    /** Open loans between the owner ([selfId]) and [personId], with interest up to [now]. */
    fun withPerson(settlements: List<Settlement>, selfId: String, personId: String, now: Long): List<LoanInfo> =
        settlements
            .filter { it.isLoan && it.deletedAt == null }
            .filter { (it.fromPersonId == selfId && it.toPersonId == personId) || (it.fromPersonId == personId && it.toPersonId == selfId) }
            .map { s ->
                LoanInfo(
                    loan = s,
                    lent = s.fromPersonId == selfId,
                    interestMinor = interest(s.amountMinor, s.interestBp, s.date, now),
                    status = status(s.dueAt, now),
                )
            }
            .sortedWith(compareBy({ it.status != LoanStatus.OVERDUE }, { it.loan.dueAt ?: Long.MAX_VALUE }))
}
