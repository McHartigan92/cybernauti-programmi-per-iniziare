# CyberNautiKit

Il coltellino cyber dei tuoi file, una creazione Cybernauti: PDF, scanner, firma, documenti Word/ODT,
editor di codice, diario e memo in cassaforte. App Android nativa (Kotlin + Jetpack Compose),
tutto offline: nessun account, nessuna statistica. Claude è facoltativo e si usa solo online, su richiesta.

(Il progetto si chiamava KimeraCraft: cartella, package e identificativo dell'app restano invariati
per non interrompere gli aggiornamenti.)

## Funzioni

**Il coltellino (Home)**: un manico che al tocco apre le lame, una per famiglia di strumenti
(PDF, Scanner, Immagini, Documenti, Codice, Diario, Memo, Audio, Claude). Ogni lama apre la sua pagina
di strumenti; ogni strumento apre il file e avvia subito la funzione scelta (es. "Firma", "Dividi").
"Apri qualsiasi file" apre tutto e sceglie lo strumento giusto.

**Scanner documenti**
- Fotografa le pagine e crea un PDF: rilevamento automatico dei bordi, raddrizzamento e filtri
  (scanner Google ML Kit, funziona offline). Senza servizi Google usa la fotocamera, una pagina alla volta.
- Dentro un PDF aperto: "Aggiungi pagine dallo scanner"

**PDF**
- Anteprima pagine in griglia (1, 2 o 3 colonne)
- Organizza le pagine: ruota, sposta, duplica, elimina, estrai in un nuovo PDF (selezione con pressione lunga)
- Dividi in più file: una pagina per file, ogni N pagine o per intervalli (es. `1-3, 4, 5-9`)
- **Modifica testo**: tocchi una riga e la correggi; il vecchio testo viene cancellato davvero (non solo coperto)
- **OCR** sulle scansioni (sul telefono, ML Kit): modifica del testo anche nei PDF scansionati e
  "Rendi ricercabile" (testo invisibile sopra l'immagine per cercare e copiare)
- Annota una pagina: penna, evidenziatore, testo, bianchetto (cancella davvero il testo coperto), zoom
- **Firma**: disegnala una volta, resta salvata sul telefono e la apponi su qualsiasi documento
- **Compila moduli** PDF (campi testo, caselle, scelte, pulsanti radio), anche in modo "definitivo"
- Aggiungi PDF in coda, immagini come pagine, pagina vuota; filigrana, numerazione pagine
- Cerca nel testo, estrai il testo
- Apre PDF protetti da password; "Salva con password" (AES-128)
- Annulla multiplo: l'originale non viene toccato finché non salvi

**Documenti Word (.docx) e LibreOffice (.odt)**
- Anteprima formattata: titoli, grassetto, corsivo, sottolineato, elenchi, tabelle
- Modifica con una barra di formattazione (scrittura leggera: `# titolo`, `**grassetto**`, `- elenco`, `| tabella |`)
- Salva in DOCX o ODT (anche conversione tra i due), esporta in PDF o testo, nuovo documento dalla Home
- Immagini, note e commenti non vengono conservati: l'app avvisa prima di sovrascrivere

**Audio**: apre mp3, m4a, ogg/opus (anche i vocali di WhatsApp), wav, aac, flac, amr…; lettore e
trascrizione di tutto il file, con "Salva nei Memo".

**Scanner**: anche "Scansiona e rendi ricercabile" e "Scansiona in Word" (OCR sul telefono).

**Editor di testo e codice** (stile editor per programmatori; all'apertura chiede sola lettura o modifica)
- Evidenziazione della sintassi per Kotlin, Java, C/C++, C#, JavaScript/TypeScript, Python, Go, Rust,
  Swift, PHP, Ruby, SQL, Shell, JSON, YAML, TOML/INI, CSS, HTML/XML, Markdown
- Numeri di riga, evidenziazione della riga corrente, più file aperti in schede
- Trova e sostituisci (maiuscole/minuscole, espressioni regolari con `$1`), vai alla riga
- Annulla/ripeti, rientro automatico, barra di simboli per programmare dal telefono
- A capo automatico e dimensione del testo regolabili
- Mantiene codifica (UTF-8, UTF-16, Windows-1252, BOM) e fine riga (LF/CRLF) del file originale

**Diario in cassaforte**
- Cartella privata cifrata con la tua password (AES-256-GCM, chiave derivata con PBKDF2): niente resta in chiaro
- Organizzato per giorni e ore

**Memo** (senza password)
- Appunti e vocali con "fissa in alto", "fatto" e promemoria con data e ora
- "Al calendario": aggiunge il memo a uno o più calendari del telefono (Google, Outlook/Exchange, Samsung…)
  con l'avviso scelto; lo aggiorna se lo aggiungi di nuovo e lo toglie se elimini il memo.
  In alternativa apre l'app Calendario con l'evento già compilato
- Note di testo (data e ora modificabili) e note vocali con piccolo lettore
- Trascrizione in italiano (Android 13+) **dal vivo mentre registri**, salvata con il vocale; anche
  per i vocali già registrati. Le sessioni del riconoscitore ripartono da sole, così viene trascritto
  tutto il messaggio. Prima il riconoscimento sul telefono; il servizio online di Google solo se lo autorizzi
- Ricerca in testi e trascrizioni, cambio password, chiusura automatica dopo 1 minuto in secondo piano
- Con Claude collegato: riassunto della giornata, cose da fare, umore

**Claude (facoltativo)**: configurazione guidata (riconosce l'app Claude, apre la pagina delle chiavi,
"Incolla e collega" dagli appunti); riassunti, traduzioni, PDF/scansione → Word, correzioni, aiuto sul codice.
Chiave API cifrata nel telefono; i contenuti partono solo quando scegli un'azione.

**Altro**: Unisci PDF, Immagini → PDF, visualizzatore immagini, "Apri con" e "Condividi" dalle altre app.


## Aggiungere un nuovo formato

Ogni tipo di file è un modulo che implementa `core/DocumentFormat`:

```kotlin
object DocxFormat : DocumentFormat {
    override val id = "docx"
    override val label = "Word"
    override val icon = Icons.Filled.Article
    override val mimeTypes = listOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
    override val extensions = listOf("docx")

    @Composable
    override fun Editor(uri: Uri, name: String, host: EditorHost) { /* schermata */ }
}
```

e si registra in `KimeraApp.onCreate()` con `FormatRegistry.register(DocxFormat)`.
Home, selettore file, "Apri con" e recenti lo usano automaticamente
(per "Apri con" aggiungi il MIME type anche in `AndroidManifest.xml`).

## Struttura

```
app/src/main/java/com/kimera/craft/
├── KimeraApp.kt            registrazione dei formati
├── MainActivity.kt         navigazione, "Apri con"/"Condividi"
├── core/                   DocumentFormat + registro, file, recenti
├── formats/pdf/            workspace (versioni/annulla), operazioni PDFBox, editor, annotazioni, firme, moduli
├── formats/document/       modello documento, lettura/scrittura DOCX e ODT, esportazione PDF
├── formats/text/           editor di codice: sintassi, schede, ricerca, codifiche
├── formats/image/
└── ui/                     home, scanner, tema, dialoghi
```

## Build

Requisiti: JDK 17+, Android SDK 35.

```
./gradlew testDebugUnitTest   # test di PDF, moduli, firme, DOCX/ODT, editor (Robolectric)
./gradlew assembleRelease     # APK ottimizzato: app/build/outputs/apk/release/CyberNautiKit-<versione>.apk
./gradlew assembleDebug       # APK di sviluppo (più grande): .../debug/CyberNautiKit-<versione>-debug.apk
```

Per firmare sempre con la stessa chiave (così ogni nuovo APK si installa come aggiornamento) crea una tua
chiave e mettila in `keystore/kimeracraft-debug.keystore`: la cartella è esclusa da git. Senza chiave la build
funziona lo stesso e firma con la chiave di debug del tuo computer.

Motore PDF: [PdfBox-Android](https://github.com/TomRoush/PdfBox-Android) (Apache 2.0).

## Grafica

Tema scuro nello stile Cybernauti. Font inclusi (licenza SIL Open Font License 1.1):
Unbounded, Space Grotesk e JetBrains Mono, convertiti dai pacchetti `@fontsource-variable`.

## Licenza

CyberNautiKit è software libero: puoi usarlo, studiarlo, modificarlo e distribuirlo secondo i termini della
**GNU General Public License versione 3** (vedi [`LICENSE`](LICENSE)). Se distribuisci una versione modificata,
deve restare libera con la stessa licenza e con il codice sorgente disponibile.
