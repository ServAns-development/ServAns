package xyz.matumaka.servans.common.model;

public record OnlinePlayer(String uuid, String name, String world, int ping, String ip) {
    public OnlinePlayer {
        uuid = uuid == null ? "" : uuid;
        name = name == null || name.isBlank() ? "unknown" : name.trim();
        world = world == null || world.isBlank() ? "world" : world.trim();
        ping = Math.max(0, ping);
        ip = ip == null ? "" : ip.trim();
    }

    /** Backwards-compatible constructor for callers that do not collect IPs. */
    public OnlinePlayer(String uuid, String name, String world, int ping) {
        this(uuid, name, world, ping, "");
    }
}
