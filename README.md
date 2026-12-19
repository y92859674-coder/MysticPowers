# MysticPowers

Supernatural abilities for Paper and Purpur 1.21.11 with particle effects, sounds, cooldowns and an inventory menu.

Abilities: **Dash**, **Blink**, **Shockwave**, **Speed Burst**, **Energy Shield**. The plugin is expandable: each ability is one class extending `AbstractAbility` and registered in `AbilityManager.registerDefaults()`.

## Compatibility

| Item | Value |
|---|---|
| Server | Purpur 1.21.11 (Paper 1.21.11 based) |
| Also runs on | Paper 1.21.11 (no Purpur-only API is used) |
| Java | 21 |
| API | `io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT` |
| NMS / dependencies | none |

The exact Purpur build number was not verified. Check https://purpurmc.org/downloads for the latest 1.21.11 build.

## Install

1. Build the jar (below) or take `target/MysticPowers-1.0.0.jar`.
2. Put it in the server's `plugins/` folder and start the server.
3. Edit `plugins/MysticPowers/config.yml`, then run `/powers reload`.

## Build

Requires JDK 21 and Maven 3.8+.

    mvn clean package

The jar is created in `target/MysticPowers-1.0.0.jar`.

## Using it

Players own abilities (given by an admin), select one in the menu, and press **F** (swap hands) to fire it.

## Commands

| Command | Permission | What it does |
|---|---|---|
| `/powers` | `mysticpowers.use` | Open the menu (console: list abilities) |
| `/powers help` | `mysticpowers.use` | Show commands |
| `/powers list` | `mysticpowers.use` | List your abilities |
| `/powers select <ability>` | `mysticpowers.use` | Select the ability fired by F |
| `/powers use <ability>` | `mysticpowers.use` | Use an ability now |
| `/powers give <player> <ability>` | `mysticpowers.admin.give` | Give an ability |
| `/powers remove <player> <ability>` | `mysticpowers.admin.remove` | Remove an ability |
| `/powers reload` | `mysticpowers.admin.reload` | Reload config.yml |
| `/powers info` | `mysticpowers.use` | Plugin information |

Alias: `/mpowers`.

## Permissions

| Permission | Default |
|---|---|
| `mysticpowers.use` | everyone |
| `mysticpowers.admin` (give, remove, reload) | op |
| `mysticpowers.ability.*` | everyone (dash, blink, shockwave, speed-burst, energy-shield) |

Using an ability needs both the ability permission **and** ownership (via `/powers give` or `settings.default-abilities`).

## Configuration reference (config.yml)

- `settings.trigger.swap-hands` / `require-sneak`: how abilities are fired.
- `settings.default-abilities`: abilities new players start with.
- `settings.performance.max-particles-per-effect`: hard particle cap per effect call.
- `gui.*`: title, rows (3-6), filler and locked materials, glow, click sound, all menu texts.
- `messages.*`: every chat message (MiniMessage format).
- `abilities.<id>.*`: `enabled`, `display-name`, `description`, `icon`, `cooldown`, `permission`, ability-specific numbers, `particles.*` (type, colors, size) and `sounds.*` (sound, volume, pitch).

Dash keys: `distance`, `duration-ticks`, `max-speed`, `vertical-multiplier`, `stop-on-collision`, `fall-damage-grace-ticks`.
Blink: `distance`. Shockwave: `radius`, `expand-ticks`, `knockback-strength`, `vertical-knockback`, `damage`, `affect-players`, `affect-mobs`.
Speed Burst: `duration-seconds`, `amplifier`. Energy Shield: `duration-seconds`, `radius`, `damage-reduction`.

## Testing checklist

1. Start the server: no errors, "enabled with 5 abilities" in the console.
2. `/powers give <you> dash`, then press F: dash with particles and sound, no fall damage.
3. Dash into a wall: stops cleanly. Dash again immediately: cooldown message.
4. Test Blink at a wall, in a 1-block gap and over lava.
5. Test Shockwave with a second player or mobs nearby.
6. Open `/powers`: left-click selects, right-click activates, close and page buttons work.
7. Quit, die and change world during a dash or shield: no errors in the console.
8. `/powers reload` after editing numbers and messages.
9. Restart: owned and selected abilities persist (`data.yml`).

## Known limitations

- Shockwave with `damage: 0` bypasses PvP-protection plugins. Set a small damage value if you need them to apply.
- Speed Burst replaces a stronger Speed effect the player already has.
- Anti-cheat plugins may flag dash velocity; whitelist the plugin if needed.
- The menu shows cooldowns as a snapshot taken when it was opened or last clicked.
- Player data stays in memory for every player who has joined.
