package com.kimera.craft.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File

object FileUtils {

    fun displayName(context: Context, uri: Uri): String {
        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0)?.let { return it } }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "documento"
    }

    fun mimeType(context: Context, uri: Uri): String? = context.contentResolver.getType(uri)

    fun copyToFile(context: Context, uri: Uri, dest: File) {
        dest.parentFile?.mkdirs()
        val input = context.contentResolver.openInputStream(uri) ?: error("Impossibile leggere il file")
        input.use { i -> dest.outputStream().use { o -> i.copyTo(o) } }
    }

    /** Sovrascrive il contenuto di [uri] con [file]. */
    fun writeToUri(context: Context, file: File, uri: Uri) {
        val out = context.contentResolver.openOutputStream(uri, "wt")
            ?: context.contentResolver.openOutputStream(uri)
            ?: error("Impossibile scrivere il file")
        out.use { o -> file.inputStream().use { i -> i.copyTo(o) } }
    }

    fun canWrite(context: Context, uri: Uri): Boolean =
        context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission } ||
            context.checkUriPermission(
                uri, android.os.Process.myPid(), android.os.Process.myUid(),
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Prova a conservare l'accesso al file anche dopo il riavvio dell'app. */
    fun persistPermission(context: Context, uri: Uri) {
        val rw = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { context.contentResolver.takePersistableUriPermission(uri, rw) }
            .recoverCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
    }

    fun share(context: Context, file: File, name: String, mime: String) {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val shared = File(dir, name)
        file.copyTo(shared, overwrite = true)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", shared)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Condividi").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Crea un nuovo file nella cartella scelta con il selettore cartelle di sistema. */
    fun createInTree(context: Context, tree: Uri, name: String, mime: String): Uri {
        val parent = android.provider.DocumentsContract.buildDocumentUriUsingTree(
            tree, android.provider.DocumentsContract.getTreeDocumentId(tree),
        )
        return android.provider.DocumentsContract.createDocument(context.contentResolver, parent, mime, name)
            ?: error("Impossibile creare $name")
    }

    fun baseName(name: String): String = name.substringBeforeLast('.', name)

    /** Cartella di lavoro temporanea, unica per ogni documento aperto. */
    fun newWorkDir(context: Context, prefix: String): File =
        File(context.cacheDir, "work/$prefix-${System.nanoTime()}").apply { mkdirs() }
}
