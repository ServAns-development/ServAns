package xyz.matumaka.servans.proxy;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** Loads the small proxy config (dashboard connection + heartbeat interval). */
public final class ProxyConfig {
    private ProxyConfig() {
    }

    /**
     * Copies the bundled config to {@code configFile} if it does not exist yet and
     * parses the YAML. Missing keys fall back to safe defaults.
     */
    public static ProxySettings load(Path configFile, InputStream defaults) throws IOException {
        if (!Files.exists(configFile)) {
            Path parent = configFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            if (defaults != null) {
                try (InputStream input = defaults) {
                    Files.copy(input, configFile);
                }
            }
        }
        if (!Files.exists(configFile)) {
            return ProxySettings.defaults();
        }
        Object parsed;
        try (Reader reader = Files.newBufferedReader(configFile, StandardCharsets.UTF_8)) {
            LoaderOptions options = new LoaderOptions();
            options.setAllowDuplicateKeys(false);
            parsed = new Yaml(new SafeConstructor(options)).load(reader);
        } catch (RuntimeException error) {
            throw new IOException("Invalid config.yml: " + error.getMessage(), error);
        }
        Map<String, Object> root = map(parsed);
        Map<String, Object> cloud = map(root.get("cloud"));
        Map<String, Object> proxy = map(root.get("proxy"));
        return new ProxySettings(
            bool(cloud.get("enabled"), true),
            text(cloud.get("url"), ProxySettings.DEFAULT_URL),
            text(cloud.get("key"), ""),
            integer(cloud.get("timeout-seconds"), 10),
            text(proxy.get("name"), "Proxy"),
            integer(proxy.get("interval-seconds"), 10)
        );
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
