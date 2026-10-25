package com.example.expensetracker.data.db

import com.example.expensetracker.domain.model.Account
import com.example.expensetracker.domain.model.Category
import com.example.expensetracker.domain.model.ExpensePayer
import com.example.expensetracker.domain.model.ExpenseShare
import com.example.expensetracker.domain.model.FriendGroup
import com.example.expensetracker.domain.model.Person
import com.example.expensetracker.domain.model.Settlement
import com.example.expensetracker.domain.model.SharedExpense
import com.example.expensetracker.domain.model.SplitItem
import com.example.expensetracker.domain.model.SplitType
import com.example.expensetracker.domain.model.Tags
import com.example.expensetracker.domain.model.Transaction
import kotlinx.serialization.json.Json

internal fun AccountEntity.toDomain() = Account(
    id, name, type, groupName, currency, openingBalanceMinor, includeInTotals, archived, sortOrder,
    icon, color, createdAt, updatedAt,
)

internal fun Account.toEntity() = AccountEntity(
    id, name, type, groupName, currency, openingBalanceMinor, includeInTotals, archived, sortOrder,
    icon, color, createdAt, updatedAt,
)

internal fun CategoryEntity.toDomain() = Category(id, name, kind, parentId, icon, color, sortOrder, budgetGroup)

internal fun Category.toEntity() = CategoryEntity(id, name, kind, parentId, icon, color, sortOrder, budgetGroup)

internal fun TransactionEntity.toDomain() = Transaction(
    id, type, amountMinor, currency, date, accountId, toAccountId, toAmountMinor, categoryId, note,
    description, createdAt, updatedAt, deletedAt, receiptPath, worth, Tags.parse(tags), refundOfId, warrantyUntil,
)

internal fun Transaction.toEntity() = TransactionEntity(
    id, type, amountMinor, currency, date, accountId, toAccountId, toAmountMinor, categoryId, note,
    description, createdAt, updatedAt, deletedAt, receiptPath, worth, Tags.join(tags), refundOfId, warrantyUntil,
)

internal fun PersonEntity.toDomain() = Person(id, name, phone, email, isSelf, archived, createdAt, updatedAt)

internal fun Person.toEntity() = PersonEntity(id, name, phone, email, isSelf, archived, createdAt, updatedAt)

internal fun GroupWithMembers.toDomain() = FriendGroup(
    group.id, group.name, group.type, group.simplifyDebts, group.defaultCurrency, memberIds,
    group.archived, group.createdAt, group.updatedAt,
)

internal fun FriendGroup.toEntity() = GroupEntity(
    id, name, type, simplifyDebts, defaultCurrency, archived, createdAt, updatedAt,
)

internal fun SharedExpenseWithDetails.toDomain() = SharedExpense(
    id = expense.id,
    description = expense.description,
    totalMinor = expense.totalMinor,
    currency = expense.currency,
    date = expense.date,
    groupId = expense.groupId,
    categoryId = expense.categoryId,
    notes = expense.notes,
    splitType = expense.splitType,
    receiptPath = expense.receiptPath,
    payers = payers.map { ExpensePayer(it.personId, it.amountMinor, it.accountId) },
    shares = shares.map { ExpenseShare(it.personId, it.amountMinor, it.weight, it.percentBp, it.adjustmentMinor) },
    createdAt = expense.createdAt,
    updatedAt = expense.updatedAt,
    deletedAt = expense.deletedAt,
    items = decodeItems(expense.itemsJson)?.items?.map { SplitItem(it.name, it.amountMinor, it.personIds) }.orEmpty(),
    extraMinor = decodeItems(expense.itemsJson)?.extraMinor ?: 0,
)

internal fun SharedExpense.toEntity() = SharedExpenseEntity(
    id, description, totalMinor, currency, date, groupId, categoryId, notes, splitType, receiptPath,
    createdAt, updatedAt, deletedAt,
    itemsJson = if (splitType == SplitType.ITEMIZED && items.isNotEmpty()) {
        itemsJsonFormat.encodeToString(
            ItemsData.serializer(),
            ItemsData(items.map { ItemData(it.name, it.amountMinor, it.personIds) }, extraMinor),
        )
    } else null,
)

private val itemsJsonFormat = Json { ignoreUnknownKeys = true; encodeDefaults = true }

private fun decodeItems(json: String?): ItemsData? =
    json?.let { runCatching { itemsJsonFormat.decodeFromString(ItemsData.serializer(), it) }.getOrNull() }

internal fun SharedExpense.payerEntities() = payers.map { ExpensePayerEntity(id, it.personId, it.amountMinor, it.accountId) }

internal fun SharedExpense.shareEntities() =
    shares.map { ExpenseShareEntity(id, it.personId, it.amountMinor, it.weight, it.percentBp, it.adjustmentMinor) }

internal fun SettlementEntity.toDomain() = Settlement(
    id, fromPersonId, toPersonId, amountMinor, currency, date, groupId, accountId, note, createdAt,
    updatedAt, deletedAt, isLoan, dueAt, interestBp,
)

internal fun Settlement.toEntity() = SettlementEntity(
    id, fromPersonId, toPersonId, amountMinor, currency, date, groupId, accountId, note, createdAt,
    updatedAt, deletedAt, isLoan, dueAt, interestBp,
)
