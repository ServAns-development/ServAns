package xyz.matumaka.servans.common.model;

/**
 * A per-world snapshot of load.
 *
 * @param world    world name
 * @param chunks   loaded chunk count
 * @param entities entity count
 * @param players  players currently in the world
 * @param mspt     per-world tick time in milliseconds, or {@code 0} when the
 *                 server software does not expose it
 * @param time     in-game time of day in ticks (0 to 24000)
 */
public record WorldSample(String world, int chunks, int entities, int players, double mspt, long time) {
    /** Backwards-compatible constructor for callers that do not report tick time. */
    public WorldSample(String world, int chunks, int entities, int players) {
        this(world, chunks, entities, players, 0.0, 0L);
    }

    public WorldSample {
        world = world == null || world.isBlank() ? "world" : world;
        chunks = Math.max(0, chunks);
        entities = Math.max(0, entities);
        players = Math.max(0, players);
        mspt = Double.isFinite(mspt) ? Math.max(0.0, mspt) : 0.0;
        time = Math.floorMod(time, 24_000L);
    }
}
