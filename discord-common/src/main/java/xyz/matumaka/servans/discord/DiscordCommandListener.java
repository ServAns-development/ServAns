package xyz.matumaka.servans.discord;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.events.session.ShutdownEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import xyz.matumaka.servans.common.ServAnsLogger;
import xyz.matumaka.servans.common.config.DiscordSettings;

import java.util.List;
import java.util.function.Consumer;

/**
 * Answers the {@code /status}, {@code /stats} and {@code /tps} slash commands and registers
 * them with Discord once the gateway connection is ready.
 */
final class DiscordCommandListener extends ListenerAdapter {
    static final String COMMAND_STATUS = "status";
    static final String COMMAND_STATS = "stats";
    static final String COMMAND_TPS = "tps";

    static final String DENIED = "You are not allowed to use the ServAns status commands here.";
    static final String FAILED = "Could not read the server status right now. Try again in a moment.";

    private final StatusProvider provider;
    private final DiscordSettings settings;
    private final ServAnsLogger logger;
    private final Consumer<JDA> onGatewayShutdown;

    DiscordCommandListener(StatusProvider provider, DiscordSettings settings, ServAnsLogger logger,
                           Consumer<JDA> onGatewayShutdown) {
        this.provider = provider;
        this.settings = settings;
        this.logger = logger;
        this.onGatewayShutdown = onGatewayShutdown;
    }

    static List<CommandData> commands() {
        return List.of(
            Commands.slash(COMMAND_STATUS, "Show the live status of the server"),
            Commands.slash(COMMAND_STATS, "Show detailed server statistics"),
            Commands.slash(COMMAND_TPS, "Show TPS and average tick time")
        );
    }

    @Override
    public void onReady(ReadyEvent event) {
        JDA jda = event.getJDA();
        logger.info("Discord status bot connected as " + jda.getSelfUser().getName());
        registerCommands(jda);
    }

    @Override
    public void onShutdown(ShutdownEvent event) {
        onGatewayShutdown.accept(event.getJDA());
    }

    @Override
    public void onSlashCommandInteraction(SlashCommandInteractionEvent event) {
        String name = event.getName();
        if (!COMMAND_STATUS.equals(name) && !COMMAND_STATS.equals(name) && !COMMAND_TPS.equals(name)) {
            return;
        }
        if (!allowed(event)) {
            event.reply(DENIED).setEphemeral(true).queue();
            return;
        }
        ServerStatus status;
        try {
            status = provider.snapshot();
        } catch (Throwable error) {
            logger.warn("Could not build the Discord status for /" + name + ": " + message(error));
            event.reply(FAILED).setEphemeral(true).queue();
            return;
        }
        MessageEmbed embed = switch (name) {
            case COMMAND_STATUS -> StatusEmbeds.status(status);
            case COMMAND_STATS -> StatusEmbeds.stats(status);
            default -> StatusEmbeds.tps(status);
        };
        event.replyEmbeds(embed).setEphemeral(true).queue();
    }

    private void registerCommands(JDA jda) {
        List<CommandData> commands = commands();
        if (!settings.guildScoped()) {
            jda.updateCommands().addCommands(commands).queue(
                registered -> logger.debug("Registered " + registered.size() + " global Discord commands"),
                error -> logger.warn("Could not register global Discord commands: " + message(error))
            );
            return;
        }
        long guildId;
        try {
            guildId = Long.parseLong(settings.guildId());
        } catch (NumberFormatException error) {
            logger.warn("Invalid discord.guild-id '" + settings.guildId()
                + "': use the numeric server id or leave it empty to register commands globally");
            return;
        }
        Guild guild = jda.getGuildById(guildId);
        if (guild == null) {
            logger.warn("Discord guild " + guildId + " was not found. Invite the bot to that server or clear "
                + "discord.guild-id to register commands globally");
            return;
        }
        guild.updateCommands().addCommands(commands).queue(
            registered -> logger.debug("Registered " + registered.size() + " Discord commands in guild " + guildId),
            error -> logger.warn("Could not register Discord commands in guild " + guildId + ": " + message(error))
        );
    }

    /**
     * Role and channel allowlists. Empty lists allow everyone / every channel; when both are set
     * a member must match a role and use the command in an allowed channel.
     */
    boolean allowed(SlashCommandInteractionEvent event) {
        if (settings.restrictChannels() && !settings.allowedChannelIds().contains(event.getChannelIdLong())) {
            return false;
        }
        if (settings.restrictRoles()) {
            Member member = event.getMember();
            if (member == null) {
                return false;
            }
            boolean match = false;
            for (Role role : member.getRoles()) {
                if (settings.allowedRoleIds().contains(role.getIdLong())) {
                    match = true;
                    break;
                }
            }
            if (!match) {
                return false;
            }
        }
        return true;
    }

    private static String message(Throwable error) {
        String text = error == null ? null : error.getMessage();
        return text == null || text.isBlank() ? "unknown error" : text;
    }
}
