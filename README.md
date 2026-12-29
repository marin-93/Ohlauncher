# Ohlauncher

Ein minimalistischer Android-Launcher nur mit Text: Privat und Arbeit sauber getrennt, Wetter und Uhrzeit an zwei Orten, ohne Werbung und ohne Tracking.

<img src="docs/vorschau.png" alt="Gezeichnete Vorschau: links der Startbildschirm mit Uhrzeit, Wetter und Apps, rechts die Liste der Arbeits-Apps" width="640">

## Funktionen

**Startbildschirm**

- Bis zu 10 Zeilen mit bis zu drei Apps: zwei direkt nebeneinander, etwa «Fahrplan / Ticket», und eine rechts, etwa für die Arbeit.
- Wetter neben dem Datum, für einen festen Ort oder den aktuellen Standort.
- Zwei eigene Orte: An einem siehst du Uhrzeit und Wetter des anderen, überall sonst die der Schweiz.
- Nächster Termin aus dem Kalender.
- Bildschirmzeit von heute, private und Arbeits-Apps zusammen.

**App-Liste**

- Umschalten zwischen Privat und Arbeit, auch mit einem Wisch.
- Das Arbeitsprofil lässt sich direkt pausieren. Pausierte Arbeits-Apps verschwinden vom Startbildschirm.
- Kontakte in der Suche, mit Anruf, WhatsApp und SMS.
- Apps, die schon auf dem Startbildschirm sind, lassen sich ausblenden. Die Suche findet sie weiterhin.
- Verknüpfungen von Apps, auch solche, die man zuerst einrichtet, und eigene Links.

Dazu kommen Backup und Wiederherstellung. Die App gibt es auf Deutsch, Englisch und brasilianischem Portugiesisch.

## Installieren

Ohlauncher braucht Android 8 oder neuer. Fertige APKs erscheinen unter [Releases](https://github.com/marin-93/Ohlauncher/releases).

Selbst bauen geht mit JDK 17 und dem Android SDK:

```
./gradlew assembleDebug
```

## Datenschutz

Die App hat keinen eigenen Server und sammelt nichts. Was sie wann an wen schickt, steht in der [Datenschutzerklärung](PRIVACY.md).

## Herkunft und Lizenz

Ohlauncher ist eine seit Dezember 2026 veränderte Fassung von [Olauncher](https://github.com/tanujnotes/Olauncher) von [@tanujnotes](https://github.com/tanujnotes) und steht wie das Original unter der [GNU GPLv3](LICENSE). Gegenüber dem Original fehlen unter anderem das tägliche Hintergrundbild, die Websuche, das Sperren per Doppeltipp, das Querformat und die meisten Sprachen.

Wetterdaten: [Open-Meteo.com](https://open-meteo.com) und MeteoSchweiz, [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).
