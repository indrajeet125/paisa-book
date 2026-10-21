package com.example.expensetracker

import android.app.Application
import com.example.expensetracker.data.ExpenseRepository
import com.example.expensetracker.data.db.ExpenseDatabase

class ExpenseTrackerApp : Application() {
    val database by lazy { ExpenseDatabase.getDatabase(this) }
    val repository by lazy { ExpenseRepository(database) }
}
