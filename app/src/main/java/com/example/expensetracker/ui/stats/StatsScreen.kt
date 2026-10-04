package com.example.expensetracker.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.expensetracker.ui.components.BudgetProgressBar
import com.example.expensetracker.ui.components.DonutChart
import com.example.expensetracker.ui.components.PieChart
import com.example.expensetracker.ui.components.PieChartData

@Composable
fun StatsScreen(modifier: Modifier = Modifier) {
    var selectedTab by remember { mutableStateOf("Stats") }
    val tabs = listOf("Stats", "Budget", "Summary")

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(16.dp)
    ) {
        // Custom Top Tab Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            tabs.forEach { tab ->
                TextButton(
                    onClick = { selectedTab = tab },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = if (selectedTab == tab) Color(0xFFE53935) else Color.Gray
                    )
                ) {
                    Text(text = tab, fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Content based on tab
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            when (selectedTab) {
                "Stats" -> StatsContent()
                "Budget" -> BudgetContent()
                "Summary" -> SummaryContent()
            }
        }
    }
}

@Composable
fun StatsContent() {
    val dummyPieData = listOf(
        PieChartData("Apparel", 1046.76f, Color(0xFFFF5252)),
        PieChartData("Household", 315.48f, Color(0xFFFF9800)),
        PieChartData("Education", 300.99f, Color(0xFFFFC107)),
        PieChartData("Transportation", 200.00f, Color(0xFFFFEB3B)),
        PieChartData("Gift", 145.36f, Color(0xFF8BC34A)),
        PieChartData("Health", 141.36f, Color(0xFF4CAF50)),
        PieChartData("Culture", 99.99f, Color(0xFF00BCD4))
    )

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text("October 2026", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // Income / Expense summary header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Income", color = Color.Gray, fontSize = 12.sp)
                Text("$ 4,831.89", color = Color(0xFF2196F3), fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Expenses", color = Color.Gray, fontSize = 12.sp)
                Text("$ 2,442.93", color = Color(0xFFE53935), fontWeight = FontWeight.Bold)
            }
        }
        
        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

        // Pie Chart
        Box(modifier = Modifier.size(200.dp)) {
            PieChart(data = dummyPieData, modifier = Modifier.fillMaxSize())
        }
        
        Spacer(modifier = Modifier.height(32.dp))

        // Legend / List
        dummyPieData.forEach { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .background(item.color, shape = androidx.compose.foundation.shape.CircleShape)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(item.categoryName, fontWeight = FontWeight.Medium)
                }
                Text("$${"%.2f".format(item.amount)}", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun BudgetContent() {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text("October 2026", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(modifier = Modifier.height(24.dp))
        
        Text("Remaining (Monthly)", color = Color.Gray, fontSize = 14.sp)
        Text("$ -26.00", color = Color(0xFFE53935), fontSize = 28.sp, fontWeight = FontWeight.Bold)
        
        Spacer(modifier = Modifier.height(32.dp))
        
        BudgetProgressBar("Monthly Total", 816.00f, 790.00f, Color(0xFFFF5252))
        Spacer(modifier = Modifier.height(24.dp))
        BudgetProgressBar("Apparel", 163.51f, 150.00f, Color(0xFFFF5252))
        Spacer(modifier = Modifier.height(24.dp))
        BudgetProgressBar("Food", 232.21f, 250.00f, Color(0xFF2196F3))
        Spacer(modifier = Modifier.height(24.dp))
        BudgetProgressBar("Health", 89.99f, 100.00f, Color(0xFF2196F3))
    }
}

@Composable
fun SummaryContent() {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Overall Summary", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(modifier = Modifier.height(32.dp))
        
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            DonutChart(percentage = 95f, color = Color(0xFF2196F3), title = "Income", modifier = Modifier.size(120.dp))
            DonutChart(percentage = 12f, color = Color(0xFFFF5252), title = "Expenses", modifier = Modifier.size(120.dp))
        }
    }
}
