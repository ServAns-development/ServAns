package xyz.matumaka.servans.discord;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Process-wide values the proxies need for their embeds. The Paper plugin already computes
 * these in its metrics collector, so it does not use this helper.
 */
public final class ProcessMetrics {
    private ProcessMetrics() {
    }

    public static long memoryUsed() {
        Runtime runtime = Runtime.getRuntime();
        return Math.max(0L, runtime.totalMemory() - runtime.freeMemory());
    }

    public static long memoryMax() {
        return Math.max(0L, Runtime.getRuntime().maxMemory());
    }

    public static double cpuPercent() {
        try {
            com.sun.management.OperatingSystemMXBean os =
                (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
            double load = os.getProcessCpuLoad();
            if (!Double.isFinite(load) || load < 0.0) {
                return 0.0;
            }
            return Math.round(load * 1000.0) / 10.0;
        } catch (Throwable ignored) {
            return 0.0;
        }
    }

    public static long uptimeMillis() {
        return Math.max(0L, ManagementFactory.getRuntimeMXBean().getUptime());
    }

    /** Disk used and total bytes for the file store holding {@code path}; zeros when unknown. */
    public static long[] diskUsage(Path path) {
        try {
            Path root = path == null ? Path.of(".") : path;
            while (root != null && !Files.exists(root)) {
                root = root.getParent();
            }
            if (root == null) {
                return new long[]{0L, 0L};
            }
            long total = Files.getFileStore(root).getTotalSpace();
            long used = Math.max(0L, total - Files.getFileStore(root).getUsableSpace());
            return new long[]{used, total};
        } catch (Throwable ignored) {
            return new long[]{0L, 0L};
        }
    }
}
