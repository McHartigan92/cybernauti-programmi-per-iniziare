# Cybernauti Musica — Specifica (v0.1, progetto iniziale)

> Documento scritto prima di cominciare (novembre 2026): resta come traccia delle scelte. Lo stato attuale è nel [`README.md`](README.md).

> Stato: **nessun codice scritto**. Questo documento fissa cosa l'app fa, cosa non fa
> e cosa serve per restare GPLv3. Il codice partirà da un fork di SimpMusic.

## 1. Decisioni prese

| Tema | Decisione |
|---|---|
| Contenuti | Radio italiane in diretta **+** YouTube Music |
| Base di codice | Fork di **SimpMusic** (GPL-3.0) |
| Licenza | **GPL-3.0, bloccata**: nessun cambio di licenza futuro, nessun modulo chiuso |
| Piattaforme | Fase 1 **Android**; fase 2 **Windows desktop** |
| Distribuzione | Repository GitHub personale; APK installati su dispositivi di amici e parenti |
| Filosofia | "Fa meno": niente cataloghi precaricati, l'app impara dall'uso |

## 2. Cosa fa (MVP Android)

### 2.1 Radio
- Elenco iniziale di emittenti (preferiti predefiniti, l'utente può toglierle):
  Radio Deejay, Virgin Radio, RTL 102.5, RDS, Radio 105, Radio Italia, m2o,
  Radio Capital, R101, Radio Kiss Kiss, Radio Monte Carlo, Rai Radio 1/2/3.
- Gli URL degli stream **non sono scritti nel codice**: si risolvono tramite
  [Radio Browser API](https://api.radio-browser.info) (database aperto), con cache locale
  e aggiornamento quando uno stream smette di funzionare.
- Riproduzione con Media3/ExoPlayer (già presente in SimpMusic), in background,
  con notifica e controlli dalla schermata di blocco.
- "In onda ora": metadati ICY dello stream (titolo/artista), quando disponibili.
- Ponte radio → YouTube Music: dal brano in onda, tasto "Cerca su YouTube Music".

### 2.2 YouTube Music (eredità SimpMusic, ridotta)
- Ricerca, riproduzione in streaming, coda, playlist locali.
- **Nessuna homepage piena di raccomandazioni all'avvio**: la home mostra solo
  ciò che il motore di apprendimento locale propone (vedi §3), all'inizio è vuota.
- Login Google **facoltativo** e sconsigliato (nessuna funzione deve richiederlo).

### 2.3 Preferiti: il centro dell'app

I preferiti non sono una lista piatta: sono il punto da cui si organizza la musica,
si creano playlist e si scoprono artisti collegati.

**Come entra un brano nei preferiti**
- Cuore su un brano YouTube Music, in coda, in ricerca o in una playlist.
- Cuore sul brano **"in onda ora"** di una radio: viene salvato con la radio e l'ora
  di provenienza e collegato al brano corrispondente su YouTube Music
  (con conferma se l'abbinamento non è sicuro).

**Come si organizzano**
- **Ordinamento**: data di aggiunta, artista, titolo, album, più ascoltati,
  ascoltati di recente, durata.
- **Raggruppamento** (vista a sezioni comprimibili): per artista/gruppo, album,
  genere, decennio, provenienza (radio X / YouTube Music).
- **Etichette personali** libere e multiple per brano (es. "palestra", "viaggio",
  "anni 90", "da cantare"), con colore. Si assegnano anche a più brani insieme.
- **Filtri combinabili** a chip in alto (es. artista = Vasco + etichetta = viaggio),
  più ricerca testuale dentro i preferiti.
- **Brani fissati** in cima e possibilità di nascondere senza eliminare.
- Ordinamento e raggruppamento scelti vengono ricordati.

**Dai preferiti alle playlist (in un tocco o due)**
- **Selezione multipla** (pressione lunga) → "Crea playlist" / "Aggiungi a playlist"
  / "Aggiungi etichetta" / "Metti in coda".
- **Scorrimento laterale** su un brano → "Aggiungi a playlist" (ultima playlist
  usata proposta per prima).
- **Ogni gruppo o filtro si salva come playlist**: dal titolo di un gruppo
  (es. "Ligabue", "anni 80", etichetta "viaggio") → "Crea playlist da questo gruppo".
- **Playlist intelligenti**: un filtro salvato che si aggiorna da solo quando
  aggiungi nuovi preferiti che lo soddisfano (es. "preferiti scoperti su Radio
  Deejay negli ultimi 30 giorni").
- Playlist statiche modificabili con trascinamento per riordinare.
- Annulla immediato (snackbar) per ogni operazione multipla.
- Esportazione/importazione playlist in M3U e JSON (solo file locali).

**Dai preferiti agli artisti collegati**
Tocco sul nome dell'artista di un preferito → **scheda artista** con:
1. *I tuoi brani* di quell'artista (preferiti e più ascoltati).
2. *Altri brani* dell'artista (YouTube Music), con "aggiungi ai preferiti" diretto.
3. *Membri, progetti paralleli e collaborazioni* (relazioni MusicBrainz, se presenti).
4. *Artisti simili / ispirati* (ListenBrainz e correlati di YouTube Music, più i
   collegamenti già imparati dal grafo locale).
5. *Dove l'hai sentito*: le radio in cui il motore locale l'ha visto in onda.

Azioni rapide nella scheda e su ogni preferito:
- **"Mix dell'artista"**: coda automatica con brani dell'artista più artisti collegati.
- **"Simili a questo brano"**: coda a partire da un singolo preferito.
- **"Crea playlist dall'artista"**: i tuoi preferiti + i suoi brani più ascoltati.

Ogni suggerimento mostra **il perché** ("perché hai salvato 5 brani dei Måneskin",
"in onda spesso su Virgin Radio quando ascolti").

**Legame con il motore di apprendimento (§3)**
- Aggiungere ai preferiti è il segnale positivo più forte; toglierlo lo riduce.
- Le etichette personali diventano nodi del grafo: suggerimenti per etichetta
  ("altri brani da *palestra*").
- I dati dei collegamenti (membri, simili) si scaricano **solo quando apri la scheda
  artista** e restano in cache: coerente con il principio "impara man mano".

**Modello dati (Room)**
```
Favorite(trackId, addedAt, source[youtube|radio], radioId?, heardAt?, pinned, hidden)
Tag(id, name, color)          FavoriteTag(trackId, tagId)
Playlist(id, name, type[static|smart], rules?)   PlaylistItem(playlistId, trackId, position)
ArtistLink(fromArtist, toArtist, kind[member|collab|similar|learned], weight, fetchedAt)
```

### 2.4 Funzioni di SimpMusic da togliere o disattivare nel fork
- Download/offline di brani YouTube.
- Telemetria / crash reporting verso servizi terzi (es. Sentry, se presente).
- Qualsiasi SDK proprietario (Firebase, Google Analytics, pubblicità).
- Funzioni "scopri tutto subito" (feed, chart, mood precaricati) → sostituite dal §3.

## 3. Motore di apprendimento locale

Obiettivo: partire da zero e costruire le preferenze **solo** da ciò che l'utente fa.

- **Eventi registrati** (solo sul dispositivo, database Room):
  ricerca, ascolto > 30 s, salto < 30 s, aggiunta ai preferiti,
  radio ascoltata con fascia oraria e giorno, brano visto "in onda" e poi cercato.
- **Grafo dei collegamenti**: nodi = artista, brano, radio, genere, fascia oraria;
  archi pesati che crescono con gli eventi positivi e calano con salti e tempo
  (decadimento, es. dimezzamento ogni 30 giorni).
- **Arricchimento pigro**: solo dopo un'interazione si chiede a fonti aperte
  (MusicBrainz / ListenBrainz, o i "correlati" di YouTube Music) artisti simili
  per *quel* nodo; il risultato va in cache. Mai scansioni massive.
- **Suggerimenti**: punteggio = somma dei pesi dei collegamenti, filtrata per
  fascia oraria (es. "il lunedì mattina ascolti Radio Deejay").
- Niente modelli ML pesanti; tutto calcolabile on-device.
- Utente sempre in controllo: vedere, esportare (JSON) e azzerare la cronologia.

## 4. Cosa NON fa (vincoli)

- Non registra né salva le dirette radio.
- Non toglie né salta la pubblicità degli stream radio.
- Non ritrasmette stream da server propri: il dispositivo si collega direttamente
  all'emittente.
- Non aggira token, geoblocchi o protezioni degli stream.
- Non usa i loghi delle radio come se fosse un'app ufficiale: nomi in testo /
  favicon da Radio Browser, dicitura "non affiliato alle emittenti".
- Non scarica contenuti da YouTube.
- Non invia dati d'uso a nessun server.

### Rischi noti (non di licenza)
- L'accesso a YouTube Music tramite API non ufficiali (InnerTube) **viola i Termini
  di servizio di YouTube**. L'uso ristretto ad amici e parenti riduce l'esposizione
  ma non elimina il rischio; le API possono rompersi senza preavviso.
- Alcune emittenti possono vietare nei loro Termini l'uso degli stream in app terze:
  verificare prima di aggiungere una radio all'elenco predefinito.
- Per questi motivi: **niente Play Store**, distribuzione solo via GitHub.

## 5. Checklist GPL-3.0

Distribuire l'APK ad amici e parenti **è distribuzione** ai sensi della GPL:
gli obblighi valgono anche se il repository è personale.

- [ ] `LICENSE` con il testo integrale GPL-3.0 nella radice del fork.
- [ ] Verificare nel repo SimpMusic se la licenza è "GPL-3.0-only" o
      "GPL-3.0-or-later" e mantenere **la stessa** formula.
- [ ] Mantenere tutte le note di copyright di SimpMusic e dei progetti da cui deriva.
- [ ] `NOTICE.md`: "Cybernauti è un'opera derivata da SimpMusic (© autori originali),
      modificata da … a partire dal <data>", con elenco sintetico delle modifiche (GPL §5a).
- [ ] Intestazione SPDX nei file nuovi: `// SPDX-License-Identifier: GPL-3.0-...`
- [ ] Sorgente completo e corrispondente a ogni APK: tag Git per ogni release,
      script di build inclusi. Se il repo resta privato, **offrire il sorgente**
      a chiunque riceva l'APK (basta dare accesso al repo o uno zip del tag).
- [ ] Istruzioni per compilare e installare da sé (GPL §6, "Installation Information"):
      `BUILDING.md` con comandi Gradle e come firmare con una propria chiave.
- [ ] Nessuna restrizione aggiuntiva (niente "uso non commerciale", niente DRM).
- [ ] Solo dipendenze compatibili: Apache-2.0, MIT, BSD, LGPL, GPL-3.0.
      Vietate: GPL-2.0-only, librerie proprietarie/binarie chiuse.
- [ ] Plugin Gradle (es. `aboutlibraries`) per generare l'elenco licenze delle dipendenze.
- [ ] Schermata "Info": nome, versione, licenza, link al sorgente, elenco librerie.
- [ ] Nome, icona e package nuovi (es. `it.cybernauti.app`): niente marchio "SimpMusic".
- [ ] Licenza **bloccata**: nessun CLA; ogni contributo entra come GPL-3.0
      (eventuale DCO "Signed-off-by" per tracciare gli autori).

## 6. Architettura

```
app-android/        UI Android (Compose), servizio di riproduzione Media3
shared/             Kotlin Multiplatform: logica comune
  ├─ radio/         client Radio Browser, cache stream, parser metadati ICY
  ├─ youtube/       client InnerTube (eredità SimpMusic)
  ├─ learning/      eventi, grafo, punteggi, decadimento
  └─ data/          database (Room KMP / SQLDelight), preferenze
app-desktop/        (fase 2) Compose Desktop per Windows
```

- Tenere **tutta la logica in `shared/`** fin da subito: è ciò che rende la fase
  Windows un lavoro di sola interfaccia e riproduzione.
- Riproduzione desktop (fase 2): candidati compatibili GPL-3.0 come vlcj
  (GPL-3.0) o GStreamer (LGPL). Da scegliere allora.

## 7. Roadmap

| Fase | Contenuto |
|---|---|
| 0 | Fork, rinomina, rimozione telemetria/download/SDK chiusi, checklist §5 completata |
| 1 | Modulo radio (Radio Browser, elenco italiano, metadati ICY) |
| 2 | Preferiti avanzati (§2.3: etichette, gruppi, playlist intelligenti, scheda artista) + motore di apprendimento locale + home basata su di essi |
| 3 | Ponte radio → YouTube Music; prove su dispositivi di amici e parenti |
| 4 | Porting Windows (Compose Desktop) + installer |

## 8. Punti ancora aperti

- Versione minima di Android supportata (SimpMusic: verificare `minSdk`).
- Come distribuire gli APK al gruppo (GitHub Releases privato, link diretto, Obtainium).
- Etichette predefinite proposte al primo avvio o solo create dall'utente.
- Sincronizzazione dei preferiti tra telefono e PC Windows (fase 4): file
  esportato a mano o sincronizzazione locale, senza server.
- Se tenere i testi sincronizzati (servizi usati da SimpMusic: verificare termini e licenze).
