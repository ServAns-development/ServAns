package xyz.matumaka.servans.paper.collect;

import xyz.matumaka.servans.common.model.WorldSample;

import java.util.List;

/**
 * A point-in-time view of the metrics exposed through commands and placeholders.
 *
 * <p>Snapshots are produced by the {@link MetricsCollector} after each sample, so the
 * values stay consistent with what is stored and uploaded to the dashboard.</p>
 */
public record MetricsSnapshot(
    int players,
    int maxPlayers,
    double tps1,
    double tps5,
    double tps15,
    double mspt,
    long ramUsed,
    long ramMax,
    double cpu,
    long uptimeMillis,
    long diskUsed,
    long diskTotal,
    List<WorldSample> worlds,
    long capturedAt
) {
    public MetricsSnapshot {
        players = Math.max(0, players);
        maxPlayers = Math.max(0, maxPlayers);
        mspt = Math.max(0.0, mspt);
        ramUsed = Math.max(0L, ramUsed);
        ramMax = Math.max(0L, ramMax);
        cpu = Math.max(0.0, Math.min(100.0, cpu));
        uptimeMillis = Math.max(0L, uptimeMillis);
        diskUsed = Math.max(0L, diskUsed);
        diskTotal = Math.max(0L, diskTotal);
        worlds = worlds == null ? List.of() : List.copyOf(worlds);
    }

    public int chunks() {
        int total = 0;
        for (WorldSample world : worlds) {
            total += world.chunks();
        }
        return total;
    }

    public int entities() {
        int total = 0;
        for (WorldSample world : worlds) {
            total += world.entities();
        }
        return total;
    }

    public int worldCount() {
        return worlds.size();
    }

    public WorldSample world(String name) {
        if (name == null) {
            return null;
        }
        for (WorldSample world : worlds) {
            if (world.world().equalsIgnoreCase(name)) {
                return world;
            }
        }
        return null;
    }
}
