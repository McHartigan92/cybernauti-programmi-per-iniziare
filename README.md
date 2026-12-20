# Cybernauti · Programmi per iniziare

Programmi liberi creati da [Cybernauti](https://www.cybernauti.it) con l'aiuto dell'AI, da **provare**,
**studiare**, **migliorare** o usare **come base** per costruirti la tua versione.

| Programma | Cos'è | Cartella |
|---|---|---|
| **Cybernauti Kit** | Il «coltellino» dei file per Android: PDF, scanner, firma, Word e LibreOffice, editor di codice, diario cifrato e memo. Funziona offline, senza account; IA e servizi Google sono facoltativi. | [`kit/`](kit/) |
| **Cybernauti Musica** | Lettore musicale per Android, derivato da [SimpMusic](https://github.com/maxrave-dev/SimpMusic) di maxrave-dev e contributori. | [`musica/`](musica/) |

Ogni cartella ha il suo README con: cosa fa l'app, come compilarla, e **il codice spiegato file per file**.
Per Cybernauti Musica c'è anche l'elenco preciso di cosa abbiamo cambiato rispetto a SimpMusic e come rispettiamo la licenza.

Come sono stati costruiti, passo passo: guida [«La tua app su misura, con l'AI»](https://www.cybernauti.it/guide/app-su-misura/).

## Da dove cominciare

1. **Vuoi solo provarle?** Gli APK pronti arriveranno nella pagina della guida. Nel frattempo puoi compilarle tu
   seguendo il README di ogni cartella (serve Android Studio, gratuito).
2. **Vuoi capire come funzionano?** Leggi la sezione "Il codice spiegato" nel README della cartella e apri i file
   indicati: il codice di Cybernauti è commentato in italiano.
3. **Vuoi farti la tua versione?** Fai un *fork* del repository, cambia nome, icona e identificativo dell'app
   (`applicationId` in `build.gradle.kts`) e tieni la licenza GPL-3.0 con i crediti.

## Proporre migliorie

Hai trovato un errore o hai un'idea? Apri una *issue* su GitHub. Vuoi proporre una modifica? Apri una *pull request*.
Per il lettore musicale in generale, la cosa migliore è proporre la miglioria direttamente a SimpMusic.

## Sicurezza

In questo repository non ci sono chiavi di firma, password o segreti di Cybernauti: ognuno usa i propri, tenuti fuori
da git (vedi i `.gitignore`). Le uniche stringhe che sembrano chiavi sono le chiavi **pubbliche** dei client YouTube
(`AIza…`), già presenti nel codice originale di SimpMusic: il README di Musica spiega cosa sono.
Se trovi qualcosa che non dovrebbe esserci, apri una *issue* senza riportare il dato.

## Licenza

Tutto il repository è distribuito sotto **GNU General Public License versione 3** (vedi [`LICENSE`](LICENSE)).
Cybernauti Musica è un'opera derivata da SimpMusic: origine, modifiche e attribuzioni sono in
[`musica/NOTICE.md`](musica/NOTICE.md).

I nomi «Cybernauti», «Cybernauti Kit», «Cybernauti Musica» e la mascotte Nauti identificano i progetti di Cybernauti:
se distribuisci una tua versione modificata, usa un nome e un'icona tuoi.

Sono progetti sperimentali, forniti così come sono, senza garanzie.
