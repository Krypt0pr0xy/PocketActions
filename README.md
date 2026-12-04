# PocketActions

Preisvergleich, Preisverlauf und Aktionen für Schweizer Online-Shops – als Flutter-App
(Android jetzt, iPhone mit derselben Codebasis später).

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

## Funktionsweise
Kein Server nötig: Die App liest die öffentlich sichtbaren Preise direkt auf dem Gerät aus
(schema.org JSON-LD, Meta-Tags als Fallback) und speichert alles lokal in SQLite.
Hinweis: Einige Shops (v. a. Galaxus/Digitec) blockieren automatische Abfragen teilweise –
dann zeigt die App den Fehler am Angebot an; die übrigen Shops funktionieren weiter.

## Bauen (Android)
```bash
flutter pub get
flutter test
flutter build apk --release      # -> build/app/outputs/flutter-apk/app-release.apk
```
Oder auf GitHub pushen: der Workflow `.github/workflows/android.yml` baut die APK automatisch
(Download unter *Actions → Artifacts*).

## Später: iPhone
```bash
flutter create --platforms=ios --org ch.pocketactions .
```
Danach in `ios/Runner/Info.plist` für die Hintergrundprüfung ergänzen:
`UIBackgroundModes` → `fetch`, `processing` und
`BGTaskSchedulerPermittedIdentifiers` → `pocketactions.refresh`.
Teilen aus anderen Apps erfordert unter iOS zusätzlich eine Share-Extension.

## Struktur
```
lib/
  main.dart                 App, Navigation, Empfang geteilter Links
  shops.dart                Shop-Definitionen (Such-/Aktions-URLs, Link-Muster)
  models.dart               Product, Offer, PricePoint
  services/scraper.dart     Abruf & Parser (JSON-LD, Listen)
  services/monitor.dart     Hinzufügen, Shop-Abgleich, Preisprüfung, Historie
  services/background.dart  periodische Hintergrundprüfung
  services/database.dart    SQLite
  screens/                  Warenkorb, Artikel (Diagramm), Hinzufügen, Aktionen, Einstellungen
```
