package com.example.expensetracker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class PieChartData(
    val categoryName: String,
    val amount: Float,
    val color: Color
)

@Composable
fun PieChart(
    data: List<PieChartData>,
    modifier: Modifier = Modifier
) {
    val totalAmount = data.sumOf { it.amount.toDouble() }.toFloat()
    if (totalAmount == 0f) return

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            var startAngle = -90f
            
            data.forEach { item ->
                val sweepAngle = (item.amount / totalAmount) * 360f
                drawArc(
                    color = item.color,
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = true,
                    size = Size(size.width, size.height)
                )
                startAngle += sweepAngle
            }
        }
    }
}

@Composable
fun BudgetProgressBar(
    categoryName: String,
    spent: Float,
    limit: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    val overBudget = spent > limit
    val progress = if (limit > 0) (spent / limit).coerceIn(0f, 1f) else 0f
    val remaining = limit - spent

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = categoryName, fontSize = 14.sp, color = Color.Gray)
            Text(
                text = if (overBudget) "-$${"%.2f".format(-remaining)}" else "$${"%.2f".format(remaining)}",
                fontSize = 14.sp,
                color = if (overBudget) Color(0xFFE53935) else Color.Gray
            )
        }
        
        Spacer(modifier = Modifier.height(4.dp))
        
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "$${"%.2f".format(spent)}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(text = "$${"%.2f".format(limit)}", fontSize = 12.sp, color = Color.LightGray)
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFFF0F0F0))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = progress)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (overBudget) Color(0xFFE53935) else color)
            )
        }
    }
}

@Composable
fun DonutChart(
    percentage: Float,
    color: Color,
    title: String,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 24f
            
            // Background circle
            drawArc(
                color = color.copy(alpha = 0.2f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            
            // Foreground circle
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = (percentage / 100f) * 360f,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = "${percentage.toInt()}%", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text(text = title, fontSize = 12.sp, color = Color.Gray)
        }
    }
}
