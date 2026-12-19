package com.anji.offlineassistant

import android.app.Activity
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract

/**
 * Bridges the system contact picker to the dialer.
 * The user chooses a contact and reviews the number; this activity never places a call.
 */
class ContactCallPickerActivity : Activity() {
    companion object {
        const val EXTRA_CONTACT_NAME = "contact_name"
        private const val REQUEST_PICK_PHONE = 7401
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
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
        if (number.isNullOrBlank()) {
            finish()
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
        } catch (_: Throwable) {
            // If no dialer is installed, do not attempt a direct call as a fallback.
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
