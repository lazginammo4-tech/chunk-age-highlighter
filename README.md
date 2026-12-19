# Chunk Age Highlighter (Fabric, Minecraft 1.21.11, nur Client)

Markiert Chunks mit einer halbtransparenten roten Box, die **wahrscheinlich** lange geladen waren.
Die Mod liest nur Blockdaten, die der Client ohnehin sieht, und trifft **keine sichere Aussage**
über eine Ladedauer von 24 Stunden.

## Jar ohne lokale Installation bauen (GitHub Actions)
1. Neues Repository auf github.com anlegen und ALLE Dateien und Ordner dieses Ordners hochladen
   ("Add file" > "Upload files", den ganzen Inhalt hineinziehen). Der Ordner `github` ist absichtlich sichtbar.
2. Den Ordner umbenennen, damit GitHub ihn erkennt: im Repository `github/workflows/build.yml` öffnen,
   oben rechts auf den Stift (Edit) klicken und im Namensfeld den Pfad auf
   `.github/workflows/build.yml` ändern (Punkt vor "github" ergänzen). Dann "Commit changes".
3. Reiter **Actions** öffnen. Der Workflow "Build mod jar" läuft (sonst "Run workflow").
4. Nach ca. 3 Minuten beim fertigen Lauf unter **Artifacts** `chunk-age-highlighter-jar` herunterladen.
5. Im ZIP liegt `chunk-age-highlighter-1.0.0.jar` (die `-sources.jar` wird nicht gebraucht).
   Diese Datei und die Fabric API 0.141.x für 1.21.11 in den `mods`-Ordner legen.

## Lokal bauen
Java 21 und Gradle 9.2 oder neuer:
```
gradle build
```
Ergebnis: `build/libs/chunk-age-highlighter-1.0.0.jar`

## Bedienung
Hotkey **K** (in den Steuerungsoptionen änderbar) schaltet die Markierung um.

## Heuristik (ChunkAnalyzer.java)
| Indikator | Punkte |
|---|---|
| Kelp-Köpfe mit Age 25 (>=8 / >=24 / >=48) | 2 / 3 / 4 |
| >=85 % aller Kelp-Köpfe (min. 8) ausgewachsen | 1 |
| Ausgewachsene Feldfrüchte (>=24 / >=64 / >=160) | 2 / 3 / 4 |
| >=90 % aller Feldfrüchte (min. 32) ausgewachsen | 1 |
| >=12 ausgewachsene Kürbis-/Melonenstiele oder Netherwarzen | 2 |

Markiert wird ab **>= 5 Punkten und >= 2 Indikatoren**. Kelp-Köpfe mit Age 25 entstehen nicht bei der
Weltgenerierung, sondern nur durch Wachstum.

Grenzen: Die Indikatoren sind teils korreliert. Knochenmehl, Dörfer und Spielerfarmen verfälschen das
Ergebnis. Fehlalarme und übersehene Chunks sind möglich. Schwellen in `ChunkAnalyzer` anpassen.
