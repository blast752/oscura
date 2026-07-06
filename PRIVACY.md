# Privacy statement

Oscura exists to remove personal data from documents, so it is built to be unable to
collect any.

## What leaves your device

Nothing. The app does not declare the `INTERNET` permission, so the operating system
prevents it from making network connections of any kind. There is no telemetry, no
crash reporting, no analytics, no ads, and no account.

## What the app stores

- **Preferences**: which redaction categories you enabled, your always-redact terms,
  and the last export format. Stored in the app's private storage, excluded from
  Android cloud backup and device-to-device transfer (`allowBackup=false`, empty
  extraction rules).
- **Working files**: the document you pick is copied into the app's private cache
  for processing and **deleted when processing ends**, even if you cancel. Camera
  captures are deleted when the scan is composed or discarded. Redacted outputs stay
  in the private cache until you save or share them, and are eventually evicted by
  the system with the rest of the cache.

## What the app reads

- The single document or photo you explicitly pick or capture. There is no
  background scanning, no media library indexing, no storage permission — access
  goes through the system picker and the system camera, one file at a time.

## OCR

Text recognition uses ML Kit's **bundled** on-device model: it ships inside the APK
and runs locally. No image or text is sent anywhere.

## Output

The redacted copy is yours. It is shared or saved only when you tap Share or Save,
via the standard Android share sheet / file picker.
