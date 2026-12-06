package com.kimera.craft.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.activity.result.contract.ActivityResultContract

/** Richiesta per "Salva come": nome file e tipo scelto al momento. */
data class CreateRequest(val name: String, val mime: String)

/**
 * Come ActivityResultContracts.CreateDocument, ma con il MIME type deciso a ogni chiamata.
 * Serve per i file di codice: con un tipo sbagliato alcuni sistemi aggiungono ".txt" al nome.
 */
class CreateAnyDocument : ActivityResultContract<CreateRequest, Uri?>() {
    override fun createIntent(context: Context, input: CreateRequest): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.mime)
            .putExtra(Intent.EXTRA_TITLE, input.name)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = intent?.data

    companion object {
        fun mimeFor(name: String): String {
            val ext = name.substringAfterLast('.', "").lowercase()
            return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }

        fun request(name: String) = CreateRequest(name, mimeFor(name))
    }
}
