# Frayd

A free, open-source PvP client mod for Minecraft 1.21.11 (Fabric), aiming for features close to the paid clients.
Press `.` (period) in game to open the menu.

## Building

Run `./gradlew build`. The jar ends up in `build/libs`. Requires Java 21.

## License

Frayd is licensed under the [GNU General Public License v3.0](LICENSE) (GPL-3.0-only).

You're free to use, study, change and share it. If you share Frayd or anything built from it, you have to share
the full source code under the same license and keep the credits below. You can't take it closed-source or pass it
off as your own.

## Credits

- **NoFall**, **Nametags**, **Parkour**, **AirPlace** and **Velocity** are ported from [Meteor Client](https://github.com/MeteorDevelopment/meteor-client)'s modules of the same names,
  copyright (c) Meteor Development, licensed under GPL-3.0. **Flight**'s Packet anti-kick is ported from Meteor's Flight
  module too (only the anti-kick, not its flight). **BoatFly** is ported from Meteor's Boat Fly as it was before Meteor
  merged it into Entity Control (December 2025). The **/vclip** (and **.vclip**) chat command is ported from Meteor's
  VClip command. **BetterTab** is ported from Meteor's BetterTab.
- **Xray (Brute)** started as a port of the OreSim module of [Meteor Rejects](https://github.com/AntiCope/meteor-rejects),
  copyright (c) AntiCope, licensed under GPL-3.0. It now runs Minecraft's own world generator instead, and keeps OreSim's
  ore colours.
- **Confuse** is ported from the Confuse module of [Meteor Rejects](https://github.com/AntiCope/meteor-rejects), copyright (c)
  AntiCope, licensed under GPL-3.0.
- **AccuratePlace** is ported from [Accurate Block Placement Reborn](https://github.com/KadTheHunter/AccurateBlockPlacement-Reborn),
  copyright (c) 2019 Clayborn, 2022 Flourick, 2023 KadTheHunter and 2023 schwar, licensed under the MIT License.
- **Reach**, **AntiHunger**, **ElytraFly**, **CleanSpeed** (its Movement hack's "Override max speed") and the **Armor HUD** (its armor overlay) are based on [CheatUtils](https://github.com/Zergatul/cheatutils),
  copyright (c) 2022-present Zergatul, licensed under the MIT License.
- **OVERHEAT**'s arm animations run on [Player Animation Library](https://github.com/ZigyTheBird/PlayerAnimationLibrary),
  copyright (c) KosmX, Zigy and dima_dencep, licensed under the MIT License, bundled inside the Frayd jar. The OVERHEAT by itself's addition is credits to Fishy Studios's OVERHEAT Roblox/Unity project.
- **Fonts** (Comfortaa, Inter, JetBrains Mono, Lexend, Montserrat, Nunito, Poppins, Quicksand, Roboto) are licensed
  under the SIL Open Font License 1.1, and Ubuntu under the Ubuntu Font Licence 1.0. Their license texts are in
  `src/main/resources/assets/frayd/font/licenses/`.
