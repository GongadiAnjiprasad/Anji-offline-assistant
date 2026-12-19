package com.anji.offlineassistant

import android.app.Activity
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract

/**
 * Lets the user choose a saved contact and opens the SMS composer for review.
 * It never sends a message automatically and requests no contacts/SMS permission.
 */
class ContactMessagePickerActivity : Activity() {
    companion object {
        const val EXTRA_MESSAGE_BODY = "message_body"
        private const val REQUEST_PICK_PHONE = 7402
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val body = intent.getStringExtra(EXTRA_MESSAGE_BODY)?.trim().orEmpty()
        if (body.isBlank()) {
            finish()
            return
        }
        val picker = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
        try {
            startActivityForResult(picker, REQUEST_PICK_PHONE)
        } catch (_: Throwable) {
            finish()
        }
    }

    @Deprecated("Deprecated by Android; retained for compatibility with the system ACTION_PICK contract.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_PICK_PHONE) return
        if (resultCode != RESULT_OK) {
            finish()
            return
        }
        val contactUri: Uri = data?.data ?: run { finish(); return }
        val number = resolvePhoneNumber(contactUri)
        val body = intent.getStringExtra(EXTRA_MESSAGE_BODY)?.trim().orEmpty()
        if (number.isNullOrBlank() || body.isBlank()) {
            finish()
            return
        }
        try {
            val compose = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
                .putExtra("sms_body", body)
            startActivity(compose)
        } catch (_: Throwable) {
            // Never send directly or fall back to an unreviewed action.
        } finally {
            finish()
        }
    }

    private fun resolvePhoneNumber(uri: Uri): String? {
        var cursor: Cursor? = null
        return try {
            cursor = contentResolver.query(
                uri,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                null,
                null,
                null
            )
            if (cursor != null && cursor.moveToFirst()) {
                cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER))
                    ?.filter { it.isDigit() || it == '+' }
                    ?.takeIf { it.count(Char::isDigit) >= 5 }
            } else null
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } finally {
            cursor?.close()
        }
    }
}
