# xStaffChat
 
**Authors:** Vyrex1 & RyzenLight
 
StaffChat, AdminChat and DonorChat for **Paper** (also Spigot / Folia) and **Velocity**, with two-way Discord chat.
Main color: `#0097FC`.
 
## Features
 
- Three chats: **StaffChat** (`/sc`), **AdminChat** (`/ac`) and **DonorChat** (`/dc`)
- Quick prefixes: `#` staff, `%` admin, `$` donor
- Talk mode, per-player toggle (hide/show a chat), global mute, AFK mode, donor cooldown
- `/stafflist` with LuckPerms sorting (by group weight or a custom group list)
- Join / quit / server-switch messages for staff
- **Two-way Discord chat**
  - Minecraft → Discord through a webhook, or through the bot itself (no webhook needed)
  - Discord → Minecraft through a Discord bot
  - Clean embeds, colors per chat, `@everyone` protection, automatic retries on rate limits
- Player names exactly like the tab list (`%tabname%`), with correct LuckPerms colors (`&`, `§`, `&#RRGGBB`, `&x&r&r&g&g&b&b`, `<#RRGGBB>`)
- Persian and English messages, fully configurable files with comments
 
## Build
 
1. Install **JDK 17 or newer** (for example Temurin 17 or 21) and **Maven** (maven.apache.org).
2. Check with `java -version` and `mvn -version` that Java is 17 or higher. With Java 8 or 11 the build fails with `release version 17 not supported`.
3. In the project folder (where `pom.xml` is), double-click `build.bat` (Windows), run `./build.sh`, or run:
 
```
mvn clean package
```
 
The jar is created at `target/xStaffChat-1.0.0.jar`. Use the same jar on Paper and on Velocity.
 
**No local setup?** Upload the project to GitHub. `.github/workflows/build.yml` builds it automatically (Actions tab > Artifacts).
 
If `velocity-api` cannot be downloaded, change its version in `pom.xml` to `3.4.0-SNAPSHOT` or `3.1.2-SNAPSHOT`.
 
## Language
 
Persian is the default (`messages_fa.yml`). For English set `language: "en"` in `config.yml` (`messages_en.yml`) and run `/xsc reload`.
 
Note: the default Minecraft font does not join Persian letters, so Persian text can look odd in-game. Discord shows it correctly.
 
## Commands
 
Names can be changed in `aliases.yml` (a restart is needed for alias changes).
 
| Command | Description |
|---|---|
| `/sc <message>`, `/ac`, `/dc` | Send a message. Without a message it toggles talk mode |
| `/sctoggle`, `/actoggle`, `/dctoggle` | Show / hide that chat for yourself |
| `/scmute`, `/acmute`, `/dcmute` | Mute / unmute the whole chat |
| `/scafk` | Toggle AFK mode |
| `/stafflist` | List online staff |
| `/xstaffchat reload` (`/xsc`) | Reload all config files |
 
## Permissions
 
| Permission | Description |
|---|---|
| `staffchat.use` / `.mute` / `.toggle` / `.afk` | StaffChat |
| `staffchat.join.silent` / `.quit.silent` / `.switch.silent` | No join / quit / switch message (when the silent options are on) |
| `adminchat.use` / `.mute` / `.toggle` | AdminChat |
| `donorchat.use` / `.mute` / `.toggle` / `.bypass` | DonorChat (`.bypass` skips the cooldown) |
| `stafflist.use` / `.show` / `.bypass` | Use the list / appear in it / hide from it |
| `staffchat.reload` | `/xstaffchat reload` |
 
All permission names can be changed in `config.yml`.
 
Example: `/lp group staff permission set staffchat.use true`
 
## Placeholders
 
Used in `messages_*.yml`:
 
| Placeholder | Meaning |
|---|---|
| `%prefix%` | Prefix of the chat |
| `%tabname%` | Player name like in the tab list (prefix + name + suffix with colors) |
| `%userprefix%`, `%usersuffix%` | LuckPerms prefix / suffix |
| `%user%` | Player name |
| `%server%`, `%serverbefore%` | Server name (Velocity: the real backend server) |
| `%message%` | The message |
| `%online%` | Online staff count (stafflist header / footer) |
 
## Discord (two-way)
 
Everything is in `plugins/xStaffChat/discord.yml`.
 
### Discord → Minecraft (bot)
 
1. Create an application at https://discord.com/developers/applications, open **Bot**, press **Reset Token** and copy the token.
2. On the same page enable **Message Content Intent** (required, otherwise messages arrive empty).
3. Invite the bot with scope `bot` and the permissions **View Channels** and **Read Message History** (add **Send Messages** and **Embed Links** if you do not use a webhook).
4. Turn on Developer Mode in Discord, right-click the channel and **Copy Channel ID**.
5. Fill in `discord.yml`:
 
```yaml
discord:
  enabled: true
  token: "BOT TOKEN"
  staffchat_channel_id: "CHANNEL ID"
```
 
Messages written in that channel appear in-game like `STAFF » [Discord] Name » message`.
Typing `!stafflist` in the channel makes the bot answer with the staff that are online.
 
### Minecraft → Discord
 
- **Option A, webhook:** create a webhook (Channel settings > Integrations > Webhooks), put its URL in `webhook.url`. All chats and events go to that channel.
- **Option B, no webhook:** leave every webhook URL empty. The bot posts the messages itself (it needs Send Messages and Embed Links, plus the channel ID of that chat).
 
Your own webhook / bot messages are never sent back into the game, so there are no loops.
 
**Never publish your bot token or webhook URL.** If one leaks, press **Reset Token** or delete the webhook and create a new one.
 
## Limitations
 
- Discord → Minecraft works by polling (every 3 seconds by default), not a websocket, so messages arrive with a short delay.
- On Velocity, talk mode and the `#` / `%` / `$` prefixes in normal chat do not work for 1.19.1+ clients (signed chat cannot be cancelled by a proxy). Use the commands. The option is `velocity_chat_hook` and it is off by default.
- `%tabname%` uses the real tab name only on Paper. Some tab plugins (for example TAB) send names by packets only, so the name is then built from the LuckPerms prefix + name + suffix.
- Paper and Velocity are not linked to each other (no plugin messaging yet): each one handles the chat of its own server / proxy.
- No BungeeCord, RedisBungee or PlaceholderAPI support.
 
## Credits
 
Written from scratch by Vyrex1 & RyzenLight. The config layout is inspired by CleanStaffChat by frafol; no code was copied from it.
 
