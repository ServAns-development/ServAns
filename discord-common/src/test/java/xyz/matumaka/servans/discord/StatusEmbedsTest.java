package xyz.matumaka.servans.discord;

import net.dv8tion.jda.api.entities.MessageEmbed;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatusEmbedsTest {
    private static final long MIB = 1024L * 1024L;
    private static final long GIB = 1024L * MIB;

    private static ServerStatus paper(double tps1) {
        return ServerStatus.builder()
            .name("Survival")
            .software("Paper")
            .version("1.21.8")
            .players(3, 20)
            .tps(tps1, 19.5, 20.0, 12.34)
            .memory(512L * MIB, 4096L * MIB)
            .cpu(4.2)
            .disk(50L * GIB, 100L * GIB)
            .uptime(2 * 3_600_000L + 14 * 60_000L)
            .worlds(3, 1234, 567)
            .capturedAt(1_700_000_000_000L)
            .build();
    }

    private static ServerStatus proxy() {
        return ServerStatus.builder()
            .name("My Proxy")
            .software("Velocity")
            .version("3.4.0")
            .proxy(true)
            .players(12, 500)
            .memory(256L * MIB, 1024L * MIB)
            .cpu(1.5)
            .disk(2048L * MIB, 10_000L * MIB)
            .uptime(90_000L)
            .backends(List.of(
                new ServerStatus.Backend("lobby", 5),
                new ServerStatus.Backend("survival", 7)
            ))
            .capturedAt(1_700_000_000_000L)
            .build();
    }

    private static String field(MessageEmbed embed, String name) {
        return embed.getFields().stream()
            .filter(field -> field.getName().equals(name))
            .map(MessageEmbed.Field::getValue)
            .findFirst()
            .orElse(null);
    }

    @Test
    void statusEmbedMirrorsInGameStatus() {
        MessageEmbed embed = StatusEmbeds.status(paper(20.0));

        assertEquals(StatusEmbeds.COLOR_HEALTHY, embed.getColorRaw());
        assertEquals("Survival", embed.getTitle());
        assertEquals("Paper 1.21.8", embed.getDescription());
        assertEquals("3 / 20", field(embed, "Players"));
        assertEquals("2h 14m", field(embed, "Uptime"));
        assertEquals("20.00 / 19.50 / 20.00", field(embed, "TPS (1m / 5m / 15m)"));
        assertEquals("12.34 ms", field(embed, "MSPT"));
        assertEquals("512 / 4,096 MB (13%)", field(embed, "Memory"));
        assertEquals("4.2%", field(embed, "CPU"));
        assertEquals("3 worlds · 1,234 chunks · 567 entities", field(embed, "Worlds"));
        assertNull(field(embed, "Players per backend"));
        assertEquals("ServAns", embed.getFooter().getText());
        assertNotNull(embed.getTimestamp());
    }

    @Test
    void statsEmbedIncludesDiskAndUsesHealthColour() {
        MessageEmbed embed = StatusEmbeds.stats(paper(16.0));

        assertEquals(StatusEmbeds.COLOR_WARNING, embed.getColorRaw());
        assertEquals("Survival · Statistics", embed.getTitle());
        assertEquals("Detailed statistics · Paper 1.21.8", embed.getDescription());
        assertEquals("3 / 20", field(embed, "Players"));
        assertEquals("51,200 / 102,400 MB (50%)", field(embed, "Disk"));
        assertEquals("3 worlds · 1,234 chunks · 567 entities", field(embed, "Worlds"));
        assertEquals("16.00 / 19.50 / 20.00", field(embed, "TPS (1m / 5m / 15m)"));
    }

    @Test
    void tpsEmbedShowsAllAveragesAndLowHealthColour() {
        MessageEmbed embed = StatusEmbeds.tps(paper(14.5));

        assertEquals(StatusEmbeds.COLOR_LOW, embed.getColorRaw());
        assertEquals("TPS", embed.getTitle());
        assertTrue(embed.getDescription().contains("Survival"));
        assertEquals("14.50", field(embed, "1m"));
        assertEquals("19.50", field(embed, "5m"));
        assertEquals("20.00", field(embed, "15m"));
        assertEquals("12.34 ms", field(embed, "MSPT"));
    }

    @Test
    void proxyStatusShowsBackendsInsteadOfTickMetrics() {
        MessageEmbed embed = StatusEmbeds.status(proxy());

        assertEquals(StatusEmbeds.COLOR_BRAND, embed.getColorRaw());
        assertEquals("My Proxy", embed.getTitle());
        assertEquals("Velocity 3.4.0 · 2 backends", embed.getDescription());
        assertEquals("12 / 500", field(embed, "Players"));
        assertEquals("2", field(embed, "Backends"));
        assertEquals("1m 30s", field(embed, "Uptime"));
        assertEquals("256 / 1,024 MB (25%)", field(embed, "Memory"));
        assertEquals("1.5%", field(embed, "CPU"));
        assertEquals("**lobby** — 5 online\n**survival** — 7 online", field(embed, "Players per backend"));
        assertNull(field(embed, "TPS (1m / 5m / 15m)"));
        assertNull(field(embed, "MSPT"));
        assertNull(field(embed, "Worlds"));
    }

    @Test
    void proxyStatsIncludesDisk() {
        MessageEmbed embed = StatusEmbeds.stats(proxy());

        assertEquals("2,048 / 10,000 MB (20%)", field(embed, "Disk"));
        assertEquals("2", field(embed, "Backends"));
        assertEquals("**lobby** — 5 online\n**survival** — 7 online", field(embed, "Players per backend"));
    }

    @Test
    void proxyTpsExplainsThatTickDataIsOnlyOnBackends() {
        MessageEmbed embed = StatusEmbeds.tps(proxy());

        assertEquals(StatusEmbeds.COLOR_WARNING, embed.getColorRaw());
        assertEquals("TPS", embed.getTitle());
        assertTrue(embed.getDescription().contains("Paper, Purpur and Folia"));
        assertTrue(embed.getDescription().contains("Velocity 3.4.0"));
        assertTrue(embed.getFields().isEmpty());
    }

    @Test
    void backendListIsTruncatedToKeepTheEmbedValid() {
        List<ServerStatus.Backend> backends = new ArrayList<>();
        for (int i = 1; i <= 25; i++) {
            backends.add(new ServerStatus.Backend("backend-" + i, i));
        }
        ServerStatus status = ServerStatus.builder()
            .name("Proxy")
            .proxy(true)
            .players(25, 100)
            .backends(backends)
            .build();

        MessageEmbed embed = StatusEmbeds.status(status);
        String value = field(embed, "Players per backend");

        assertNotNull(value);
        assertTrue(value.length() <= 1024, "field value must stay inside Discord's 1024 character limit");
        assertEquals(21, value.split("\n").length);
        assertTrue(value.endsWith("…and 5 more"));
    }

    @Test
    void serverStatusClampsInvalidValues() {
        ServerStatus status = ServerStatus.builder()
            .name("  ")
            .tps(99.0, Double.NaN, -4.0, -2.0)
            .cpu(250.0)
            .memory(-5L, -1L)
            .uptime(-10L)
            .capturedAt(0L)
            .build();

        assertEquals("Server", status.name());
        assertEquals(20.0, status.tps1());
        assertEquals(0.0, status.tps5());
        assertEquals(0.0, status.tps15());
        assertEquals(0.0, status.mspt());
        assertEquals(100.0, status.cpu());
        assertEquals(0L, status.ramUsed());
        assertEquals(0L, status.uptimeMillis());
        assertTrue(status.capturedAt() > 0L);
        assertTrue(status.backends().isEmpty());
    }
}
