# ServAns 1.1

Release date: 2026-12-20

ServAns 1.1 replaces the old inbound web server with a push-based dashboard connection, adds
in-game commands and PlaceholderAPI support, expands collected metrics and improves performance and
resilience.

## Highlights

- **Dashboard push and settings sync.** The plugin now sends samples to `POST /api/ingest` and
  fetches server settings from `GET /api/plugin/settings` with the dashboard server key. No inbound
  port or web server is opened on the Minecraft server.
- **Commands and permissions.** Added `/servans` with `status`, `players`, `tps`, `mspt`, `stats`,
  `worlds`, `memory`, `disk`, `uptime`, `sample`, `version`, `reload` and `help`. Reload and sample
  have separate permissions (`servans.command.reload`, `servans.command.sample`).
- **PlaceholderAPI expansion.** Added live `%servans_*%` placeholders for TPS, MSPT, players,
  memory, CPU, disk, uptime, theme, sample age/timestamp and per-world stats.
- **Localisation.** All command and console text moved to `messages.yml` with MiniMessage support.

## New and improved metrics

- Added disk used/total and process CPU metrics.
- Added per-world tick time and in-game time (best effort where the server software exposes them).
- Added plugin inventory metadata: website, authors, description and `api-version`.
- Added opt-in player IP reporting when `privacy.store-ips` is enabled on the dashboard.
- Plugin inventory scans are throttled and only rewritten when contents change.
- World chunk/entity scans run at most once a minute; shorter sample intervals reuse cached counts.

## Reliability and performance

- Bounded the background database queue (512 tasks) so a stalled database drops work instead of
  growing memory without limit. Drops are counted and warned about at most once a minute.
- Cached live placeholder snapshots for 500 ms and reused live tick-time method lookups.
- Reduced per-sample allocations and avoided rebuilding unchanged plugin rows.
- Plugin disables itself, without affecting the server, when `cloud.key` is empty.
- Added a startup banner, CI workflow and security policy.
- Fixed legacy config cleanup so the obsolete `web` section is removed on upgrade.

## Upgrade notes

- Version `1.0.x` `config.yml` files are upgraded automatically. Old `web`, collection, retention,
  maintenance, privacy, logging and theme sections are removed; collection settings now come from
  the dashboard.
- Database migrations `2` through `4` run automatically on first start.
- Remove the old inbound web port from firewalls when upgrading from `1.0.x`.
- If `cloud.key` is not configured, the plugin logs a warning and disables itself until a key is
  added.

## Compatibility

- Java 21
- Paper 1.21+ (compiled against Paper 1.21.8, `api-version: 1.21`)
- Purpur and Folia
- SQLite by default; MySQL 8 or MariaDB 10.6+ optional
- PlaceholderAPI, Vault and LuckPerms are optional soft dependencies

## Release artifact

- `ServAns-1.1.jar`
- SHA-256: `0c124ebd2bd2ba6292610dead914040bd17884f58dc407d015f8bca13ef7c721`
