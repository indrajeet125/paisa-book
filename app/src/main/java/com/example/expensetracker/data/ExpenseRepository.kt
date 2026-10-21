package com.example.expensetracker.data

import com.example.expensetracker.data.db.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class ExpenseRepository(private val db: ExpenseDatabase) {

    // --- Accounts ---
    fun getAllAccounts(): Flow<List<AccountEntity>> = db.dataVersion.map {
        withContext(Dispatchers.IO) {
            db.getAllAccounts()
        }
    }.flowOn(Dispatchers.IO)

    fun getAccountBalance(accountId: Long): Flow<Double> = db.dataVersion.map {
        withContext(Dispatchers.IO) {
            val accounts = db.getAllAccounts()
            val initial = accounts.find { it.id == accountId }?.initialBalance ?: 0.0
            val txs = db.getAllTransactions()
            var sum = initial
            for (tx in txs) {
                if (tx.accountId == accountId) {
                    when (tx.type) {
                        TransactionType.INCOME -> sum += tx.amount
                        TransactionType.EXPENSE, TransactionType.LOAN_GIVEN -> sum -= tx.amount
                        TransactionType.TRANSFER -> sum -= tx.amount
                        TransactionType.LOAN_TAKEN -> sum += tx.amount
                    }
                }
                if (tx.toAccountId == accountId && tx.type == TransactionType.TRANSFER) {
                    sum += tx.amount
                }
            }
            sum
        }
    }.flowOn(Dispatchers.IO)

    suspend fun insertAccount(account: AccountEntity): Long = withContext(Dispatchers.IO) {
        db.insertAccount(account)
    }

    // --- Categories ---
    fun getAllCategories(): Flow<List<CategoryEntity>> = db.dataVersion.map {
        withContext(Dispatchers.IO) {
            db.getAllCategories()
        }
    }.flowOn(Dispatchers.IO)

    fun getMainCategories(): Flow<List<CategoryEntity>> = db.dataVersion.map {
        withContext(Dispatchers.IO) {
            db.getAllCategories().filter { it.parentId == null }
        }
    }.flowOn(Dispatchers.IO)

    fun getSubcategories(parentId: Long): Flow<List<CategoryEntity>> = db.dataVersion.map {
        withContext(Dispatchers.IO) {
            db.getAllCategories().filter { it.parentId == parentId }
        }
    }.flowOn(Dispatchers.IO)

    // --- Transactions ---
    fun getAllTransactions(): Flow<List<TransactionEntity>> = db.dataVersion.map {
        withContext(Dispatchers.IO) {
            db.getAllTransactions()
        }
    }.flowOn(Dispatchers.IO)

    suspend fun insertTransaction(transaction: TransactionEntity): Long = withContext(Dispatchers.IO) {
        db.insertTransaction(transaction)
    }

    suspend fun deleteTransaction(id: Long): Boolean = withContext(Dispatchers.IO) {
        db.deleteTransaction(id)
    }

    fun getCategoryTotals(): Flow<List<CategoryTotal>> = db.dataVersion.map {
        withContext(Dispatchers.IO) {
            db.getCategoryTotals()
        }
    }.flowOn(Dispatchers.IO)
}
