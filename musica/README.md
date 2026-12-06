# Cybernauti Musica

Lettore musicale Android (poi Windows) di **Cybernauti**: fork di [SimpMusic](https://github.com/maxrave-dev/SimpMusic)
con l'identità Cybernauti. Software libero sotto **GPL-3.0**: chiunque può studiarlo, modificarlo e farsene
la propria versione, purché la lasci libera con la stessa licenza.

> Progetto personale in prova su telefoni di amici e parenti. Chi riceve l'APK ha diritto anche al codice
> sorgente: basta chiederlo.

Origine, modifiche e attribuzioni: vedi [`NOTICE.md`](NOTICE.md). README originale: [`README.SimpMusic.md`](README.SimpMusic.md).
Specifica e roadmap: [`SPEC.md`](SPEC.md).

## Compilare l'APK

Serve **JDK 21** e l'SDK Android (piattaforma 37). Nella cartella `CybernautiMusica/`:

```bash
./gradlew :androidApp:assembleDebug
```

L'APK esce in `androidApp/build/outputs/apk/debug/`. Per una versione definitiva firmata con la propria chiave:
`./gradlew :androidApp:assembleRelease` dopo aver configurato la firma.

## Cosa c'è già

- Tutto SimpMusic (YouTube Music, testi sincronizzati, riconoscimento brani in Cerca…) con l'identità Cybernauti.
- **Importa da SimpMusic** (Impostazioni → Backup): preferiti, playlist, album e artisti seguiti da un backup.
  Se SimpMusic è sul telefono, l'app lo propone da sola al primo avvio.
- **Preferiti** ordinabili per data o per artista (con un'intestazione per artista); "Riproduci tutto" segue l'ordine scelto.
- **Preferiti → Importa**: brani trovati con Shazam (riconosciuti in Cerca, o condivisi dall'app Shazam con
  Condividi → Cybernauti Musica) e preferiti da SimpMusic.
- Niente popup promozionali né controlli di aggiornamento verso SimpMusic.

## Prossimi passi

1. Radio italiane (Radio Deejay, Virgin Radio, RTL 102.5, RDS, …) tramite Radio Browser.
2. Preferiti organizzati anche per genere, con playlist in un tocco.
3. "Identità musicale" che si costruisce man mano da ascolti e ricerche.
