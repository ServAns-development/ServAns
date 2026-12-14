# ServAns

Self-hosted Minecraft server analytics with a central web dashboard. The dashboard runs on your own
machine or VPS; the plugin connects **out** to it with a server key. Nothing is hosted inside the
Minecraft server and no inbound website port is opened.

Current release: **1.1-alpha** (commands, placeholders and dashboard push)

## How it works

1. Run the ServAns website (`ServAns-website`).
2. Sign in and create a server on the site.
3. Copy the generated key into `plugins/ServAns/config.yml`.
4. Restart the Minecraft server.
5. Samples arrive at the dashboard within about a minute.

Collection, retention, maintenance, privacy, logging and theme are configured per server on the
dashboard and fetched by the plugin at startup and every five minutes. The local `config.yml`
only needs the dashboard connection and local storage settings.

The plugin still stores samples locally, so a dashboard outage never affects gameplay. Uploads run on
a separate background thread with a bounded queue and retry once.

## Requirements

- Java 21
- Paper 1.21.x (Purpur and Folia are supported)
- SQLite by default; MySQL 8 or MariaDB 10.6+ optional for local storage
- An HTTPS URL for the ServAns website
- Gradle wrapper included; no local Gradle installation needed

## Build

```bash
./gradlew build
```

The distributable jar is written to `paper/build/libs/ServAns-1.1-alpha.jar`.

Run only the tests:

```bash
./gradlew :common:test
```

## Install

1. Copy `ServAns-1.1-alpha.jar` into `plugins/`.
2. Start the server once. ServAns generates `plugins/ServAns/config.yml` and `plugins/ServAns/messages.yml`.
3. Create a server on the website and paste the key into `cloud.key`.
4. Restart the server.

The local database is created at `plugins/ServAns/servans.db` by default and is not required for the
dashboard to work.

## Configuration

```yaml
server:
  id: ''
  name: 'Minecraft Server'
cloud:
  enabled: true
  url: 'https://servans.matumaka.com'
  key: ''
  timeout-seconds: 10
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
```

ServAns merges new keys into an existing `config.yml` on startup, so upgrades do not require deleting
the file. Older collection, retention, maintenance, privacy, logging and theme sections are removed
automatically because those settings now live on the dashboard.

- `server.id` is the local id used for the plugin's own database. It is generated once and can be
  changed to a URL-safe slug using lowercase letters, digits, `_` and `-` (2 to 64 characters).
  The dashboard identifies the server by its key, not this id.
- `cloud.enabled` turns dashboard uploads and settings sync on or off.
- `cloud.url` is the base URL of the ServAns website, for example `https://servans.matumaka.com`.
- `cloud.key` is the key shown once when you create or rotate a server on the website.
- `cloud.timeout-seconds` is the HTTP timeout, clamped to 1 to 60 seconds.
- `database.pool-size` applies to SQLite and MySQL. The legacy `database.mysql.pool-size` key is
  migrated automatically.

### Messages

All command output and the console startup messages live in `messages.yml`. The file is created on
first start and is never overwritten, so edits survive upgrades. Values use
[MiniMessage](https://docs.advntr.dev/minimessage/format.html) formatting and `<placeholder>` tokens
that the plugin fills in, for example `<name>`, `<online>` or `<value>`.

Run `/servans reload` to apply message changes without restarting. If a key is missing, the plugin
shows `Missing message: <key>` in game instead of failing the command. Console messages are rendered
as plain text, so colors are ignored there.

### Commands

`/servans` requires the `servans.command` permission (operators by default). The state-changing
subcommands need an extra permission: `/servans reload` requires `servans.command.reload` and
`/servans sample` requires `servans.command.sample`. This lets staff view statistics without being
able to reload the config or trigger samples.

- `/servans status` shows the server id and name, dashboard connection, players, TPS, MSPT,
  memory, CPU, uptime and world totals.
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
- `/servans reload` reloads `config.yml` and refreshes the dashboard settings in the background.
  `server.*` and `database.*` changes still require a restart; `cloud.*` changes apply immediately.
- `/servans help` lists all subcommands.

### Placeholders

When [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/) is installed, ServAns
registers the `servans` expansion. Live values (players, TPS, memory, CPU, uptime and disk) are
refreshed at most twice a second, so a scoreboard or hologram can request them every tick without
hammering the disk or the runtime. World, chunk and entity totals come from the most recent sample,
and full world scans run at most once a minute even when samples are collected more often.

| Placeholder | Value |
| --- | --- |
| `%servans_status%` | `online`, `offline`, `connecting` or `not configured` |
| `%servans_server_name%` | Configured server name |
| `%servans_server_id%` | Local server id |
| `%servans_version%` | Installed ServAns version |
| `%servans_players%` / `%servans_players_max%` | Online and maximum players |
| `%servans_tps%`, `%servans_tps_1m%`, `%servans_tps_5m%`, `%servans_tps_15m%` | TPS with two decimals |
| `%servans_mspt%` | Average tick time |
| `%servans_ram_used%`, `%servans_ram_max%`, `%servans_ram_percent%` | JVM memory in MB and percent used |
| `%servans_cpu%` | Process CPU load in percent |
| `%servans_uptime%` | Server uptime, for example `2h 14m` |
| `%servans_chunks%`, `%servans_entities%`, `%servans_worlds%` | Totals from the latest sample |
| `%servans_disk_used%`, `%servans_disk_max%`, `%servans_disk_percent%` | World container disk in MB and percent used |
| `%servans_sample_last%` | Time of the most recent sample, for example `14:32:05` |
| `%servans_sample_age%` | Time since the most recent sample, for example `45s` or `2m 10s` |
| `%servans_sample_timestamp%` | Epoch milliseconds of the most recent sample |
| `%servans_sample_interval%` | Configured number of seconds between samples |
| `%servans_theme_title%`, `%servans_theme_accent%`, `%servans_theme_logo%` | Dashboard theme values |
| `%servans_world_<world>_players%` | Live players in a specific world |
| `%servans_world_<world>_chunks%` | Loaded chunks from the latest sample |
| `%servans_world_<world>_entities%` | Entities from the latest sample |

World, chunk and entity placeholders return `0` until the first sample that includes world statistics.
Sample placeholders return `never` until the first sample has completed.
Per-world scans are skipped on Folia.

### Dashboard settings

Open the server on the dashboard and click **Settings**. The plugin fetches the result from
`GET <cloud.url>/api/plugin/settings` with the same bearer key and applies it at runtime:

- `collection.interval-seconds` (10–3600) controls how often samples are collected.
- `collection.world-stats` disables per-world chunk and entity sampling. It is automatically skipped on Folia.
- `collection.online-players` controls whether the detailed online player list is sent.
- `collection.plugins` and `collection.plugin-scan-minutes` control the plugin inventory refresh.
- `retention.raw-days`, `retention.minute-days` and `retention.hour-days` control local history cleanup.
- `maintenance.interval-seconds` (30–3600) controls rollup and retention frequency.
- `privacy.store-ips` is reserved for the web/auth milestone. No player IP addresses are stored.
- `logging.debug` enables verbose ServAns diagnostics, including successful dashboard uploads.
- `theme.title`, `theme.accent-color` and `theme.logo-url` are delivered to the plugin for branding.

Changes take effect on the next five-minute settings refresh. Invalid values are clamped to safe limits.

If `cloud.key` is empty, the plugin logs a warning with the dashboard URL and keeps collecting
locally. If the dashboard rejects the key, you will see a clear warning in the console; create a new
server or rotate the key on the site.

### Upload payload

Every sample is sent as JSON to `POST <cloud.url>/api/ingest` with:

```http
Authorization: Bearer <cloud.key>
Content-Type: application/json
```

The payload includes:

- timestamp, online players, joins and leaves
- TPS 1m/5m/15m, MSPT, memory used/max, CPU, disk used/total and uptime
- server name, software, Minecraft version and max players
- per-world chunks, entities, players, tick time (when the server exposes it) and in-game time
- plugin list when the scan runs
- online player names, worlds and ping

### MySQL

Set `database.type: mysql` and fill in the `mysql` block. Schema migrations run automatically on
startup. Use a dedicated database and user.

## What is collected

Every sample interval, on the server thread:

- Online players with world and ping
- TPS (1m, 5m, 15m) and MSPT
- Used and maximum JVM memory, process CPU load, disk used/total, uptime
- Loaded chunks, entities and players per world (Paper/Purpur only)
- Join and leave counts for the interval
- Server software, Minecraft version and maximum players

The expensive part of a sample (chunk, entity and per-world tick-time scans) runs at most once a
minute. Shorter sample intervals reuse those counts and refresh only player counts and in-game time.

Every 30 minutes:

- Installed plugin list

All database access happens on a dedicated single-thread executor with batched transactions. The tick
thread only performs cheap state reads. Dashboard uploads use a separate executor. Placeholder
requests share a live snapshot that is refreshed at most twice a second.

Sessions are tracked from join/quit/world-change events. Kills and deaths are recorded from death
events. Playtime, worlds visited, session duration, join count and last seen are persisted locally per
player and per server.

No chat, commands or IP addresses are stored.

## Storage and retention

| Data | Default retention |
| --- | --- |
| Raw samples and world samples | 7 days |
| Minute rollups | 30 days |
| Hourly rollups | 365 days |

A background maintenance job runs every 60 seconds. It rolls completed minutes into `samples_minute`,
completed hours into `samples_hour`, and applies retention cleanup. Rollup state is checkpointed in
`job_state`, so restarts do not reprocess old windows.

### Tables

- `servers`, `plugins`, `online_players`
- `samples`, `world_samples`
- `samples_minute`, `samples_hour`
- `players`, `player_sessions`, `player_stats`, `player_worlds`
- `schema_version`, `job_state`

## Folia notes

Collection is scheduled through the Folia global region scheduler when Folia is detected, and through
the Bukkit scheduler on Paper/Purpur. Async database and dashboard work always uses dedicated
executors. Per-world chunk and entity scans are skipped on Folia because those world-wide reads are not
region-safe.

## Privacy

- No player IPs are stored.
- A player data deletion API exists in `DataStore#deletePlayer(UUID)` and will be exposed through an
  admin command in milestone 2.
- World names, player names, UUIDs, sessions and aggregate server metrics are stored.

## Roadmap

1. Common module, database layer, migrations, Paper metrics collector ✅
2. Central dashboard, API keys, server limits ✅
3. In-game commands and auth
4. Player pages, query, settings, badges
5. Velocity and Bungee modules, network linking
6. Documentation, reverse proxy guides, release packaging
