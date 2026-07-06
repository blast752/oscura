# Contributing to Oscura

Thanks for helping make document redaction better. The most valuable contributions,
in rough order:

1. **False negatives** — a piece of PII the engine missed. Open an issue with a
   *minimal synthetic* example (never real personal data) or, better, a failing test.
2. **False positives** — ordinary text that got redacted. Same drill.
3. **Lexicon fixes** — a missing surname, a mislabelled ambiguous entry. These are
   plain text files under `app/src/main/assets/lexicons/`; see
   [DATA_SOURCES.md](DATA_SOURCES.md) for how they're generated.
4. Code, docs, translations.

## Ground rules

- **Every detection change ships with a test.** The whole accuracy surface lives in
  pure JVM code (`domain/`), so `./gradlew :app:testDebugUnitTest` covers it — no
  device or emulator needed.
- **Fail closed.** Any code path that could emit unredacted bytes on error is a bug,
  not a trade-off.
- **No new permissions, no network.** The empty manifest permission list is the
  product.
- **One source of truth.** Patterns go in `Patterns.kt`, checksums in `Validators.kt`,
  colours in the theme, dimensions in `Dimens.kt`. If you're repeating a literal,
  you're in the wrong place.
- Match the style around you (4-space indent, trailing commas, KDoc that explains
  *why*). Avoid drive-by reformatting.

## Dev setup

```bash
git clone https://github.com/blast752/oscura
cd oscura
./gradlew :app:testDebugUnitTest    # engine tests, pure JVM
./gradlew :app:assembleDebug        # debug APK
```

JDK 17+ and Android SDK Platform 37 are required (any recent Android Studio works).

To regenerate the detection lexicons from their upstream datasets:

```powershell
powershell -ExecutionPolicy Bypass -File tools/build-lexicons.ps1
./gradlew :app:testDebugUnitTest    # smoke tests validate format and key contents
```

## Pull requests

- Keep them focused: one fix or one feature per PR.
- Explain the *behavioural* change in the description; a before/after snippet of a
  redacted document says more than a paragraph.
- CI must be green (`test` + `assembleRelease`).

## Reporting sensitive issues

If your finding means **redacted output can leak original data**, do not open a
public issue — follow [SECURITY.md](SECURITY.md) instead.
