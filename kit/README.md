# Cybernauti Kit

Il coltellino dei tuoi file, una creazione [Cybernauti](https://www.cybernauti.it): PDF, scanner, firma,
documenti Word/ODT, editor di codice, diario e memo in cassaforte. App Android nativa (Kotlin + Jetpack Compose),
offline di base: nessun account, nessuna statistica.

> **Cosa usa internet, e solo se lo chiedi tu.** L'IA online (Claude o un'altra) parte solo quando scegli un'azione.
> Alcune funzioni usano i servizi Google del telefono (Google ML Kit): scanner con bordi automatici, OCR, togli sfondo,
> IA del telefono. Lavorano sul telefono, ma la prima volta Google Play può dover scaricare il modello; sono tutte
> facoltative e, se il telefono non ha i servizi Google, l'app usa un'alternativa (es. la fotocamera, una pagina alla volta)
> o non mostra la funzione. Il riconoscimento vocale online di Google si usa solo se lo autorizzi.

> **Nome tecnico.** L'app è nata come *KimeraCraft* e poi *CyberNautiKit*. Il package (`com.kimera.craft`),
> il nome del progetto Gradle e il file APK (`CyberNautiKit-<versione>.apk`) restano quelli, così le versioni
> già installate si aggiornano senza perdere dati.

**In breve**

| | |
|---|---|
| A chi serve | A chi vuole un'app sola per i file di tutti i giorni, senza pubblicità e senza account. A chi vuole imparare come è fatta un'app Android vera, o costruirsi la propria partendo da qui. |
| Requisiti telefono | Android 9 (API 28) o più recente. Alcune funzioni chiedono Android 13+ (trascrizione dal vivo) o i servizi Google (scanner automatico, OCR, IA del telefono). |
| Stato | Versione 0.11.0-demo: sperimentale, in prova su pochi telefoni. |
| Licenza | GNU GPL versione 3 ([`LICENSE`](LICENSE)) |
| Come è nata | Guida passo passo: [«La tua app su misura, con l'AI»](https://www.cybernauti.it/guide/app-su-misura/) |

## Funzioni

**Il coltellino (Home)**: un manico che al tocco apre le lame, una per famiglia di strumenti
(PDF, Scanner, Immagini, Documenti, Codice, Diario, Memo, Audio, Claude). Ogni lama apre la sua pagina
di strumenti; ogni strumento apre il file e avvia subito la funzione scelta (es. "Firma", "Dividi").
"Apri qualsiasi file" apre tutto e sceglie lo strumento giusto.

**Scanner documenti**
- Fotografa le pagine e crea un PDF: rilevamento automatico dei bordi, raddrizzamento e filtri
  (scanner Google ML Kit, facoltativo: lavora sul telefono, il modello arriva da Google Play). Senza servizi Google usa la fotocamera, una pagina alla volta.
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


## Compilare e provare

Requisiti: **JDK 17** o più recente, **Android SDK 35** (lo installa Android Studio). Dalla cartella `kit/`:

```bash
./gradlew testDebugUnitTest   # test di PDF, moduli, firme, DOCX/ODT, editor, cassaforte (Robolectric, girano sul PC)
./gradlew assembleDebug       # APK di sviluppo: app/build/outputs/apk/debug/CyberNautiKit-<versione>-debug.apk
./gradlew assembleRelease     # APK ottimizzato: app/build/outputs/apk/release/CyberNautiKit-<versione>.apk
```

Su Windows usa `gradlew.bat` al posto di `./gradlew`. L'APK si installa sul telefono copiandolo e aprendolo
(bisogna permettere "installa app sconosciute") oppure con `adb install`.

**La chiave di firma non è nel repository.** Android accetta un aggiornamento solo se è firmato con la stessa
chiave della versione installata. Se vuoi firmare sempre con la stessa chiave, creane una tua:

```bash
keytool -genkeypair -v -keystore keystore/kimeracraft-debug.keystore -alias androiddebugkey \
  -keyalg RSA -keysize 2048 -validity 10000 -storepass android -keypass android -dname "CN=Android Debug"
```

La cartella `keystore/` è esclusa da git (vedi `.gitignore`): non caricare mai la tua chiave su GitHub.
Senza chiave la build funziona lo stesso e usa la chiave di debug del tuo computer (`build.gradle.kts`, righe 19-36).
Le password `android` sono quelle standard delle chiavi di *debug*: per una versione da distribuire usa una chiave
con password vera, letta da variabili d'ambiente e mai scritta nel codice.

## Aggiungere un nuovo formato

Ogni tipo di file è un modulo che implementa `core/DocumentFormat`:

```kotlin
object DocxFormat : DocumentFormat {
    override val id = "docx"                 // identificativo stabile
    override val label = "Word"              // nome mostrato
    override val icon = Icons.Filled.Article // icona
    override val mimeTypes = listOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
    override val extensions = listOf("docx") // usate quando il MIME type non è affidabile

    @Composable
    override fun Editor(uri: Uri, name: String, host: EditorHost, action: String?) { /* schermata */ }
}
```

e si registra in `KimeraApp.onCreate()` con `FormatRegistry.register(DocxFormat)`.
Home, selettore file, "Apri con" e recenti lo usano automaticamente
(per "Apri con" aggiungi il MIME type anche in `AndroidManifest.xml`).

## Il codice spiegato, file per file

Il codice è commentato in italiano dentro i file: qui trovi la mappa, cosa fa ogni file e, per i file
principali, cosa fa ogni blocco. Tutti i percorsi partono da `app/src/main/java/com/kimera/craft/`.

### Come gira l'app (il percorso di un file)

1. **Avvio**: Android crea `KimeraApp`, che prepara PDFBox e registra i formati (PDF, Word, Immagini, Audio, Testo).
2. **Home**: `MainActivity` mostra `HomeScreen` (il coltellino). Ogni lama apre una pagina di strumenti.
3. **Scelta del file**: il selettore di sistema restituisce un `Uri` (un indirizzo del file, non un percorso).
   `MainActivity.openDocument` ne legge nome e tipo, chiede a `FormatRegistry` chi lo sa aprire e lo salva nei recenti.
4. **Editor**: si apre l'editor del formato (`format.Editor(...)`), con l'eventuale strumento già scelto
   (`action`, per esempio `"sign"` per la firma).
5. **Salvataggio**: l'editor lavora su una copia nella cartella privata dell'app e scrive sul file originale
   solo quando salvi (`FileUtils.writeToUri`).

### Radice

| File | Cosa fa |
|---|---|
| `KimeraApp.kt` | Classe `Application`: parte per prima. Riga 15: `PDFBoxResourceLoader.init` carica i font e le risorse di PDFBox. Righe 19-23: registra i cinque formati nel `FormatRegistry`. |
| `MainActivity.kt` | L'unica schermata Android. **Stato** (righe 30-39): documento aperto (`current`), impostazioni, diario/memo, recenti. **`host`** (righe 41-52): i servizi offerti agli editor (chiudi, apri un altro file, apri impostazioni). **`onCreate`** (righe 54-101): barre di sistema trasparenti, carica i recenti, gestisce l'intent di apertura e disegna Home oppure l'editor; diario e impostazioni si aprono *sopra*, così l'editor non perde il lavoro. **`onStop`/`onStart`** (righe 103-113): se l'app resta in secondo piano più di un minuto la cassaforte si richiude. **`handleIntent`** (righe 120-127): "Apri con" (`ACTION_VIEW`) e "Condividi" (`ACTION_SEND`) dalle altre app. **`openDocument`** (righe 129-140): nome, tipo, formato giusto, recenti, apertura. |

### `core/`: i servizi comuni

| File | Cosa fa |
|---|---|
| `DocumentFormat.kt` | Il contratto dei formati. `EditorHost`: cosa l'app offre a un editor. `DocumentFormat`: id, nome, icona, colore della lama, MIME type ed estensioni; `matches()` decide se un file è suo guardando prima il MIME type (anche con jolly tipo `image/*`) e poi l'estensione. `FormatRegistry`: l'elenco dei formati, con `find()` (chi apre questo file?) e `allMimeTypes` (per il selettore di sistema). |
| `FileUtils.kt` | Operazioni sui file via `ContentResolver`: nome visibile (`displayName`), tipo (`mimeType`), copia in un file locale (`copyToFile`), scrittura sul file dell'utente (`writeToUri`, modalità `"wt"` = sovrascrivi), permesso persistente per riaprirlo dai recenti (`persistPermission`), condivisione tramite `FileProvider` (`share`), creazione in una cartella scelta (`createInTree`), cartelle di lavoro temporanee (`newWorkDir`). |
| `Contracts.kt` | `CreateAnyDocument`: come il "Salva come" di Android ma con il tipo deciso a ogni chiamata, così un file `.kt` non diventa `.kt.txt`. |
| `RecentFiles.kt` | I file recenti, salvati come JSON nelle preferenze dell'app: `load`, `add` (in cima, senza doppioni), `remove`. |
| `ai/Ai.kt` | L'IA facoltativa. `AiRequest` (istruzioni + testo + PDF allegato). `AiProvider`: le IA supportate (telefono, Claude, ChatGPT, Gemini, Mistral, OpenRouter, Groq, IA locale sul PC) con indirizzo e modello di default. `AiSettings`: quale IA usare, chiavi cifrate con `SecretBox`. `Ai`: smista la richiesta all'IA scelta e verifica il collegamento. `OpenAiCompat`: client per tutte le IA che parlano il protocollo `chat/completions`, con risposta in streaming. |
| `ai/ClaudeClient.kt` | Client di Claude con l'SDK ufficiale Anthropic per Java: invio di testo e PDF, risposta man mano che arriva, verifica della chiave con una chiamata gratuita (informazioni sul modello), messaggi d'errore comprensibili (chiave sbagliata, credito finito, modello non disponibile). |
| `ai/ClaudeSettings.kt` | Dove sta la chiave di Claude: cifrata, esclusa dai backup, inviata solo ad Anthropic quando usi una funzione. |
| `ai/SecretBox.kt` | Cifra le chiavi API con una chiave AES-GCM generata nel **Keystore di Android** (righe 34-45): la chiave di cifratura non esce mai dal chip di sicurezza del telefono. Il testo salvato è `iv:datiCifrati` in Base64. |
| `ai/DeviceAi.kt` | L'IA dentro il telefono (Gemini Nano tramite AICore e ML Kit GenAI): niente internet, niente chiavi; controlla se il telefono la supporta e, se serve, la scarica. |
| `calendar/PhoneCalendars.kt` | Legge i calendari del telefono (Google, Outlook, Samsung…) e aggiunge, aggiorna o toglie l'evento di un memo con il promemoria scelto, tramite `CalendarContract` di Android. |
| `vault/Vault.kt` | Il modello dei dati di Diario e Memo. `VaultEntry`: testo o vocale, trascrizione, fissato, fatto, scadenza, eventi del calendario collegati, con conversione da/verso JSON. `EntryStore`: l'interfaccia comune. `VaultStore`: la cassaforte cifrata. `setup` crea sale casuale e chiave dalla password e salva solo un "controllo" cifrato (mai la password); `unlock` rideriva la chiave e verifica il controllo; la chiave resta solo in memoria e `lock()` la cancella. |
| `vault/VaultCrypto.kt` | La crittografia. Chiave AES-256 derivata dalla password con **PBKDF2-HMAC-SHA256, 150.000 iterazioni** (`deriveKey`). Ogni dato è cifrato con **AES-GCM** e un IV casuale di 12 byte (`encrypt`/`decrypt`): se la password è sbagliata o il file è stato alterato, la decifratura fallisce. `encryptStream` cifra i file grandi (i vocali) a blocchi da 256 KB, ognuno con il suo IV, dopo l'intestazione `NKV1`. |
| `vault/MemoStore.kt` | L'archivio dei Memo, senza password ma nella cartella privata dell'app, esclusa dai backup. |
| `voice/VoiceRecorder.kt` | Registra dal microfono in WAV 16 kHz mono 16 bit, il formato che il riconoscimento vocale legge direttamente. |
| `voice/AudioDecoder.kt` | `AudioDecoder` trasforma qualsiasi audio (mp3, m4a, ogg/opus dei vocali WhatsApp, flac, amr…) in PCM 16 kHz con `MediaExtractor` e `MediaCodec`. `Resampler` cambia la frequenza di campionamento a pezzi, senza tenere tutto in memoria. |
| `voice/Transcriber.kt` | La trascrizione. `LiveTranscriber` passa l'audio al riconoscimento vocale di Android mentre registri e, quando il riconoscitore chiude la sessione (pause lunghe, limiti interni), ne apre subito un'altra che riparte dal punto giusto: così viene trascritto tutto. Prima prova il riconoscimento sul telefono; quello online di Google solo se lo autorizzi. `Transcriber` fa lo stesso sui vocali già salvati. |

### `formats/pdf/`: il PDF

| File | Cosa fa |
|---|---|
| `PdfFormat.kt` | Registra il formato PDF e apre `PdfEditorScreen`. |
| `PdfWorkspace.kt` | Il cuore dell'annulla. Ogni modifica (`edit`) apre la versione corrente con PDFBox, applica il blocco di codice e salva una **nuova versione** `vN.pdf` nella cartella di lavoro: l'originale resta intatto finché non salvi e "Annulla" torna alla versione precedente (`undo`). `render` disegna le pagine con il `PdfRenderer` di Android e tiene una piccola cache di anteprime; `load` usa memoria mista (RAM fino a 64 MB, poi disco) per i PDF grandi. |
| `PdfOps.kt` | Le operazioni sulle pagine con PDFBox: ruota, elimina, riordina, sposta, duplica, pagina vuota, aggiungi un PDF in coda, estrai pagine, dividi per intervalli (`parseRanges("1-3, 4")`) o ogni N pagine, immagini come pagine, filigrana, numeri di pagina, ricerca ed estrazione del testo, salvataggio con password AES-128. |
| `PdfEditorScreen.kt` | La schermata del PDF: caricamento (anche con password), griglia delle pagine a 1-3 colonne, selezione con pressione lunga, barra degli strumenti, dialoghi (filigrana, password, dividi, cerca), salvataggio e "Salva come". In fondo `PDF_ACTIONS` elenca gli strumenti che la lama del coltellino può avviare subito. |
| `PageAnnotateScreen.kt` | Annotazioni su una pagina: modifica testo, penna, evidenziatore, testo, firma, bianchetto, zoom e spostamento. I segni sono salvati in coordinate 0..1 e poi scritti nel PDF. |
| `Marks.kt` | I tipi di segno (tratto di penna, riquadro evidenziatore/bianchetto, testo, immagine della firma) in coordinate normalizzate, indipendenti dalla risoluzione. |
| `PdfTextLines.kt` | `PdfTextLines` trova le righe di testo di una pagina con posizione e dimensione (dal PDF o, nelle scansioni, dall'OCR): servono per "tocca una riga e correggila". `PdfRedact` **cancella davvero** il testo sotto il bianchetto: svuota le istruzioni che lo disegnano nel contenuto della pagina, così non si ritrova cercando o copiando. |
| `ScanOcr.kt` | OCR sul telefono con ML Kit: riconosce il testo di ogni pagina scansionata e ricostruisce i paragrafi (per "Scansiona in Word" e "Rendi ricercabile"). |
| `PdfForms.kt` | Legge e compila i moduli PDF (AcroForm): campi di testo, caselle, scelte, pulsanti radio; con "definitivo" i campi diventano testo fisso. |
| `FormFillScreen.kt` | L'elenco dei campi del modulo, da compilare uno per uno. |
| `Signatures.kt` | `SignatureStore` salva le firme come PNG trasparenti nel telefono, per riusarle su qualsiasi documento. `SignaturePadDialog` è il riquadro dove disegnarle. |

### `formats/document/`: Word e LibreOffice

| File | Cosa fa |
|---|---|
| `DocModel.kt` | Il modello comune del documento, indipendente dal formato: `Run` (pezzo di testo con grassetto/corsivo/sottolineato), `Block` (paragrafo, titolo, elenco, tabella), `DocModel` con l'elenco `lost` di ciò che il file aveva e il modello non conserva (immagini, note). `Markup` converte da/verso la scrittura leggera usata nell'editor (`# titolo`, `**grassetto**`, `- elenco`, `\| cella \|`). |
| `DocxIO.kt` | Legge e scrive i `.docx`: un DOCX è uno zip di file XML. `readZip` estrae solo le parti utili, `parser` le legge con `XmlPullParser`, la scrittura ricrea lo zip minimo valido (`document.xml`, stili, numerazione). `xmlEscape` protegge i caratteri speciali. |
| `OdtIO.kt` | Lo stesso per gli `.odt` di LibreOffice (zip con `content.xml` e `styles.xml`). |
| `DocPdf.kt` | Impagina il documento in un PDF A4 con il motore di testo di Android (tutte le lingue ed emoji). |
| `WordFormat.kt` | La schermata: anteprima formattata, modifica con barra di formattazione (titoli, elenchi, grassetto, tabelle), avviso `LostBanner` prima di sovrascrivere un file che perderebbe immagini o note, salvataggio in DOCX/ODT, esportazione in PDF o testo. |

### `formats/text/`: l'editor di codice

| File | Cosa fa |
|---|---|
| `TextFormat.kt` | Registra testo e codice sorgente (tante estensioni) e apre `CodeEditorScreen`. |
| `EditorBuffer.kt` | `TextCodec` riconosce la codifica del file (UTF-8, UTF-16, Windows-1252, con o senza BOM) e il fine riga (LF/CRLF) e la rispetta in scrittura. `EditorBuffer` è un file aperto in una scheda, con annulla/ripeti. `TextSearch` cerca testo semplice o espressioni regolari (con sostituzioni `$1`). |
| `Syntax.kt` | L'evidenziazione: `Languages` descrive ogni linguaggio (parole chiave, tipi, commenti, stringhe); `Highlighter` divide il testo in pezzi colorati (`TokSpan`). |
| `CodeEditorScreen.kt` | La schermata: schede, numeri di riga, riga corrente, trova e sostituisci, vai alla riga, a capo automatico, dimensione del testo, barra dei simboli per programmare dal telefono, `autoIndent` (mantiene il rientro e lo aumenta dopo `{`, `(`, `[`, `:`), domanda iniziale "sola lettura o modifica". |

### `formats/image/` e `formats/audio/`

| File | Cosa fa |
|---|---|
| `image/ImageOps.kt` | Operazioni offline: ruota, rifletti, ritaglia, ridimensiona, togli lo sfondo (ML Kit, modello scaricato da Google Play), salva in JPEG/PNG/WebP. |
| `image/ImageFormat.kt` | Visualizzatore ed editor di immagini: zoom, ritaglio con proporzioni fisse o libere (`CropView`), ridimensiona, scacchiera per vedere la trasparenza, "Immagini → PDF". |
| `audio/AudioFormat.kt` | Lettore audio con trascrizione di tutto il file (usa `AudioDecoder` e `Transcriber`) e "Salva nei Memo". Chiede una volta se si può usare il riconoscimento online. |

### `ui/`: le schermate comuni

| File | Cosa fa |
|---|---|
| `HomeScreen.kt` | Il coltellino. `BLADES` elenca le lame (PDF, Scanner, Immagini, Documenti, Codice, Diario, Memo, Audio, Claude). `CyberKnife` disegna l'illustrazione 3D e usa `KNIFE_HOTSPOTS` (poligoni in coordinate 0..1) per capire quale attrezzo hai toccato. `BladeScreen` mostra gli strumenti di una lama. In più: recenti, "Apri qualsiasi file", unisci PDF, immagini → PDF, scansione. |
| `Scanner.kt` | Scanner documenti: usa lo scanner di Google (bordi, raddrizzamento, filtri); se il telefono non ha i servizi Google scatta foto con la fotocamera una pagina alla volta. |
| `DiaryScreen.kt` | Diario (cassaforte con password) e Memo (senza password): creazione e sblocco della cassaforte, linea del tempo per giorni e ore, note di testo e vocali con lettore, trascrizione dal vivo, fissa/fatto/promemoria, "Al calendario", ricerca, cambio password, riassunto della giornata con l'IA se collegata. |
| `SettingsScreen.kt` | Scelta e configurazione dell'IA: schede per IA del telefono, Claude (riconosce l'app Claude, apre la pagina delle chiavi, "Incolla e collega"), IA online compatibili OpenAI e IA locale; verifica del collegamento. |
| `AiPanel.kt` | Il pannello dell'IA negli editor: azioni proposte (riassumi, traduci, correggi, spiega il codice…), risposta in streaming, "Applica al documento", copia, condividi e "Invia a un'app IA" (funziona anche senza chiavi). |
| `Common.kt` | Pezzi riusati: `toast`, messaggio d'errore leggibile, dialogo di testo, conferma, velo "Elaborazione…". |
| `theme/Theme.kt` | Lo stile Cybernauti: palette `Kimera` (fondo scuro, arancione neon), un neon per funzione (`Feature`), caratteri Unbounded / Space Grotesk / JetBrains Mono, effetti `glass` e `neonBackdrop`, logo testuale `Wordmark`. |

### Fuori dal codice Kotlin

| File | Cosa fa |
|---|---|
| `app/build.gradle.kts` | Versione dell'app, firma (vedi sopra), R8 per l'APK ottimizzato, nome del file APK, dipendenze (Compose, PDFBox-Android, ML Kit, SDK Anthropic). |
| `app/src/main/AndroidManifest.xml` | Permessi (microfono per i vocali, calendario per "Al calendario"), `allowBackup="false"` (i dati non finiscono nei backup), filtri per "Apri con" e "Condividi". |
| `app/src/main/res/xml/` | `data_extraction_rules.xml` (niente backup né trasferimenti), `file_paths.xml` (cartelle condivisibili con `FileProvider`), `network_security_config.xml` (permette `http` in chiaro, che serve solo per l'IA sul tuo PC di casa, Ollama o LM Studio: l'app non apre altre connessioni `http` oltre all'indirizzo che scrivi tu). |
| `app/src/test/` | Test che girano sul PC con Robolectric: PDF, moduli, firme, testo dei PDF, DOCX/ODT, editor, cassaforte, client IA, ricampionamento. `ScreenshotTest` salva le schermate solo se imposti la variabile `KIMERA_SHOTS`. |

## Privacy e sicurezza in breve

- Nessun account, nessuna statistica, nessun server Cybernauti: i file restano sul telefono.
- Diario cifrato con la tua password (AES-256-GCM, PBKDF2): senza password nessuno lo legge, nemmeno noi.
- Chiavi API cifrate nel Keystore di Android, escluse dai backup, inviate solo all'IA che hai scelto.
- Internet serve solo se usi un'IA online o il riconoscimento vocale online, e solo quando lo chiedi tu.
- Le funzioni Google ML Kit sono facoltative; Google Play può scaricarne i modelli la prima volta.

## Motore PDF, grafica e crediti

- Motore PDF: [PdfBox-Android](https://github.com/TomRoush/PdfBox-Android) (Apache 2.0), porting di Apache PDFBox.
- Scanner, OCR, scontorno e IA del telefono: Google ML Kit (servizi Google Play, facoltativi).
- Font inclusi (SIL Open Font License 1.1): Unbounded, Space Grotesk e JetBrains Mono.
- Icona e illustrazioni: Nauti e il coltellino sono opere di Cybernauti.

## Contribuire

Hai trovato un errore o hai un'idea? Apri una *issue*. Vuoi proporre una modifica? Fai un *fork*, lavora su un ramo
e apri una *pull request* spiegando cosa cambia e come l'hai provato (`./gradlew testDebugUnitTest`).

## Licenza

Cybernauti Kit è software libero: puoi usarlo, studiarlo, modificarlo e distribuirlo secondo i termini della
**GNU General Public License versione 3** (vedi [`LICENSE`](LICENSE)). Se distribuisci una versione modificata,
deve restare libera con la stessa licenza e con il codice sorgente disponibile.
Viene fornito così com'è, senza garanzie.

### Eccezione per Google ML Kit (GPL-3.0, sezione 7)

Il Kit usa alcune librerie di Google che **non sono software libero** (scanner documenti, OCR, scontorno e IA del
telefono). Perché chi riceve il programma possa distribuirlo insieme a quelle librerie senza violare la GPL, Cybernauti,
titolare dei diritti sul codice del Kit, aggiunge questo permesso. Vale **solo** per le librerie elencate:
tutto il resto del codice resta sotto la GPL-3.0 piena, e il permesso non si applica al codice di altri autori.

> *Additional permission under GNU GPL version 3 section 7*
>
> If you modify this Program, or any covered work, by linking or combining it with the Google ML Kit libraries
> distributed by Google as `com.google.android.gms:play-services-mlkit-document-scanner`,
> `com.google.android.gms:play-services-mlkit-text-recognition`,
> `com.google.android.gms:play-services-mlkit-subject-segmentation` and `com.google.mlkit:genai-prompt`
> (or a modified version of those libraries), containing parts covered by the terms of the Google licenses that apply
> to them, the licensors of this Program grant you additional permission to convey the resulting work.
> Corresponding Source for a non-source form of such a combination shall not include the source code for the parts
> of those libraries used as well as that of the covered work.

In italiano: puoi collegare il Kit a quelle librerie di Google e distribuire il risultato; non devi fornire il codice
sorgente delle librerie di Google (che non è pubblico), ma devi fornire quello di tutto il resto. Puoi togliere questa
eccezione dalla tua versione, se non usi quelle librerie.
