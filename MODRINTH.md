<!-- Modrinth listing for Speak Easy. It covers both 26.x and 1.21.1, so the same text fits
     the one project once the 1.21.1 jars are up. Paste everything below the line into the
     project's Description; the other fields are listed here for reference.
     Name: Speak Easy
     Slug: speak-easy
     Summary: A bigger, friendlier chat: emoji, @mentions, channels, pictures and GIFs, with safety tools for staff.
     Categories: Social, Utility
     Environment: Client and server (works with only one, with fewer features)
     License: LGPL-3.0-only
     Icon: common/src/main/resources/assets/speakeasy/icon.png
     Source: https://github.com/WBMJunior-Minecraft/speak-easy
     Issues: https://github.com/WBMJunior-Minecraft/speak-easy/issues
-->
---

A bigger, friendlier Minecraft chat, with emoji, @mentions, channels and pictures, and safety tools so staff stay in charge.

Minecraft 1.21.1 and 26.1 to 26.4, on Fabric (needs Fabric API) and NeoForge. On 1.21.1, NeoForge has to be 21.1.60 or newer. Download the file for your Minecraft version and loader.

## What it adds

- **Emoji:** type `:heart:` or `:tada:` and it shows as a Twemoji picture. Typing `:hea` brings up suggestions, shortest first. Like commands, Tab fills in the top one, and each Tab or arrow key after that fills in the next. The smiley button at the end of the chat box opens a picker with all 1,868 standard emoji.
- **@mentions:** type `@` to pick from the players online, shown with their faces. Online players' names are colored in chat. When someone mentions you, their message gets a gold bar beside it and plays a bell.
- **Channels:** players can make their own chat channels, public or invite-only. Tabs above the chat box switch where your chat goes.
- **Pictures and GIFs:** send a PNG, JPEG or GIF with the picture button, or drop the file on the game window. It shows right in chat; click it to see it bigger. The server cleans every picture first: it re-encodes it, strips hidden data and shrinks it.
- **Staff tools:** a word filter, a chat rate limit, `/report`, picture approval, muting one player's pictures, and deleting a picture from everyone's chat.

## Where to install it

- **On the server** for channels, pictures and the staff tools.
- **On each player's game** for emoji, suggestions, @mentions and pictures in chat. Emoji and @mentions also work on servers without the mod.

Players without Speak Easy can still join a server that has it. They see channel messages as normal chat, and "[sent a picture]" for pictures.

## Presets

Settings live in `config/speakeasy.properties`. Pick a preset and change anything under it, then run `/speakeasy reload`.

| Preset | Meant for | Pictures | Channels | Word filter |
| --- | --- | --- | --- | --- |
| `camp` | Young players | Off | Only staff make them, no private ones | On, with a chat rate limit |
| `friends` (default) | People who know each other | On | Private allowed | Off |
| `open` | Public servers | Staff approve each one | Private allowed | On, with limits |

## Commands

| Command | Who | What it does |
| --- | --- | --- |
| `/ch` | Everyone | Your channels and where your chat goes |
| `/ch create <name> [invite]` | Everyone | Makes a channel; add `invite` for an invite-only one |
| `/ch join`, `/ch leave`, `/ch list` | Everyone | Join, leave or browse channels |
| `/ch talk <name>` / `/ch talk all` | Everyone | Sends your chat to a channel, or back to everyone |
| `/ch say <name> <message>` | Everyone | One message to a channel |
| `/ch invite`, `/ch kick`, `/ch members`, `/ch delete` | Channel owner and staff | Manage a channel |
| `/report <player> [reason]` | Everyone | Sends staff the player's last few messages |
| `/speakeasy reports` | Staff | The latest reports |
| `/speakeasy pictures waiting`, `approve`, `deny`, `delete` | Staff | Picture approval and removal |
| `/speakeasy pictures mute` / `unmute <player>` | Staff | Stop or allow one player's pictures |
| `/speakeasy reload` | Staff | Reads the settings again |

## Credits

Made by WBMJunior and Claude. Emoji graphics are [Twemoji](https://github.com/jdecked/twemoji) (CC-BY 4.0), and emoji names come from [Emojibase](https://emojibase.dev) (MIT). Source code is on [GitHub](https://github.com/WBMJunior-Minecraft/speak-easy) under the LGPL-3.0.

Nothing in this world is permanent, but truths like math clearly are. I hope you see the order of our universe and realize its creator is intentional. He desires a relationship with you. Jesus loves you, died for you, and lives again that you can live again free from the chains of evil. He has transformed my life, I pray He transforms yours. God bless!
