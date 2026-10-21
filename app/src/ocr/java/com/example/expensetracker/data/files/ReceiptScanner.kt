package com.example.expensetracker.data.files

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

/**
 * Reads the text on a receipt photo entirely on the phone (ML Kit's bundled model; the app's
 * manifest removes the internet permission, so nothing can be uploaded).
 * The lite build (`-Plite`) replaces this file with a stub from `src/lite`.
 */
class ReceiptScanner(private val context: Context) {

    val isAvailable = true

    /** Recognised text as receipt rows, top to bottom, each row's pieces left to right. */
    suspend fun readLines(uri: Uri): List<String> {
        val image = InputImage.fromFilePath(context, uri)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val text = suspendCancellableCoroutine<Text> { cont ->
                recognizer.process(image)
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resumeWithException(it) }
            }
            return toRows(text)
        } finally {
            recognizer.close()
        }
    }

    /**
     * Receipts print names and prices in separate columns, which the recogniser returns as
     * separate lines. Lines whose vertical centres are close are joined into one row.
     */
    private fun toRows(text: Text): List<String> {
        val lines = text.textBlocks.flatMap { it.lines }.filter { it.boundingBox != null }
        if (lines.isEmpty()) return text.text.lines()
        val heights = lines.map { it.boundingBox!!.height() }.sorted()
        val tolerance = heights[heights.size / 2] * 0.6f
        val rows = mutableListOf<MutableList<Text.Line>>()
        lines.sortedBy { it.boundingBox!!.centerY() }.forEach { line ->
            val row = rows.lastOrNull()
            if (row != null && abs(row.first().boundingBox!!.centerY() - line.boundingBox!!.centerY()) <= tolerance) {
                row += line
            } else {
                rows += mutableListOf(line)
            }
        }
        return rows.map { row -> row.sortedBy { it.boundingBox!!.left }.joinToString("  ") { it.text } }
    }
}
