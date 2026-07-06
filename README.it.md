<p align="center">
  <img src="docs/logo.svg" alt="Oscura — oscuramento irreversibile dei documenti, in locale" width="720">
</p>

<p align="center">
  <a href="https://github.com/blast752/oscura/actions/workflows/ci.yml"><img src="https://github.com/blast752/oscura/actions/workflows/ci.yml/badge.svg" alt="CI"></a>
  <a href="https://github.com/blast752/oscura/releases"><img src="https://img.shields.io/github/v/release/blast752/oscura?include_prereleases&color=0E4A50" alt="Ultima release"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/licenza-Apache--2.0-blue" alt="Licenza: Apache-2.0"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/rete-nessuna-0E4A50" alt="Nessun accesso alla rete">
</p>

**Oscura** prende un documento — Word, Excel, PowerPoint, PDF, immagine, testo o una foto dalla fotocamera — e ne produce una copia **nello stesso formato** con i dati sensibili **distrutti in modo irreversibile**, non nascosti. Nomi, indirizzi, codici fiscali, IBAN, telefoni, email, numeri di documento: spariti dal file, irrecuperabili.

Pensata per l'era dell'AI: condividi contratti, referti, fatture e lettere con chatbot e servizi cloud **dopo** che i dati personali hanno lasciato il file. Tutta l'elaborazione avviene sul dispositivo — l'app non dichiara nemmeno il permesso `INTERNET`. In più è uno **scanner documenti completo** (rilevamento bordi, correzione prospettica, filtri, PDF multipagina) che sostituisce le funzioni a pagamento delle classiche app di scansione, offline e open source.

*Read this in [English](README.md).*

---

## Cosa riconosce e oscura

| Categoria | Come viene riconosciuta |
|---|---|
| Nomi e cognomi | Lexicon aperti (~9.100 nomi, ~36.700 cognomi) + titoli (`Sig.`, `Dott.ssa`…) + etichette (`Cliente:`…) + **coreferenza documentale** |
| Codice fiscale | Struttura (anche con spazi) + **checksum**, con **riparazione dei caratteri confusi dall'OCR** (0↔O, 1↔I, 8↔B…) |
| Partita IVA | 11 cifre + checksum ufficiale + intervallo del codice ufficio |
| IBAN / carte / BIC | MOD-97 (ISO 13616), Luhn + prefissi di circuito, BIC etichettato |
| Indirizzi e luoghi | Odonimi (`Via`, `P.zza`, `Corso`… + civico), CAP + comune (lexicon ISTAT), contesto personale (`residente a…`, `nato a…`) |
| Date di nascita | Solo dal contesto (`nato il…`, `data di nascita:`) — le date ordinarie restano |
| Documenti e targhe | Passaporto, CIE, patente, tessera sanitaria (prefisso + Luhn), targhe, numeri etichettati |
| Email e telefoni | Pattern rigorosi + plausibilità (prefissi italiani/internazionali, etichette `Tel.`) — niente falsi positivi su protocolli e date |
| Parole personalizzate | Termini scelti dall'utente, sempre rimossi, insensibili a maiuscole e accenti |

### Il modello di accuratezza

Tre livelli di evidenza, in ordine di affidabilità:

1. **checksum** (CF, P.IVA, IBAN, carte, tessera sanitaria): una sequenza è oscurata solo
   se è *matematicamente* un dato valido — zero falsi positivi strutturali;
2. **contesto** (titoli, etichette, `residente a…`): il contesto stesso è la prova, e
   conferma anche nomi stranieri o assenti dai lexicon;
3. **lexicon + regole di sostegno**: un nome noto conferma l'intera sequenza
   ("Michele Di Pietro", "ROSSI MARIO"); un cognome sicuro cattura nomi ignoti
   ("Yuki Esposito"); i ~4.300 nomi **ambigui** ("Rosa", "Ferrari", "Milano") non
   scattano mai da soli, così la prosa ordinaria sopravvive.

Sopra a tutto, la **coreferenza documentale**: una volta confermato "Mario Rossi" in
qualunque punto, ogni altra occorrenza di "Rossi" — una firma, un'intestazione, un
foglio diverso dello stesso file — viene oscurata in tutto il documento.

In caso di dubbio il motore preferisce **oscurare in più**: per uno strumento di privacy
il falso negativo è l'unico errore davvero costoso.

## Formati supportati

| Formato | Strategia |
|---|---|
| Testo (`.txt/.csv/.md/.log`) | Sostituzione dei caratteri in place con `█` |
| Word (`.docx`) | Testo nei run XML (anche diviso tra run), note, intestazioni/piè, commenti, autori delle revisioni |
| Excel (`.xlsx`) | Stringhe condivise e inline, commenti classici e threaded, testi dei disegni, intestazioni; le **celle numeriche** con PII validata (cellulari, P.IVA, carte) diventano celle testo oscurate |
| PowerPoint (`.pptx`) | Testo di slide, note e commenti, autori dei commenti classici e moderni |
| PDF | Rasterizzazione → OCR a piena pagina → riquadri neri → PDF ricostruito **in streaming** |
| Immagini (`.jpg/.png/…`) | OCR → riquadri neri sui pixel; il re-encode elimina anche gli EXIF (GPS incluso) |
| **Scansione da fotocamera** | Rilevamento bordi → correzione prospettica → filtri scanner → JPEG (1 pagina) o PDF (multipagina), con scelta finale: oscura o salva com'è |

Per tutti i formati Office vengono inoltre **azzerati i metadati identificativi**
(autore, ultimo autore, società, autori di commenti e revisioni) e **rimossa la
miniatura incorporata** della prima pagina — che altrimenti farebbe trapelare il
contenuto originale per intero.

## Lo scanner integrato

Implementato interamente in-app, senza librerie di visione esterne né moduli scaricati
a runtime:

- **rilevamento del foglio**: Sobel + trasformata di Hough guidata dal gradiente sul
  raster di analisi; i quattro angoli restano sempre regolabili a mano;
- **correzione prospettica**: trasformazione proiettiva con proporzioni ricavate dai
  lati opposti del quadrilatero;
- **filtri**: *Documento* (appiattimento dell'illuminazione + bilanciamento del bianco +
  testo nitido: le ombre spariscono e la carta torna bianca) e *B/N* (binarizzazione
  morbida antialiased); lo stesso miglioramento alimenta l'OCR, quindi **migliora anche
  l'oscuramento**;
- **multipagina**: più scatti diventano un unico PDF scritto in streaming; alla fine si
  sceglie se oscurare il risultato o salvarlo così com'è.

La fotocamera è quella di sistema: l'app non chiede il permesso `CAMERA`. Il nucleo
matematico (rilevamento, geometria, filtri) è puro Kotlin/JVM in `domain/scan/`, coperto
da unit test su immagini sintetiche.

## Perché l'oscuramento è irreversibile

- **Testo / Office**: i caratteri sensibili vengono **sostituiti** dentro l'XML, non
  nascosti: l'originale non esiste più nel file. Se una parte non è riscrivibile,
  l'elaborazione **fallisce chiusa** — mai emettere byte non oscurati.
- **PDF / immagini**: la pagina è rasterizzata e i pixel sotto i riquadri sono
  **distrutti**. Il PDF prodotto è solo-immagini, senza alcun layer di testo — il che
  copre in modo trasparente anche PDF scansionati o fotografati.

## Architettura

```
domain/pii/          Motore di rilevamento: Lexicon (forma canonica), Patterns e
                     Validators centralizzati, finder componibili, PiiDetector con
                     scansione multi-chunk e coreferenza. Puro Kotlin/JVM: l'intera
                     superficie di accuratezza è coperta da unit test locali.
domain/scan/         Matematica dello scanner: quadrilateri (Hough), geometria, filtri.
domain/redaction/    Sostituzione irreversibile con █
data/processing/     Un processore per formato + RedactionService (factory unica)
data/pdf/            ImagePdfWriter: writer PDF minimale in streaming (memoria O(1 pagina))
data/ocr/            ML Kit on-device; OcrPage mappa i match a livello pagina sui box parola
data/                LexiconRepository (assets), PreferencesStore (preset versionato)
ui/                  Jetpack Compose + Material 3 (Home / Revisione scan / Elaborazione / Risultato)
assets/lexicons/     Pacchetti dati versionati e rigenerabili (vedi DATA_SOURCES.md)
```

I processori estraggono il testo a modo loro e lo passano **in un'unica chiamata** allo
stesso `DocumentScanner`: è questo che rende possibile la coreferenza tra pagine, fogli e
paragrafi. Pattern, validatori, stringhe e versioni sono definiti una sola volta.

### Dati aggiornabili, non hardcoded

I lexicon sono file di testo in `assets/lexicons/`, generati da dataset aperti (ISTAT,
liste MIT) con [`tools/build-lexicons.ps1`](tools/build-lexicons.ps1) e convalidati dagli
smoke test. Migliorare il riconoscimento non richiede toccare il codice: si rigenera o si
corregge il pacchetto dati. Fonti e licenze in [DATA_SOURCES.md](DATA_SOURCES.md).

## Prestazioni

Ottimizzata per i SoC ARM a 64 bit moderni — Snapdragon 8 Gen 1/2/3 e 8 Elite,
Dimensity 9300/9400 e successivi, Exynos 2400/2500 — restando compatibile da Android 8.0:

- le release contengono solo **arm64-v8a + armeabi-v7a**, minimizzate da R8 full mode
  con resource shrinking (~20 MB di APK, modello OCR incluso);
- **compatibile con le pagine da 16 KB** (verificato con `zipalign -P 16`);
- i **baseline profile** di Compose e AndroidX sono compilati nell'APK e installati al
  primo avvio via `profileinstaller`: prestazioni AOT senza warm-up del JIT;
- la pipeline immagini lavora su `IntArray` piatti con aritmetica fixed-point e filtri
  separabili a passata singola; le pagine PDF fluiscono una alla volta, quindi la
  memoria resta costante qualunque sia la dimensione del documento;
- nessun blob dipendenze cifrato per il Play Store e nessun metadato VCS nell'APK:
  build riproducibili.

## Build e test

Requisiti: **JDK 17+** e **Android SDK Platform 37** (o Android Studio aggiornato).

```bash
./gradlew :app:testDebugUnitTest    # il motore: validatori, finder, coreferenza, OOXML, PDF writer
./gradlew :app:assembleDebug        # APK di debug
./gradlew :app:assembleRelease      # APK release (firmata se esiste keystore.properties)
```

Per firmare: copia `keystore.properties.sample` in `keystore.properties` e punta al tuo
keystore.

## Privacy

- Nessun permesso di rete, nessuna telemetria, `allowBackup=false`, backup cloud e
  trasferimento tra dispositivi disabilitati.
- I file temporanei vivono nella cache privata e l'input viene eliminato a fine
  elaborazione, anche se annullata. L'output è condiviso solo su azione esplicita.
- Dei documenti Office vengono ripuliti anche metadati e miniatura; delle immagini
  vengono rimossi gli EXIF.

Dichiarazione completa in [PRIVACY.md](PRIVACY.md).

## Limiti noti e direzioni

- Formati legacy (`.doc/.xls/.ppt`) non supportati; le parti `customXml/` di Office e le
  etichette dei grafici Excel non sono scansionate.
- Il riconoscimento dei nomi è ottimizzato per documenti italiani; il rilevamento
  strutturale (IBAN, carte, email, telefoni) è già internazionale.
- L'OCR usa il modello on-device di ML Kit — l'unico componente closed-source (ed è ciò
  che per ora tiene l'app fuori dal repo principale di F-Droid). Il seam `PiiFinder` è
  pensato perché un backend NER/OCR aperto possa essere aggiunto come finder aggiuntivo
  senza toccare il resto.

## Contribuire

Segnalazioni, correzioni ai lexicon e casi di test per il rilevamento sono i contributi
più preziosi — vedi [CONTRIBUTING.md](CONTRIBUTING.md). Ogni modifica al motore di
rilevamento deve arrivare con uno unit test che fissa il nuovo comportamento.

## Licenza

[Apache-2.0](LICENSE) © blast752. I componenti di terze parti sono elencati in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
