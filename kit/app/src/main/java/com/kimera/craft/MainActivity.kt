package com.kimera.craft

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import com.kimera.craft.core.EditorHost
import com.kimera.craft.core.FileUtils
import com.kimera.craft.core.FormatRegistry
import com.kimera.craft.core.RecentFile
import com.kimera.craft.core.RecentFiles
import com.kimera.craft.core.vault.VaultStore
import com.kimera.craft.ui.DiaryScreen
import com.kimera.craft.ui.HomeScreen
import com.kimera.craft.ui.SettingsScreen
import com.kimera.craft.ui.theme.FeatureTheme
import com.kimera.craft.ui.theme.KimeraTheme
import com.kimera.craft.ui.toast

class MainActivity : ComponentActivity() {

    private data class OpenDoc(val uri: Uri, val name: String, val mime: String?, val formatId: String, val action: String? = null)

    private var current by mutableStateOf<OpenDoc?>(null)
    private var showSettings by mutableStateOf(false)
    /** null = chiuso; false = diario; true = memo */
    private var diary by mutableStateOf<Boolean?>(null)
    private var diaryAction by mutableStateOf<String?>(null)
    private var backgroundSince = 0L
    private lateinit var recentStore: RecentFiles
    private var recents by mutableStateOf<List<RecentFile>>(emptyList())

    private val host = object : EditorHost {
        override fun close() {
            current = null
            recents = recentStore.load()
        }

        override fun open(uri: Uri, name: String, mime: String?) = openDocument(uri, name, mime)

        override fun openSettings() {
            showSettings = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        recentStore = RecentFiles(this)
        recents = recentStore.load()
        handleIntent(intent)

        setContent {
            KimeraTheme {
              androidx.compose.foundation.layout.Box {
                val doc = current
                if (doc == null) {
                    HomeScreen(
                        recents = recents,
                        onOpen = { uri, action ->
                            FileUtils.persistPermission(this@MainActivity, uri)
                            openDocument(uri, null, null, action)
                        },
                        onOpenRecent = { r -> openDocument(r.uri, r.name, r.mime) },
                        onRemoveRecent = { r ->
                            recentStore.remove(r.uri)
                            recents = recentStore.load()
                        },
                        onOpenSettings = { showSettings = true },
                        onOpenDiary = { memo, action -> diary = memo; diaryAction = action },
                    )
                } else {
                    val format = FormatRegistry.byId(doc.formatId)!!
                    // key: un nuovo documento riparte con uno stato pulito
                    key(doc.uri) { FeatureTheme(format.accent) { format.Editor(doc.uri, doc.name, host, doc.action) } }
                }
                // le impostazioni si aprono sopra, così l'editor non perde il suo stato
                diary?.let { memo ->
                    DiaryScreen(
                        startOnMemo = memo,
                        startAction = diaryAction,
                        onClose = { diary = null; VaultStore.get(this@MainActivity).lock() },
                        onOpenSettings = { showSettings = true },
                    )
                }
                if (showSettings) SettingsScreen(onClose = { showSettings = false })
              }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        backgroundSince = System.currentTimeMillis()
    }

    override fun onStart() {
        super.onStart()
        // la cassaforte si richiude se l'app resta in secondo piano per più di un minuto
        if (backgroundSince > 0 && System.currentTimeMillis() - backgroundSince > 60_000) VaultStore.get(this).lock()
        backgroundSince = 0
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val uri = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        } ?: return
        openDocument(uri, null, intent?.type)
    }

    private fun openDocument(uri: Uri, knownName: String?, knownMime: String?, action: String? = null) {
        val name = knownName ?: runCatching { FileUtils.displayName(this, uri) }.getOrDefault("documento")
        val mime = runCatching { FileUtils.mimeType(this, uri) }.getOrNull() ?: knownMime
        val format = FormatRegistry.find(mime, name)
        if (format == null) {
            toast("Formato non supportato: ${mime ?: name}")
            return
        }
        recentStore.add(RecentFile(uri, name, mime, System.currentTimeMillis()))
        recents = recentStore.load()
        current = OpenDoc(uri, name, mime, format.id, action)
    }
}
