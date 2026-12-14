package xyz.matumaka.servans.paper.collect;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import xyz.matumaka.servans.common.ServAnsLogger;
import xyz.matumaka.servans.common.config.CollectionSettings;
import xyz.matumaka.servans.common.config.PrivacySettings;
import xyz.matumaka.servans.common.model.OnlinePlayer;
import xyz.matumaka.servans.common.model.PluginEntry;
import xyz.matumaka.servans.common.model.SampleBundle;
import xyz.matumaka.servans.common.model.ServerDescriptor;
import xyz.matumaka.servans.common.model.WorldSample;
import xyz.matumaka.servans.common.store.DataStore;
import xyz.matumaka.servans.paper.AsyncWorker;
import xyz.matumaka.servans.paper.cloud.CloudUploader;
import xyz.matumaka.servans.paper.schedule.PaperScheduler;
import xyz.matumaka.servans.paper.schedule.PlatformScheduler;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public final class MetricsCollector {
    /** Placeholders are requested many times per tick; refresh live values at most twice a second. */
    private static final long LIVE_SNAPSHOT_TTL_MILLIS = 500L;
    /** Chunk, entity and tick-time scans are heavy on large worlds; keep them on a slower cadence. */
    private static final long WORLD_SCAN_INTERVAL_MILLIS = 60_000L;
    private static final double[] DEFAULT_TPS = {20.0, 20.0, 20.0};
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Method[] NO_TICK_ACCESSORS = {null, null};
    private static final ClassValue<Method[]> TICK_ACCESSORS = new ClassValue<>() {
        @Override
        protected Method[] computeValue(Class<?> type) {
            Method average = findMethod(type, "getAverageTickTime");
            Method times = findMethod(type, "getTickTimes");
            if (average == null && times == null) {
                return NO_TICK_ACCESSORS;
            }
            return new Method[]{average, times};
        }
    };

    private final Plugin plugin;
    private final DataStore store;
    private final PlatformScheduler scheduler;
    private final AsyncWorker worker;
    private final ServerDescriptor descriptor;
    private final ActivityCounters counters;
    private final CloudUploader uploader;
    private volatile CollectionSettings settings;
    private volatile PrivacySettings privacy;
    private final ServAnsLogger logger;
    private final boolean folia;
    private volatile List<PluginEntry> plugins;
    private volatile long pluginsScannedAt;
    private volatile PlatformScheduler.Cancellable task;
    private volatile MetricsSnapshot latest;
    private volatile long lastSampleAt;
    private volatile MetricsSnapshot liveSnapshot;
    private volatile long liveSnapshotAt;
    private volatile List<WorldSample> worldScan = List.of();
    private volatile long worldScanAt;

    public MetricsCollector(Plugin plugin, DataStore store, PlatformScheduler scheduler, AsyncWorker worker, ServerDescriptor descriptor, ActivityCounters counters, CloudUploader uploader, CollectionSettings settings, PrivacySettings privacy, ServAnsLogger logger, boolean folia) {
        this.plugin = plugin;
        this.store = store;
        this.scheduler = scheduler;
        this.worker = worker;
        this.descriptor = descriptor;
        this.counters = counters;
        this.uploader = uploader;
        this.settings = settings;
        this.privacy = privacy == null ? PrivacySettings.defaults() : privacy;
        this.logger = logger;
        this.folia = folia;
        this.latest = live(List.of());
    }

    public void start() {
        if (settings.plugins()) {
            plugins = scanPlugins();
            pluginsScannedAt = System.currentTimeMillis();
        }
        schedule();
    }

    /**
     * Applies settings fetched from the dashboard. Changing the sample interval
     * reschedules the collection task; other changes take effect on the next sample.
     */
    public void applySettings(CollectionSettings next) {
        if (next == null) {
            return;
        }
        CollectionSettings previous = settings;
        settings = next;
        if (next.plugins() && plugins == null) {
            plugins = scanPlugins();
            pluginsScannedAt = System.currentTimeMillis();
        }
        if (previous != null && previous.intervalSeconds() != next.intervalSeconds() && task != null) {
            task.cancel();
            schedule();
        }
    }

    /** Applies the dashboard privacy settings; IP collection takes effect on the next sample. */
    public void applyPrivacy(PrivacySettings next) {
        if (next != null) {
            privacy = next;
        }
    }

    private void schedule() {
        task = scheduler.repeatGlobal(this::collect, 5_000L, settings.intervalSeconds() * 1000L);
    }

    public void stop() {
        PlatformScheduler.Cancellable current = task;
        if (current != null) {
            current.cancel();
            task = null;
        }
    }

    public void sampleNow() {
        collect();
    }

    /**
     * Returns live values for commands and placeholders. Chunk, entity and world-list
     * data is reused from the most recent sample because scanning every world on each
     * request would be too expensive; per-world player counts are read from the server.
     * The result is cached for half a second so frequent placeholder requests are cheap.
     */
    public MetricsSnapshot snapshot() {
        long now = System.currentTimeMillis();
        MetricsSnapshot cached = liveSnapshot;
        if (cached != null && now - liveSnapshotAt < LIVE_SNAPSHOT_TTL_MILLIS) {
            return cached;
        }
        MetricsSnapshot fresh = live(liveWorldPlayers(latest));
        liveSnapshot = fresh;
        liveSnapshotAt = now;
        return fresh;
    }

    /** Epoch millis of the most recent completed sample, or {@code 0} before the first sample. */
    public long lastSampleAt() {
        return lastSampleAt;
    }

    /** Configured number of seconds between samples. */
    public int intervalSeconds() {
        return settings.intervalSeconds();
    }

    private MetricsSnapshot live(List<WorldSample> worlds) {
        double[] tps = tpsValues();
        long[] disk = diskUsage();
        Runtime runtime = Runtime.getRuntime();
        return new MetricsSnapshot(
            Bukkit.getOnlinePlayers().size(),
            Bukkit.getMaxPlayers(),
            tpsAt(tps, 0),
            tpsAt(tps, 1),
            tpsAt(tps, 2),
            mspt(),
            runtime.totalMemory() - runtime.freeMemory(),
            runtime.maxMemory(),
            SystemMetrics.cpuPercent(),
            SystemMetrics.uptimeMillis(),
            disk[0],
            disk[1],
            worlds,
            System.currentTimeMillis()
        );
    }

    private static List<WorldSample> liveWorldPlayers(MetricsSnapshot cached) {
        if (cached == null || cached.worlds().isEmpty()) {
            return List.of();
        }
        List<WorldSample> worlds = new ArrayList<>(cached.worlds().size());
        for (WorldSample sample : cached.worlds()) {
            World world = Bukkit.getWorld(sample.world());
            int players = world == null ? sample.players() : world.getPlayerCount();
            worlds.add(new WorldSample(
                sample.world(), sample.chunks(), sample.entities(), players, sample.mspt(), sample.time()));
        }
        return worlds;
    }

    private static MetricsSnapshot fromBundle(SampleBundle bundle) {
        return new MetricsSnapshot(
            bundle.players(),
            bundle.server().maxPlayers(),
            bundle.tps1(),
            bundle.tps5(),
            bundle.tps15(),
            bundle.mspt(),
            bundle.ramUsed(),
            bundle.ramMax(),
            bundle.cpu(),
            bundle.uptime(),
            bundle.diskUsed(),
            bundle.diskTotal(),
            bundle.worlds(),
            bundle.ts()
        );
    }

    private static long[] diskUsage() {
        long diskTotal = 0L;
        long diskUsed = 0L;
        try {
            java.io.File root = Bukkit.getWorldContainer();
            diskTotal = root.getTotalSpace();
            diskUsed = Math.max(0L, diskTotal - root.getUsableSpace());
        } catch (Throwable ignored) {
            // Disk metrics are best-effort and must never break a sample.
        }
        return new long[]{diskUsed, diskTotal};
    }

    private void collect() {
        try {
            long now = System.currentTimeMillis();
            Collection<? extends Player> onlinePlayers = Bukkit.getOnlinePlayers();
            int playerCount = onlinePlayers.size();
            List<OnlinePlayer> online = new ArrayList<>(settings.onlinePlayers() ? playerCount : 0);
            if (settings.onlinePlayers()) {
                boolean storeIps = privacy.storeIps();
                for (Player player : onlinePlayers) {
                    String ip = storeIps ? address(player) : "";
                    online.add(new OnlinePlayer(player.getUniqueId().toString(), player.getName(), player.getWorld().getName(), player.getPing(), ip));
                }
            }
            List<WorldSample> worlds = settings.worldStats() && !folia ? scanWorlds(now) : List.of();
            long[] disk = diskUsage();
            long diskUsed = disk[0];
            long diskTotal = disk[1];
            List<PluginEntry> pluginSnapshot = null;
            if (settings.plugins()) {
                if (plugins == null || now - pluginsScannedAt > settings.pluginScanIntervalMillis()) {
                    plugins = scanPlugins();
                    pluginsScannedAt = now;
                }
                pluginSnapshot = plugins;
            }
            double[] tps = tpsValues();
            Runtime runtime = Runtime.getRuntime();
            SampleBundle bundle = new SampleBundle(
                now,
                descriptor,
                playerCount,
                tpsAt(tps, 0),
                tpsAt(tps, 1),
                tpsAt(tps, 2),
                mspt(),
                runtime.totalMemory() - runtime.freeMemory(),
                runtime.maxMemory(),
                SystemMetrics.cpuPercent(),
                SystemMetrics.uptimeMillis(),
                worlds,
                pluginSnapshot,
                online,
                counters.takeJoins(),
                counters.takeLeaves(),
                diskUsed,
                diskTotal
            );
            MetricsSnapshot snapshot = fromBundle(bundle);
            latest = snapshot;
            lastSampleAt = now;
            liveSnapshot = snapshot;
            liveSnapshotAt = now;
            worker.execute(() -> store.recordSample(bundle));
            uploader.upload(bundle);
        } catch (Throwable error) {
            logger.error("Sample collection failed", error);
        }
    }

    private static String address(Player player) {
        try {
            java.net.InetSocketAddress socket = player.getAddress();
            if (socket == null || socket.getAddress() == null) {
                return "";
            }
            return socket.getAddress().getHostAddress();
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private List<WorldSample> scanWorlds(long now) {
        List<WorldSample> previous = worldScan;
        boolean fullScan = now - worldScanAt >= WORLD_SCAN_INTERVAL_MILLIS || previous.isEmpty();
        Map<String, WorldSample> known = fullScan ? Map.of() : byName(previous);
        List<World> liveWorlds = Bukkit.getWorlds();
        List<WorldSample> worlds = new ArrayList<>(liveWorlds.size());
        for (World world : liveWorlds) {
            WorldSample old = known.get(world.getName());
            if (old == null) {
                worlds.add(fullSample(world));
            } else {
                worlds.add(new WorldSample(
                    old.world(), old.chunks(), old.entities(),
                    world.getPlayerCount(), old.mspt(), world.getTime()));
            }
        }
        if (fullScan || worlds.size() != previous.size()) {
            worldScanAt = now;
        }
        worldScan = worlds;
        return worlds;
    }

    private static Map<String, WorldSample> byName(List<WorldSample> worlds) {
        Map<String, WorldSample> map = new HashMap<>(worlds.size() * 2);
        for (WorldSample world : worlds) {
            map.put(world.world(), world);
        }
        return map;
    }

    private static WorldSample fullSample(World world) {
        return new WorldSample(
            world.getName(),
            world.getChunkCount(),
            world.getEntityCount(),
            world.getPlayerCount(),
            tickMs(world),
            world.getTime()
        );
    }

    /**
     * Best-effort per-world tick time.
     *
     * <p>The Bukkit {@code World} API does not expose per-world tick durations as of
     * Paper 1.21.8, so this probes for an implementation method and leaves the value
     * at zero when none is available. The dashboard treats zero as "not reported"
     * and still correlates lag with entity, chunk and player changes.</p>
     */
    private static double tickMs(World world) {
        Method[] accessors = TICK_ACCESSORS.get(world.getClass());
        Method average = accessors[0];
        if (average != null) {
            try {
                Object value = average.invoke(world);
                if (value instanceof Number number) {
                    double result = number.doubleValue();
                    if (Double.isFinite(result) && result >= 0.0) {
                        return result;
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // Fall through to the tick-time samples below.
            }
        }
        Method times = accessors[1];
        if (times != null) {
            try {
                Object value = times.invoke(world);
                if (value instanceof long[] nanos && nanos.length > 0) {
                    long total = 0L;
                    for (long sample : nanos) {
                        total += Math.max(0L, sample);
                    }
                    return total / (double) nanos.length / 1_000_000.0;
                }
                if (value instanceof double[] samples && samples.length > 0) {
                    double total = 0.0;
                    for (double sample : samples) {
                        total += Math.max(0.0, sample);
                    }
                    return total / samples.length;
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // No per-world tick times available on this server.
            }
        }
        return 0.0;
    }

    private static Method findMethod(Class<?> type, String name) {
        try {
            Method method = type.getMethod(name);
            method.trySetAccessible();
            return method;
        } catch (NoSuchMethodException | RuntimeException ignored) {
            return null;
        }
    }

    private static double[] tpsValues() {
        try {
            return Bukkit.getTPS();
        } catch (Throwable ignored) {
            return DEFAULT_TPS;
        }
    }

    private static double tpsAt(double[] values, int index) {
        return index < values.length ? values[index] : 20.0;
    }

    private double mspt() {
        try {
            return Bukkit.getAverageTickTime();
        } catch (Throwable ignored) {
            return 0.0;
        }
    }

    private List<PluginEntry> scanPlugins() {
        Plugin[] installed = Bukkit.getPluginManager().getPlugins();
        List<PluginEntry> entries = new ArrayList<>(installed.length);
        for (Plugin other : installed) {
            if (other.getName().equals("ServAns")) {
                continue;
            }
            var description = other.getDescription();
            String author = String.join(", ", description.getAuthors());
            entries.add(new PluginEntry(
                other.getName(),
                description.getVersion(),
                description.getAPIVersion(),
                description.getWebsite(),
                oneLine(author),
                oneLine(description.getDescription())
            ));
        }
        return entries;
    }

    private static String oneLine(String value) {
        return value == null ? null : WHITESPACE.matcher(value).replaceAll(" ").trim();
    }
}
