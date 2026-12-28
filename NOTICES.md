# Code, artwork and third-party notices

## Original program code

SPDX-License-Identifier: GPL-3.0-only

Mewnth's original mobile and Rust desktop code, tests and build scripts are licensed under the [GNU General Public License, version 3 only](LICENSE). No later version is selected. Third-party components keep their own licenses.

When sharing a modified program, preserve the license and notices, identify your changes and their dates, and license the covered work under GPLv3. When distributing binaries, provide the corresponding source under [GPLv3 sections 4–6](LICENSE). For a download, one option is to offer the exact matching source, including required build and installation scripts, alongside the binary at no extra charge. Include installation information where required. A link to a moving branch is not a substitute.

## Illustrations and branding

The [five theme packs](shared/src/commonMain/composeResources/files/themes/) use original, code-drawn illustrations. The month artwork, page backs, stickers, launcher artwork, widget previews, screenshots and Mewnth branding are **not** licensed under the code grant. No separate permission to reuse these assets or the brand is granted here.

The app builds bundle artwork. Before redistributing the full tree or a build, replace those assets with ones you can distribute or obtain separate, compatible permission. The fonts below are distinct from the artwork.

## Bundled fonts

The fonts use the **SIL Open Font License 1.1**. Each linked folder contains the font files and their copyright and license notices (`OFL-*.txt`). Keep those notices with redistributed fonts, including in packaged apps, and observe any Reserved Font Names when modifying fonts.

| Pack | Font families |
| --- | --- |
| [Doodle](shared/src/commonMain/composeResources/files/themes/doodle/fonts/) | Pangolin, Patrick Hand |
| [Meadow](shared/src/commonMain/composeResources/files/themes/meadow/fonts/) | DM Serif Display, Outfit |
| [Pantry](shared/src/commonMain/composeResources/files/themes/pantry/fonts/) | Bangers, Bowlby One SC, Bree Serif, Bungee, Caprasimo, Chicle, Concert One, DM Serif Display, Leckerli One, Lilita One, Nunito, Oleo Script, Outfit, Yeseva One |
| [Peekaboo](shared/src/commonMain/composeResources/files/themes/peekaboo/fonts/) | Fredoka, Nunito |
| [Riso](shared/src/commonMain/composeResources/files/themes/riso/fonts/) | Barlow Condensed, Lilita One |

## Tooling and libraries

- The Gradle wrapper is distributed under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0). [gradlew](gradlew) and [gradlew.bat](gradlew.bat) retain their original notices. The [wrapper JAR](gradle/wrapper/gradle-wrapper.jar) contains the license in `META-INF/LICENSE`.
- Mobile builds resolve Kotlin, Compose Multiplatform, AndroidX, SQLDelight and other libraries through [Gradle](gradle/libs.versions.toml). Native desktop builds use Cargo, including GPUI. Check the resolved dependencies and retain the required license texts and attributions for the actual build you ship. This index is not a complete set of binary distribution notices.
