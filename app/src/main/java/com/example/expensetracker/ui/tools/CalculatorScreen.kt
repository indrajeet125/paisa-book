package com.example.expensetracker.ui.tools

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.NavKey
import com.example.expensetracker.EditTransaction
import com.example.expensetracker.R
import com.example.expensetracker.ui.common.BackTopBar
import com.example.expensetracker.ui.common.CalculatorPanel
import com.example.expensetracker.ui.common.ExpenseColor

/** Stand-alone calculator; "Add as expense" opens a new entry with the result as its amount. */
@Composable
fun CalculatorScreen(open: (NavKey) -> Unit, onBack: () -> Unit) {
    Scaffold(topBar = { BackTopBar(stringResource(R.string.calculator), onBack) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Spacer(Modifier.weight(1f))
            CalculatorPanel(
                ExpenseColor, start = "", decimals = 2,
                onUse = { result -> onBack(); open(EditTransaction(amount = result)) },
                onClose = onBack,
                useLabel = R.string.add_as_expense,
            )
        }
    }
}
