# ServAns

![ServAns banner](https://raw.githubusercontent.com/ServAns-development/assets/main/png/banner_background.png)

[![CI](https://github.com/ServAns-development/ServAns/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/ServAns-development/ServAns/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

> [!Warning]
> This is the `dev` branch for upcoming work. Builds and guides here may change before release;
> use the latest tagged release on `main` unless you are testing development builds.

A lightweight Minecraft plugin that streams server telemetry to the ServAns dashboard. It is the
data-collection half of ServAns: the dashboard owns accounts, storage, history and alerts, while the
plugin reads the values the game server already exposes and pushes them out over normal HTTPS.

Current version: **2.0** (network support, developed on the `dev` branch). The latest stable release
is **1.1**.

ServAns is split across repositories:

| Repository | What it is |
| --- | --- |
| [ServAns](https://github.com/ServAns-development/ServAns) | This plugin, built for Paper, Purpur and Folia |
| [ServAns-website](https://github.com/ServAns-development/ServAns-website) | The central dashboard, API and admin tools |
| [ServAns-discord-bot](https://github.com/ServAns-development/ServAns-discord-bot) | Support tickets, web chat and Discord moderation |
| [assets](https://github.com/ServAns-development/assets) | Logos, banners and teaser videos |

## What it does

- Collects TPS, MSPT, player counts, JVM memory, process CPU, disk usage and uptime.
- Collects per-world chunk, entity and player counts, plus in-game time and per-world tick time when
  the server software exposes it.
- Tracks sessions from join, quit and world-change events, and records kills and deaths.
- Stores everything locally in SQLite or MySQL, so a dashboard outage never affects gameplay.
- Uploads samples to the dashboard and pulls per-server settings back from it every five minutes.
- Adds `/servans` commands for live statistics, a manual sample and config reload.
- Registers a PlaceholderAPI expansion for scoreboards, holograms and other plugins.
- Optional Discord status bot hosted by the plugin itself: `/status`, `/stats` and `/tps` slash commands
  with live server statistics. Off by default; enable it and enter the bot token in `config.yml`.
- Optional Velocity and BungeeCord proxy plugins report network-wide player counts, each player's
  current backend and per-server player counts to a ServAns network.

There is no inbound web server, no open port and no dashboard code inside the Minecraft server. The
plugin only makes outbound requests, which means it works behind NAT, firewalls and hosting panels.

## Design

**Local-first.** Every sample is written to the plugin's own database before it is uploaded. Local
history is kept so commands, placeholders and rollups keep working when the dashboard is unreachable.

**Push, not poll.** The dashboard never connects to the Minecraft server. The plugin sends JSON to
`POST <cloud.url>/api/ingest` with the server key and fetches settings from
`GET <cloud.url>/api/plugin/settings`. Both use the same bearer token.

**Cheap on the tick thread.** The tick thread only reads values that are already in memory. Database
writes run one at a time on a dedicated thread with a bounded queue, and uploads use a separate
single-thread executor. Expensive world scans run at most once a minute; shorter sample intervals
reuse those counts and refresh only player counts and in-game time.

**Folia-aware.** Collection uses the global region scheduler on Folia and the Bukkit scheduler on
Paper/Purpur. Per-world chunk and entity scans are skipped on Folia because those world-wide reads
are not region-safe.

**Keys are never trusted to the client.** The dashboard stores only a SHA-256 hash of each server
key. The plain key is shown once when a server is created or its key is rotated.

## Compatibility

| | |
| --- | --- |
| Java | 21 |
| Server | Paper 1.21+ (compiled against Paper 1.21.8, `api-version: 1.21`) |
| Also tested on | Purpur and Folia |
| Proxies | Velocity 3.x (`ServAns-Velocity-<version>.jar`) and BungeeCord 1.21+ (`ServAns-Bungee-<version>.jar`) |
| Local storage | SQLite by default; MySQL 8 or MariaDB 10.6+ optional |
| Optional | PlaceholderAPI, Vault and LuckPerms are declared as soft dependencies |

## Commands

`/servans` requires `servans.command` (operators by default). The state-changing subcommands need an
extra permission: `/servans reload` requires `servans.command.reload` and `/servans sample` requires
`servans.command.sample`. Staff can therefore view statistics without being able to reload the
config or trigger samples.

- `/servans status` shows the server id and name, dashboard connection, players, TPS, MSPT, memory,
  CPU, uptime and world totals.
- `/servans players` lists online players with their world and ping.
- `/servans tps` shows the 1m, 5m and 15m TPS.
- `/servans mspt` shows the average tick time, tick budget usage, headroom and TPS.
- `/servans stats` shows an overall summary: uptime, players, TPS, MSPT, memory, CPU, disk and worlds.
- `/servans worlds` shows players, chunks and entities per world.
- `/servans memory` shows JVM memory used, max, free and percent (alias: `/servans ram`).
- `/servans disk` shows world container disk used, total, free and percent.
- `/servans uptime` shows how long the server has been running.
- `/servans sample` collects and uploads a sample immediately.
- `/servans version` shows the ServAns, server and runtime versions.
- `/servans reload` reloads `config.yml` and refreshes dashboard settings in the background.
  `server.*` and `database.*` changes still require a restart; `cloud.*` and `discord.*` changes apply
  immediately (the Discord bot is started, stopped or reconnected live).
- `/servans help` lists every subcommand.

All command output lives in `messages.yml` and uses MiniMessage formatting. Run `/servans reload` to
apply message edits without a restart.

## Discord status bot

ServAns can host a small Discord bot itself, without running a separate bot process. It connects
outbound to Discord through the bundled JDA library and answers three slash commands with
ephemeral embeds (only the member who ran the command sees the reply, so channels stay clean):

| Command | Paper, Purpur and Folia | Velocity and BungeeCord |
| --- | --- | --- |
| `/status` | Server name and version, players, uptime, TPS, MSPT, memory, CPU, world, chunk and entity totals | Proxy name and version, players, backends, uptime, memory, CPU and players per backend |
| `/stats` | The same summary plus disk usage in one compact embed | Proxy summary plus disk usage and players per backend |
| `/tps` | 1m, 5m and 15m TPS and average tick time, coloured by health | Explains that TPS and MSPT are only measured on Paper, Purpur and Folia backends |

The feature is off by default. Set `discord.enabled` to `true` and paste the bot token into
`discord.token` in `config.yml`. Create the bot at
<https://discord.com/developers/applications> and invite it with the `bot` and
`applications.commands` scopes. No privileged intents are needed. The token is read locally and is
never sent to the dashboard, so keep `discord` out of anything you share.

```yaml
discord:
  enabled: true
  token: 'your-bot-token'
  guild-id: '123456789012345678'
  allowed-role-ids: []
  allowed-channel-ids: []
```

- `discord.enabled` turns the bot on or off. With `false` nothing connects to Discord.
- `discord.token` is the bot token. When `enabled` is `true` and the token is empty, the plugin logs
  a warning and keeps running without the bot.
- `discord.guild-id` registers the slash commands to that one server, where they appear immediately.
  Leave it empty to register them globally; Discord can take up to an hour to show global commands.
- `discord.allowed-role-ids` (optional) restricts the commands to members with at least one of the
  listed role IDs. `discord.allowed-channel-ids` (optional) only answers in those channels. Leave
  both empty to allow everyone in every channel the bot can see.
- `/servans reload` applies `discord.*` changes immediately: enabling starts the bot, disabling stops
  it, and a changed token, guild or access list reconnects it. The proxy plugins read their
  `config.yml` at startup.

The same `discord` block lives in the proxy plugins' `config.yml`, so the proxy can be the one
hosting the bot; in that case `/status` and `/stats` describe the proxy and `/tps` has no tick data
to show. ServAns merges the section into existing `config.yml` files on startup, and proxy configs
without it get the section appended on the next start. Commands are registered when the bot
connects. If the bot is disabled again, Discord keeps showing commands registered earlier until the
bot is kicked from the server, because clearing them would require connecting while disabled. If
the gateway connection drops, the bot tries again on the next settings refresh or `/servans reload`.
Bundling JDA grows each jar by roughly 15 MB.

## Placeholders

With [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/) installed, ServAns
registers the `servans` expansion. Live values are refreshed at most twice a second, so a scoreboard
or hologram can request them every tick without hitting the disk or the runtime. World, chunk and
entity totals come from the most recent sample; full world scans run at most once a minute.

| Placeholder | Value |
| --- | --- |
| `%servans_status%` | `online`, `offline`, `connecting` or `not configured` |
| `%servans_server_name%` / `%servans_server%` | Configured server name |
| `%servans_server_id%` | Local server id |
| `%servans_version%` | Installed ServAns version |
| `%servans_players%` / `%servans_players_online%` | Online players |
| `%servans_players_max%` / `%servans_max_players%` | Maximum players |
| `%servans_tps%`, `%servans_tps_1m%`, `%servans_tps_5m%`, `%servans_tps_15m%` | TPS with two decimals |
| `%servans_mspt%` | Average tick time |
| `%servans_ram_used%`, `%servans_ram_max%`, `%servans_ram_percent%` | JVM memory in MB and percent used |
| `%servans_cpu%` | Process CPU load in percent |
| `%servans_uptime%` | Server uptime, for example `2h 14m` |
| `%servans_chunks%`, `%servans_entities%`, `%servans_worlds%` | Totals from the latest sample |
| `%servans_disk_used%`, `%servans_disk_max%`, `%servans_disk_percent%` | World container disk in MB and percent used |
| `%servans_sample_last%` / `%servans_sample_time%` | Time of the most recent sample, for example `14:32:05` |
| `%servans_sample_age%` | Time since the most recent sample, for example `45s` or `2m 10s` |
| `%servans_sample_timestamp%` | Epoch milliseconds of the most recent sample |
| `%servans_sample_interval%` | Configured number of seconds between samples |
| `%servans_theme_title%`, `%servans_theme_accent%`, `%servans_theme_logo%` | Dashboard theme values |
| `%servans_world_<world>_players%` | Live players in a specific world |
| `%servans_world_<world>_chunks%` | Loaded chunks from the latest sample |
| `%servans_world_<world>_entities%` | Entities from the latest sample |

The shorter TPS aliases (`%servans_tps_1%`, `%servans_tps_5%`, `%servans_tps_15%`) and theme aliases
(`theme_accent_color`, `theme_logo_url`) are also accepted. World, chunk and entity placeholders
return `0` until the first sample that includes world statistics. Sample time and age placeholders
return `never` until the first sample has completed; `sample_timestamp` returns `0` and
`sample_interval` is always available. Per-world scans are skipped on Folia.

## Dashboard settings

Collection, retention, maintenance, privacy, logging, alerts and theme are configured per server on
the dashboard and fetched by the plugin at startup and every five minutes. The local `config.yml`
only needs the dashboard connection, local storage and the optional [Discord status bot](#discord-status-bot)
settings.

- `collection.interval-seconds` (10–3600) controls how often samples are collected.
- `collection.world-stats` disables per-world chunk and entity sampling. It is skipped on Folia.
- `collection.online-players` controls whether the detailed online player list is sent.
- `collection.plugins` and `collection.plugin-scan-minutes` control the plugin inventory refresh.
- `retention.raw-days`, `retention.minute-days` and `retention.hour-days` control local history cleanup.
- `maintenance.interval-seconds` (30–3600) controls rollup and retention frequency.
- `privacy.store-ips` opts in to sending the current address of each online player. It is off by
  default. See [Privacy](#privacy).
- `logging.debug` enables verbose ServAns diagnostics, including successful dashboard uploads.
- `theme.title`, `theme.accent-color` and `theme.logo-url` are delivered to the plugin for branding.

Changes take effect on the next five-minute settings refresh. Invalid values are clamped to safe
limits. If `cloud.key` is empty, the plugin logs a warning and disables itself without affecting the
rest of the server. If the dashboard is temporarily unreachable, the plugin keeps collecting and
storing samples locally. If the dashboard rejects the key, the console shows a clear warning; create
a new server or rotate the key on the site.

## Networks (Velocity and BungeeCord)

> Network support is new in version 2.0 and the dashboard side is currently an admin-only preview.
> Only staff accounts can open the Networks pages on the website; proxy and backend plugins connect
> with the shared network key as described below.

A ServAns network links one proxy with any number of backend servers so the dashboard can show who is
online across the whole network, which backend each player is on, and the health of every backend in
one place. Networks use a single shared network key instead of a per-server approval flow.

1. Create a network on the dashboard (`Networks` → `Create network`) and copy the network key
   (`svn_…`). It is shown only once; rotate it later if it leaks.
2. Install `ServAns-Velocity-<version>.jar` in the proxy's `plugins/` folder (or
   `ServAns-Bungee-<version>.jar` on BungeeCord) and start the proxy once. The plugin generates
   `plugins/servans/config.yml` on Velocity or `plugins/ServAns/config.yml` on BungeeCord.
3. Paste the network key into the proxy's `cloud.key` and restart the proxy.
4. On every backend that should appear in the network, keep its own server key in `cloud.key` and
   add the shared network key under `network.key` with the name the proxy uses for that server:

```yaml
cloud:
  enabled: true
  url: 'https://servans.matumaka.com'
  key: '<this server key>'
network:
  key: 'svn_…'
  server-name: 'lobby'
```

The proxy sends a heartbeat to `POST <cloud.url>/api/network/ingest` every 10 seconds using the
network key as a bearer token. Each backend sends `network.key` and `network.server-name` with its
normal telemetry upload; the dashboard links the server to the network only when the key matches an
active network and the server is not already linked to a different one. A backend never changes
networks on its own — delete the network (or the server's link by deleting the network) to unlink it.

- Players are identified across servers by their Mojang UUID.
- Per-player IP addresses are stored with network player rows only when the backend the player is
  currently on has `privacy.store-ips` enabled. Shared-IP groups on the network page follow the same
  rule.
- Free accounts include 1 active network. Extra networks are kept, not deleted: the oldest network
  stays active and the rest are paused (read-only, proxy heartbeats rejected, new backends cannot
  join) until Premium is restored or the extra networks are deleted. Premium and staff accounts have
  unlimited networks.
- Servers still count toward the account's normal 3-server Free limit; a network itself can hold any
  number of servers, including servers owned by other accounts that present the same network key.

## What is collected

Every sample interval:

- Online players with world and ping
- TPS (1m, 5m, 15m) and MSPT
- Used and maximum JVM memory, process CPU load, disk used/total, uptime
- Loaded chunks, entities and players per world (Paper/Purpur only)
- Join and leave counts for the interval
- Server software, Minecraft version and maximum players

Every 30 minutes by default:

- The installed plugin list, including name, version, `api-version`, author, website and description

Sessions, playtime, worlds visited, session duration, join count, kills, deaths and last-seen times
are persisted locally per player and per server.

No chat messages or executed commands are collected or stored. Player IP addresses are optional and
off by default. The server's own public upload address is seen by the dashboard when the plugin
connects; it is used only for the admin network overview.

## Privacy

- **No player IPs by default.** With `privacy.store-ips` off, no address is stored locally or sent.
- **Opt-in IP storage.** When a server owner enables it, the plugin includes every currently online
  player's address in the sample. The dashboard keeps the latest address per player for the country
  map, country leaderboard and alt-account grouping, and only accounts with access to that server's
  Players or Geolocations sections can see it. Turning the setting off removes the stored addresses
  and location history with the next sample.
- **Server host address.** The public address a server uploads from is stored on the server record so
  staff can show where servers are hosted. It is not a player address.
- **No advertising or analytics SDKs.** The plugin contains no third-party telemetry, tracking or
  advertising code. The only outbound requests go to the configured ServAns dashboard URL, plus
  Discord's gateway and REST API when the optional Discord status bot is enabled. The bot never
  opens an inbound port, and its token stays in the local `config.yml`.
- **Data deletion.** The local store exposes `DataStore#deletePlayer(UUID)`, which removes a player
  from the player, session and world-time tables. There is no in-game deletion command yet. On the
  dashboard, deleting a server removes its samples and player history.

## Storage and retention

| Data | Default retention |
| --- | --- |
| Raw samples and world samples | 7 days |
| Minute rollups | 30 days |
| Hourly rollups | 365 days |

A background maintenance job runs every 60 seconds by default. It rolls completed minutes into
`samples_minute`, completed hours into `samples_hour`, and applies retention cleanup. Rollup state is
checkpointed in `job_state`, so restarts do not reprocess old windows.

Tables created by the automatic migrations:

- `servers`, `plugins`, `online_players`
- `samples`, `world_samples`
- `samples_minute`, `samples_hour`
- `players`, `player_sessions`, `player_stats`, `player_worlds`
- `schema_version`, `job_state`

## Architecture

```
common/         Shared model, config records, JSON writer, database layer, migrations, rollups, DataStore
discord-common/ Shared Discord status bot: status model, embed renderer, slash commands, JDA lifecycle
paper/          Paper plugin: collector, scheduler adapter, uploader, commands, placeholders, messages
proxy-common/   Shared proxy config loader, heartbeat snapshot and HTTP client
velocity/       Velocity proxy plugin (scheduler, player and server snapshot)
bungee/         BungeeCord proxy plugin (scheduler, player and server snapshot)
```

| Area | Main classes |
| --- | --- |
| Plugin lifecycle | `ServAnsPlugin`, `StartupBanner` |
| Collection | `MetricsCollector`, `SystemMetrics`, `ActivityCounters`, `SessionTracker` |
| Scheduling | `PlatformScheduler`, `PaperScheduler` |
| Uploads and settings sync | `CloudUploader` |
| Local persistence | `DataStore`, `Database`, `Migrations` |
| Maintenance | `MaintenanceService` |
| Commands and placeholders | `ServAnsCommand`, `ServAnsPlaceholders`, `Messages` |
| Discord status bot | `DiscordSettings`, `DiscordConfig`, `DiscordStatusBot`, `DiscordCommandListener`, `StatusEmbeds`, `ServerStatus`, `PaperStatusProvider` |
| Proxy network heartbeat | `ProxyConfig`, `ProxySnapshot`, `ProxyCloudClient`, `ServAnsVelocityPlugin`, `ServAnsBungeePlugin` |

## Credits

ServAns uses the Paper API and PlaceholderAPI at compile time, HikariCP for connection pooling,
SQLite JDBC and the MariaDB Java client for local storage. All third-party libraries remain under
their own licenses. The plugin itself is MIT licensed; see [LICENSE](LICENSE). Report security issues
privately as described in [SECURITY.md](SECURITY.md).

## Forking and self-hosting

Everything below is only needed if you want to run your own plugin or build from source. A normal
server owner downloads the release jar and configures it on a ServAns dashboard.

### Requirements

- Java 21
- Paper 1.21.x (Purpur and Folia are supported)
- SQLite by default; MySQL 8 or MariaDB 10.6+ optional
- The URL of a running ServAns website
- The Gradle wrapper is included; no local Gradle installation is needed

### Build

```bash
./gradlew build
```

The distributable jars are written to `paper/build/libs/ServAns-2.0.jar`,
`velocity/build/libs/ServAns-Velocity-2.0.jar` and `bungee/build/libs/ServAns-Bungee-2.0.jar`.

Run only the tests:

```bash
./gradlew :common:test
```

### Install

1. Put `ServAns-2.0.jar` into `plugins/`.
2. Start the server once. ServAns generates `plugins/ServAns/config.yml` and `messages.yml`.
3. Create a server on the dashboard and paste the generated key into `cloud.key`.
4. Restart the server. Samples arrive within about a minute with the default interval.
5. Optional: to join the server to a network, add the shared network key under `network.key` and set
   `network.server-name` to the proxy's name for this server.

The local database is created at `plugins/ServAns/servans.db` by default.

Proxy jars are installed the same way: drop `ServAns-Velocity-2.0.jar` into Velocity's `plugins/` or
`ServAns-Bungee-2.0.jar` into BungeeCord's `plugins/`, let the plugin generate `config.yml`, then set
`cloud.key` to the network key and restart the proxy. The proxy config only has `cloud.*`
(`enabled`, `url`, `key`, `timeout-seconds`), `proxy.*` (`name`, `interval-seconds`) and `discord.*`
(the optional [Discord status bot](#discord-status-bot): `enabled`, `token`, `guild-id`,
`allowed-role-ids`, `allowed-channel-ids`).

### Configuration

```yaml
server:
  id: ''
  name: 'Minecraft Server'
cloud:
  enabled: true
  url: 'https://servans.matumaka.com'
  key: ''
  timeout-seconds: 10
network:
  key: ''
  server-name: ''
database:
  type: sqlite
  pool-size: 6
  file: servans.db
  mysql:
    host: 127.0.0.1
    port: 3306
    database: servans
    username: servans
    password: ''
    use-ssl: false
discord:
  enabled: false
  token: ''
  guild-id: ''
  allowed-role-ids: []
  allowed-channel-ids: []
```

ServAns merges new keys into an existing `config.yml` on startup, so upgrades do not require deleting
the file. Older `web`, collection, retention, maintenance, privacy, logging and theme sections are
removed automatically; the dashboard now handles collection settings, and the plugin no longer opens
an inbound web server.

- `server.id` is the local id used for the plugin's own database. It is generated once and can be
  changed to a URL-safe slug using lowercase letters, digits, `_` and `-` (2 to 64 characters). The
  dashboard identifies the server by its key, not this id.
- `cloud.enabled` turns dashboard uploads and settings sync on or off.
- `cloud.url` is the base URL of the ServAns website.
- `cloud.key` is the key shown once when a server is created or rotated on the dashboard.
- `cloud.timeout-seconds` is the HTTP timeout, clamped to 1 to 60 seconds.
- `network.key` is the shared key of the ServAns network this backend belongs to. Leave it empty to
  keep the server outside any network.
- `network.server-name` is the name the proxy uses for this backend (for example `lobby`). When
  empty, the plugin sends its configured `server.name` instead.
- `database.pool-size` applies to SQLite and MySQL.
- `discord.*` configures the optional [Discord status bot](#discord-status-bot). `enabled` turns it
  on, `token` holds the bot token, `guild-id` scopes command registration to one server (empty for
  global commands), and `allowed-role-ids` / `allowed-channel-ids` optionally restrict who may use
  the commands and where.

To use MySQL, set `database.type: mysql` and fill in the `mysql` block. Schema migrations run
automatically on startup. Use a dedicated database and user.

### Messages

`messages.yml` is created on first start and is never overwritten, so edits survive upgrades. Values
use [MiniMessage](https://docs.advntr.dev/minimessage/format.html) formatting and `<placeholder>`
tokens that the plugin fills in. A missing key shows `Missing message: <key>` in game instead of
failing the command; console messages are rendered as plain text.

### Fork checklist

- Replace the `website` and `author` fields in `paper/src/main/resources/plugin.yml`,
  `bungee/src/main/resources/plugin.yml` and `velocity/src/main/resources/velocity-plugin.json`.
- Change the default dashboard URL in `common/.../config/CloudSettings.java` and
  `paper/src/main/resources/config.yml` if you run a different dashboard.
- Keep the MIT license notice if you distribute a modified plugin.
- Pair the fork with the matching `ServAns-website` version so the settings payload stays compatible.
