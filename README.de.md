# Folgen-Ripper

[English](README.md)

Rippt die Folgen einer Serien-Disc mit MakeMKV und benennt sie in der richtigen Reihenfolge.
Als Beleg dient „Alle abspielen“ auf der Disc. Fehlt es oder widerspricht es sich, gilt die
Reihenfolge als nicht gesichert, und das Programm fragt nach, statt zu raten.

Oberfläche auf Deutsch und Englisch, hell und dunkel. Voreingestellt gilt, was das System vorgibt.

Voraussetzungen: [MakeMKV](https://www.makemkv.com) und `ffprobe` (Teil von FFmpeg).

## Stand

Unter Windows 11 mit Blu-ray-Daten getestet. DVDs, macOS und Linux sind vorgesehen, aber noch ungetestet.

Belegt wird die Reihenfolge, in der die Disc die Folgen abspielt. Die Nummer der ersten Folge steht nicht auf
der Disc und muss geprüft werden.

## Bauen (JDK 21)

    ./gradlew run                    # direkt starten
    ./gradlew createDistributable    # fertiges Programm in build/compose/binaries/main/app
    ./gradlew packageDmg             # macOS-Installer, nur auf einem Mac
    ./gradlew packageDeb             # Linux-Paket, nur unter Linux

## Aufbau

- `domain`: Reihenfolge, Abgleich und Benennung, ohne Abhängigkeiten
- `data`: MakeMKV, ffprobe, Dateien, Einstellungen, Unterschiede der Betriebssysteme
- `presentation`: MVVM mit einem unveränderlichen `UiState` und einmaligen `UiEvent`s
- `ui`: Compose-Oberfläche
- `composeResources/values` (Englisch) und `values-de` (Deutsch): alle Texte. Die Fachlogik meldet nur ein
  typisiertes `Problem`, erst die Oberfläche macht daraus Text.

Alle Versionen stehen in `gradle/libs.versions.toml`.

## Codestil

Zerlegt wird nach Position mit eckigen Klammern (Kotlin 2.5): `val [name, items] = …`

    ./gradlew ktlintFormat    # formatieren
    ./gradlew ktlintCheck     # prüfen, läuft auch bei ./gradlew check mit

## Tests

    ./gradlew test                              # Logik und Oberflächenbilder (build/screens)
    ./gradlew test -PtestDisc=<Ordner BDMV>     # dazu ganze Abläufe mit echtem MakeMKV

## Rechtliches

Folgen-Ripper ist ein unabhängiges Projekt und steht in keiner Verbindung zu GuinpinSoft, dem Hersteller von
MakeMKV. Es enthält keinen Code zum Umgehen von Kopierschutz, sondern ruft das installierte MakeMKV auf. Ob und
welche Discs kopiert werden dürfen, hängt vom jeweiligen Land ab. Dafür ist jeder selbst verantwortlich.

## Lizenz

Copyright (C) 2026 diasDominik

[GNU General Public License, Version 3](LICENSE). Die Schriften Red Hat Display und Red Hat Text stehen unter der
[SIL Open Font License 1.1](src/main/resources/font/OFL.txt).
