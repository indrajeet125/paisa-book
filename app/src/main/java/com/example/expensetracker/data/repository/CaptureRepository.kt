package com.example.expensetracker.data.repository

import androidx.room.withTransaction
import com.example.expensetracker.data.db.AppDatabase
import com.example.expensetracker.data.db.CapturedAlertEntity
import com.example.expensetracker.domain.capture.Captures
import com.example.expensetracker.domain.capture.ParsedAlert
import com.example.expensetracker.domain.model.CaptureStatus
import com.example.expensetracker.domain.model.CapturedAlert
import com.example.expensetracker.domain.model.newId
import com.example.expensetracker.domain.repository.CaptureRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal fun CapturedAlertEntity.toDomain() =
    CapturedAlert(id, type, amountMinor, currency, merchant, reference, accountHint, source, postedAt, status)

internal fun CapturedAlert.toEntity() =
    CapturedAlertEntity(id, type, amountMinor, currency, merchant, reference, accountHint, source, postedAt, status)

class RoomCaptureRepository(private val db: AppDatabase, private val clock: Clock = System::currentTimeMillis) : CaptureRepository {
    private val dao get() = db.captureDao()

    override fun observePending(): Flow<List<CapturedAlert>> = dao.observePending().map { list -> list.map { it.toDomain() } }

    override suspend fun add(alert: ParsedAlert, source: String, postedAt: Long): Boolean = db.withTransaction {
        require(alert.amountMinor > 0) { "Amount must be greater than zero" }
        dao.deleteHandled(clock() - Captures.KEEP_HANDLED)
        val recent = dao.since(postedAt - Captures.KEEP_HANDLED).map { it.toDomain() }
        if (Captures.isDuplicate(alert, postedAt, recent)) return@withTransaction false
        dao.insert(
            CapturedAlert(
                id = newId(), type = alert.type, amountMinor = alert.amountMinor, currency = alert.currency,
                merchant = alert.merchant, reference = alert.reference, accountHint = alert.accountHint,
                source = source, postedAt = postedAt,
            ).toEntity(),
        )
        true
    }

    override suspend fun setStatus(id: String, status: CaptureStatus) = dao.setStatus(id, status.name)
}
