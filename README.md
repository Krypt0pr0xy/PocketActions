<p align="center">
  <img src="docs/icon.png" width="96" alt="PocketActions-Icon">
</p>

<h1 align="center">PocketActions</h1>

<p align="center">
  <b>Preisvergleich, Preisverlauf und Aktionen für Schweizer Online-Shops.</b><br>
  Kein Konto, kein Server: Alles läuft und bleibt auf deinem Handy.
</p>

<p align="center">
  <a href="https://github.com/Krypt0pr0xy/PocketActions/raw/apk/PocketActions.apk"><img src="https://img.shields.io/badge/Download-APK-2EA66F?style=for-the-badge&logo=android&logoColor=white" alt="APK herunterladen"></a>
  <img src="https://img.shields.io/badge/Android-9%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 9+">
  <img src="https://img.shields.io/badge/Kotlin-Compose%20Multiplatform-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin">
</p>

<p align="center">
  <img src="docs/screens.png" alt="Warenkorb, Artikel mit Preisverlauf, Suche, Aktionen und Einstellungen">
</p>

## Funktionen

| | |
|---|---|
| 🛒 **Imaginärer Warenkorb** | Artikel per Suche (alle Shops gleichzeitig), per Link oder über *Teilen → PocketActions* aus Shop-App oder Browser |
| ⚖️ **Preisvergleich** | Derselbe Artikel wird in den anderen Shops gesucht (über EAN, sonst Name). Günstigste Kombination auf einen Blick |
| 📈 **Preisverlauf** | Diagramm pro Artikel, eine Linie pro Shop, Wunschpreis als Linie, Zeitraum 7 T bis alles |
| 🔔 **Überwachung** | Prüfung im Hintergrund (stündlich bis täglich), Meldung bei Preissenkung oder erreichtem Wunschpreis |
| 🏪 **Im Laden abholbar** | Filter *Alle Shops / Im Laden abholbar / Nur online*: Brauchst du etwas sofort, zeigen Suche und Preisvergleich nur Shops mit Filialen |
| 🏷️ **Aktionen** | Aktionen aller Shops auf einen Blick, mit Rabatt in % neben dem Preis, nach Kategorie und Marke filterbar |
| ↕️ **Beste Deals zuerst** | Sortieren nach *Günstigste* oder *Grösster Rabatt*, in Aktionen, Suche und Kategorien |
| 🗂️ **Kategorien beobachten** | Statt eines Artikels eine ganze Kategorie, Marke oder Suche in den Warenkorb legen (z. B. alle reduzierten Einhell-Werkzeuge). Neue Treffer werden gemeldet |
| ➕ **Eigene Shops** | Fehlt ein Shop? Produkt-Link teilen, der Shop wird automatisch übernommen, oder in den Einstellungen per Link hinzufügen |
| 🎨 **4 Designs** | Kontrast, Feuilleton, Magazin, Terminal, jeweils hell und dunkel, gleich wie in allen Pocket-Apps |
| ⬆️ **Update in der App** | *Einstellungen → Nach Updates suchen* lädt die neue Version direkt herunter |

## Shops

23 Schweizer Shops plus eigene, einzeln oder pro Gruppe ein- und ausschaltbar (🏪 = Filialen, vor Ort kaufen oder abholen):

| Gruppe | Shops |
|---|---|
| Elektronik & Haushalt | Brack · Galaxus 🏪 · Digitec 🏪 · Interdiscount 🏪 · Microspot 🏪 · MediaMarkt 🏪 · Fust 🏪 · Nettoshop · Conrad |
| Baumarkt & Garten | Jumbo 🏪 · Hornbach 🏪 · Bauhaus 🏪 · OBI 🏪 · Landi 🏪 · Migros / Do it + Garden 🏪 · Coop Bau+Hobby 🏪 |
| Warenhaus & Wohnen | Manor 🏪 · Otto's 🏪 · IKEA 🏪 · Pfister 🏪 · Conforama 🏪 |
| Sport | Decathlon 🏪 · Ochsner Sport 🏪 |

> Viele Shops laden ihre Suchtreffer erst per Script oder schützen sich vor automatischen Abfragen.
> Dann zeigt die App den Grund an und bietet *Im Browser* an: dort suchen, Link mit *Teilen → PocketActions*
> übernehmen. Ab dann überwacht die App den Preis wie bei jedem anderen Shop.
> Der Filter *Im Laden abholbar* richtet sich danach, ob der Shop Filialen hat. Den Lagerbestand
> einer bestimmten Filiale kann die App nicht abfragen.

## Designs

<p align="center">
  <img src="docs/themes.png" alt="Die vier Designs in hell und dunkel">
</p>

## Installation

1. [**PocketActions.apk**](https://github.com/Krypt0pr0xy/PocketActions/raw/apk/PocketActions.apk) auf dem Handy herunterladen und öffnen.
2. Falls gefragt: *Installation aus unbekannten Quellen* erlauben.
3. Spätere Versionen bietet die App selbst an.

## Funktionsweise

Die App liest die öffentlich sichtbaren Preise direkt auf dem Gerät aus (schema.org JSON-LD,
Meta-Tags als Fallback) und speichert alles lokal. Es gibt keine Werbung, kein Tracking und kein Konto.

## Für Entwickler

```bash
./gradlew :app:testDebugUnitTest      # Parser- und UI-Tests (Screenshots in app/build/screens)
./gradlew :app:assembleRelease        # -> app/build/outputs/apk/release/app-release.apk
scripts/publish-apk.sh                # bauen und auf Branch apk veröffentlichen (version.json fürs Update)
```

```
app/      Android: MainActivity, Hintergrundprüfung (WorkManager), Tests
shared/   gemeinsamer Code für Android und iPhone (Compose Multiplatform)
  data/   Shops, Modell, Speicher, Preisüberwachung, Demo-Daten
  net/    HTTP und Scraper (JSON-LD, Listen)
  ui/     Warenkorb, Artikel, Hinzufügen, Aktionen, Einstellungen, Update
```

Neuer Shop: ein Eintrag in `shared/src/commonMain/kotlin/app/pocketactions/data/Shops.kt`.
