package xyz.matumaka.servans.discord;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import xyz.matumaka.servans.common.ServAnsLogger;
import xyz.matumaka.servans.common.config.DiscordSettings;

/**
 * Owns the JDA connection of the optional Discord status bot.
 *
 * <p>The bot is a normal Discord gateway client: like the rest of ServAns it only makes
 * outbound connections, so no port has to be opened on the server. {@link #apply} compares
 * the new settings with the running connection and only reconnects when something changed,
 * which lets {@code /servans reload} toggle or reconfigure the bot without a restart.</p>
 */
public final class DiscordStatusBot {
    /** Minimum wait before an unchanged configuration that just failed to start is tried again. */
    private static final long START_RETRY_DELAY_MILLIS = 30_000L;

    private final ServAnsLogger logger;
    private final StatusProvider provider;
    private final Object lock = new Object();
    private DiscordSettings settings = DiscordSettings.defaults();
    private JDA jda;
    private long lastStartFailureAt;

    public DiscordStatusBot(ServAnsLogger logger, StatusProvider provider) {
        this.logger = logger;
        this.provider = provider;
    }

    /** Applies new settings, connecting, disconnecting or reconnecting as needed. */
    public void apply(DiscordSettings next) {
        DiscordSettings target = next == null ? DiscordSettings.defaults() : next;
        JDA previous;
        synchronized (lock) {
            // Equal settings are a no-op while the connection is alive, but an enabled bot
            // whose start failed or whose gateway shut down gets another try later (at most
            // once per START_RETRY_DELAY_MILLIS, so a reload does not retry twice in a row).
            if (target.equals(settings)) {
                if (jda != null || !target.configured()
                    || System.currentTimeMillis() - lastStartFailureAt < START_RETRY_DELAY_MILLIS) {
                    return;
                }
            }
            settings = target;
            previous = jda;
            jda = null;
        }
        // Shut the old connection down outside the lock: JDA fires its shutdown event on
        // another thread, and gatewayClosed() needs the lock to ignore that event.
        shutdown(previous);
        if (!target.enabled()) {
            logger.info("Discord status bot disabled");
            return;
        }
        if (!target.hasToken()) {
            logger.warn("discord.enabled is true but discord.token is empty; the Discord status bot will not start");
            return;
        }
        synchronized (lock) {
            // Another apply() or stop() may have run while the old connection was closing.
            if (!target.equals(settings) || jda != null) {
                return;
            }
            startLocked(target);
        }
    }

    /** Disconnects the bot, if it is running. */
    public void stop() {
        JDA previous;
        synchronized (lock) {
            settings = DiscordSettings.defaults();
            previous = jda;
            jda = null;
        }
        shutdown(previous);
    }

    /** True while a JDA connection is owned by this bot, including while it is still logging in. */
    public boolean running() {
        synchronized (lock) {
            return jda != null;
        }
    }

    private void startLocked(DiscordSettings target) {
        try {
            DiscordCommandListener listener = new DiscordCommandListener(provider, target, logger, this::gatewayClosed);
            // createLight keeps the default (non-privileged) intents but disables the audio module,
            // member cache and guild member chunking, which a status bot does not need.
            JDA created = JDABuilder.createLight(target.token())
                .setEnableShutdownHook(false)
                .addEventListeners(listener)
                .build();
            jda = created;
            logger.info("Discord status bot connecting (" + (target.guildScoped()
                ? "commands for guild " + target.guildId()
                : "global commands") + ")");
        } catch (Throwable error) {
            jda = null;
            lastStartFailureAt = System.currentTimeMillis();
            String message = error.getMessage();
            logger.warn("Could not start the Discord status bot: "
                + (message == null || message.isBlank() ? error.getClass().getSimpleName() : message));
        }
    }

    /**
     * Called from JDA's shutdown event. Events from a connection that was already replaced or
     * stopped on purpose are ignored, because apply() and stop() clear the field first.
     */
    private void gatewayClosed(JDA closed) {
        synchronized (lock) {
            if (jda != closed) {
                return;
            }
            jda = null;
            if (settings.configured()) {
                logger.warn("Discord status bot disconnected; it will retry on the next settings refresh "
                    + "or /servans reload");
            }
        }
    }

    private void shutdown(JDA current) {
        if (current == null) {
            return;
        }
        try {
            current.shutdownNow();
        } catch (Throwable ignored) {
            // The connection is already gone; nothing else to clean up.
        }
    }
}
