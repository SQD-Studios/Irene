package com.sqdstudios.irene;

import com.sqdstudios.irene.api.IreneApi;
import com.sqdstudios.irene.api.channel.ChannelService;
import com.sqdstudios.irene.channels.ChannelManager;
import com.sqdstudios.irene.channels.CommandChannelManager;
import com.sqdstudios.irene.commands.*;
import com.sqdstudios.irene.commands.message.MessageCommandBrigadier;
import com.sqdstudios.irene.commands.message.RespondCommandBrigadier;
import com.sqdstudios.irene.commands.suggestions.LuckpermsGroupsImpl;
import com.sqdstudios.irene.integration.discord.DiscordSRVIntegration;
import com.sqdstudios.irene.integration.discord.EssentialsDiscordIntegration;
import com.sqdstudios.irene.listeners.*;
import com.sqdstudios.irene.messaging.MessageMessaging;
import com.sqdstudios.irene.messaging.NatsMessage;
import com.sqdstudios.irene.messaging.RabbitMessage;
import com.sqdstudios.irene.messaging.RedisMessage;
import com.sqdstudios.irene.messaging.VelocityMessage;
import com.sqdstudios.irene.model.ChatSettings;
import com.sqdstudios.irene.model.RepeatedBroadcast;
import com.sqdstudios.irene.renderer.ChatFormatRegistry;
import com.sqdstudios.irene.util.ChatLoggerUtil;
import com.sqdstudios.irene.util.ChatUtil;
import com.sqdstudios.irene.util.LuckPermsUtil;
import com.sqdstudios.irene.util.ModerationUtil;
import com.sqdstudios.sqdlib.exceptions.command.CommandRegisterException;
import com.sqdstudios.sqdlib.paper.SqdPlugin;
import com.sqdstudios.sqdlib.paper.util.*;
import com.sqdstudios.sqdlib.util.log.LogType;
import dev.faststats.ErrorTracker;
import dev.faststats.FastStatsContext;
import dev.faststats.Metrics;
import dev.faststats.bukkit.FastStatsBukkit;
import github.scarsz.discordsrv.DiscordSRV;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class IrenePlugin extends SqdPlugin implements IreneApi {
    private ModerationUtil moderationUtil;
    private @Nullable MessageMessaging messageMessaging = null;
    private LuckPermsUtil luckPermsUtil;
    private ChatUtil chatUtil;
    private ChatLoggerUtil logger;
    private ChannelManager channelManager;
    private CommandChannelManager commandChannelManager;
    private CommandManager commandManager;
    private volatile ChatSettings chatSettings;
    private volatile ChatFormatRegistry chatFormats;
    private YamlConfiguration broadcastConfig;
    private int broadcastEveryTicks;
    private volatile List<RepeatedBroadcast> broadcasts = List.of();

    public static final ErrorTracker ERROR_TRACKER = ErrorTracker.contextAware();

    private final FastStatsContext fastStats = FastStatsBukkit.builder(this)
            .token("7150a98192fc4b7f9d6803ad86766574")
            .errorTrackerService(ERROR_TRACKER)
            .metrics(Metrics.Factory::create)
            .build();


    @Override
    public void onLoad() {
        this.channelManager = new ChannelManager(this);

        Bukkit.getServicesManager().register(IreneApi.class, this, this, ServicePriority.Normal);
        Bukkit.getServicesManager().register(ChannelService.class, channelManager, this, ServicePriority.Normal);
    }

    @Override
    public void onEnable() {
        fastStats.ready();

        // noinspection all
        new DebugLogger(this);
        new LoggerUtil("<red>Irene</red>| ");

        new UpdateUtil(this, "DuQIck1Y", "https://modrinth.com/plugin/irene#download", "<red>Irene</red>| The plugin has a new released version!<br>We recommend updating immediately <u><click:open_url:%url%>here</u>")
                .versionCheck();

        registerConfigReloadable(channelManager);

        this.broadcastConfig = ConfigUtil.loadDataFile(this, "broadcast.yml");
        this.broadcastEveryTicks = broadcastConfig.getInt("repeated.every-s", 60) * 20;

        this.logger = new ChatLoggerUtil(this);
        registerConfigReloadable(logger);

        this.luckPermsUtil = new LuckPermsUtil(this);
        this.moderationUtil = new ModerationUtil(this);
        registerConfigReloadable(moderationUtil);
        this.chatUtil = new ChatUtil(this);
        registerConfigReloadable(chatUtil);

        this.commandManager = new CommandManager(this, moderationUtil);
        this.commandChannelManager = new CommandChannelManager(channelManager);

        DebugLogger.log(LogType.INFO, "Debug mode is enabled.");
        new DebugListener(this);


        if (!getDataFolder().exists()) {
            getDataFolder().mkdirs();
        }
        ConfigUtil.loadOrAdapt(this, "config.yml", List.of("chat-formats."));

        this.chatSettings = ChatSettings.load(getConfig());
        this.chatFormats = new ChatFormatRegistry(this);
        registerConfigReloadable(chatFormats);
        this.chatUtil.reload();
        loadBroadcasts();

        scheduleBroadcast();

        setupPluginMessaging();

        registerCommands();

        new ChatMessageListener(this, moderationUtil, messageMessaging, luckPermsUtil, chatUtil, commandManager, logger, channelManager);
        new JoinLeaveListener(this, luckPermsUtil, commandManager, moderationUtil, messageMessaging, channelManager);

        if (getConfig().getBoolean("disable-chat-reporting")) {
            if (Bukkit.getPluginManager().isPluginEnabled("packetevents")) {
                new ChatReportListener(this, logger, luckPermsUtil, chatUtil, commandManager, messageMessaging, moderationUtil, channelManager);
            } else {
                LoggerUtil.log(LogType.WARNING, "PacketEvents is not installed! We cannot disable chat reporting until this issue is resolved");
            }
        } else if (getConfig().getBoolean("geyser.secure-profile-bypass")) {
            if (Bukkit.getPluginManager().isPluginEnabled("floodgate") && Bukkit.getPluginManager().isPluginEnabled("packetevents")) {
                new GeyserChatListener(this, logger, luckPermsUtil, chatUtil, commandManager, messageMessaging, moderationUtil, channelManager);
            } else {
                LoggerUtil.log(LogType.WARNING, "Floodgate and/or PacketEvents are not installed in the server! This won't allow bedrock players to chat without disabling enforced chat profiles");
            }
        }

        setupDiscord();

        PingToggleCommand.init(this);
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            commandManager.loadIgnored(onlinePlayer);
            PingToggleCommand.load(onlinePlayer);
            if (messageMessaging != null) {
                messageMessaging.updateAddPlayer(onlinePlayer.getUniqueId().toString());
            }
        }

        LoggerUtil.log(LogType.INFO, "Irene is waiting for chat events...");
    }

    @Override
    public void onDisable() {
        LoggerUtil.log(LogType.INFO, "Irene plugin is stopping...");
        AsyncChatEvent.getHandlerList().unregister(this);

        LoggerUtil.log(LogType.INFO, "Unregistered listeners...");

        if (messageMessaging != null) {
            messageMessaging.closeConnection();
        }

        if (logger != null) {
            logger.close();
        }

        fastStats.shutdown();
        LoggerUtil.log(LogType.INFO, "Irene has been disabled successfully.");
    }

    @Override
    public void reloadConfig() {
        super.reloadConfig();
        this.chatSettings = ChatSettings.load(getConfig());
        this.broadcastConfig = ConfigUtil.loadDataFile(this, "broadcast.yml");
        this.broadcastEveryTicks = broadcastConfig.getInt("repeated.every-s", 60) * 20;
        loadBroadcasts();
    }

    @SuppressWarnings("all")
    public void registerCommands() {
        this.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS.newHandler(event -> {
            try {
                Commands registrar = event.registrar();

                IreneCommandBrigadier.register(registrar, this, moderationUtil, messageMessaging, luckPermsUtil, commandManager, chatUtil, logger, channelManager);
                BroadcastCommandBrigadier.register(registrar, broadcastConfig);

                if (getConfig().getBoolean("private-message.enabled", true)) {
                    registrar.register(
                            MessageCommandBrigadier.create(
                                    getConfig().getString("private-message.name", "msg"),
                                    this,
                                    commandManager
                            ),
                            "",
                            getConfig().getStringList("private-message.aliases")
                    );
                    LoggerUtil.log(LogType.INFO, "Registered message command");

                    // Respond Command
                    if (getConfig().getBoolean("private-message.respond.enabled", true)) {
                        registrar.register(
                                RespondCommandBrigadier.create(
                                        getConfig().getString("private-message.respond.name", "r"),
                                        this,
                                        commandManager
                                ),
                                "",
                                getConfig().getStringList("private-message.respond.aliases")
                        );
                        LoggerUtil.log(LogType.INFO, "Registered respond command");
                    }
                }


                if (getConfig().getBoolean("pings.toggle-ping.enabled")) {
                    registrar.register(
                            PingToggleCommandBrigadier.create(getConfig().getString("pings.toggle-ping.command", "pingtoggle"), this),
                            "",
                            getConfig().getStringList("pings.toggle-ping.aliases")
                    );
                }

                if (getConfig().getBoolean("ignore.enabled")) {
                    new LuckpermsGroupsImpl(luckPermsUtil);
                    registrar.register(
                            IgnoreCommandBrigadier.create(commandManager, this)
                    );
                }

                if (channelManager.isEnabled) {
                    String rootCommand = channelManager.config.getString("root-command");
                    if (rootCommand != null) {
                        registrar.register(
                                ChannelCommandBrigadier.create(rootCommand, channelManager, commandChannelManager)
                        );
                    }

                    commandChannelManager.commandsToBeRegistered.forEach(node -> {
                        registrar.register(node);
                    });
                }
            } catch (Exception e) {
                throw new CommandRegisterException("Failed to register the commands!", e);
            }
        }));
    }

    public void setupPluginMessaging() {
        if (getConfig().getBoolean("messaging.enabled", false)) {
            switch (getConfig().getString("messaging.database", "REDIS").toUpperCase()) {
                case "REDIS":
                    messageMessaging = new RedisMessage(this, logger, commandManager);
                    break;
                case "NATS":
                    messageMessaging = new NatsMessage(this, logger, commandManager);
                    break;
                case "RABBITMQ":
                    messageMessaging = new RabbitMessage(this, logger, commandManager);
                    break;
                case "VELOCITY":
                    messageMessaging = new VelocityMessage(this, logger, commandManager);
                    break;
            }
        }
        commandManager.setMessageMessaging(messageMessaging);
    }

    public @Nullable MessageMessaging messageMessaging() {
        return messageMessaging;
    }

    public void setupDiscord() {
        if (getConfig().getBoolean("discord-integration.enabled", false)) {
            if (getServer().getPluginManager().isPluginEnabled("DiscordSRV")) {
                DiscordSRV.api.subscribe(new DiscordSRVIntegration(this));
                LoggerUtil.log(LogType.INFO, "DiscordSRV integration enabled.");
            }
            if (getServer().getPluginManager().isPluginEnabled("EssentialsDiscord")) {
                Bukkit.getPluginManager().registerEvents(new EssentialsDiscordIntegration(this), this);
            }
        }
    }

    private void scheduleBroadcast() {
        Bukkit.getGlobalRegionScheduler().runDelayed(this, _ -> {
            scheduleBroadcast();

            RepeatedBroadcast message = getRandomBroadcast();
            if (message == null || message.message() == null) return;

            Bukkit.getServer().sendMessage(ColorUtil.parse(message.message()));
        }, broadcastEveryTicks);
    }

    private void loadBroadcasts() {
        ConfigurationSection section = broadcastConfig.getConfigurationSection("repeated.messages");
        if (section == null) {
            this.broadcasts = List.of();
            return;
        }

        List<RepeatedBroadcast> loaded = new ArrayList<>();
        for (String key : section.getKeys(false)) {
            String message = section.getString(key + ".message");
            if (message != null) {
                loaded.add(new RepeatedBroadcast(section.getInt(key + ".chance"), message));
            }
        }
        this.broadcasts = List.copyOf(loaded);
    }

    private @Nullable RepeatedBroadcast getRandomBroadcast() {
        List<RepeatedBroadcast> broadcastList = broadcasts;
        if (broadcastList.isEmpty()) return null;

        for (int attempts = 0; attempts < 10; attempts++) {
            RepeatedBroadcast reward = broadcastList.get(ThreadLocalRandom.current().nextInt(broadcastList.size()));
            double chance = ThreadLocalRandom.current().nextDouble(0, 100);
            if (reward.chance() >= 100 || reward.chance() >= chance) {
                return reward;
            }
        }

        return null;
    }

    public ChatSettings chatSettings() {
        return chatSettings;
    }

    public ChatFormatRegistry chatFormats() {
        return chatFormats;
    }

    @Override
    public ChannelService channelService() {
        return channelManager;
    }
}
