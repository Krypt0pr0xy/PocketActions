# PocketActions fürs iPhone

Oberfläche und Logik kommen aus `shared/` (Kotlin, Compose Multiplatform). Dieser Ordner ist nur die Hülle.

## Bauen
- **GitHub Actions** (`.github/workflows/ios.yml`): baut bei jedem Push eine unsignierte `PocketActions.ipa` auf den Branch `ipa`.
- **Mac:** `brew install xcodegen && cd iosApp && xcodegen && open PocketActions.xcodeproj`, Team unter *Signing & Capabilities* wählen, iPhone anschliessen, ▶︎.

## Aufs iPhone ohne Mac
Die unsignierte IPA mit [Sideloadly](https://sideloadly.io) (Windows/Mac) und der eigenen Apple-ID signieren und installieren.
- Kostenlose Apple-ID: läuft 7 Tage, dann neu installieren.
- Apple Developer Program (99 USD/Jahr): 1 Jahr gültig, Verteilung über TestFlight möglich.

## Unterschiede zu Android
- Updates kommen über die neue IPA (kein In-App-Update).
- Hintergrundprüfung: iOS entscheidet selbst, wann sie läuft (BGAppRefresh).
