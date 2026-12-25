package xyz.matumaka.servans.paper;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import xyz.matumaka.servans.common.ServAnsLogger;
import xyz.matumaka.servans.common.config.Settings;
import xyz.matumaka.servans.common.db.Database;
import xyz.matumaka.servans.common.db.Migrations;
import xyz.matumaka.servans.common.model.ServerDescriptor;
import xyz.matumaka.servans.common.rollup.MaintenanceService;
import xyz.matumaka.servans.common.store.DataStore;
import xyz.matumaka.servans.discord.DiscordStatusBot;
import xyz.matumaka.servans.paper.cloud.CloudUploader;
import xyz.matumaka.servans.paper.collect.ActivityCounters;
import xyz.matumaka.servans.paper.collect.MetricsCollector;
import xyz.matumaka.servans.paper.command.ServAnsCommand;
import xyz.matumaka.servans.paper.config.Messages;
import xyz.matumaka.servans.paper.config.PaperConfig;
import xyz.matumaka.servans.paper.discord.PaperStatusProvider;
import xyz.matumaka.servans.paper.placeholder.ServAnsPlaceholders;
import xyz.matumaka.servans.paper.schedule.PaperScheduler;
import xyz.matumaka.servans.paper.schedule.PlatformScheduler;
import xyz.matumaka.servans.paper.session.SessionTracker;

public final class ServAnsPlugin extends JavaPlugin {
    private ServAnsLogger logger;
    private volatile Settings settings;
    private volatile Messages messages;
    private Database database;
    private DataStore store;
    private AsyncWorker worker;
    private PlatformScheduler scheduler;
    private CloudUploader uploader;
    private MetricsCollector collector;
    private DiscordStatusBot discord;
    private SessionTracker sessions;
    private MaintenanceService maintenance;
    private PlatformScheduler.Cancellable maintenanceTask;
    private PlatformScheduler.Cancellable settingsTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        logger = new BukkitLogger(getLogger(), false);
        messages = Messages.load(this);
        StartupBanner banner = new StartupBanner(this, logger, messages);
        banner.printHeader();
        try {
            settings = PaperConfig.load(this, logger);
            banner.printSettings(settings);
            scheduler = PaperScheduler.create(this);
            database = Database.open(settings.database(), getDataFolder().toPath(), logger);
            Migrations.migrate(database, logger);
            store = new DataStore(database);
            ServerDescriptor descriptor = descriptor();
            long now = System.currentTimeMillis();
            store.ensureServer(descriptor, now);
            store.closeStaleSessions(descriptor.id(), now);
            store.clearOnline(descriptor.id());
            worker = new AsyncWorker(logger);
            ActivityCounters counters = new ActivityCounters();
            sessions = new SessionTracker(store, worker, descriptor.id(), counters);
            getServer().getPluginManager().registerEvents(sessions, this);
            uploader = new CloudUploader(settings.cloud(), getDescription().getVersion(), logger);
            collector = new MetricsCollector(this, store, scheduler, worker, descriptor, counters, uploader, settings.collection(), settings.privacy(), logger, PaperScheduler.isFolia());
            collector.start();
            discord = new DiscordStatusBot(logger, new PaperStatusProvider(this));
            discord.apply(settings.discord());
            registerCommand();
            registerPlaceholders();
            maintenance = new MaintenanceService(database, settings.retention(), logger);
            scheduleMaintenance(settings.maintenance().intervalSeconds());
            if (uploader.configured()) {
                banner.printConnecting(settings.cloud());
                Settings remote = uploader.fetchSettings(settings);
                if (remote != null) {
                    applySettings(remote);
                    banner.printKeyAccepted(settings.cloud().key());
                    banner.printDashboardOnline();
                } else {
                    banner.printDashboardOffline();
                }
                settingsTask = scheduler.repeatAsync(this::refreshRemoteSettings, 5_000L, 300_000L);
            } else {
                logger.warn(messages.plain("console.no-key", "url", settings.cloud().url()));
                getServer().getPluginManager().disablePlugin(this);
            }
            banner.printLogo();
        } catch (Throwable error) {
            logger.error("Could not enable ServAns", error);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        if (discord != null) {
            discord.stop();
            discord = null;
        }
        if (settingsTask != null) {
            settingsTask.cancel();
            settingsTask = null;
        }
        if (maintenanceTask != null) {
            maintenanceTask.cancel();
            maintenanceTask = null;
        }
        if (collector != null) {
            collector.stop();
            collector.sampleNow();
        }
        if (sessions != null) {
            sessions.closeAll();
        }
        if (uploader != null) {
            uploader.close();
            uploader = null;
        }
        if (worker != null) {
            worker.close();
            worker = null;
        }
        if (database != null) {
            database.close();
            database = null;
        }
    }

    public Settings settings() {
        return settings;
    }

    public Messages messages() {
        return messages;
    }

    public DataStore store() {
        return store;
    }

    public PlatformScheduler scheduler() {
        return scheduler;
    }

    public MetricsCollector collector() {
        return collector;
    }

    public CloudUploader uploader() {
        return uploader;
    }

    /**
     * Reloads {@code config.yml}, applies the local cloud settings immediately and
     * refreshes dashboard-managed settings in the background.
     *
     * @return {@code true} when a dashboard refresh was scheduled
     */
    public boolean reloadSettings() {
        Settings previous = settings;
        if (previous == null) {
            return false;
        }
        reloadConfig();
        messages = Messages.load(this);
        Settings local = PaperConfig.load(this, logger);
        if (!local.server().equals(previous.server())) {
            logger.warn(messages.plain("console.restart-required", "section", "server.*"));
        }
        if (!local.database().equals(previous.database())) {
            logger.warn(messages.plain("console.restart-required", "section", "database.*"));
        }
        Settings merged = new Settings(
            previous.server(),
            local.cloud(),
            previous.theme(),
            previous.database(),
            previous.retention(),
            previous.collection(),
            previous.maintenance(),
            previous.privacy(),
            previous.logging(),
            local.discord()
        );
        CloudUploader current = uploader;
        if (current != null) {
            current.applySettings(local.cloud());
        }
        applySettings(merged);
        if (current == null || !current.configured()) {
            return false;
        }
        scheduler.runAsync(() -> {
            CloudUploader active = uploader;
            if (active == null) {
                return;
            }
            Settings remote = active.fetchSettings(settings);
            if (remote != null) {
                applySettings(remote);
            }
        });
        return true;
    }

    private void registerCommand() {
        PluginCommand command = getCommand("servans");
        if (command == null) {
            logger.warn("Command 'servans' is missing from plugin.yml");
            return;
        }
        ServAnsCommand executor = new ServAnsCommand(this);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    private void registerPlaceholders() {
        if (!Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            return;
        }
        try {
            new ServAnsPlaceholders(this).register();
            logger.debug("Registered PlaceholderAPI expansion 'servans'");
        } catch (Throwable error) {
            logger.warn("Could not register PlaceholderAPI expansion: " + error.getMessage());
        }
    }

    private void refreshRemoteSettings() {
        CloudUploader current = uploader;
        if (current == null || !current.configured()) {
            return;
        }
        Settings remote = current.fetchSettings(settings);
        if (remote != null) {
            applySettings(remote);
        }
    }

    private synchronized void applySettings(Settings next) {
        if (next == null) {
            return;
        }
        Settings previous = settings;
        settings = next;
        if (logger instanceof BukkitLogger bukkit) {
            bukkit.setDebug(next.logging().debug());
        }
        if (collector != null) {
            collector.applySettings(next.collection());
            collector.applyPrivacy(next.privacy());
        }
        if (discord != null) {
            discord.apply(next.discord());
        }
        if (maintenance != null) {
            maintenance.updateRetention(next.retention());
        }
        if (previous == null || previous.maintenance().intervalSeconds() != next.maintenance().intervalSeconds()) {
            scheduleMaintenance(next.maintenance().intervalSeconds());
        }
        logger.debug("Loaded dashboard settings: sample every " + next.collection().intervalSeconds()
            + "s, maintenance every " + next.maintenance().intervalSeconds() + "s");
    }

    private void scheduleMaintenance(int intervalSeconds) {
        if (maintenanceTask != null) {
            maintenanceTask.cancel();
        }
        maintenanceTask = scheduler.repeatAsync(
            () -> {
                MaintenanceService current = maintenance;
                if (current != null) {
                    current.runOnce(System.currentTimeMillis());
                }
            },
            30_000L,
            Math.max(30, intervalSeconds) * 1000L
        );
    }

    private ServerDescriptor descriptor() {
        String software = "Paper";
        try {
            software = Bukkit.getName();
        } catch (Throwable ignored) {
        }
        String version = "1.21";
        try {
            version = Bukkit.getMinecraftVersion();
        } catch (Throwable ignored) {
            try {
                version = Bukkit.getBukkitVersion().split("-")[0];
            } catch (Throwable ignoredAgain) {
            }
        }
        return new ServerDescriptor(settings.server().id(), settings.server().name(), software, version, Bukkit.getMaxPlayers());
    }
}
