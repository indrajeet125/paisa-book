package com.example.expensetracker.ui.main

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import com.example.expensetracker.theme.ExpenseTrackerTheme
import com.example.expensetracker.ui.stats.StatsScreen
import com.example.expensetracker.ui.transaction.TransactionScreen

@Composable
fun MainScreen(
    onItemClick: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedItem by remember { mutableStateOf(0) }
    val items = listOf("Transactions", "Stats", "Accounts", "Settings")

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                items.forEachIndexed { index, item ->
                    val iconText = when (item) {
                        "Transactions" -> "📋"
                        "Stats" -> "📊"
                        "Accounts" -> "💳"
                        "Settings" -> "⚙️"
                        else -> "📁"
                    }
                    NavigationBarItem(
                        icon = { Text(iconText, fontSize = 20.sp) },
                        label = { Text(item, fontSize = 11.sp) },
                        selected = selectedItem == index,
                        onClick = { selectedItem = index }
                    )
                }
            }
        }
    ) { innerPadding ->
        when (selectedItem) {
            0 -> TransactionScreen(modifier = Modifier.padding(innerPadding))
            1 -> StatsScreen(modifier = Modifier.padding(innerPadding))
            else -> {
                Text(
                    text = "Coming Soon: ${items[selectedItem]}",
                    modifier = Modifier.padding(innerPadding),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.Gray
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun MainScreenPreview() {
    ExpenseTrackerTheme { MainScreen(onItemClick = {}) }
}

