package com.example.expensetracker.data.files

import android.content.Context
import android.net.Uri

/**
 * Lite build (`-Plite`): no text-recognition library, which saves its native code. The scan button
 * is hidden, so [readLines] is never called; it returns nothing just in case.
 */
@Suppress("UNUSED_PARAMETER")
class ReceiptScanner(context: Context) {

    val isAvailable = false

    suspend fun readLines(uri: Uri): List<String> = emptyList()
}
