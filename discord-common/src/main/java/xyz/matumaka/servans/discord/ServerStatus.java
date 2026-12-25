package xyz.matumaka.servans.discord;

import java.util.List;

/**
 * One point-in-time view of a server or proxy, as shown by the Discord status bot.
 *
 * <p>Backend servers fill in TPS, world and disk values; proxies leave those flags off and
 * report their backends instead. Features are gated by the {@code has*} flags so the embed
 * renderer can show the same layout everywhere without inventing values.</p>
 */
public record ServerStatus(
    String name,
    String software,
    String version,
    boolean proxy,
    int players,
    int maxPlayers,
    boolean hasTps,
    double tps1,
    double tps5,
    double tps15,
    double mspt,
    boolean hasMemory,
    long ramUsed,
    long ramMax,
    boolean hasCpu,
    double cpu,
    boolean hasDisk,
    long diskUsed,
    long diskTotal,
    long uptimeMillis,
    boolean hasWorlds,
    int worlds,
    int chunks,
    int entities,
    List<Backend> backends,
    long capturedAt
) {
    public record Backend(String name, int players) {
        public Backend {
            name = name == null ? "" : name;
            players = Math.max(0, players);
        }
    }

    public ServerStatus {
        name = name == null || name.isBlank() ? "Server" : name;
        software = software == null ? "" : software;
        version = version == null ? "" : version;
        players = Math.max(0, players);
        maxPlayers = Math.max(0, maxPlayers);
        tps1 = clampTps(tps1);
        tps5 = clampTps(tps5);
        tps15 = clampTps(tps15);
        mspt = Math.max(0.0, mspt);
        ramUsed = Math.max(0L, ramUsed);
        ramMax = Math.max(0L, ramMax);
        cpu = Math.max(0.0, Math.min(100.0, cpu));
        diskUsed = Math.max(0L, diskUsed);
        diskTotal = Math.max(0L, diskTotal);
        uptimeMillis = Math.max(0L, uptimeMillis);
        worlds = Math.max(0, worlds);
        chunks = Math.max(0, chunks);
        entities = Math.max(0, entities);
        backends = backends == null ? List.of() : List.copyOf(backends);
        capturedAt = capturedAt <= 0L ? System.currentTimeMillis() : capturedAt;
    }

    /** Software and version, for example {@code Paper 1.21.8} or {@code Velocity 3.4.0}. */
    public String versionLabel() {
        if (software.isBlank()) {
            return version.isBlank() ? "Unknown software" : version;
        }
        return version.isBlank() ? software : software + " " + version;
    }

    public static Builder builder() {
        return new Builder();
    }

    private static double clampTps(double value) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(20.0, value));
    }

    public static final class Builder {
        private String name = "Server";
        private String software = "";
        private String version = "";
        private boolean proxy;
        private int players;
        private int maxPlayers;
        private boolean hasTps;
        private double tps1;
        private double tps5;
        private double tps15;
        private double mspt;
        private boolean hasMemory;
        private long ramUsed;
        private long ramMax;
        private boolean hasCpu;
        private double cpu;
        private boolean hasDisk;
        private long diskUsed;
        private long diskTotal;
        private long uptimeMillis;
        private boolean hasWorlds;
        private int worlds;
        private int chunks;
        private int entities;
        private List<Backend> backends = List.of();
        private long capturedAt;

        private Builder() {
        }

        public Builder name(String value) {
            this.name = value;
            return this;
        }

        public Builder software(String value) {
            this.software = value;
            return this;
        }

        public Builder version(String value) {
            this.version = value;
            return this;
        }

        /** Marks this status as coming from a proxy, which has no TPS, worlds or MSPT. */
        public Builder proxy(boolean value) {
            this.proxy = value;
            return this;
        }

        public Builder players(int online, int max) {
            this.players = online;
            this.maxPlayers = max;
            return this;
        }

        public Builder tps(double tps1, double tps5, double tps15, double mspt) {
            this.hasTps = true;
            this.tps1 = tps1;
            this.tps5 = tps5;
            this.tps15 = tps15;
            this.mspt = mspt;
            return this;
        }

        public Builder memory(long used, long max) {
            this.hasMemory = true;
            this.ramUsed = used;
            this.ramMax = max;
            return this;
        }

        public Builder cpu(double percent) {
            this.hasCpu = true;
            this.cpu = percent;
            return this;
        }

        public Builder disk(long used, long total) {
            this.hasDisk = total > 0L;
            this.diskUsed = used;
            this.diskTotal = total;
            return this;
        }

        public Builder uptime(long millis) {
            this.uptimeMillis = millis;
            return this;
        }

        public Builder worlds(int count, int chunks, int entities) {
            this.hasWorlds = true;
            this.worlds = count;
            this.chunks = chunks;
            this.entities = entities;
            return this;
        }

        public Builder backends(List<Backend> value) {
            this.backends = value == null ? List.of() : value;
            return this;
        }

        public Builder capturedAt(long millis) {
            this.capturedAt = millis;
            return this;
        }

        public ServerStatus build() {
            return new ServerStatus(
                name, software, version, proxy,
                players, maxPlayers,
                hasTps, tps1, tps5, tps15, mspt,
                hasMemory, ramUsed, ramMax,
                hasCpu, cpu,
                hasDisk, diskUsed, diskTotal,
                uptimeMillis,
                hasWorlds, worlds, chunks, entities,
                backends, capturedAt
            );
        }
    }
}
