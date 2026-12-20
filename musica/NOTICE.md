# NOTICE: Cybernauti Musica

Cybernauti Musica è un'**opera derivata** da [SimpMusic](https://github.com/maxrave-dev/SimpMusic)
di maxrave-dev e contributori, distribuita sotto licenza **GNU GPL versione 3** (vedi `LICENSE`).

## Origine

| Componente | Repository | Commit di partenza |
|---|---|---|
| SimpMusic | https://github.com/maxrave-dev/SimpMusic | `025d5b43bdcc708e41893fdeee52fa4d0a19452c` |
| core (sottomodulo, incluso in `core/`) | https://github.com/maxrave-dev/core | `8413a257cbe45d102a9f101f2760e35b549e4d9e` |

Tutte le note di copyright e le attribuzioni originali (SimpMusic, Metrolist, SongRec, MusicRecognizer,
InnerTune e gli altri progetti citati nei sorgenti) sono mantenute.

## Modifiche (GPL-3.0, sezione 5a)

Modificato da **Cybernauti** a partire dal **22/11/2026**. In questo repository pubblico il codice arriva già
modificato: l'elenco completo dei file aggiunti, modificati e tolti rispetto ai commit qui sopra, con la spiegazione
di ogni modifica, è nel [`README.md`](README.md#cosa-ha-cambiato-cybernauti-file-per-file), insieme ai comandi per
rifare il confronto da soli. Nei sorgenti ogni punto cambiato contiene la parola "Cybernauti".

- 22/11/2026: nuova identità: nome "Cybernauti Musica", identificativo `it.cybernauti.musica`,
  icona (Nauti con le cuffie), palette e carattere Cybernauti (Space Grotesk).
- 22/11/2026: build FOSS di default (`isFullBuild=false`): niente Sentry, Google Cast, Last.fm.
- 22/11/2026: rimossi il controllo "build ufficiale" e il controllo aggiornamenti verso SimpMusic.
- 22/11/2026: rimossi il modulo `vivoAndroidApp` e la cartella `fastlane`; il JDK 21 non è più vincolato
  al produttore Microsoft.
- 06/12/2026: per la copia pubblica tolti anche `.github/`, `.claude/`, `CLAUDE.md`, `skills-lock.json` e
  `.gitmodules` (il sottomodulo `core` è incluso nella cartella `core/`).
- 22/11/2026: nuova icona (artwork Cybernauti in `asset/cybernauti-musica-icona.webp`).
- 22/11/2026: tolti i popup promozionali (recensioni, stelle su GitHub, blog, condivisione testi),
  le notifiche del blog e le voci autore/social/donazioni nelle Impostazioni; testi dell'interfaccia
  con il nome "Cybernauti Musica" (restano i nomi dei servizi SimpMusic Lyrics e SimpMusic Charts).
- 22/11/2026: "Importa da SimpMusic": preferiti, playlist, album e artisti seguiti da un backup di SimpMusic,
  proposto in automatico se SimpMusic è installato (`core/data/.../cybernauti/FavoritesImporter.kt`).

- 22/11/2026: corretto il cuore "preferito" nel menu dei brani: aprendo i menu di una lista uno dopo l'altro
  mostrava lo stato del brano precedente e il primo tocco agiva su quello (bug presente anche in SimpMusic).

- 22/11/2026: preferiti ordinabili "Più recenti" / "Per artista" (raggruppati, anche per Riproduci tutto e Casuale)
  e tasto "Importa": brani trovati con Shazam (riconosciuti in Cerca o condivisi dall'app Shazam)
  e preferiti da SimpMusic.

- 12/2026: icona del launcher aggiornata (Nauti con le cuffie e le note musicali).

## Licenze di terze parti aggiunte

- Space Grotesk: SIL Open Font License 1.1.

Cybernauti Musica non è affiliata a SimpMusic, YouTube, Google o Shazam.
