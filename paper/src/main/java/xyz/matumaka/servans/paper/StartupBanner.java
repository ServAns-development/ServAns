package xyz.matumaka.servans.paper;

import org.bukkit.plugin.java.JavaPlugin;
import xyz.matumaka.servans.common.ServAnsLogger;
import xyz.matumaka.servans.common.config.CloudSettings;
import xyz.matumaka.servans.common.config.Settings;

import java.io.File;
import java.net.URI;
import java.nio.file.Path;

/**
 * Prints the branded startup block shown in the console when ServAns enables.
 *
 * <p>The bar chart mirrors the ServAns logo: three bars of increasing height over the
 * version line. The version, config path, server id, dashboard host and masked key are
 * taken from the running server.</p>
 */
final class StartupBanner {
    private static final int BAR_WIDTH = 13;
    private static final int BAR_GAP = 2;
    private static final int[] BAR_HEIGHTS = {7, 13, 19};
    private static final int TOTAL_HEIGHT = 19;
    private static final int LOGO_WIDTH = BAR_HEIGHTS.length * BAR_WIDTH + (BAR_HEIGHTS.length - 1) * BAR_GAP;

    private final ServAnsLogger logger;
    private final String version;
    private final String configPath;

    StartupBanner(JavaPlugin plugin, ServAnsLogger logger) {
        this.logger = logger;
        this.version = plugin.getDescription().getVersion();
        this.configPath = configPath(plugin);
    }

    void printHeader() {
        logger.info("ServAns version " + version + " starting");
        logger.info("Loading " + configPath);
    }

    void printSettings(Settings settings) {
        logger.info("server.id = " + settings.server().id());
        logger.info("cloud.enabled = " + settings.cloud().enabled());
    }

    void printConnecting(CloudSettings cloud) {
        logger.info("Connecting to " + host(cloud.url()));
    }

    void printKeyAccepted(String key) {
        logger.info("Key accepted: " + maskKey(key));
    }

    void printDashboardOnline() {
        logger.info("Dashboard online.");
    }

    void printDashboardOffline() {
        logger.info("Dashboard offline, retrying in the background.");
    }

    void printLogo() {
        for (int row = 0; row < TOTAL_HEIGHT; row++) {
            StringBuilder line = new StringBuilder();
            for (int bar = 0; bar < BAR_HEIGHTS.length; bar++) {
                if (bar > 0) {
                    line.append(" ".repeat(BAR_GAP));
                }
                boolean visible = row >= TOTAL_HEIGHT - BAR_HEIGHTS[bar];
                line.append((visible ? "@" : " ").repeat(BAR_WIDTH));
            }
            logger.info(stripTrailing(line.toString()));
        }
        String text = "ServAns v" + version;
        int indent = Math.max(0, (LOGO_WIDTH - text.length()) / 2);
        logger.info(" ".repeat(indent) + text);
    }

    private static String maskKey(String key) {
        if (key == null || key.isBlank()) {
            return "(not set)";
        }
        int underscore = key.indexOf('_');
        String prefix = underscore >= 0 ? key.substring(0, underscore + 1) : "";
        return prefix + "*".repeat(10);
    }

    private static String host(String url) {
        try {
            String host = URI.create(url).getHost();
            if (host != null && !host.isBlank()) {
                return host;
            }
        } catch (IllegalArgumentException ignored) {
        }
        return url;
    }

    private static String configPath(JavaPlugin plugin) {
        Path config = new File(plugin.getDataFolder(), "config.yml").toPath().toAbsolutePath().normalize();
        try {
            Path root = plugin.getServer().getWorldContainer().toPath().toAbsolutePath().normalize();
            if (config.startsWith(root)) {
                return root.relativize(config).toString().replace('\\', '/');
            }
        } catch (RuntimeException ignored) {
        }
        return config.toString().replace('\\', '/');
    }

    private static String stripTrailing(String value) {
        int end = value.length();
        while (end > 0 && value.charAt(end - 1) == ' ') {
            end--;
        }
        return value.substring(0, end);
    }
}
