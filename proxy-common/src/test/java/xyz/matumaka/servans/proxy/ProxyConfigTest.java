package xyz.matumaka.servans.proxy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import xyz.matumaka.servans.common.config.DiscordSettings;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProxyConfigTest {
    private static final String BUNDLED = """
        # ServAns proxy plugin
        cloud:
          enabled: true
          url: 'https://servans.matumaka.com'
          key: ''
          timeout-seconds: 10
        proxy:
          name: 'My Proxy'
          interval-seconds: 10
        # Optional Discord status bot
        discord:
          enabled: false
          token: ''
          guild-id: ''
          allowed-role-ids: []
          allowed-channel-ids: []
        """;

    private static InputStream bundled() {
        return new ByteArrayInputStream(BUNDLED.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void writesBundledConfigWhenMissing(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("nested").resolve("config.yml");

        ProxySettings settings = ProxyConfig.load(file, bundled());

        assertTrue(Files.exists(file));
        assertEquals(ProxySettings.DEFAULT_URL, settings.url());
        assertEquals("My Proxy", settings.name());
        assertEquals(DiscordSettings.defaults(), settings.discord());
        assertFalse(settings.configured());
    }

    @Test
    void appendsDiscordSectionToExistingConfigOnce(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("config.yml");
        String old = "# my proxy\r\ncloud:\r\n  enabled: true\r\n  key: 'svn_abc'\r\nproxy:\r\n  name: 'Edge'\r\n  interval-seconds: 20\r\n";
        Files.writeString(file, old);

        ProxySettings settings = ProxyConfig.load(file, bundled());

        assertEquals("svn_abc", settings.key());
        assertEquals("Edge", settings.name());
        assertEquals(20, settings.intervalSeconds());
        assertEquals("https://servans.matumaka.com/api/network/ingest", settings.heartbeatUrl());
        assertEquals(DiscordSettings.defaults(), settings.discord());
        String updated = Files.readString(file);
        assertTrue(updated.startsWith(old), "existing content and line endings must be preserved");
        assertTrue(updated.contains("discord:\r\n"));
        assertTrue(updated.contains("allowed-channel-ids: []"));

        // A second start must not append the section again.
        ProxyConfig.load(file, bundled());
        assertEquals(updated, Files.readString(file));
    }

    @Test
    void readsDiscordSectionFromExistingConfig(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("config.yml");
        Files.writeString(file, """
            cloud:
              enabled: true
              key: 'svn_abc'
            proxy:
              name: 'Edge'
            discord:
              enabled: true
              token: '  bot-token  '
              guild-id: 123456789012345678
              allowed-role-ids:
                - 111
                - '222'
              allowed-channel-ids: [333]
            """);

        ProxySettings settings = ProxyConfig.load(file, bundled());

        DiscordSettings discord = settings.discord();
        assertTrue(discord.enabled());
        assertEquals("bot-token", discord.token());
        assertEquals("123456789012345678", discord.guildId());
        assertEquals(java.util.Set.of(111L, 222L), discord.allowedRoleIds());
        assertEquals(java.util.Set.of(333L), discord.allowedChannelIds());
        assertTrue(discord.configured());
        assertTrue(settings.configured());
    }

    @Test
    void invalidYamlReportsAConfigError(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("config.yml");
        Files.writeString(file, "cloud: [unclosed\n");

        try {
            ProxyConfig.load(file, bundled());
            org.junit.jupiter.api.Assertions.fail("expected an IOException for invalid YAML");
        } catch (IOException error) {
            assertTrue(error.getMessage().startsWith("Invalid config.yml"));
        }
    }
}
