# Fonti dei dati di rilevamento

I lexicon in `app/src/main/assets/lexicons/` sono generati da dataset aperti tramite
[`tools/build-lexicons.ps1`](tools/build-lexicons.ps1). Nessun dato personale reale è
incluso: sono liste di nomi possibili, cognomi possibili e toponimi ufficiali.

| File | Voci | Fonte | Licenza |
|------|------|-------|---------|
| `first_names.txt` | ~9.100 | [napolux/paroleitaliane](https://github.com/napolux/paroleitaliane) (`9000_nomi_propri.txt`) + lista curata di nomi stranieri comuni in Italia | MIT |
| `surnames.txt` | ~36.700 | [napolux/paroleitaliane](https://github.com/napolux/paroleitaliane) (`lista_38000_cognomi.txt`) | MIT |
| `places.txt` | ~9.000 | [ISTAT — Elenco dei comuni italiani](https://www.istat.it/it/archivio/6789) (comuni, denominazioni bilingui, province, regioni) | [CC BY 3.0 IT](https://creativecommons.org/licenses/by/3.0/it/) |
| `ambiguous.txt` | ~4.300 | Derivato: intersezione tra i nomi/cognomi e `60000_parole_italiane.txt` (MIT), i toponimi ISTAT e una lista curata di marchi/geografia | MIT + CC BY 3.0 IT |

## Il ruolo di `ambiguous.txt`

È la lista che protegge la precisione: contiene i nomi che sono **anche** parole comuni
("Rosa", "Franco"), toponimi ("Milano") o marchi ("Ferrari"). Il motore non li oscura mai
da soli — servono un titolo ("Sig.ra Rosa…"), una coppia nome+cognome ("Rosa Villa"), o la
coreferenza documentale (se "Rosa Villa" è confermato, ogni altra "Rosa" maiuscola del
documento viene oscurata).

## Aggiornare i dati

```powershell
powershell -ExecutionPolicy Bypass -File tools/build-lexicons.ps1
./gradlew :app:testDebugUnitTest    # gli smoke test convalidano formato e contenuti chiave
```

Lo script scarica le fonti, le normalizza (minuscolo, senza diacritici — la stessa forma
canonica usata da `Lexicon.kt` a runtime), deriva la lista degli ambigui e riscrive gli
asset con intestazione datata. I file sono ordinari `.txt`, una voce per riga: si possono
anche correggere a mano, aprendo una PR.
