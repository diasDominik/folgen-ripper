# Folgen-Ripper

[Deutsch](README.de.md)

Rips the episodes of a series disc with MakeMKV and names them in the right order ("Folgen" is German for
episodes). The proof is the "Play all" title on the disc. If it is missing or contradicts itself, the order counts
as not confirmed, and the program asks instead of guessing.

Finished rips can be put in order as well: their picture data is compared with the large "Play all" file.

The user interface comes in English and German, light and dark, and follows the system by default.

Requirements: [MakeMKV](https://www.makemkv.com) and `ffprobe` (part of FFmpeg).

## Status

Tested on Windows 11 with Blu-ray data. DVDs, macOS and Linux are supported by design but still untested.

What gets confirmed is the order in which the disc plays the episodes. The number of the first episode is not
stored on the disc and has to be checked.

## Building (JDK 21)

    ./gradlew run                    # start directly
    ./gradlew createDistributable    # ready-to-run program in build/compose/binaries/main/app
    ./gradlew packageDmg             # macOS installer, only on a Mac
    ./gradlew packageDeb             # Linux package, only on Linux

## Structure

- `domain`: order, matching and naming, independent of the other layers
- `data`: MakeMKV, ffprobe, files, settings, differences between operating systems
- `presentation`: MVVM with one immutable `UiState` and one-off `UiEvent`s
- `ui`: Compose user interface
- `composeResources/values` (English) and `values-de` (German): all texts. The domain only reports a typed
  `Problem`, and the user interface turns it into text.

All versions are listed in `gradle/libs.versions.toml`.

## Code style

Position-based destructuring uses square brackets (Kotlin 2.5): `val [name, items] = …`

    ./gradlew ktlintFormat    # format
    ./gradlew ktlintCheck     # check, also part of ./gradlew check

## Tests

    ./gradlew test                             # logic and user interface images (build/screens)
    ./gradlew test -PtestDisc=<BDMV folder>    # adds complete runs with the real MakeMKV

The complete runs expect a specific test disc, described in `RipperFlowTest`.

## Legal

Folgen-Ripper is an independent project and is not affiliated with GuinpinSoft, the maker of MakeMKV. It contains
no code to circumvent copy protection; it calls the installed MakeMKV. Whether and which discs may be copied
depends on the country, and everyone is responsible for that themselves.

## License

Copyright (C) 2026 diasDominik

[GNU General Public License, version 3](LICENSE). The fonts Red Hat Display and Red Hat Text are licensed under the
[SIL Open Font License 1.1](src/main/resources/font/OFL.txt).
