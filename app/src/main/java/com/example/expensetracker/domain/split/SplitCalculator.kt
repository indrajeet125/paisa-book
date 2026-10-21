package com.example.expensetracker.domain.split

import com.example.expensetracker.domain.model.ExpensePayer
import com.example.expensetracker.domain.model.ExpenseShare
import com.example.expensetracker.domain.model.SharedExpense
import com.example.expensetracker.domain.model.SplitItem
import com.example.expensetracker.domain.model.SplitType
import com.example.expensetracker.domain.money.allocate

/** What the user entered on the split screen. Participant order is preserved for rounding. */
sealed interface SplitInput {
    val type: SplitType

    data class Equal(val personIds: List<String>) : SplitInput {
        override val type get() = SplitType.EQUAL
    }

    data class Exact(val amounts: List<Pair<String, Long>>) : SplitInput {
        override val type get() = SplitType.EXACT
    }

    /** Percentages in basis points; must add up to 10 000 (100 %). */
    data class Percent(val basisPoints: List<Pair<String, Int>>) : SplitInput {
        override val type get() = SplitType.PERCENT
    }

    data class Shares(val weights: List<Pair<String, Int>>) : SplitInput {
        override val type get() = SplitType.SHARES
    }

    /** Equal split of what is left after each person's extra amount, plus that extra. */
    data class Adjustment(val adjustments: List<Pair<String, Long>>) : SplitInput {
        override val type get() = SplitType.ADJUSTMENT
    }

    /**
     * Each item is split equally among its own people; [extraMinor] (tax, tip, service charge, or
     * a negative discount) is shared in proportion to each person's item subtotal.
     * [participants] fixes the order of the resulting shares.
     */
    data class Itemized(val items: List<SplitItem>, val extraMinor: Long, val participants: List<String>) : SplitInput {
        override val type get() = SplitType.ITEMIZED
    }
}

enum class SplitError {
    NON_POSITIVE_TOTAL,
    NO_PARTICIPANTS,
    DUPLICATE_PARTICIPANT,
    NEGATIVE_AMOUNT,
    EXACT_SUM_MISMATCH,
    PERCENT_NOT_100,
    NON_POSITIVE_WEIGHT,
    ADJUSTMENTS_EXCEED_TOTAL,
    /** An item has no amount or nobody sharing it. */
    INVALID_ITEM,
    /** Items plus extra do not add up to the total; difference = total − (items + extra). */
    ITEMS_SUM_MISMATCH,
}

sealed interface SplitResult {
    data class Ok(val shares: List<ExpenseShare>) : SplitResult
    data class Error(val error: SplitError, val differenceMinor: Long = 0) : SplitResult
}

object SplitCalculator {

    fun split(totalMinor: Long, input: SplitInput): SplitResult {
        if (totalMinor <= 0) return SplitResult.Error(SplitError.NON_POSITIVE_TOTAL)
        val ids = when (input) {
            is SplitInput.Equal -> input.personIds
            is SplitInput.Exact -> input.amounts.map { it.first }
            is SplitInput.Percent -> input.basisPoints.map { it.first }
            is SplitInput.Shares -> input.weights.map { it.first }
            is SplitInput.Adjustment -> input.adjustments.map { it.first }
            is SplitInput.Itemized -> input.participants
        }
        if (ids.isEmpty()) return SplitResult.Error(SplitError.NO_PARTICIPANTS)
        if (ids.toSet().size != ids.size) return SplitResult.Error(SplitError.DUPLICATE_PARTICIPANT)

        return when (input) {
            is SplitInput.Equal -> {
                val parts = allocate(totalMinor, ids.map { 1L })
                SplitResult.Ok(ids.zip(parts) { id, amount -> ExpenseShare(id, amount) })
            }

            is SplitInput.Exact -> {
                if (input.amounts.any { it.second < 0 }) return SplitResult.Error(SplitError.NEGATIVE_AMOUNT)
                val diff = totalMinor - input.amounts.sumOf { it.second }
                if (diff != 0L) return SplitResult.Error(SplitError.EXACT_SUM_MISMATCH, diff)
                SplitResult.Ok(input.amounts.map { (id, amount) -> ExpenseShare(id, amount) })
            }

            is SplitInput.Percent -> {
                if (input.basisPoints.any { it.second < 0 }) return SplitResult.Error(SplitError.NEGATIVE_AMOUNT)
                val diff = 10_000L - input.basisPoints.sumOf { it.second.toLong() }
                if (diff != 0L) return SplitResult.Error(SplitError.PERCENT_NOT_100, diff)
                val parts = allocate(totalMinor, input.basisPoints.map { it.second.toLong() })
                SplitResult.Ok(input.basisPoints.zip(parts) { (id, bp), amount -> ExpenseShare(id, amount, percentBp = bp) })
            }

            is SplitInput.Shares -> {
                if (input.weights.any { it.second <= 0 }) return SplitResult.Error(SplitError.NON_POSITIVE_WEIGHT)
                val parts = allocate(totalMinor, input.weights.map { it.second.toLong() })
                SplitResult.Ok(input.weights.zip(parts) { (id, w), amount -> ExpenseShare(id, amount, weight = w) })
            }

            is SplitInput.Adjustment -> {
                if (input.adjustments.any { it.second < 0 }) return SplitResult.Error(SplitError.NEGATIVE_AMOUNT)
                val rest = totalMinor - input.adjustments.sumOf { it.second }
                if (rest < 0) return SplitResult.Error(SplitError.ADJUSTMENTS_EXCEED_TOTAL, rest)
                val parts = allocate(rest, input.adjustments.map { 1L })
                SplitResult.Ok(
                    input.adjustments.zip(parts) { (id, adj), amount ->
                        ExpenseShare(id, amount + adj, adjustmentMinor = adj)
                    }
                )
            }

            is SplitInput.Itemized -> itemized(totalMinor, input)
        }
    }

    private fun itemized(totalMinor: Long, input: SplitInput.Itemized): SplitResult {
        if (input.items.isEmpty()) return SplitResult.Error(SplitError.NO_PARTICIPANTS)
        if (input.items.any { it.amountMinor <= 0 || it.personIds.isEmpty() || it.personIds.any { p -> p !in input.participants } }) {
            return SplitResult.Error(SplitError.INVALID_ITEM)
        }
        val itemsTotal = input.items.sumOf { it.amountMinor }
        val diff = totalMinor - (itemsTotal + input.extraMinor)
        if (diff != 0L) return SplitResult.Error(SplitError.ITEMS_SUM_MISMATCH, diff)
        if (itemsTotal + input.extraMinor <= 0) return SplitResult.Error(SplitError.NON_POSITIVE_TOTAL)

        val subtotal = linkedMapOf<String, Long>().apply { input.participants.forEach { put(it, 0L) } }
        input.items.forEach { item ->
            val people = item.personIds.distinct()
            allocate(item.amountMinor, people.map { 1L }).forEachIndexed { i, part ->
                subtotal[people[i]] = subtotal.getValue(people[i]) + part
            }
        }
        val weights = input.participants.map { subtotal.getValue(it) }
        val extraParts = allocate(kotlin.math.abs(input.extraMinor), weights).map { if (input.extraMinor < 0) -it else it }
        return SplitResult.Ok(
            input.participants.mapIndexed { i, id -> ExpenseShare(id, weights[i] + extraParts[i]) }
        )
    }

    /** Rebuilds the editor input from a saved expense so it reopens exactly as entered. */
    fun inputFrom(expense: SharedExpense): SplitInput = when (expense.splitType) {
        SplitType.EQUAL -> SplitInput.Equal(expense.shares.map { it.personId })
        SplitType.EXACT -> SplitInput.Exact(expense.shares.map { it.personId to it.amountMinor })
        SplitType.PERCENT -> SplitInput.Percent(expense.shares.map { it.personId to (it.percentBp ?: 0) })
        SplitType.SHARES -> SplitInput.Shares(expense.shares.map { it.personId to (it.weight ?: 1) })
        SplitType.ADJUSTMENT -> SplitInput.Adjustment(expense.shares.map { it.personId to (it.adjustmentMinor ?: 0) })
        SplitType.ITEMIZED -> SplitInput.Itemized(expense.items, expense.extraMinor, expense.shares.map { it.personId })
    }
}

enum class ExpenseError {
    EMPTY_DESCRIPTION,
    NON_POSITIVE_TOTAL,
    NO_PAYER,
    PAYER_SUM_MISMATCH,
    SHARE_SUM_MISMATCH,
    NO_PARTICIPANTS,
    DUPLICATE_PERSON,
    ACCOUNT_ON_OTHER_PAYER,
    NOT_A_GROUP_MEMBER,
}

object ExpenseValidator {
    /** Returns every problem with [expense]; empty means it can be saved. */
    fun validate(expense: SharedExpense, selfId: String, groupMemberIds: Collection<String>? = null): List<ExpenseError> {
        val errors = mutableListOf<ExpenseError>()
        if (expense.description.isBlank()) errors += ExpenseError.EMPTY_DESCRIPTION
        if (expense.totalMinor <= 0) errors += ExpenseError.NON_POSITIVE_TOTAL
        if (expense.payers.isEmpty() || expense.payers.any { it.amountMinor <= 0 }) errors += ExpenseError.NO_PAYER
        if (expense.payers.sumOf { it.amountMinor } != expense.totalMinor) errors += ExpenseError.PAYER_SUM_MISMATCH
        if (expense.shares.isEmpty()) errors += ExpenseError.NO_PARTICIPANTS
        if (expense.shares.sumOf { it.amountMinor } != expense.totalMinor ||
            expense.shares.any { it.amountMinor < 0 }
        ) errors += ExpenseError.SHARE_SUM_MISMATCH
        if (expense.payers.map { it.personId }.toSet().size != expense.payers.size ||
            expense.shares.map { it.personId }.toSet().size != expense.shares.size
        ) errors += ExpenseError.DUPLICATE_PERSON
        if (expense.payers.any { it.accountId != null && it.personId != selfId }) errors += ExpenseError.ACCOUNT_ON_OTHER_PAYER
        if (groupMemberIds != null) {
            val people = expense.payers.map { it.personId } + expense.shares.map { it.personId }
            if (people.any { it !in groupMemberIds }) errors += ExpenseError.NOT_A_GROUP_MEMBER
        }
        return errors
    }

    /** Splits a total equally between several payers (used when "multiple people paid equally"). */
    fun equalPayers(totalMinor: Long, personIds: List<String>): List<ExpensePayer> =
        personIds.zip(allocate(totalMinor, personIds.map { 1L })) { id, amount -> ExpensePayer(id, amount) }
}
