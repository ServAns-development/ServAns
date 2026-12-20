package xyz.matumaka.servans.proxy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One point-in-time view of the proxy, ready to be serialized for the dashboard. */
public record ProxySnapshot(
    long timestamp,
    int players,
    int maxPlayers,
    String software,
    String version,
    String proxyName,
    List<Player> online,
    List<Server> servers
) {
    public ProxySnapshot {
        software = software == null || software.isBlank() ? "Proxy" : software;
        version = version == null ? "" : version;
        proxyName = proxyName == null || proxyName.isBlank() ? "Proxy" : proxyName;
        online = online == null ? List.of() : List.copyOf(online);
        servers = servers == null ? List.of() : List.copyOf(servers);
    }

    public record Player(String uuid, String name, String server, int ping, String ip) {
    }

    public record Server(String name, int players) {
    }

    public Map<String, Object> toPayload() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("timestamp", timestamp);
        root.put("players", players);
        root.put("maxPlayers", maxPlayers);
        root.put("software", software);
        root.put("version", version);
        root.put("proxyName", proxyName);

        List<Map<String, Object>> playerRows = new ArrayList<>(online.size());
        for (Player player : online) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("uuid", player.uuid());
            row.put("name", player.name());
            row.put("server", player.server());
            row.put("ping", player.ping());
            if (player.ip() != null && !player.ip().isBlank()) {
                row.put("ip", player.ip());
            }
            playerRows.add(row);
        }
        root.put("online", playerRows);

        List<Map<String, Object>> serverRows = new ArrayList<>(servers.size());
        for (Server server : servers) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", server.name());
            row.put("players", server.players());
            serverRows.add(row);
        }
        root.put("servers", serverRows);
        return root;
    }
}
