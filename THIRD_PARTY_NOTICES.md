# Third-party notices

Oscura is licensed under [Apache-2.0](LICENSE). It builds on the following
third-party components.

## Libraries

| Component | License |
|---|---|
| Kotlin standard library & coroutines (JetBrains) | Apache-2.0 |
| AndroidX (Core, Lifecycle, Activity, ExifInterface, ProfileInstaller) | Apache-2.0 |
| Jetpack Compose & Material 3 (Google) | Apache-2.0 |
| ML Kit Text Recognition, bundled model (Google) | [Google APIs Terms of Service](https://developers.google.com/ml-kit/terms) — **proprietary binary**, runs fully on-device |

ML Kit is the only closed-source dependency. It is linked as a separate library and
never receives data over the network; see [PRIVACY.md](PRIVACY.md).

## Detection data

The lexicons under `app/src/main/assets/lexicons/` are derived from openly licensed
datasets (MIT word lists, ISTAT CC BY 3.0 IT). Full sources, entry counts and
licences are documented in [DATA_SOURCES.md](DATA_SOURCES.md).

## Font

**Space Grotesk** — Copyright 2020 The Space Grotesk Project Authors
(https://github.com/floriankarsten/space-grotesk), bundled at
`app/src/main/res/font/space_grotesk.ttf` under the SIL Open Font License 1.1.
Full license text: [licenses/space-grotesk-OFL.txt](licenses/space-grotesk-OFL.txt).
