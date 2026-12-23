# Speak Easy

A bigger, friendlier chat for Minecraft, on Fabric and NeoForge.

This is the Minecraft 1.21.1 branch, for Fabric (with Fabric API) and NeoForge 21.1.60 or newer. The [main branch](https://github.com/WBMJunior-Minecraft/speak-easy) is for Minecraft 26.x. Both have the same features, commands, presets and safety settings, and the settings and world files are the same, so a 1.21.1 server that moves to 26.x keeps its channels, pictures and mutes.

- **Emoji:** type `:heart:` or `:tada:` and it shows as a Twemoji picture. Start typing `:hea` for suggestions: like commands, Tab fills in the top one and each Tab (or arrow key) after that fills in the next, the mouse wheel scrolls, and Enter or a click finishes it. Or open the picker with the smiley button at the end of the chat box. All 1,868 standard emoji are there.
- **@mentions:** type `@` to pick from the players online, shown with their faces. Online players' names are colored in chat, and a message that mentions you gets a gold bar beside it and plays a bell.
- **Channels:** each player can make a few chat channels, public or invite-only. Tabs above the chat box switch where your chat goes.
- **Pictures and GIFs:** send a PNG, JPEG or GIF with the picture button or by dropping the file on the game window. It shows right in chat; click it to see it bigger. The server cleans every picture (re-encodes it, strips hidden data, shrinks it) before anyone sees it.
- **Safety tools for staff:** a word filter, a chat rate limit, `/report`, picture approval, muting a player's pictures, and deleting a picture from everyone's chat.

Players without Speak Easy can still join a server that has it. They see channel messages as normal chat and see "[sent a picture]" for pictures.

## For server owners

Settings live in `config/speakeasy.properties`, made the first time the server starts. Pick a preset and change anything under it, then run `/speakeasy reload`.

| Preset | Meant for | Pictures | Channels | Word filter |
|---|---|---|---|---|
| `camp` | Young players | Off | Only staff make them, no private ones | On, with a chat rate limit |
| `friends` (default) | People who know each other | On | Private allowed | Off |
| `open` | Public servers | Staff approve each one | Private allowed | On, with limits |

The word list is `config/speakeasy-words.txt`. Channels, pictures, pictures waiting for approval and the moderation log are kept in the world folder under `speakeasy/`.

### Commands

| Command | Who | What it does |
|---|---|---|
| `/ch` | Everyone | Shows your channels and where your chat goes |
| `/ch create <name> [invite]` | Everyone | Makes a channel; add `invite` for an invite-only one |
| `/ch join`, `/ch leave`, `/ch list` | Everyone | Join, leave or browse channels |
| `/ch talk <name>` / `/ch talk all` | Everyone | Sends your chat to a channel, or back to everyone |
| `/ch say <name> <message>` | Everyone | One message to a channel |
| `/ch invite`, `/ch kick`, `/ch members`, `/ch delete` | Channel owner (and staff) | Manage a channel |
| `/report <player> [reason]` | Everyone | Sends staff the player's last few messages |
| `/speakeasy reports` | Staff | The latest reports |
| `/speakeasy pictures waiting`, `approve <id>`, `deny <id>`, `delete <id>` | Staff | Picture approval and removal |
| `/speakeasy pictures mute <player>` / `unmute <player>` | Staff | Stop or allow one player's pictures |
| `/speakeasy reload` | Staff | Reads the settings again |

Staff are players at `staff.permission_level` (2 by default, which is ops).

## Building

Needs Java 21.

```
./gradlew build --configure-on-demand
```

Jars land in `fabric/build/libs` and `neoforge/build/libs`. The game and loader versions are in `versions/1.21.1.properties`, and the game calls that differ from 26.x are in `common/src/compat/mc1_21_1`.

The one part built differently from 26.x is emoji inside a chat message: Minecraft 1.21.1 can't put a picture in a line of text, so the build makes a font out of the emoji pictures (`EmojiFontTask` in `build-logic`), and chat draws each emoji as a letter of it. Copied chat and the game's log still have the real emoji.

`scripts/run-client-xvfb.sh fabric` (or `neoforge`) runs the tests in a real game on a virtual screen and saves screenshots of the chat box: emoji, suggestions, the picker, mentions, channels and pictures, what the `camp` and `open` presets let players do, and the bugs fixed in 1.0.1. To try it on a server that's already running instead, set `SE_TEST_SERVER=host:port` first; `JoinClientTest` says what else it takes. Releasing is in `RELEASING.md`.

## Credits

- Emoji graphics are [Twemoji](https://github.com/jdecked/twemoji), copyright Twitter, Inc and other contributors, licensed under [CC-BY 4.0](https://creativecommons.org/licenses/by/4.0/). The SVG drawings were turned into 32x32 PNG pictures.
- The mod icon is the Twemoji grin and framed picture, cut from an in-game screenshot by `scripts/make_icon.py`.
- Emoji names and shortcodes come from [Emojibase](https://emojibase.dev) (MIT license).
- Full notices are in `common/src/main/resources/assets/speakeasy/emoji/CREDITS.txt`, which ships inside the mod.

Everything else is our own code, with no other mods or libraries needed.

## Authors and license

Made by WBMJunior and Claude. Licensed under the GNU Lesser General Public License v3.0 (see `LICENSE.md`).

Nothing in this world is permanent, but truths like math clearly are. I hope you see the order of our universe and realize its creator is intentional. He desires a relationship with you. Jesus loves you, died for you, and lives again that you can live again free from the chains of evil. He has transformed my life, I pray He transforms yours. God bless!
