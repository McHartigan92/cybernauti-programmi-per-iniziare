package com.kimera.craft.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.graphics.asAndroidBitmap
import com.kimera.craft.core.EditorHost
import com.kimera.craft.core.FormatRegistry
import com.kimera.craft.core.RecentFile
import com.kimera.craft.formats.document.WordFormat
import com.kimera.craft.formats.text.TextFormat
import com.kimera.craft.ui.theme.KimeraTheme
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Salva le schermate principali come PNG se è impostata KIMERA_SHOTS (controllo visivo). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val out = System.getenv("KIMERA_SHOTS")?.let { File(it) }

    private val host = object : EditorHost {
        override fun close() {}
        override fun open(uri: Uri, name: String, mime: String?) {}
        override fun openSettings() {}
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        Thread.sleep(300)
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun fixture(name: String, content: ByteArray): Uri {
        val f = File(out, name).apply { writeBytes(content) }
        return Uri.fromFile(f)
    }

    @Test fun home() {
        assumeTrue(out != null)
        FormatRegistry.register(com.kimera.craft.formats.pdf.PdfFormat)
        FormatRegistry.register(WordFormat)
        FormatRegistry.register(TextFormat)
        compose.setContent {
            KimeraTheme {
                HomeScreen(
                    recents = listOf(
                        RecentFile(Uri.parse("content://x/1"), "Contratto affitto.pdf", "application/pdf", 1763700000000),
                        RecentFile(Uri.parse("content://x/2"), "main.kt", "text/plain", 1763600000000),
                    ),
                    onOpen = { _, _ -> }, onOpenRecent = {}, onRemoveRecent = {},
                )
            }
        }
        shot("home")
    }

    @Test @org.robolectric.annotation.Config(qualifiers = "w400dp-h2600dp")
    fun settings() {
        assumeTrue(out != null)
        compose.setContent { KimeraTheme { SettingsScreen(onClose = {}) } }
        shot("settings")
    }

    @Test fun imageCrop() {
        assumeTrue(out != null)
        val src = File("src/main/res/drawable-nodpi/cn_knife.webp") // percorso relativo al modulo app/
        assumeTrue(src.exists())
        val uri = fixture("foto.webp", src.readBytes())
        compose.setContent {
            KimeraTheme { com.kimera.craft.ui.theme.FeatureTheme(com.kimera.craft.formats.image.ImageFormat.accent) {
                com.kimera.craft.formats.image.ImageFormat.Editor(uri, "foto.webp", host, "crop")
            } }
        }
        Thread.sleep(1500)
        shot("image_crop")
    }

    @Test fun imageEditor() {
        assumeTrue(out != null)
        val src = File("src/main/res/drawable-nodpi/cn_knife.webp") // percorso relativo al modulo app/
        assumeTrue(src.exists())
        val uri = fixture("foto2.webp", src.readBytes())
        compose.setContent {
            KimeraTheme { com.kimera.craft.ui.theme.FeatureTheme(com.kimera.craft.formats.image.ImageFormat.accent) {
                com.kimera.craft.formats.image.ImageFormat.Editor(uri, "foto.webp", host, null)
            } }
        }
        Thread.sleep(1500)
        shot("image")
    }

    @Test fun codeEditor() {
        assumeTrue(out != null)
        val code = """
            package demo

            /** Esempio di evidenziazione */
            fun main(args: Array<String>) {
                val nome = "KimeraCraft" // commento
                for (i in 1..3) {
                    println("Ciao ${'$'}nome ${'$'}i")
                }
                @Suppress("unused") val x = 42
            }
        """.trimIndent()
        val uri = fixture("Main.kt", code.toByteArray())
        compose.setContent { KimeraTheme { com.kimera.craft.ui.theme.FeatureTheme(TextFormat.accent) { TextFormat.Editor(uri, "Main.kt", host, null) } } }
        shot("code")
    }

    @Test fun documentPreview() {
        assumeTrue(out != null)
        val bytes = javaClass.classLoader!!.getResourceAsStream("sample.docx")!!.readBytes()
        val uri = fixture("Relazione.docx", bytes)
        compose.setContent { KimeraTheme { com.kimera.craft.ui.theme.FeatureTheme(WordFormat.accent) { WordFormat.Editor(uri, "Relazione.docx", host, null) } } }
        shot("document")
    }
}
