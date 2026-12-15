<h1 align="center">
  SF PV
</h1>

<h3 align="center">
  SkyFart Profile Viewer
</h3>

<p align="center">
  The classic NotEnoughUpdates <code>/pv</code> for Hypixel SkyBlock, on modern Minecraft.
</p>

SF PV (SkyFart Profile Viewer) brings back the profile viewer from [NotEnoughUpdates](https://github.com/NotEnoughUpdates/NotEnoughUpdates)
(Minecraft 1.8.9) as a Fabric mod for Minecraft 26.2 and 26.3. It recreates NEU's window, tabs and page layouts,
and runs on the codebase of [SkyBlockPV](https://github.com/meowdding/skyblock-pv).

Source code: <https://github.com/xeloh/SkyFart-Profile-Viewer>

## Features

- **The classic NEU layout.** NEU's window, top tabs, side buttons, profile selector, player search and
  "Open in SkyCrypt" button, drawn with NEU's own textures.
- **Every part of a SkyBlock profile.** NEU's pages for the main page, dungeons, extra stats, inventories,
  collections, pets, mining, trophy fishing and the bestiary. Foraging, farming, the museum, the Chocolate Factory
  and the Rift come from SkyBlockPV and are laid out to fit the same window.
- **Held pet items.** The Pets page shows the item each pet is holding, with its icon and name; hover it for the full
  item tooltip. Hovering a pet in the grid adds a `Held Item` line to its tooltip.
- **SkyBlock XP breakdown.** NEU's SkyBlock Level page, updated to today's tasks: what each category has given, what is
  left, and how much of the XP the API doesn't explain. Open it with the second button on the left of the main page.
- **Skill overflow levels.** Optionally show levels past the maximum on maxed skills, with the progress and XP in
  the tooltip. Turn it on in `/pv config`.
- **Settings in `/pv config`.** Like NEU's settings, with a page layout editor: reorder the top tabs and pick the
  page `/pv` opens on.
- **SkyBlock only.** `/pv` only opens while you are in Hypixel SkyBlock, where the item textures it needs are
  loaded. Anywhere else it says so in chat.
- **Quality-of-life features.**
  - A button in Hypixel's own profile viewer that opens a player's profile here.
  - A chat message to open the profile of whoever joins your Party Finder group.
  - Clicking a player's name in chat opens their profile.

## Commands

| Command          | What it does                                    |
|------------------|-------------------------------------------------|
| `/pv`            | Opens your own profile.                         |
| `/pv <username>` | Opens another player's profile.                 |
| `/pv config`     | Opens the settings. Works anywhere, not just in SkyBlock. |

`/sfpv pv [username]` and `/sfpv` (settings) also work, and so does `/sbpv` in place of `/sfpv`.

## Compatibility

This mod takes over the `/pv` command, including SkyBlocker's. To use SkyBlocker's profile viewer instead,
run `/skyblocker pv`.

## Installing

Requires [Fabric Loader](https://fabricmc.net/use/), [Fabric API](https://modrinth.com/mod/fabric-api) and
[Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin). Download the jar for your Minecraft
version (`SF-PV-26.2-<version>.jar` or `SF-PV-26.3-<version>.jar`) and put it in your
`mods` folder.

## Credits

This mod would not exist without these two projects:

- **[NotEnoughUpdates](https://github.com/NotEnoughUpdates/NotEnoughUpdates)** by Moulberry and the NEU
  contributors: the original 1.8.9 profile viewer's UI design, page layouts and textures. Licensed under the
  GNU LGPL 3.0. The museum XP and Rift Guide lists come from its
  [item repository](https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO) (MIT).
- **[SkyBlockPV](https://github.com/meowdding/skyblock-pv)** by Owdding (Meowdding): the Fabric codebase for
  Minecraft 26.2+ this mod is built on. Portions of this code are from the SkyBlockPv mod.

SF PV is not affiliated with or endorsed by the NotEnoughUpdates or SkyBlockPV teams, or by
Hypixel. Report problems with this mod [here](https://github.com/xeloh/SkyFart-Profile-Viewer/issues), not to either
upstream project.

## License

See [LICENSE](LICENSE). In short: code from SkyBlockPV is under the SkyBlockPv License (MIT with an attribution
requirement), SkyBlockPV's other assets are under CC BY 4.0, and the textures and design from NotEnoughUpdates are
under the GNU LGPL 3.0 ([COPYING.LESSER](COPYING.LESSER), [COPYING](COPYING)).
