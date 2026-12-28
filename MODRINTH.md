<!--
Modrinth page for Speak Easy. Paste everything below this comment into the project's Description.
This copy already lists Minecraft 1.21.1. Use it once the 1.21.1 version is released, and copy it to the main branch then.

Name: Speak Easy
Slug: speak-easy
Summary: A bigger, friendlier chat with emoji, @mentions, channels, pictures and GIFs, and safety tools that help staff look after everyone.
Categories: Social, Utility
Environment: Client optional, server optional
License: LGPL-3.0-only
Source: https://github.com/WBMJunior-Minecraft/speak-easy
Issues: https://github.com/WBMJunior-Minecraft/speak-easy/issues
Icon: common/src/main/resources/assets/speakeasy/icon.png
-->

A bigger, friendlier Minecraft chat, with emoji, @mentions, channels and pictures, and safety tools that help staff look after everyone.

## At a glance

- **Minecraft:** 1.21.1, and 26.1 to 26.4.1
- **Loaders:** Fabric (with Fabric API) and NeoForge
- **Install on:** the server, players' games, or both. Each is useful alone, and together you get everything

## What it does

- **Emoji:** type `:heart:` or `:tada:` and it shows as a picture. The smiley button at the end of the chat box opens a picker with all 1,868 standard emoji.
- **@mentions:** type `@` to pick from the players online, shown with their faces. When someone mentions you, their message gets a gold bar beside it and plays a bell.
- **Channels:** players can make their own chat channels, public or invite-only. Tabs above the chat box switch where your chat goes.
- **Pictures and GIFs:** send a PNG, JPEG or GIF with the picture button, or drop the file on the game window. It shows right in chat, and you can click it to see it bigger. The server cleans every picture first: it re-encodes it, strips hidden data and shrinks it.
- **Staff tools:** a word filter, a chat rate limit, `/report`, picture approval, muting one player's pictures, and deleting a picture from everyone's chat.

## How to use it

Typing `:hea` brings up suggestions, shortest first. Tab fills in the top one, and each Tab or arrow key after that fills in the next.

| Command | Who | What it does |
| --- | --- | --- |
| `/ch` | Everyone | Your channels and where your chat goes |
| `/ch create <name> [invite]` | Everyone | Makes a channel. Add `invite` for an invite-only one |
| `/ch join`, `/ch leave`, `/ch list` | Everyone | Join, leave or browse channels |
| `/ch talk <name>` / `/ch talk all` | Everyone | Sends your chat to a channel, or back to everyone |
| `/ch say <name> <message>` | Everyone | Sends one message to a channel |
| `/ch invite`, `/ch kick`, `/ch members`, `/ch delete` | Channel owner and staff | Manage a channel |
| `/report <player> [reason]` | Everyone | Sends staff the player's last few messages |
| `/speakeasy reports` | Staff | The latest reports |
| `/speakeasy pictures waiting`, `approve`, `deny`, `delete` | Staff | Picture approval and removal |
| `/speakeasy pictures mute` / `unmute <player>` | Staff | Stops or allows one player's pictures |
| `/speakeasy reload` | Staff | Reads the settings again |

## Settings

The server's settings are in `config/speakeasy.properties`. Pick a preset, change anything under it, then run `/speakeasy reload`.

| Preset | Meant for | Pictures | Channels | Word filter |
| --- | --- | --- | --- | --- |
| `camp` | Young players | Off | Only staff make them, no private ones | On, with a chat rate limit |
| `friends` (default) | People who know each other | On | Private allowed | Off |
| `open` | Public servers | Staff approve each one | Private allowed | On, with limits |

## Good to know

- On NeoForge, 1.21.1 needs 21.1.60 or newer.
- **On the server,** Speak Easy adds channels, pictures and the staff tools. **On a player's game,** it adds emoji, suggestions, @mentions and pictures in chat. Emoji and @mentions also work on servers without the mod.
- Players without Speak Easy are still welcome on a server that has it. They see channel messages as normal chat, and "[sent a picture]" for pictures.
- It works well next to Server Utility Commands: players muted with `/mute` can't talk in channels or post pictures, and vanished players look offline in `/ch members`.

## Thank you

Thank you for giving Speak Easy a try. If something isn't working or you have an idea, please feel free to tell me on [GitHub](https://github.com/WBMJunior-Minecraft/speak-easy/issues).

Made by WBMJunior, with Claude as co-author. Emoji graphics are [Twemoji](https://github.com/jdecked/twemoji) (CC-BY 4.0), and emoji names come from [Emojibase](https://emojibase.dev) (MIT). Licensed under LGPL-3.0: you're welcome to use it in any modpack or server, and to fork it, as long as changes to the mod itself stay open source under the same license.

---

Nothing in this world is permanent, but truths like math clearly are. I hope you see the order of our universe and realize its creator is intentional. He desires a relationship with you. Jesus loves you, died for you, and lives again that you can live again free from the chains of evil. He has transformed my life, I pray He transforms yours. God bless!
