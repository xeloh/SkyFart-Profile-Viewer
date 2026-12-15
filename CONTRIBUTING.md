# Contributing to SF PV (SkyFart Profile Viewer)

Bug reports, ideas and pull requests are welcome at <https://github.com/xeloh/SkyFart-Profile-Viewer>.

- **Bugs:** open an [issue](https://github.com/xeloh/SkyFart-Profile-Viewer/issues). Include the player and page, your
  Minecraft version, and the log if the game crashed.
- **Upstream projects:** this mod is built on NotEnoughUpdates' design and SkyBlockPV's code. Please report problems
  with this mod here, not to either of those projects.

## Prerequisites

- **JDK 25**, for example [Eclipse Temurin 25](https://adoptium.net/temurin/releases/?version=25)
- **IDE:** [IntelliJ IDEA](https://www.jetbrains.com/idea/download/) is recommended. These plugins help:
    - [Minecraft Development](https://plugins.jetbrains.com/plugin/8327-minecraft-development)
    - [Stonecutter Dev](https://plugins.jetbrains.com/plugin/25044-stonecutter-dev)

## Building

```powershell
git clone https://github.com/xeloh/SkyFart-Profile-Viewer.git
cd SkyFart-Profile-Viewer
.\gradlew.bat build
```

On macOS or Linux, use `./gradlew build`.

The jars are written to `build/libs/`, one per Minecraft version: `SF-PV-26.2-<version>.jar` and
`SF-PV-26.3-<version>.jar`. To build a single version, run `.\gradlew.bat :26.2:build` or
`.\gradlew.bat :26.3:build`.

The build treats every Kotlin warning as an error, so please make sure both versions build cleanly.

## Project layout

- One codebase covers several Minecraft versions using [Stonecutter](https://stonecutter.kikugie.dev/). Shared
  code is in `src/main`, and version-specific code in `src/<version>` or behind Stonecutter comments in `src/main`.
- The NEU-style window, tabs and pages are in `src/main/kotlin/me/owdding/skyblockpv/screens/`. NEU's own
  rendering helpers are recreated in `screens/windowed/neu/`.
- Translations are in `src/lang/`.

## Libraries

- [SkyBlockAPI](https://github.com/SkyBlockAPI/SkyblockAPI): SkyBlock data and helpers (location, items,
  currencies and so on).
- [MeowddingLib](https://github.com/meowdding/meowdding-lib): rendering (Displays, Layouts) and common
  utilities.

## License

By contributing you agree that your contribution is released under the same terms as the rest of the project (see
[LICENSE](LICENSE)).
