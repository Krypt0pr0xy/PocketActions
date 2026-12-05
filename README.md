# PocketActions

Preisvergleich, Preisverlauf und Aktionen für Schweizer Online-Shops – in Kotlin
(Compose Multiplatform: Android jetzt, iPhone mit demselben Code in `shared/`).

## Funktionen
- **Distributoren wählbar**: Brack, Galaxus, Digitec, Interdiscount, Microspot, MediaMarkt
  (Einstellungen → an/aus). Weitere Shops: ein Eintrag in `lib/shops.dart`.
- **Imaginärer Warenkorb**: Artikel per Suche (alle Shops gleichzeitig), per Link oder über
  „Teilen → PocketActions“ aus der Shop-App/dem Browser hinzufügen.
- **Preisvergleich**: derselbe Artikel wird automatisch in den anderen Shops gesucht
  (über EAN, sonst Name). Günstigste Kombination und „alles bei einem Shop“-Summe.
- **Preishistorie**: Diagramm pro Artikel, eine Linie pro Shop, Zeitraum 7T/30T/90T/1J/Alle.
- **Ständige Überwachung**: Hintergrundprüfung (WorkManager, 1–24 h), Benachrichtigung bei
  Preissenkung oder erreichtem Wunschpreis.
- **Aktionen**: reduzierte Artikel im Warenkorb (Streichpreis oder ≥5 % unter 30-Tage-Schnitt)
  und die Aktions-/Tagesangebotsseiten der Shops.
- **Demo-Daten** (Einstellungen) zum Ausprobieren ohne Internet.

## Update direkt aus der App
Einstellungen → App → „Nach Updates suchen“ (zusätzlich stille Prüfung beim Start).
Die App liest `version.json` auf dem Branch `apk`, lädt die APK, prüft SHA-256 und
öffnet den Android-Installer. Veröffentlichen: `scripts/publish-apk.sh`
(baut, pusht auf `apk`). Voraussetzung: Repo bzw. Branch `apk` öffentlich lesbar.
Download: https://github.com/Krypt0pr0xy/PocketActions/raw/apk/PocketActions.apk

## Funktionsweise
Kein Server nötig: Die App liest die öffentlich sichtbaren Preise direkt auf dem Gerät aus
(schema.org JSON-LD, Meta-Tags als Fallback) und speichert alles lokal.

## Bauen
```bash
./gradlew :app:testDebugUnitTest      # Parser- und UI-Tests (Screenshots in app/build/screens)
./gradlew :app:assembleRelease        # -> app/build/outputs/apk/release/app-release.apk
scripts/publish-apk.sh                # bauen + auf Branch apk veröffentlichen
```

## Struktur
```
app/      Android: MainActivity, Hintergrundprüfung (WorkManager), Tests
shared/   gemeinsamer Code (Android + iOS)
  data/   Shops, Modell, Speicher, Preisüberwachung, Demo-Daten
  net/    HTTP & Scraper (JSON-LD, Listen)
  ui/     Warenkorb, Artikel (Diagramm), Hinzufügen, Aktionen, Einstellungen, Update
```
