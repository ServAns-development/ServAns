package xyz.matumaka.servans.proxy;

import xyz.matumaka.servans.common.ServAnsLogger;
import xyz.matumaka.servans.common.json.Json;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * Sends proxy heartbeats to the central ServAns dashboard using the network key.
 * Heartbeats are best effort: a slow or unreachable dashboard never blocks the
 * proxy's own event loop, and at most one request is in flight at a time.
 */
public final class ProxyCloudClient implements AutoCloseable {
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private final ProxySettings settings;
    private final ServAnsLogger logger;
    private final String userAgent;
    private final HttpClient client;
    private final ExecutorService executor;
    private final AtomicBoolean inFlight = new AtomicBoolean();
    private volatile long lastFailureLog;
    private volatile String lastFailure;
    private volatile boolean everAccepted;

    public ProxyCloudClient(ProxySettings settings, String pluginVersion, ServAnsLogger logger) {
        this.settings = settings;
        this.logger = logger;
        this.userAgent = "ServAns-Proxy/" + (pluginVersion == null || pluginVersion.isBlank() ? "dev" : pluginVersion);
        this.client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(Math.min(settings.timeoutSeconds(), 15)))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "ServAns-Network");
            thread.setDaemon(true);
            return thread;
        });
    }

    public ProxySettings settings() {
        return settings;
    }

    public void send(ProxySnapshot snapshot) {
        if (!settings.configured()) {
            return;
        }
        if (!inFlight.compareAndSet(false, true)) {
            logger.debug("A network heartbeat is still in flight; skipping this interval");
            return;
        }
        try {
            executor.execute(() -> {
                try {
                    deliver(snapshot);
                } finally {
                    inFlight.set(false);
                }
            });
        } catch (RuntimeException error) {
            inFlight.set(false);
            logger.debug("Could not queue network heartbeat: " + error.getMessage());
        }
    }

    private void deliver(ProxySnapshot snapshot) {
        String body;
        try {
            body = Json.write(snapshot.toPayload());
        } catch (RuntimeException error) {
            logger.warn("Could not encode network heartbeat: " + error.getMessage());
            return;
        }

        URI uri;
        HttpRequest request;
        try {
            uri = URI.create(settings.heartbeatUrl());
            request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(settings.timeoutSeconds()))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + settings.key())
                .header("User-Agent", userAgent)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        } catch (IllegalArgumentException error) {
            warn("Invalid cloud.url '" + settings.url() + "': " + error.getMessage());
            return;
        }

        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                int status = response.statusCode();
                if (status >= 200 && status < 300) {
                    if (!everAccepted) {
                        everAccepted = true;
                        logger.info("Connected to the ServAns network dashboard at " + host(uri));
                    }
                    if (lastFailure != null) {
                        logger.info("Network dashboard connection restored");
                        lastFailure = null;
                    }
                    logger.debug("Sent network heartbeat: " + snapshot.players() + " players across "
                        + snapshot.servers().size() + " servers");
                    return;
                }
                String message = response.body() == null || response.body().isBlank()
                    ? "HTTP " + status
                    : "HTTP " + status + ": " + truncate(response.body());
                if (status == 401 || status == 403) {
                    warn("Dashboard rejected the network key or paused this network. Rotate the key in the dashboard and update cloud.key. (" + message + ")");
                    return;
                }
                if (status >= 500 && attempt == 1) {
                    sleep(750L);
                    continue;
                }
                warn("Network heartbeat failed (" + message + ")");
                return;
            } catch (IOException error) {
                if (attempt == 1) {
                    sleep(750L);
                    continue;
                }
                warn("Could not reach the dashboard at " + settings.url() + ": " + error.getMessage());
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void warn(String message) {
        long now = System.currentTimeMillis();
        if (message.equals(lastFailure) && now - lastFailureLog < 60_000L) {
            return;
        }
        lastFailure = message;
        lastFailureLog = now;
        logger.warn(message);
    }

    private static String host(URI uri) {
        return uri.getHost() == null ? uri.toString() : uri.getHost();
    }

    private static String truncate(String value) {
        String clean = WHITESPACE.matcher(value).replaceAll(" ").trim();
        return clean.length() <= 240 ? clean : clean.substring(0, 237) + "...";
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
    }
}
