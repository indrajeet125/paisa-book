package com.example.expensetracker.ui.transaction

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class TransactionType { INCOME, EXPENSE, TRANSFER }

@Composable
fun TransactionScreen(modifier: Modifier = Modifier) {
    var selectedType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var amount by remember { mutableStateOf("0") }
    var selectedDate by remember { mutableStateOf("2026/10/04 (Sun)") }
    var selectedAccount by remember { mutableStateOf("Cash") }
    var selectedCategory by remember { mutableStateOf("Food/Eating out") }
    var noteText by remember { mutableStateOf("") }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }

    val incomeColor = Color(0xFF2196F3)
    val expenseColor = Color(0xFFE53935)
    val transferColor = Color(0xFF4CAF50)

    val accentColor by animateColorAsState(
        targetValue = when (selectedType) {
            TransactionType.INCOME -> incomeColor
            TransactionType.EXPENSE -> expenseColor
            TransactionType.TRANSFER -> transferColor
        },
        animationSpec = tween(300), label = "accentColor"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF5F5F5))
    ) {
        // Header
        TransactionHeader(
            selectedType = selectedType,
            onTypeSelected = { selectedType = it },
            accentColor = accentColor
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Form Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Amount display
                    Text(
                        text = "$ $amount",
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        textAlign = TextAlign.End
                    )

                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(12.dp))

                    // Date Row
                    TransactionFieldRow(
                        label = "Date",
                        value = selectedDate,
                        icon = "📅",
                        accentColor = accentColor
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    // Account Row
                    TransactionFieldRow(
                        label = "Account",
                        value = selectedAccount,
                        icon = "💳",
                        accentColor = accentColor,
                        onClick = { showAccountDialog = true }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    // Category Row (hidden for Transfer)
                    if (selectedType != TransactionType.TRANSFER) {
                        TransactionFieldRow(
                            label = "Category",
                            value = selectedCategory,
                            icon = "🍽️",
                            accentColor = accentColor,
                            onClick = { showCategoryDialog = true }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    } else {
                        // To Account for Transfer
                        TransactionFieldRow(
                            label = "To Account",
                            value = "Bank Account",
                            icon = "🏦",
                            accentColor = accentColor,
                            onClick = { showAccountDialog = true }
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    }

                    // Note Row
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("Note") },
                        placeholder = { Text("Add a note...") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentColor,
                            focusedLabelColor = accentColor
                        ),
                        singleLine = true
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Numpad
            NumPad(
                onDigit = { digit ->
                    if (amount == "0") {
                        if (digit != "0") amount = digit
                    } else {
                        if (amount.replace(".", "").length < 9) {
                            amount += digit
                        }
                    }
                },
                onDot = {
                    if (!amount.contains(".")) amount += "."
                },
                onDelete = {
                    if (amount.length > 1) amount = amount.dropLast(1)
                    else amount = "0"
                },
                onSave = {
                    // TODO: Save transaction to Room DB
                    amount = "0"
                    noteText = ""
                },
                accentColor = accentColor,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // Category Selection Dialog
    if (showCategoryDialog) {
        CategoryPickerDialog(
            selectedType = selectedType,
            onCategorySelected = { selectedCategory = it; showCategoryDialog = false },
            onDismiss = { showCategoryDialog = false }
        )
    }

    // Account Selection Dialog
    if (showAccountDialog) {
        AccountPickerDialog(
            onAccountSelected = { selectedAccount = it; showAccountDialog = false },
            onDismiss = { showAccountDialog = false }
        )
    }
}

@Composable
fun TransactionHeader(
    selectedType: TransactionType,
    onTypeSelected: (TransactionType) -> Unit,
    accentColor: Color
) {
    val types = listOf(
        Triple(TransactionType.INCOME, "Income", Color(0xFF2196F3)),
        Triple(TransactionType.EXPENSE, "Expense", Color(0xFFE53935)),
        Triple(TransactionType.TRANSFER, "Transfer", Color(0xFF4CAF50))
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        types.forEach { (type, label, color) ->
            val isSelected = selectedType == type
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (isSelected) color else color.copy(alpha = 0.1f))
                    .clickable { onTypeSelected(type) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (isSelected) Color.White else color,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
fun TransactionFieldRow(
    label: String,
    value: String,
    icon: String,
    accentColor: Color,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(icon, fontSize = 18.sp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(label, fontSize = 14.sp, color = Color.Gray)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(value, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = accentColor)
            if (onClick != null) {
                Text(" ›", fontSize = 18.sp, color = Color.LightGray)
            }
        }
    }
}

@Composable
fun NumPad(
    onDigit: (String) -> Unit,
    onDot: () -> Unit,
    onDelete: () -> Unit,
    onSave: () -> Unit,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val keys = listOf(
        listOf("7", "8", "9"),
        listOf("4", "5", "6"),
        listOf("1", "2", "3"),
        listOf(".", "0", "⌫")
    )

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            keys.forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { key ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(2f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (key == "⌫") Color(0xFFFFEBEE)
                                    else Color(0xFFF8F8F8)
                                )
                                .clickable {
                                    when (key) {
                                        "⌫" -> onDelete()
                                        "." -> onDot()
                                        else -> onDigit(key)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = key,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (key == "⌫") Color(0xFFE53935) else Color.DarkGray
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Save button
            Button(
                onClick = onSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor)
            ) {
                Text("✓  Save", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@Composable
fun CategoryPickerDialog(
    selectedType: TransactionType,
    onCategorySelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val expenseCategories = listOf(
        "🍽️" to "Food/Eating out",
        "🏠" to "Household",
        "👕" to "Apparel",
        "🚗" to "Transportation",
        "🏥" to "Health",
        "🎓" to "Education",
        "🎁" to "Gift",
        "🎭" to "Culture",
        "💊" to "Medicine",
        "🛒" to "Groceries",
        "📱" to "Electronics",
        "✈️" to "Travel"
    )
    val incomeCategories = listOf(
        "💼" to "Salary",
        "🏢" to "Business",
        "📈" to "Investments",
        "🎁" to "Gift Received",
        "💰" to "Freelance",
        "🏠" to "Rental Income"
    )
    val categories = if (selectedType == TransactionType.INCOME) incomeCategories else expenseCategories

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Category", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                categories.forEach { (emoji, name) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onCategorySelected("$emoji $name") }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(emoji, fontSize = 22.sp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(name, fontSize = 15.sp)
                    }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun AccountPickerDialog(
    onAccountSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val accounts = listOf(
        "💵" to "Cash",
        "🏦" to "Bank Account",
        "💳" to "Credit Card",
        "💳" to "Debit Card",
        "💰" to "Savings",
        "👛" to "Pocket Money"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Account", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                accounts.forEach { (emoji, name) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAccountSelected("$emoji $name") }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(emoji, fontSize = 22.sp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(name, fontSize = 15.sp)
                    }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
