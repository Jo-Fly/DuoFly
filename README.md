# DuoFly

Android-App zum Lernen mit eigenen Duolingo-Screenshots. Sie sortiert die Bilder nach Sprache, merkt sich in jeder Sprache die Stelle und zeigt öfter, was noch wackelt.

Sprachen: Englisch, Russisch, Ukrainisch, Griechisch, Latein, Tschechisch, Französisch, Italienisch, Spanisch.

Gemacht und geprüft für Android 17. Installieren lässt sie sich ab Android 7.0, dort wird aber nicht mehr getestet.

## Was sie kann

- **Weitermachen, wo du warst.** Beim Öffnen liegt sofort das letzte Bild in der zuletzt gelernten Sprache da. Jede Sprache hat ihre eigene Stelle; sie wird bei jedem Bild gespeichert und übersteht auch Absturz und Neustart. Die Sprache wechselst du oben links.
- **Bewerten in zehn Stufen**, von „wusste ich gar nicht“ bis „wusste ich sehr gut“. Danach richtet sich, wann das Bild wiederkommt.
- **Selbst einsortieren.** Neue Screenshots werden erkannt und in den Unterordner ihrer Sprache verschoben, auch wenn die App zu ist. Ist die Sprache unsicher, fragt die App im Eingang nach. Screenshots anderer Apps bleiben, wo sie sind.
- **Doppelte finden.** Verglichen wird der Text im Bild, nicht die Datei. Gefunden werden gleiche und fast gleiche Sätze.
- **Dateien verwalten.** Umbenennen (auch viele auf einmal), in eine andere Sprache verschieben, löschen, Text und Notizen bearbeiten.
- **Bilder bearbeiten.** Zuschneiden, drehen, markieren und unterstreichen, als Kopie oder anstelle des Originals.
- **Fragen wiederfinden.** Ein paar Wörter aus dem Satz, der Übersetzung oder der eigenen Notiz genügen. Gesucht wird in allen Sprachen oder nur in einer, der beste Treffer steht oben. Akzente und Großschreibung sind egal, „spasibo“ findet auch „спасибо“, und bei Tippfehlern kommt das Ähnlichste. Wörter in Anführungszeichen müssen genau so nebeneinanderstehen.

Gelöschtes und Ersetztes liegt 30 Tage im Papierkorb.

## Wann ein Bild wiederkommt

| Bewertung beim ersten Mal | Rückkehr nach etwa |
| --- | --- |
| 1 oder 2 | 4 Bildern |
| 3 oder 4 | 11 Bildern |
| 5 | 28 Bildern |
| 6 | 1 Tag |
| 7 | 3 Tagen |
| 8 | 1 Woche |
| 9 | 2 Wochen |
| 10 | 5 Wochen |

Jeder Abstand schwankt zufällig, etwa zwischen dem 0,6- und dem 1,5-fachen. So prägst du dir den Inhalt ein und nicht die Reihenfolge. Wer ein Bild wieder weiß, sieht es danach seltener, am Ende nur noch alle paar Monate. Nach höchstens drei Wiederholungen hintereinander kommt ein neues Bild aus der Reihe.

Die Idee stammt aus der Lernrolle von [Danis-JQuiz](https://github.com/oldy-22/Danis-JQuiz).

## Wo die Bilder liegen

```
DCIM/Screenshots/            neue Screenshots
DCIM/Screenshots/Latein/     einsortiert
DCIM/Screenshots/Griechisch/
…
```

Je nach Hersteller ist es `Pictures/Screenshots`; weitere Ordner lassen sich in den Einstellungen hinzufügen. Sprachordner, die es schon gibt, nutzt die App weiter, auch unter anderem Namen („Latin“, „Duolingo Francais“).

Lernstand, Bewertungen und Notizen sichert die App in `Documents/DuoFly/duofly-sicherung.json`. Nach einer Neuinstallation holt sie den Stand von dort zurück.

## Installieren

1. `app-arm64-v8a-release.apk` aufs Handy kopieren und öffnen. Android fragt einmal, ob es Apps aus dieser Quelle installieren darf. Für alte 32-Bit-Handys und den Emulator gibt es `app-universal-release.apk`.
2. Beim ersten Start den Zugriff auf alle Dateien erlauben (bis Android 10: auf Speicher). Den braucht die App, weil Android die Screenshots anlegt und fremde Dateien sonst nicht verschoben werden dürfen.

Die App hat keine Internet-Berechtigung. Die Texterkennung läuft auf dem Handy.

Beim ersten Mal dauert das Einsortieren mehrerer tausend Bilder eine Weile. Lernen geht schon währenddessen, und es läuft weiter, wenn du die App verlässt.

## Bauen

Android Studio mit SDK-Plattform 37.2 und JDK 21 oder neuer.

```
gradlew testDebugUnitTest    # Tests
gradlew assembleRelease      # beide APKs, in app/build/outputs/apk/release/
```

Die Release-Fassung ist mit dem Debug-Schlüssel des jeweiligen PCs signiert. Ein Update lässt sich deshalb nur vom selben PC aus darüberinstallieren; sonst erst deinstallieren, der Lernstand kommt aus der Sicherung zurück. Für den Play Store wäre ein eigener Schlüssel nötig.

| Paket | Inhalt |
| --- | --- |
| `recognize` | Ist es Duolingo, was steht da, welche Sprache ist es? |
| `search` | Fragen nach Wörtern finden und ordnen |
| `files` | Ordner abgleichen, einsortieren, Dateiaktionen, Doppelte, Sicherung |
| `learn` | Reihenfolge, Lesezeichen, Wiederholungen |
| `data` | Datenbank (Room) |
| `background` | Einsortieren ohne offene App |
| `ui` | Oberfläche (Jetpack Compose) |

## Lizenzen

DuoFly steht unter der [Apache-Lizenz 2.0](LICENSE). Enthalten sind Tesseract mit den Sprachdaten `rus`, `ukr` und `ell` (Apache-Lizenz 2.0) und die Texterkennung von Google ML Kit (ML Kit Terms of Service).

DuoFly ist ein privates Projekt und hat nichts mit der Duolingo, Inc. zu tun.
