package xyz.matumaka.servans.proxy;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import xyz.matumaka.servans.common.config.DiscordConfig;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** Loads the small proxy config (dashboard connection, heartbeat interval, Discord status bot). */
public final class ProxyConfig {
    private ProxyConfig() {
    }

    /**
     * Copies the bundled config to {@code configFile} if it does not exist yet and
     * parses the YAML. Missing keys fall back to safe defaults.
     *
     * <p>Existing files from older versions are upgraded in place: when they have no
     * {@code discord} section, the bundled one is appended so the new feature can be
     * configured without rewriting the rest of the file.</p>
     */
    public static ProxySettings load(Path configFile, InputStream defaults) throws IOException {
        byte[] bundled = readBundled(defaults);
        if (!Files.exists(configFile)) {
            Path parent = configFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            if (bundled != null) {
                Files.write(configFile, bundled);
            }
        }
        if (!Files.exists(configFile)) {
            return ProxySettings.defaults();
        }
        Map<String, Object> root = read(configFile);
        if (bundled != null && !root.containsKey("discord")) {
            String block = section(new String(bundled, StandardCharsets.UTF_8), "discord");
            if (!block.isBlank()) {
                appendSection(configFile, block);
                root = read(configFile);
            }
        }
        Map<String, Object> cloud = map(root.get("cloud"));
        Map<String, Object> proxy = map(root.get("proxy"));
        return new ProxySettings(
            bool(cloud.get("enabled"), true),
            text(cloud.get("url"), ProxySettings.DEFAULT_URL),
            text(cloud.get("key"), ""),
            integer(cloud.get("timeout-seconds"), 10),
            text(proxy.get("name"), "Proxy"),
            integer(proxy.get("interval-seconds"), 10),
            DiscordConfig.fromMap(map(root.get("discord")))
        );
    }

    private static byte[] readBundled(InputStream defaults) throws IOException {
        if (defaults == null) {
            return null;
        }
        try (InputStream input = defaults) {
            return input.readAllBytes();
        }
    }

    private static Map<String, Object> read(Path configFile) throws IOException {
        Object parsed;
        try (Reader reader = Files.newBufferedReader(configFile, StandardCharsets.UTF_8)) {
            LoaderOptions options = new LoaderOptions();
            options.setAllowDuplicateKeys(false);
            parsed = new Yaml(new SafeConstructor(options)).load(reader);
        } catch (RuntimeException error) {
            throw new IOException("Invalid config.yml: " + error.getMessage(), error);
        }
        return map(parsed);
    }

    /** Returns the top-level {@code key:} block of a YAML document, including its indented lines. */
    private static String section(String yaml, String key) {
        StringBuilder block = new StringBuilder();
        boolean inside = false;
        for (String line : yaml.split("\\R", -1)) {
            boolean topLevel = !line.isEmpty() && !Character.isWhitespace(line.charAt(0)) && !line.startsWith("#");
            if (topLevel) {
                inside = line.startsWith(key + ":");
                if (inside) {
                    block.append(line).append('\n');
                }
                continue;
            }
            if (inside) {
                block.append(line).append('\n');
            }
        }
        return block.toString().stripTrailing();
    }

    private static void appendSection(Path configFile, String block) throws IOException {
        String existing = Files.readString(configFile, StandardCharsets.UTF_8);
        String newline = existing.contains("\r\n") ? "\r\n" : "\n";
        StringBuilder out = new StringBuilder(existing);
        if (out.length() > 0 && out.charAt(out.length() - 1) != '\n') {
            out.append(newline);
        }
        if (out.length() > 0) {
            out.append(newline);
        }
        out.append(block.replace("\r\n", "\n").replace("\n", newline)).append(newline);
        Files.writeString(configFile, out.toString(), StandardCharsets.UTF_8);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    private static String text(Object value, String fallback) {
        return value instanceof CharSequence text ? text.toString() : fallback;
    }

    private static boolean bool(Object value, boolean fallback) {
        return value instanceof Boolean flag ? flag : fallback;
    }

    private static int integer(Object value, int fallback) {
        return value instanceof Number number ? number.intValue() : fallback;
    }
}
