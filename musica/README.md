# Cybernauti Musica

Lettore musicale libero per Android, con l'identità [Cybernauti](https://www.cybernauti.it).

> **Cybernauti Musica è basata su [SimpMusic](https://github.com/maxrave-dev/SimpMusic)**, il progetto di
> **maxrave-dev e dei suoi contributori**, distribuito sotto licenza GNU GPL versione 3.
> Quasi tutto il codice di questa cartella è loro: noi abbiamo cambiato identità, tolto alcune parti e aggiunto
> poche funzioni, elencate qui sotto file per file. Se l'app ti piace, il merito è prima di tutto di SimpMusic:
> passa a lasciare una stella al [progetto originale](https://github.com/maxrave-dev/SimpMusic).
>
> Cybernauti Musica **non è affiliata** a SimpMusic, YouTube, Google o Shazam. Origine, modifiche e attribuzioni
> complete: [`NOTICE.md`](NOTICE.md). README originale di SimpMusic: [`README.SimpMusic.md`](README.SimpMusic.md).

| | |
|---|---|
| Cos'è | Un lettore per YouTube Music (ricerca, streaming, testi sincronizzati, riconoscimento dei brani) senza popup promozionali, con preferiti più comodi e l'importazione da SimpMusic e Shazam. |
| A chi serve | A chi vuole provare un lettore libero, e a chi vuole capire come si parte da un'app libera esistente per farsene una propria rispettando la licenza. |
| Requisiti telefono | Android 8 (API 26) o più recente. |
| Stato | Versione 0.1.3, basata su SimpMusic 2.6.0 (commit `025d5b4`). Sperimentale, in prova su pochi telefoni. |
| Licenza | GNU GPL versione 3 ([`LICENSE`](LICENSE)), la stessa di SimpMusic. Non si può cambiare. |
| Come è nata | Guida passo passo: [«La tua app su misura, con l'AI»](https://www.cybernauti.it/guide/app-su-misura/) |

## Cosa c'è

- Tutto SimpMusic (YouTube Music, testi sincronizzati, riconoscimento brani in Cerca…) con l'identità Cybernauti.
- **Importa da SimpMusic** (Impostazioni → Backup): preferiti, playlist, album e artisti seguiti da un backup.
  Se SimpMusic è sul telefono, l'app lo propone da sola al primo avvio.
- **Preferiti** ordinabili per data o per artista (con un'intestazione per artista); "Riproduci tutto" segue l'ordine scelto.
- **Preferiti → Importa**: brani trovati con Shazam (riconosciuti in Cerca, o condivisi dall'app Shazam con
  Condividi → Cybernauti Musica) e preferiti da SimpMusic.
- Corretto il cuore "preferito" nel menu dei brani (mostrava lo stato del brano aperto prima).
- Niente popup promozionali né controlli di aggiornamento verso SimpMusic.
- Build **FOSS** di default: niente Sentry (segnalazione errori), Google Cast e Last.fm.

## Compilare l'APK

Servono **JDK 21** e l'**Android SDK** con la piattaforma 37 (Android Studio li installa). Dalla cartella `musica/`:

```bash
./gradlew :androidApp:assembleDebug
```

L'APK esce in `androidApp/build/outputs/apk/debug/`. Su Windows usa `gradlew.bat`.
Per una versione da distribuire: `./gradlew :androidApp:assembleRelease` dopo aver configurato la **tua** chiave
di firma. Nessuna chiave è inclusa nel repository e non va mai caricata su GitHub.

`gradle.properties` contiene `isFullBuild=false`: così si compilano i moduli "vuoti" (`crashlytics-empty`,
`cast-empty`, `lastfm-empty`) al posto di Sentry, Google Cast e Last.fm. Con `isFullBuild=true` servirebbero
le tue chiavi di quei servizi (in un file `local.properties`, mai nel repository).

Lo script `build_and_sign_apk.sh` è quello originale di SimpMusic: legge le password della chiave da variabili
d'ambiente e non contiene segreti. Il modulo `vivo` a cui accenna è stato tolto.

## Come rispettiamo la licenza GPL-3.0

Partire da un'app libera è permesso, ma con regole precise. Ecco cosa abbiamo fatto, punto per punto:

| Regola della GPL-3.0 | Cosa abbiamo fatto |
|---|---|
| Mantenere la licenza e le note di copyright (sezione 4) | `LICENSE` identico all'originale; intestazioni e attribuzioni nei sorgenti lasciate al loro posto; `README.SimpMusic.md`, `CODE_OF_CONDUCT.md` e `CONTRIBUTING.md` originali conservati. |
| Dichiarare che il programma è modificato, con la data (sezione 5a) | [`NOTICE.md`](NOTICE.md) con l'elenco delle modifiche e le date; avviso nella schermata Crediti dell'app ("Fork di SimpMusic di maxrave-dev, modificato da Cybernauti dal 22/11/2026"); i file nuovi hanno `SPDX-License-Identifier: GPL-3.0-only` e "Cybernauti Musica" in testa; nei file Kotlin modificati ogni punto cambiato contiene la parola "Cybernauti". |
| Stessa licenza per tutta l'opera derivata (sezione 5c) | Tutto il codice, anche quello nuovo, è GPL-3.0. |
| Codice sorgente disponibile per chi riceve l'app (sezione 6) | Questo repository. Chi riceve un APK riceve anche il link al codice. |
| Non spacciarsi per l'originale | Identificativo proprio (`it.cybernauti.musica`), nome e icona propri, tolto il controllo "build ufficiale" di SimpMusic e il suo canale di aggiornamenti. I nomi dei servizi SimpMusic Lyrics e SimpMusic Charts restano perché sono servizi del progetto originale e li citiamo per quello che sono. |

## Com'è fatta SimpMusic (la mappa del codice)

SimpMusic è scritta in **Kotlin Multiplatform** con **Compose Multiplatform**: lo stesso codice gira su Android e
sul computer (Windows, macOS, Linux). Il codice è diviso in moduli Gradle, elencati in `settings.gradle.kts`.

| Modulo (cartella) | Cosa fa |
|---|---|
| `androidApp/` | Il punto d'ingresso Android: `SimpMusicApplication` avvia Koin (il sistema che collega tra loro i pezzi dell'app), `MainActivity` riceve link e condivisioni e mostra l'interfaccia. Qui ci sono icona, nome e `AndroidManifest.xml`. |
| `desktopApp/` | Il punto d'ingresso per computer (JVM). `conveyor.conf` serve a impacchettarla. |
| `composeApp/` | Tutta l'interfaccia, condivisa tra Android e computer. `ui/screen/` (Home, Libreria, Lettore, Impostazioni…), `ui/component/` (pezzi riusabili), `ui/theme/` (colori, caratteri), `viewModel/` (lo stato di ogni schermata), `expect/` (funzioni con una versione per piattaforma: `commonMain` dichiara, `androidMain` e `jvmMain` realizzano). |
| `core/domain/` | Le definizioni: entità (brano, album, playlist…) e interfacce dei repository. Non sa da dove arrivano i dati. |
| `core/data/` | Da dove arrivano i dati: database locale **Room** (`db/`, schema in `core/data/schemas/`), impostazioni **DataStore** (`dataStore/`), repository che uniscono database e servizi online, backup e sincronizzazione. |
| `core/common/` | Costanti e utilità comuni (`Config.kt`). |
| `core/service/kotlinYtmusicScraper/` | Il client di YouTube Music: parla con l'API interna `music.youtube.com/youtubei/v1/` (la stessa che usa il sito) e trasforma le risposte in oggetti Kotlin; con NewPipe ricava gli indirizzi audio. |
| `core/service/lyricsService/` | Testi sincronizzati (SimpMusic Lyrics, LRCLIB) e traslitterazione. |
| `core/service/spotify/`, `aiService/`, `autoEqService/` | Canvas e testi da Spotify, traduzione/lettura del gusto con un'IA facoltativa, equalizzatore AutoEq. |
| `core/service/discord/`, `kizzy/` | Stato "sto ascoltando" su Discord, facoltativo. |
| `core/service/listenTogether/`, `loginSync/` | Ascolto insieme e passaggio dell'accesso tra dispositivi. |
| `core/service/ktorExt/` | Configurazione del client HTTP (Ktor) per ogni piattaforma. |
| `core/media/media3/` | Il motore di riproduzione su Android: **Media3/ExoPlayer**, servizio in background, notifica, Android Auto. |
| `core/media/media-jvm/` | Il motore di riproduzione sul computer. |
| `crashlytics/`, `cast/`, `lastfm/` e le versioni `-empty` | Moduli intercambiabili: con la build FOSS si usano i `-empty`, che hanno le stesse funzioni ma non fanno nulla. |

**Il percorso di un brano**, in breve: cerchi un titolo → `SearchViewModel` chiede al repository in `core/data` →
il repository interroga `kotlinYtmusicScraper` → i risultati arrivano come entità di `core/domain` e si mostrano →
tocchi un brano → il servizio in `core/media/media3` ricava l'indirizzo audio e lo riproduce con ExoPlayer →
se metti il cuore, il brano viene salvato nel database Room con `liked = 1`.

**Le stringhe `AIza…` nei file `YouTubeClient.kt` e `Ytmusic.kt` non sono segreti nostri.** Sono le chiavi pubbliche
dei client ufficiali di YouTube (web, Android, iOS…), le stesse che chiunque vede nel traffico del sito e che si trovano
in tutti i progetti di questo tipo (NewPipe, InnerTune, SimpMusic). Sono nel codice originale di SimpMusic.

## Cosa ha cambiato Cybernauti, file per file

Confronto fatto il 20/12/2026 tra questa cartella e SimpMusic al commit
[`025d5b4`](https://github.com/maxrave-dev/SimpMusic/tree/025d5b43bdcc708e41893fdeee52fa4d0a19452c)
(con il sottomodulo [`core`](https://github.com/maxrave-dev/core/tree/8413a257cbe45d102a9f101f2760e35b549e4d9e) al commit `8413a25`).
Puoi rifarlo tu, vedi [Controllare le differenze da solo](#controllare-le-differenze-da-solo).

### 1. File nuovi (tutto codice Cybernauti)

**`core/data/src/commonMain/kotlin/com/maxrave/data/cybernauti/FavoritesImporter.kt`**: importa la libreria da un backup di SimpMusic.

- *Classe e `Result`*: riceve il database dell'app (`MusicDatabase`) e restituisce quanti brani, playlist, album e
  artisti ha importato. `NotABackupException` scatta se il file non contiene una libreria.
- *`importFrom(percorso)`*: con SQLite `ATTACH DATABASE … AS bk` apre il database del backup **accanto** a quello
  dell'app, copia i dati con `importAll()` e alla fine lo stacca (`DETACH`), anche se qualcosa va storto (`finally`).
  Poi `invalidationTracker.refreshAsync()` aggiorna subito le liste aperte. Gli apici nel percorso vengono raddoppiati
  per non rompere il comando SQL.
- *`importAll()`, passo 1, brani*: copia i brani preferiti e quelli che stanno nelle playlist locali, azzerando lo
  stato di download (i file scaricati sono dell'altra app); segna come preferiti anche quelli già presenti; se il
  backup ha la data di aggiunta (`favoriteAt`), la riporta, così l'ordine "Più recenti" resta giusto.
- *Passo 2, artisti, album e playlist salvati*: stessa logica, con `followed = 1` o `liked = 1`.
- *Passo 3, playlist locali*: ogni playlist riceve un nuovo id; i suoi brani vengono ricollegati al nuovo id;
  si toglie il collegamento a YouTube (`youtubePlaylistId = NULL`, `syncState = 0`); se una playlist con lo stesso
  `syncId` c'è già, viene saltata, così importare due volte non crea doppioni.
- *Funzioni di supporto*: `copy()` fa `INSERT OR IGNORE` solo sulle **colonne presenti in entrambi i database**
  (lette con `PRAGMA table_info`): così funziona anche con backup di versioni di SimpMusic un po' diverse.
  `tableExists()` e `count()` sono piccole query di controllo.

**`core/data/src/jvmTest/kotlin/com/maxrave/data/cybernauti/FavoritesImporterTest.kt`**: due test automatici: importa solo la libreria
lasciando intatto quello che c'è già, e rifiuta un file che non è un backup. Si lancia con `./gradlew :data:jvmTest`.

**`composeApp/src/androidMain/kotlin/com/maxrave/simpmusic/cybernauti/ShazamHistory.kt`**: la lista dei brani trovati con Shazam.

- *`ShazamFind`*: titolo, artista, copertina, quando e come è stato trovato (`"riconosciuto"` o `"app Shazam"`) e,
  se già importato, il `videoId` del brano su YouTube Music. `key` (titolo|artista in minuscolo) evita i doppioni.
- *`ShazamHistory`*: salva la lista in JSON nelle preferenze dell'app, sul telefono, al massimo 500 voci, i più
  recenti in cima. `add` (aggiunge o riporta in cima), `markImported`, `remove`; `@Synchronized` evita che due
  scritture contemporanee si sovrascrivano.
- *`parseShare(testo, oggetto)`*: legge il testo che l'app Shazam mette nella condivisione ("Ho usato Shazam per
  scoprire *Titolo* di *Artista*. https://www.shazam.com/track/…") in italiano, inglese, tedesco, spagnolo e francese;
  se non riconosce la frase prova "Titolo - Artista" e, come ultima possibilità, il nome nel link.

**`composeApp/src/commonMain/.../expect/ui/SimpMusicImport.kt`** (con le versioni `.android.kt` e `.jvm.kt`): il dialogo
"Porta qui i tuoi preferiti da SimpMusic".

- *`commonMain`*: dichiara il dialogo con `expect`, così l'interfaccia comune può usarlo su ogni piattaforma.
- *`android`*: cerca SimpMusic sul telefono (`com.maxrave.simpmusic` o `.dev`); con `autoPrompt` il dialogo compare
  da solo una volta sola e solo se SimpMusic c'è; spiega come fare il backup in SimpMusic e lo apre; fa scegliere
  lo zip con il selettore di sistema; `extractDatabase()` estrae il file "Music Database" dallo zip (o usa il file
  così com'è se non è uno zip) e lo passa a `FavoritesImporter`; mostra il riepilogo.
- *`jvm`* (computer): non mostra nulla e chiude subito.

**`composeApp/src/commonMain/.../expect/ui/FavoritesImport.kt`** (con `.android.kt` e `.jvm.kt`): il dialogo del tasto "Importa" nei preferiti.

- *`android`*: due scelte: "Da SimpMusic" (apre il dialogo sopra) e "Brani trovati con Shazam". Per ogni brano di
  Shazam cerca su YouTube Music titolo + artista (`SearchRepository.getSearchDataSong`), salva il primo risultato
  (`insertSong`), lo mette tra i preferiti (`updateLikeStatus`) e lo segna come importato in `ShazamHistory`.
  C'è anche "Importa tutti".
- *`jvm`*: non disponibile sul computer.

**Altri file nuovi**: `androidApp/src/main/res/values/cn_colors.xml` (colori Cybernauti per icona e barre),
`asset/cybernauti-musica-icona.webp` (icona originale, Nauti con le cuffie), `composeResources/font/space_grotesk_medium.ttf`
(carattere Space Grotesk, licenza SIL OFL 1.1), `NOTICE.md`, `SPEC.md` (progetto iniziale), questo README.

### 2. File originali modificati

Nei file Kotlin ogni punto cambiato contiene la parola `Cybernauti` (in un commento o nel testo mostrato).

| File | Cosa abbiamo cambiato |
|---|---|
| `androidApp/build.gradle.kts` | `applicationId` da `com.maxrave.simpmusic` a `it.cybernauti.musica` (si installa accanto all'originale); versione nostra `0.1.3` (codice 4) al posto di quella di SimpMusic. |
| `androidApp/src/main/AndroidManifest.xml` | Aggiunto `com.maxrave.simpmusic.dev` tra le app che possiamo "vedere", per proporre l'importazione anche da quella versione. |
| `androidApp/.../MainActivity.kt` | Nuova funzione `handleShazamShare`: se arriva una condivisione dall'app Shazam, la salva in `ShazamHistory` e mostra un avviso, invece di trattarla come un link. Chiamata in `onCreate` e `onNewIntent`. Tolta la chiamata a `checkOfficialBuild` (il controllo "build ufficiale" di SimpMusic, che non ha senso per un fork dichiarato). |
| `gradle.properties` | `isFullBuild=false`: build FOSS. |
| `settings.gradle.kts` | Tolto il modulo `:vivoAndroidApp`. |
| `gradle/gradle-daemon-jvm.properties` | JDK 21 di qualsiasi produttore (non più solo Microsoft). |
| `core/data/.../di/DatabaseModule.kt` | Registra `FavoritesImporter` in Koin, così le schermate possono usarlo. |
| `core/data/.../dataStore/DataStoreManagerImpl.kt` | Controllo aggiornamenti e notifiche del blog SimpMusic **spenti di default** (`FALSE` al posto di `TRUE`). |
| `composeApp/.../viewModel/SharedViewModel.kt` | `checkForUpdate` esce subito (`CYBERNAUTI_FORK = true`): gli aggiornamenti di SimpMusic sono per l'app originale. |
| `composeApp/.../viewModel/NowPlayingBottomSheetViewModel.kt` | **Correzione del cuore nel menu dei brani** (il difetto c'è anche in SimpMusic). Ora il ViewModel ricorda il brano per cui è aperto il menu (`requestedSong`), mostra subito i suoi dati (`toSongUIState`), ignora le risposte del database che riguardano un brano diverso e, quando tocchi il cuore, salva prima il brano se non è ancora nel database (altrimenti il preferito andava perso). |
| `composeApp/.../viewModel/LibraryDynamicPlaylistViewModel.kt` | Ordine dei preferiti: `FavoriteSort` (`DATE` o `ARTIST`), `setFavoriteSort` che riordina e salva la scelta in DataStore (`cn_favorite_sort`), `sortedFor` (per artista e poi per titolo), funzioni `artistDisplayName` e `artistGroupKey`. "Riproduci tutto" e "Casuale" leggono la stessa lista, quindi seguono l'ordine. |
| `composeApp/.../ui/screen/library/LibraryDynamicPlaylistScreen.kt` | In cima ai preferiti la riga `FavoriteToolsRow` (Più recenti / Per artista, tasto Importa); con "Per artista" i brani sono raggruppati sotto un'intestazione `FavoriteArtistHeader` con il numero di brani; apre `FavoritesImportDialog`. |
| `composeApp/.../ui/screen/home/HomeScreen.kt` | Proposta automatica di `SimpMusicImportDialog`; tolti i popup promozionali (recensione, stella su GitHub, blog, kotlin-footguns, condivisione testi). |
| `composeApp/.../ui/screen/home/SettingScreen.kt` | Voce "Importa da SimpMusic" in Backup; tolti il controllo aggiornamenti, il canale di aggiornamento (F-Droid / GitHub di SimpMusic) e le voci autore, social, blog e donazioni; al loro posto la voce "Basato su SimpMusic" con il link al codice originale. |
| `composeApp/.../ui/screen/other/CreditScreen.kt` | Avviso di opera derivata e "Basato su SimpMusic, autore originale:" sopra i crediti originali, che restano. |
| `composeApp/.../expect/ui/SongRecognition.android.kt` | Ogni brano riconosciuto in Cerca viene ricordato in `ShazamHistory`. |
| `composeApp/.../ui/theme/Color.kt`, `Theme.kt`, `Typo.kt` | Palette Cybernauti (fondo scuro, accenti neon) e carattere Space Grotesk. |
| `composeApp/.../ShareLyricsCard.kt`, `ShareLyricsSheet.kt`, `ShareTasteSheet.kt`, `WrappedScreen.kt`, `WrappedShareCard.kt`, `ListeningReceipt.kt`, `AppLogFiles.kt` | Una riga ciascuno: il nome "Cybernauti Musica" al posto di "SimpMusic" nelle immagini da condividere e nei log. |
| `composeResources/values*/strings.xml` (tutte le lingue), `values/app_name.xml`, `androidApp/.../values/app_name.xml` | Nome dell'app e testi con "Cybernauti Musica". |
| Icone: `mipmap-*/ic_launcher_foreground.webp`, `ic_launcher.xml`, `ic_launcher_round.xml`, `app_icon.png`, `circle_app_icon.png`, `mono.xml`, `monochrome.xml` | Icona Cybernauti (Nauti con le cuffie e le note musicali) al posto di quella di SimpMusic. |

### 3. File originali tolti

| Cosa | Perché |
|---|---|
| `vivoAndroidApp/` | Edizione per i telefoni vivo: non ci serve. |
| `fastlane/` | Testi e immagini per gli store di SimpMusic. |
| `.github/` | Automazioni e modelli di SimpMusic (rilasci, segnalazioni). |
| `.claude/`, `CLAUDE.md`, `skills-lock.json` | Istruzioni per gli assistenti AI usate dagli sviluppatori di SimpMusic. |
| `.gitmodules` | Il sottomodulo `core` è incluso direttamente nella cartella `core/`. |
| `mipmap-*/ic_launcher.webp`, `ic_launcher_round*.webp` | Icone di SimpMusic, sostituite da quelle adattive Cybernauti. |

## Controllare le differenze da solo

```bash
git clone https://github.com/maxrave-dev/SimpMusic simpmusic && cd simpmusic
git checkout 025d5b43bdcc708e41893fdeee52fa4d0a19452c
git submodule update --init   # scarica core al commit 8413a25
cd ..
diff -rq simpmusic cybernauti-programmi-per-iniziare/musica   # elenco dei file diversi
diff -u simpmusic/androidApp/build.gradle.kts cybernauti-programmi-per-iniziare/musica/androidApp/build.gradle.kts
```

Dentro il codice basta cercare `Cybernauti` per trovare ogni punto toccato da noi.

## Prossimi passi

1. Radio italiane (Radio Deejay, Virgin Radio, RTL 102.5, RDS, …) tramite Radio Browser.
2. Preferiti organizzati anche per genere, con playlist in un tocco.
3. "Identità musicale" che si costruisce man mano da ascolti e ricerche.

Il progetto iniziale è in [`SPEC.md`](SPEC.md).

## Contribuire

Le migliorie al lettore in generale vanno proposte **prima a SimpMusic**, così ne beneficiano tutti.
Qui ha senso proporre quello che riguarda solo Cybernauti Musica: apri una *issue* o una *pull request*.

## Licenza

Cybernauti Musica è software libero sotto **GNU General Public License versione 3** (vedi [`LICENSE`](LICENSE)),
come SimpMusic da cui deriva. Puoi usarla, studiarla, modificarla e distribuirla, purché anche la tua versione resti
libera, con la stessa licenza, il codice sorgente disponibile e i crediti a SimpMusic e a Cybernauti.
Viene fornita così com'è, senza garanzie.
