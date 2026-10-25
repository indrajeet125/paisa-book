package com.example.expensetracker.ui.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/** A person chosen from the phone's contacts. */
data class PickedContact(val name: String, val phone: String?)

/**
 * Opens the phone's own contact picker. No contacts permission is needed: Android lets the app
 * read only the one contact the user picks, and nothing else in the address book. Returns a
 * function that opens the picker; it returns false when the phone has no contacts app.
 */
@Composable
fun rememberContactPicker(onPicked: (PickedContact) -> Unit): () -> Boolean {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.data?.let { uri -> readContact(context, uri)?.let(onPicked) }
    }
    return {
        try {
            launcher.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI))
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }
}

private fun readContact(context: Context, uri: Uri): PickedContact? = runCatching {
    context.contentResolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use { c ->
        if (!c.moveToFirst()) return@use null
        val name = c.getString(0)?.trim().orEmpty()
        // "+91 98765-43210" → "+919876543210"
        val phone = c.getString(1)?.filterIndexed { i, ch -> ch.isDigit() || (i == 0 && ch == '+') }?.ifEmpty { null }
        if (name.isEmpty() && phone == null) null else PickedContact(name.ifEmpty { phone.orEmpty() }, phone)
    }
}.getOrNull()
