package com.kimera.craft.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.io.File

/** Risultato di una scansione: un PDF già pronto oppure delle foto da impaginare. */
sealed interface ScanResult {
    data class Pdf(val uri: Uri, val pages: Int) : ScanResult
    data class Photos(val uris: List<Uri>) : ScanResult
}

class DocumentScannerLauncher internal constructor(private val start: () -> Unit) {
    fun launch() = start()
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Scanner documenti: usa lo scanner di Google (ritaglio automatico dei bordi, raddrizzamento, filtri)
 * e, se non è disponibile sul telefono, scatta foto con la fotocamera una pagina alla volta.
 */
@Composable
fun rememberDocumentScanner(onResult: (ScanResult) -> Unit): DocumentScannerLauncher {
    val context = LocalContext.current
    val photos = remember { mutableStateListOf<Uri>() }
    var pendingPhoto by remember { mutableStateOf<Uri?>(null) }
    var askMore by remember { mutableStateOf(false) }

    val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val scan = GmsDocumentScanningResult.fromActivityResultIntent(res.data) ?: return@rememberLauncherForActivityResult
        val pdf = scan.pdf
        when {
            pdf != null -> onResult(ScanResult.Pdf(pdf.uri, pdf.pageCount))
            !scan.pages.isNullOrEmpty() -> onResult(ScanResult.Photos(scan.pages!!.map { it.imageUri }))
        }
    }

    fun newPhotoUri(): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val f = File(dir, "scan-${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.files", f)
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingPhoto
        pendingPhoto = null
        if (ok && uri != null) photos += uri
        if (photos.isNotEmpty()) askMore = true
    }

    fun takePhoto() {
        val uri = newPhotoUri()
        pendingPhoto = uri
        try {
            camera.launch(uri)
        } catch (e: Exception) {
            context.toast("Nessuna app fotocamera disponibile")
        }
    }

    if (askMore) {
        ConfirmDialog(
            title = "${photos.size} ${if (photos.size == 1) "pagina scansionata" else "pagine scansionate"}",
            message = "Vuoi aggiungere un'altra pagina o creare il PDF?",
            confirm = "Crea PDF",
            dismissLabel = "Altra pagina",
            onDismiss = { askMore = false; takePhoto() },
            onDismissRequest = {},
            onConfirm = {
                askMore = false
                val list = photos.toList()
                photos.clear()
                onResult(ScanResult.Photos(list))
            },
        )
    }

    return remember {
        DocumentScannerLauncher {
            val activity = context.findActivity()
            val options = GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                .setPageLimit(100)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build()
            if (activity == null) {
                photos.clear(); takePhoto()
                return@DocumentScannerLauncher
            }
            GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
                .addOnSuccessListener { sender -> scanLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
                .addOnFailureListener {
                    // Servizi Google non disponibili: fotocamera semplice
                    context.toast("Scanner automatico non disponibile: uso la fotocamera")
                    photos.clear()
                    takePhoto()
                }
        }
    }
}
