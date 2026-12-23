# DuoFly

Android-App zum Lernen mit eigenen Duolingo-Screenshots. Sie sortiert die Bilder nach Sprache, merkt sich in jeder Sprache die Stelle und zeigt öfter, was noch wackelt.

Sprachen: Englisch, Russisch, Ukrainisch, Griechisch, Latein, Tschechisch, Französisch, Italienisch, Spanisch.

Gemacht und geprüft für Android 17. Installieren lässt sie sich ab Android 7.0, dort wird aber nicht mehr getestet.

- [Was sie kann](#was-sie-kann)
- [So lernst du: Fragentopf und Lernrolle](#so-lernst-du-fragentopf-und-lernrolle)
- [Gruppen](#gruppen)
- [Gesten](#gesten)
- [Lernstand oder Bilddatei](#lernstand-oder-bilddatei)
- [Einsortieren und Ordner](#einsortieren-und-ordner)
- [Datenbank](#datenbank)
- [Installieren](#installieren)
- [Bauen](#bauen)

Dieselben Erklärungen in kurz stehen in der App unter „Mehr“ → „Hilfe“.

## Was sie kann

- **Weitermachen, wo du warst.** Beim Öffnen liegt sofort das letzte Bild in der zuletzt gelernten Sprache da. Jede Sprache hat ihre eigene Stelle; sie wird bei jedem Bild gespeichert und übersteht auch Absturz und Neustart. Die Sprache wechselst du oben links.
- **Bewerten in zehn Stufen**, von „wusste ich gar nicht“ bis „wusste ich sehr gut“. Danach richtet sich, wann die Karte wiederkommt.
- **Selbst einsortieren.** Neue Screenshots werden erkannt und in den Unterordner ihrer Sprache verschoben, auch wenn die App zu ist. Ist die Sprache unsicher, fragt die App im Eingang nach. Screenshots anderer Apps bleiben, wo sie sind.
- **Nachgeschlagenes dazulegen.** Wörterbuchseiten und das graue Übersetzungsfenster von Duolingo kommen als Gruppe zur Übung, zu der sie gehören.
- **Doppelte finden.** Verglichen wird der Text im Bild, nicht die Datei. Gefunden werden gleiche und fast gleiche Sätze.
- **Fragen wiederfinden.** Ein paar Wörter aus dem Satz, der Übersetzung oder der eigenen Notiz genügen. Gesucht wird in allen Sprachen oder nur in einer, der beste Treffer steht oben. Akzente und Großschreibung sind egal, „spasibo“ findet auch „спасибо“, und bei Tippfehlern kommt das Ähnlichste. Wörter in Anführungszeichen müssen genau so nebeneinanderstehen.
- **Dateien verwalten.** Umbenennen (auch viele auf einmal), in eine andere Sprache verschieben, löschen, Text und Notizen bearbeiten.
- **Bilder bearbeiten.** Zuschneiden, drehen, markieren und unterstreichen, als Kopie oder anstelle des Originals.

## So lernst du: Fragentopf und Lernrolle

Die Logik stammt aus [Danis-JQuiz](https://github.com/oldy-22/Danis-JQuiz) und ist um zehn Bewertungsstufen erweitert.

- Im **Fragentopf** liegen alle Karten einer Sprache, die noch nicht fertig sind.
- Die **Lernrolle** ist ein kleiner Stapel daraus, am Anfang 6 Karten. Gezeigt wird nur, was auf ihr liegt, immer mit Zufall gezogen. Wird ein Platz frei, rückt eine zufällige Karte aus dem Fragentopf nach.
- Eine **Sperre** heißt: Trifft der Zufall diese Karte, wird sie einmal übersprungen, verliert dabei eine Sperre, und es wird neu gezogen.

| Bewertung | Was passiert | Sperren |
| --- | --- | --- |
| 1 | bleibt auf der Lernrolle | keine, kommt beim ersten Treffer wieder |
| 2 | bleibt auf der Lernrolle | 1 |
| 3 | bleibt auf der Lernrolle | 2 |
| 4 | bleibt auf der Lernrolle | 3 |
| 5 | bleibt auf der Lernrolle | 4 |
| 6 | fliegt von der Lernrolle, bleibt im Fragentopf | keine |
| 7 | fliegt von der Lernrolle, bleibt im Fragentopf | 1 vor der Wiederaufnahme |
| 8 | fliegt von der Lernrolle, bleibt im Fragentopf | 2 vor der Wiederaufnahme |
| 9 | fliegt von der Lernrolle, bleibt im Fragentopf | 3 vor der Wiederaufnahme |
| 10 | fertig, raus aus dem Fragentopf | – |

Oben in der Mitte steht, wie viele Karten auf der Lernrolle und im Fragentopf liegen und wie viele fertig sind. Ein Tipp darauf zeigt die Lernrolle; dort und in den Einstellungen stellst du ihre Größe ein (3 bis 30). Klein heißt: Dieselben Karten kommen schnell wieder.

Die zuletzt gezeigten Karten kommen nicht sofort noch einmal. Weiterblättern ohne Bewertung ändert am Lernstand nichts. Ist der Fragentopf leer, beginnst du auf Wunsch von vorn; die Bewertungen bleiben dabei stehen.

Im Code (`learn/JQEngine.kt`) heißen die Dinge wie in JQuiz:

| Name | Bedeutung |
| --- | --- |
| `quizItemVector` | alle Karten einer Sprache |
| `unAskedQuestions` | Fragentopf |
| `learnRoll`, `LEARN_ROLL_SIZE` | Lernrolle und ihre Größe |
| `createLearnRoll()` | Lernrolle aus dem Fragentopf auffüllen |
| `getRandomLearnRollQuizItem()` | nächste Karte ziehen |
| `setQuizItemReady()`, `isReady` | fertig |
| `tasksBlocked` | Sperren einer Karte |
| `noAsk` | zuletzt gezeigt, kommt nicht gleich wieder |

## Gruppen

Hast du bis zu fünf Minuten nach einer Übung etwas nachgeschlagen, legt die App die Bilder zusammen:

- dieselbe Übung noch einmal, mit dem grauen Fenster, das beim Antippen eines Wortes aufgeht
- eine Seite aus einem Wörterbuch oder eine schlichte Seite, die ein Wort aus der Übung erklärt

Die Seite zieht dafür in den Sprachordner der Übung um. Beim Lernen kommen die Bilder direkt hintereinander, mit farbigem Rahmen und „Gruppe · Bild 1 von 3“. Eine Gruppe ist **eine** Karte: ein Platz auf der Lernrolle, einer im Fragentopf, eine Bewertung für alle.

Lag die App falsch, löst du ein Bild unter „Mehr“ aus der Gruppe. Umgekehrt kannst du dort mit dem vorigen Bild zusammenfassen oder in der Übersicht mehrere Bilder auswählen und gruppieren. Was du von Hand entscheidest, ändert die App nicht mehr.

## Gesten

| Geste | Wirkung |
| --- | --- |
| nach links wischen oder rechts an den Rand tippen | nächstes Bild |
| nach rechts wischen oder links an den Rand tippen | voriges Bild |
| doppelt tippen oder zwei Finger | vergrößern; nochmal doppelt tippen zeigt wieder das ganze Bild |
| nach unten wischen | Karte oder Gruppe von der Lernrolle werfen; sie bleibt im Fragentopf |

Die geschwungene **Linie über den Bildern** ist der Fortschritt der Arbeit im Hintergrund: Screenshots einsortieren, Texte lesen, Gruppen suchen. Du kannst dabei weiterlernen. Ein Tipp darauf öffnet die Einstellungen, die Benachrichtigung ebenso.

## Lernstand oder Bilddatei

| | Nur Lernstand | Bilddatei |
| --- | --- | --- |
| Beispiele | bewerten, von der Lernrolle werfen, gruppieren, von vorn beginnen | löschen, bearbeiten, umbenennen, andere Sprache |
| Was sich ändert | Einträge in der Datenbank und in der JSON-Sicherung | Dateien in deinen Screenshot-Ordnern |
| Zu erkennen an | normaler Schrift, „Nur Lernstand, Bild bleibt“ | roter Schrift, „Ändert die Bilddatei“ |
| Rückfrage | keine | vor dem Löschen immer |

Gelöschtes und Ersetztes liegt 30 Tage im Papierkorb der App und lässt sich so lange zurückholen.

## Einsortieren und Ordner

```
DCIM/Screenshots/            neue Screenshots
DCIM/Screenshots/Latein/     einsortiert
DCIM/Screenshots/Griechisch/
…
```

Je nach Hersteller ist es `Pictures/Screenshots`. In den Einstellungen lässt sich jeder dieser Ordner abwählen und ein eigener hinzufügen. Aus einem abgewählten Ordner liest die App nichts Neues mehr; was schon in Sprachordnern liegt, bleibt. Sprachordner, die es schon gibt, nutzt sie weiter, auch unter anderem Namen („Latin“, „Duolingo Francais“).

## Datenbank

Die App speichert alles in einer SQLite-Datenbank (`duofly.db`, über Room) in ihrem eigenen Bereich. Die Bilder selbst stehen nicht darin, nur ihr Pfad. Den genauen Aufbau jeder Version legt der Bau als JSON unter `app/schemas` ab; aktuell ist Version 3.

### `shots`: eine Zeile je Bild

| Spalte | Inhalt |
| --- | --- |
| `id` | laufende Nummer, darauf verweisen die anderen Tabellen |
| `path` | Pfad der Bilddatei, eindeutig |
| `status` | `NEW` gefunden, `ACTIVE` einsortiert, `UNSURE` im Eingang, `IGNORED` kein Duolingo, `TRASHED` im Papierkorb, `MISSING` Datei verschwunden |
| `language` | Sprache als Kürzel, etwa `la` |
| `position` | Platz in der Übersicht der Sprache |
| `takenAt`, `modifiedAt`, `sizeBytes` | Aufnahmezeit, Änderungszeit, Größe |
| `text`, `searchText` | erkannter Text; derselbe klein und ohne Akzente für Suche und Doppelte |
| `textIsEdited`, `readAgain` | Text von Hand verbessert; Text soll neu gelesen werden |
| `note` | eigene Notiz |
| `guess` | vermutete Sprache, wenn die App unsicher ist |
| `rating`, `ratedAt` | letzte Bewertung (1 bis 10) und wann |
| `isReady` | fertig, nicht mehr im Fragentopf |
| `onLearnRoll` | liegt auf der Lernrolle |
| `tasksBlocked` | übrige Sperren |
| `seenAt` | zuletzt gezeigt |
| `originalPath`, `trashedAt` | Ort vor dem Verschieben; wann gelöscht |
| `groupId` | `id` des ersten Bildes der Gruppe; leer bei einzelnen und ersten Bildern |
| `groupChecked` | schon verglichen, ob es zu einer Gruppe gehört |

Fragentopf und Lernrolle sind keine eigenen Tabellen, sondern Abfragen. Eine Karte ist eine Zeile mit `status = ACTIVE` und leerer `groupId`; der Lernstand einer Gruppe steht nur an ihrem ersten Bild.

- Fragentopf: Karten mit `isReady = 0`
- Lernrolle: Karten mit `isReady = 0` und `onLearnRoll = 1`

### `bookmarks`: die Stelle in jeder Sprache

| Spalte | Inhalt |
| --- | --- |
| `language` | Sprache, eine Zeile je Sprache |
| `currentItem`, `picture` | gezeigte Karte und das wievielte Bild der Gruppe (ab 0) |
| `nextItem` | schon gezogene nächste Karte |
| `noAsk` | zuletzt gezeigte Karten |
| `updatedAt` | wann gespeichert |

### `app_state`: eine Zeile für die ganze App

`language` (zuletzt gelernt), `learnRollSize`, `autoSort`, `extraFolders` (hinzugefügte Ordner), `skippedFolders` (abgewählte Ordner), `lastScanAt`, `lastBackupAt`.

### `kept_apart`: keine Doppelten

`firstId` und `secondId`: zwei Bilder mit ähnlichem Text, die du beide behalten willst.

### Sicherung als JSON

Lernstand, Bewertungen, Notizen, Gruppen und Ordnerwahl schreibt die App zusätzlich nach `Documents/DuoFly/duofly-sicherung.json`. Nach einer Neuinstallation holt sie den Stand von dort zurück und erkennt die Bilder an Name und Größe wieder. Die Datei enthält keine Bilder. Sicherungen älterer Versionen lassen sich weiter einlesen.

## Installieren

1. `app-arm64-v8a-release.apk` aufs Handy kopieren und öffnen. Android fragt einmal, ob es Apps aus dieser Quelle installieren darf. Für alte 32-Bit-Handys und den Emulator gibt es `app-universal-release.apk`.
2. Beim ersten Start den Zugriff auf alle Dateien erlauben (bis Android 10: auf Speicher). Den braucht die App, weil Android die Screenshots anlegt und fremde Dateien sonst nicht verschoben werden dürfen.

Die App hat keine Internet-Berechtigung. Die Texterkennung läuft auf dem Handy.

Beim ersten Mal dauert das Einsortieren mehrerer tausend Bilder eine Weile. Lernen geht schon währenddessen, und es läuft weiter, wenn du die App verlässt.

Beim Update von 1.1 bleiben Bilder, Bewertungen, Notizen und Lesezeichen erhalten. Mit 10 Bewertetes gilt als fertig, alles andere liegt im Fragentopf. Danach vergleicht die App einmal alle Bilder, um Gruppen zu finden.

## Bauen

Android Studio mit SDK-Plattform 37.2 und JDK 21 oder neuer.

```
gradlew testDebugUnitTest    # Tests
gradlew assembleRelease      # beide APKs, in app/build/outputs/apk/release/
```

Die Release-Fassung ist mit dem Debug-Schlüssel des jeweiligen PCs signiert. Ein Update lässt sich deshalb nur vom selben PC aus darüberinstallieren; sonst erst deinstallieren, der Lernstand kommt aus der Sicherung zurück. Für den Play Store wäre ein eigener Schlüssel nötig.

| Paket | Inhalt |
| --- | --- |
| `recognize` | Ist es Duolingo, was steht da, welche Sprache ist es, gehört es zur Übung davor? |
| `search` | Fragen nach Wörtern finden und ordnen |
| `files` | Ordner abgleichen, einsortieren, gruppieren, Dateiaktionen, Doppelte, Sicherung |
| `learn` | Fragentopf, Lernrolle, Lesezeichen |
| `data` | Datenbank (Room) |
| `background` | Einsortieren ohne offene App |
| `ui` | Oberfläche (Jetpack Compose) |

## Lizenzen

DuoFly steht unter der [Apache-Lizenz 2.0](LICENSE). Enthalten sind Tesseract mit den Sprachdaten `rus`, `ukr` und `ell` (Apache-Lizenz 2.0) und die Texterkennung von Google ML Kit (ML Kit Terms of Service).

DuoFly ist ein privates Projekt und hat nichts mit der Duolingo, Inc. zu tun.
