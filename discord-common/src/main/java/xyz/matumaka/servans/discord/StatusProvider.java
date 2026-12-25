package xyz.matumaka.servans.discord;

/**
 * Supplies the values shown by the Discord status bot.
 *
 * <p>Called from JDA's gateway thread whenever a slash command is used, so implementations
 * must be thread-safe and should return quickly.</p>
 */
@FunctionalInterface
public interface StatusProvider {
    ServerStatus snapshot();
}
