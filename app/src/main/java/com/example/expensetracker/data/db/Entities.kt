package com.example.expensetracker.data.db

enum class AccountType { CASH, BANK, CARD, SAVINGS, OTHER }
enum class TransactionType { INCOME, EXPENSE, TRANSFER, LOAN_GIVEN, LOAN_TAKEN }

data class AccountEntity(
    val id: Long = 0,
    val name: String,
    val type: AccountType = AccountType.CASH,
    val initialBalance: Double = 0.0,
    val currency: String = "INR",
    val icon: String = "💵",
    val color: Int = 0xFF2196F3.toInt(),
    val createdAt: Long = System.currentTimeMillis()
)

data class CategoryEntity(
    val id: Long = 0,
    val name: String,
    val type: TransactionType = TransactionType.EXPENSE, // INCOME or EXPENSE
    val icon: String = "📦",
    val color: Int = 0xFFE53935.toInt(),
    val parentId: Long? = null // null = main category, non-null = subcategory
)

data class TransactionEntity(
    val id: Long = 0,
    val type: TransactionType,
    val amount: Double,
    val date: Long = System.currentTimeMillis(),
    val accountId: Long,
    val toAccountId: Long? = null,       // for Transfer only
    val categoryId: Long? = null,         // for Income/Expense only
    val note: String = "",
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class CategoryTotal(
    val categoryId: Long,
    val total: Double
)
