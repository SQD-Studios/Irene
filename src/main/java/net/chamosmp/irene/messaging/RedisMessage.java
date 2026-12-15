package net.chamosmp.irene.messaging;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisFuture;
import io.lettuce.core.pubsub.RedisPubSubAdapter;
import io.lettuce.core.pubsub.StatefulRedisPubSubConnection;
import io.lettuce.core.pubsub.api.async.RedisPubSubAsyncCommands;
import net.chamosmp.irene.IrenePlugin;
import net.chamosmp.irene.commands.CommandManager;
import net.chamosmp.irene.util.ChatLoggerUtil;
import net.chamosmp.sqdlib.paper.util.ColorUtil;
import net.chamosmp.sqdlib.paper.util.LoggerUtil;
import net.chamosmp.sqdlib.util.LogType;
import net.kyori.adventure.text.Component;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.FileConfiguration;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;

public class RedisMessage implements MessageMessaging {

    private static final String CHANNEL_NAME = "irene-redis-message:";

    private final IrenePlugin plugin;
    private final ChatLoggerUtil logger;
    private final CommandManager commandManager;

    private RedisClient redisClient;
    private StatefulRedisPubSubConnection<String, String> connection;
    RedisPubSubAsyncCommands<String, String> async;

    public RedisMessage(IrenePlugin plugin, ChatLoggerUtil logger, CommandManager commandManager) {
        this.plugin = plugin;
        this.logger = logger;
        this.commandManager = commandManager;

        connect();
    }

    @Override
    public void connect() {
        try {
            FileConfiguration config = plugin.getConfig();
            String host = config.getString("messaging.host");
            int port = config.getInt("messaging.port");
            String password = config.getString("messaging.password");

            if (password != null) {
                this.redisClient = RedisClient.create("redis://" + password + "@" + host + ":" + port + "/0");
            } else {
                this.redisClient = RedisClient.create("redis://" + host + ":" + port + "/0");
            }
            this.connection = redisClient.connectPubSub();

            LoggerUtil.log(LogType.INFO, "Connected to Redis");

            onMessage();

            this.async = connection.async();

            RedisFuture<Void> subscribeAsync =
                    async.subscribe(CHANNEL_NAME);
            subscribeAsync.thenAccept(_ -> {
                LoggerUtil.log(LogType.INFO, "Successfully subscribed to the Redis Channels");
            });
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public @NonNull RedisFuture<Long> sendMessage(@NonNull Component message, @NonNull UUID senderUuid) {
        return async.publish(CHANNEL_NAME, ColorUtil.deParse(message) + MessageMessaging.temporaryServerUuid + senderUuid);
    }

    @Override
    public @NonNull Future<?> sendPrivateMessage(@NotNull Component message, @NonNull String sender, @NonNull String recipient) {
        return CompletableFuture.runAsync(() -> {
        });
    }

    @Override
    public @NonNull Future<?> updateAddPlayer(@NonNull String uuid) {
        return CompletableFuture.runAsync(() -> {
        });
    }

    @Override
    public @NonNull Future<?> updateRemovePlayer(@NonNull String uuid) {
        return CompletableFuture.runAsync(() -> {
        });
    }

    @Override
    public @NonNull List<OfflinePlayer> getPlayersOnNetwork() {
        return List.of();
    }

    @Override
    public void onMessage() {
        connection.addListener(new RedisPubSubAdapter<>() {
            @Override
            public void message(String channel, String stringMessage) {
                if (channel.equals(CHANNEL_NAME) && MessageMessaging.isNotSameUuidAsMessage(stringMessage)) {
                    sendMessageToServer(logger, stringMessage, commandManager);
                }
            }
        });
    }

    @Override
    public void closeConnection() {
        async.unsubscribe(CHANNEL_NAME);
        connection.close();
        redisClient.close();
        LoggerUtil.log(LogType.INFO, "Closed connection to Redis");
    }
}
