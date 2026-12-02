package com.safetrack.app.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

object ShareUtil {
    /** Ouvre la feuille de partage Android (e-mail, WhatsApp, Bluetooth, clé USB…) pour un fichier. */
    fun shareFile(context: Context, file: File, mimeType: String, subject: String, phoneNumbers: List<String> = emptyList()) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            if (phoneNumbers.isNotEmpty()) {
                putExtra(Intent.EXTRA_TEXT, "$subject\nDestinataires autorisés : ${phoneNumbers.joinToString(", ")}")
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(intent, subject).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
