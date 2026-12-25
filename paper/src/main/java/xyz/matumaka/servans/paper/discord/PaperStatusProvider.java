package xyz.matumaka.servans.paper.discord;

import org.bukkit.Bukkit;
import xyz.matumaka.servans.discord.ServerStatus;
import xyz.matumaka.servans.discord.StatusProvider;
import xyz.matumaka.servans.paper.ServAnsPlugin;
import xyz.matumaka.servans.paper.collect.MetricsSnapshot;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Feeds the Discord status bot from the plugin's own metrics collector.
 *
 * <p>Slash commands arrive on JDA's gateway thread, so the live snapshot is captured on the
 * server's global (main) thread. The wait is bounded: a frozen server answers with an error
 * instead of holding the Discord interaction open.</p>
 */
public final class PaperStatusProvider implements StatusProvider {
    private static final long CAPTURE_TIMEOUT_MILLIS = 2_000L;

    private final ServAnsPlugin plugin;

    public PaperStatusProvider(ServAnsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public ServerStatus snapshot() {
        MetricsSnapshot metrics = capture();
        return ServerStatus.builder()
            .name(plugin.settings().server().name())
            .software(software())
            .version(version())
            .players(metrics.players(), metrics.maxPlayers())
            .tps(metrics.tps1(), metrics.tps5(), metrics.tps15(), metrics.mspt())
            .memory(metrics.ramUsed(), metrics.ramMax())
            .cpu(metrics.cpu())
            .disk(metrics.diskUsed(), metrics.diskTotal())
            .uptime(metrics.uptimeMillis())
            .worlds(metrics.worldCount(), metrics.chunks(), metrics.entities())
            .capturedAt(metrics.capturedAt())
            .build();
    }

    private MetricsSnapshot capture() {
        CompletableFuture<MetricsSnapshot> future = new CompletableFuture<>();
        plugin.scheduler().runGlobal(() -> {
            try {
                future.complete(plugin.collector().snapshot());
            } catch (Throwable error) {
                future.completeExceptionally(error);
            }
        });
        try {
            return future.get(CAPTURE_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while reading server metrics", error);
        } catch (TimeoutException error) {
            throw new IllegalStateException("The server thread did not answer within "
                + CAPTURE_TIMEOUT_MILLIS + " ms", error);
        } catch (ExecutionException error) {
            Throwable cause = error.getCause() == null ? error : error.getCause();
            throw new IllegalStateException("Could not read server metrics: " + cause.getMessage(), cause);
        }
    }

    private static String software() {
        try {
            return Bukkit.getName();
        } catch (Throwable ignored) {
            return "Paper";
        }
    }

    private static String version() {
        try {
            return Bukkit.getMinecraftVersion();
        } catch (Throwable ignored) {
            try {
                return Bukkit.getBukkitVersion().split("-")[0];
            } catch (Throwable ignoredAgain) {
                return "";
            }
        }
    }
}
