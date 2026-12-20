package xyz.matumaka.servans.bungee;

import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.api.config.ServerInfo;
import xyz.matumaka.servans.common.ServAnsLogger;
import xyz.matumaka.servans.proxy.ProxyCloudClient;
import xyz.matumaka.servans.proxy.ProxyConfig;
import xyz.matumaka.servans.proxy.ProxySettings;
import xyz.matumaka.servans.proxy.ProxySnapshot;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/** BungeeCord proxy plugin: reports network-wide players and server counts. */
public final class ServAnsBungeePlugin extends Plugin {
    private ProxyCloudClient client;
    private ProxySettings settings;
    private int heartbeatTask = -1;

    @Override
    public void onEnable() {
        try {
            settings = ProxyConfig.load(
                getDataFolder().toPath().resolve("config.yml"),
                getResourceAsStream("config.yml")
            );
            if (!settings.configured()) {
                getLogger().warning("ServAns is not connected yet: set cloud.key in "
                    + getDataFolder().toPath().resolve("config.yml")
                    + " to the network key from the dashboard, then restart the proxy.");
                return;
            }
            ServAnsLogger logger = new ServAnsLogger() {
                @Override
                public void info(String message) {
                    getLogger().info(message);
                }

                @Override
                public void warn(String message) {
                    getLogger().warning(message);
                }

                @Override
                public void error(String message, Throwable error) {
                    getLogger().log(Level.SEVERE, message, error);
                }

                @Override
                public void debug(String message) {
                    getLogger().fine(message);
                }
            };
            client = new ProxyCloudClient(settings, getDescription().getVersion(), logger);
            heartbeatTask = getProxy().getScheduler()
                .schedule(this, this::heartbeat, 2L, settings.intervalSeconds(), TimeUnit.SECONDS)
                .getId();
            getLogger().info("ServAns proxy heartbeat enabled every " + settings.intervalSeconds()
                + "s for network " + settings.name());
        } catch (Throwable error) {
            getLogger().log(Level.SEVERE, "Could not enable ServAns proxy plugin", error);
        }
    }

    @Override
    public void onDisable() {
        if (heartbeatTask >= 0) {
            getProxy().getScheduler().cancel(heartbeatTask);
            heartbeatTask = -1;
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
            getLogger().warning("Could not collect network heartbeat: " + error.getMessage());
        }
    }

    private ProxySnapshot snapshot() {
        Collection<ProxiedPlayer> players = getProxy().getPlayers();
        Map<String, Integer> serverPlayers = new HashMap<>();
        for (ServerInfo info : getProxy().getServers().values()) {
            serverPlayers.put(info.getName(), 0);
        }

        List<ProxySnapshot.Player> online = new ArrayList<>(players.size());
        for (ProxiedPlayer player : players) {
            String serverName = player.getServer() == null ? "" : player.getServer().getInfo().getName();
            if (!serverName.isBlank()) {
                serverPlayers.merge(serverName, 1, Integer::sum);
            }
            online.add(new ProxySnapshot.Player(
                player.getUniqueId().toString(),
                player.getName(),
                serverName,
                player.getPing(),
                address(player.getAddress())
            ));
        }

        List<ProxySnapshot.Server> servers = serverPlayers.entrySet().stream()
            .sorted(Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER))
            .map(entry -> new ProxySnapshot.Server(entry.getKey(), entry.getValue()))
            .toList();

        return new ProxySnapshot(
            System.currentTimeMillis(),
            players.size(),
            getProxy().getConfig().getPlayerLimit(),
            "BungeeCord",
            getProxy().getVersion(),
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
}
