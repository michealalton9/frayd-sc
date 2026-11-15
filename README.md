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
  module too (only the anti-kick, not its flight).
- **Xray (Brute)** started as a port of the OreSim module of [Meteor Rejects](https://github.com/AntiCope/meteor-rejects),
  copyright (c) AntiCope, licensed under GPL-3.0. It now runs Minecraft's own world generator instead, and keeps OreSim's
  ore colours.
- **Reach** and **AntiHunger** are based on the hacks of the same names in [CheatUtils](https://github.com/Zergatul/cheatutils),
  copyright (c) 2022-present Zergatul, licensed under the MIT License.
- **OVERHEAT**'s arm animations run on [Player Animation Library](https://github.com/ZigyTheBird/PlayerAnimationLibrary),
  copyright (c) KosmX, Zigy and dima_dencep, licensed under the MIT License, bundled inside the Frayd jar.
- **Fonts** (Comfortaa, Inter, JetBrains Mono, Lexend, Montserrat, Nunito, Poppins, Quicksand, Roboto) are licensed
  under the SIL Open Font License 1.1, and Ubuntu under the Ubuntu Font Licence 1.0. Their license texts are in
  `src/main/resources/assets/frayd/font/licenses/`.
