package xyz.matumaka.servans.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.server.ServerInfo;
import com.velocitypowered.api.scheduler.ScheduledTask;
import org.slf4j.Logger;
import xyz.matumaka.servans.common.ServAnsLogger;
import xyz.matumaka.servans.discord.DiscordStatusBot;
import xyz.matumaka.servans.discord.ProcessMetrics;
import xyz.matumaka.servans.discord.ServerStatus;
import xyz.matumaka.servans.proxy.ProxyCloudClient;
import xyz.matumaka.servans.proxy.ProxyConfig;
import xyz.matumaka.servans.proxy.ProxySettings;
import xyz.matumaka.servans.proxy.ProxySnapshot;

import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Velocity proxy plugin: reports network-wide players and server counts. */
public final class ServAnsVelocityPlugin {
    private final ProxyServer server;
    private final Logger logger;
    private final Path dataDirectory;
    private final ServAnsLogger servAnsLogger;
    private final String version;

    private ProxyCloudClient client;
    private ProxySettings settings;
    private ScheduledTask heartbeatTask;
    private DiscordStatusBot discord;

    @Inject
    public ServAnsVelocityPlugin(ProxyServer server, Logger logger, @DataDirectory Path dataDirectory) {
        this.server = server;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
        this.version = version();
        this.servAnsLogger = new ServAnsLogger() {
            @Override
            public void info(String message) {
                logger.info(message);
            }

            @Override
            public void warn(String message) {
                logger.warn(message);
            }

            @Override
            public void error(String message, Throwable error) {
                logger.error(message, error);
            }

            @Override
            public void debug(String message) {
                logger.debug(message);
            }
        };
    }

    @Subscribe
    public void onProxyInitialize(ProxyInitializeEvent event) {
        try {
            Path configFile = dataDirectory.resolve("config.yml");
            InputStream defaults = getClass().getClassLoader().getResourceAsStream("config.yml");
            settings = ProxyConfig.load(configFile, defaults);
            // The Discord status bot is local to the proxy and works even when the
            // dashboard connection is not configured yet.
            discord = new DiscordStatusBot(servAnsLogger, this::discordStatus);
            discord.apply(settings.discord());
            if (!settings.configured()) {
                logger.warn("ServAns is not connected yet: set cloud.key in " + configFile
                    + " to the network key from the dashboard, then restart the proxy.");
                return;
            }
            client = new ProxyCloudClient(settings, version, servAnsLogger);
            heartbeatTask = server.getScheduler()
                .buildTask(this, this::heartbeat)
                .delay(Duration.ofSeconds(2))
                .repeat(Duration.ofSeconds(settings.intervalSeconds()))
                .schedule();
            logger.info("ServAns proxy heartbeat enabled every " + settings.intervalSeconds()
                + "s for network " + settings.name());
        } catch (Throwable error) {
            logger.error("Could not enable ServAns proxy plugin", error);
        }
    }

    @Subscribe
    public void onProxyShutdown(ProxyShutdownEvent event) {
        if (discord != null) {
            discord.stop();
            discord = null;
        }
        if (heartbeatTask != null) {
            heartbeatTask.cancel();
            heartbeatTask = null;
        }
        if (client != null) {
            client.close();
            client = null;
        }
    }

    private void heartbeat() {
        ProxyCloudClient current = client;
        if (current == null || settings == null) {
            return;
        }
        try {
            current.send(snapshot());
        } catch (Throwable error) {
            logger.warn("Could not collect network heartbeat: " + error.getMessage());
        }
    }

    /** Live values for the Discord /status, /stats and /tps commands. Called from JDA's thread. */
    private ServerStatus discordStatus() {
        ProxySnapshot current = snapshot();
        long[] disk = ProcessMetrics.diskUsage(dataDirectory);
        List<ServerStatus.Backend> backends = current.servers().stream()
            .map(server -> new ServerStatus.Backend(server.name(), server.players()))
            .toList();
        return ServerStatus.builder()
            .name(current.proxyName())
            .software(current.software())
            .version(current.version())
            .proxy(true)
            .players(current.players(), current.maxPlayers())
            .memory(ProcessMetrics.memoryUsed(), ProcessMetrics.memoryMax())
            .cpu(ProcessMetrics.cpuPercent())
            .disk(disk[0], disk[1])
            .uptime(ProcessMetrics.uptimeMillis())
            .backends(backends)
            .capturedAt(current.timestamp())
            .build();
    }

    private ProxySnapshot snapshot() {
        Collection<Player> players = server.getAllPlayers();
        Map<String, Integer> serverPlayers = new HashMap<>();
        for (RegisteredServer registered : server.getAllServers()) {
            serverPlayers.put(registered.getServerInfo().getName(), 0);
        }

        List<ProxySnapshot.Player> online = new ArrayList<>(players.size());
        for (Player player : players) {
            String serverName = player.getCurrentServer()
                .map(ServerConnection::getServerInfo)
                .map(ServerInfo::getName)
                .orElse("");
            if (!serverName.isBlank()) {
                serverPlayers.merge(serverName, 1, Integer::sum);
            }
            online.add(new ProxySnapshot.Player(
                player.getUniqueId().toString(),
                player.getUsername(),
                serverName,
                (int) Math.min(Integer.MAX_VALUE, player.getPing()),
                address(player.getRemoteAddress())
            ));
        }

        List<ProxySnapshot.Server> servers = serverPlayers.entrySet().stream()
            .sorted(Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER))
            .map(entry -> new ProxySnapshot.Server(entry.getKey(), entry.getValue()))
            .toList();

        return new ProxySnapshot(
            System.currentTimeMillis(),
            players.size(),
            server.getConfiguration().getShowMaxPlayers(),
            "Velocity",
            server.getVersion().getVersion(),
            settings.name(),
            online,
            servers
        );
    }

    private static String address(InetSocketAddress address) {
        if (address == null) {
            return null;
        }
        if (address.getAddress() != null) {
            return address.getAddress().getHostAddress();
        }
        return address.getHostString();
    }

    private String version() {
        Package pkg = getClass().getPackage();
        String value = pkg == null ? null : pkg.getImplementationVersion();
        return value == null || value.isBlank() ? "dev" : value;
    }
}
