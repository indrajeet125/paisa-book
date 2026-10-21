package com.example.expensetracker.data.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.expensetracker.domain.model.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Receipt photos live in the app's private `files/receipts` folder; entries store only the file
 * name. Photos are re-encoded to at most [MAX_SIDE] px JPEG so backups stay small.
 */
class ReceiptStore(context: Context) {
    private val resolver = context.contentResolver
    private val dir = File(context.filesDir, "receipts")

    fun file(name: String): File = File(dir, File(name).name) // never allow paths outside the folder

    fun exists(name: String) = file(name).exists()

    /** Copies the picked image into private storage and returns its file name. */
    suspend fun import(uri: Uri): String = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "That file is not an image" }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val bitmap = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw IllegalArgumentException("Could not read the image")
        val name = "${newId()}.jpg"
        file(name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        bitmap.recycle()
        name
    }

    fun write(name: String, bytes: ByteArray) {
        dir.mkdirs()
        file(name).writeBytes(bytes)
    }

    fun read(name: String): ByteArray? = file(name).takeIf { it.exists() }?.readBytes()

    fun delete(name: String) {
        file(name).delete()
    }

    /** Small preview bitmap for display. */
    suspend fun loadPreview(name: String, maxSide: Int = 1200): Bitmap? = withContext(Dispatchers.IO) {
        val f = file(name)
        if (!f.exists()) return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private companion object {
        const val MAX_SIDE = 1600
    }
}
