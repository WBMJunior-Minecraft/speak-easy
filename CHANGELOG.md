# Changelog

## 1.0.1

First version for Minecraft 1.21.1, on Fabric and NeoForge (21.1.60 or newer). It does everything the 26.x version does. If you played 1.0.0 on 26.4, 1.0.1 also fixes:

- The word filter and chat rate limit now also cover `/msg`, `/tell`, `/me` and `/teammsg`, not only plain chat.
- The word filter catches words hidden with invisible characters, accents or fullwidth letters.
- Being in more than 256 channels no longer disconnects you.
- Photos from phones show the right way up instead of sideways.
- A picture that was still loading when the server's download limit was reached now loads a moment later instead of saying "loading" for good.
- A slow picture upload that keeps sending is no longer cut off after a minute, and an upload that stops arriving now says so.
- Announcing a picture upload no longer sets aside memory for the whole file before any of it arrives.
- After playing in a Speak Easy world, joining a server without Speak Easy no longer shows the picture button and channel tabs that don't work there.
- Leaving one server and joining another quickly no longer turns Speak Easy off on the new one.
- With `channels.enabled=false`, plain chat goes to everyone, `/ch say` and `/ch talk` say that channels are off, and the tabs go away. Before, players who were already in a channel kept talking there.
- Talking in a channel counts toward Minecraft's own kick for flooding the chat, as plain chat does.
- Every channel name in the `/ch` line can be clicked, not only the one you're talking in.
- Players who become staff, or stop being staff, get or lose the picture button right away instead of after rejoining.
- On NeoForge, a picture still in the chat after a proxy moves you to a server without Speak Easy no longer causes an error.
- On Linux computers with no file picker (zenity or kdialog), the picture button now says so and suggests dropping the file on the window. Before, it did nothing.
- Players muted with Server Utility Commands can't talk in channels or post pictures either, and someone vanished with it looks offline in `/ch members`. On Fabric, other mods that stop chat through Fabric's own chat event can stop channel chat and pictures too.
- Leaving a channel, or having it closed, while your picture is still being sent no longer posts that picture to everyone.
- One unreadable character in a channel, mute or settings file no longer loses all channels, resets the server's settings to the defaults, or empties the file at the next save. Unreadable files are now copied aside first, and these files are saved in a way that a crash can't leave half-written.

## 1.0.0

First release, for Minecraft 26.4 only.

- **Emoji:** `:shortcodes:` and typed emoji show as Twemoji pictures in chat. Typing `:hea` suggests matches, shortest first. Like commands, Tab fills in the top one and each Tab or arrow key after that fills in the next. The smiley button opens a picker with all 1,868 standard emoji.
- **@mentions:** typing `@` suggests the players online, with their faces. Names of online players are colored in chat. A message that mentions you gets a gold bar beside it and plays a bell.
- **Channels:** players can make public or invite-only chat channels, with tabs above the chat box to switch where chat goes.
- **Pictures and GIFs:** send a PNG, JPEG or GIF with the picture button or by dropping the file on the game window. The server cleans every picture before anyone sees it. Click one in chat to see it bigger.
- **Staff tools:** a word filter, a chat rate limit, `/report`, picture approval, muting a player's pictures, and deleting a picture from everyone's chat. Pictures waiting for approval are kept through a server restart.
- **Presets:** `camp` for young players, `friends` (the default) and `open` for public servers.
- Players without Speak Easy can still join a server that has it.
