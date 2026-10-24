package com.example.expensetracker.domain.model

/** Where a captured payment is in the review list. */
enum class CaptureStatus { PENDING, ADDED, IGNORED }

/**
 * A payment read from a bank / UPI alert, waiting for the user to add or ignore it. Holds only
 * what the review list needs, never the alert text.
 */
data class CapturedAlert(
    val id: String = newId(),
    /** [TransactionType.EXPENSE] or [TransactionType.INCOME]. */
    val type: TransactionType,
    val amountMinor: Long,
    val currency: String,
    val merchant: String,
    val reference: String?,
    val accountHint: String?,
    /** Where it came from: an app's package name, or "shared" / "pasted". */
    val source: String,
    val postedAt: Long,
    val status: CaptureStatus = CaptureStatus.PENDING,
)
