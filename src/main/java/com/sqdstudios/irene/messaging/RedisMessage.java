package com.sqdstudios.irene.messaging;

import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.commands.CommandManager;
import com.sqdstudios.irene.util.ChatLoggerUtil;
import com.sqdstudios.sqdlib.paper.util.LoggerUtil;
import com.sqdstudios.sqdlib.util.log.LogType;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisFuture;
import io.lettuce.core.pubsub.RedisPubSubAdapter;
import io.lettuce.core.pubsub.StatefulRedisPubSubConnection;
import io.lettuce.core.pubsub.api.async.RedisPubSubAsyncCommands;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.FileConfiguration;
import org.jspecify.annotations.NonNull;

import java.util.UUID;

public class RedisMessage extends AbstractMessageMessaging {

    RedisPubSubAsyncCommands<String, String> async;
    private RedisClient redisClient;
    private StatefulRedisPubSubConnection<String, String> connection;

    public RedisMessage(IrenePlugin plugin, ChatLoggerUtil logger, CommandManager commandManager) {
        super(plugin, logger, commandManager);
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
                    async.subscribe(MESSAGE_CHANNEL_NAME);
            subscribeAsync.thenAccept(_ -> {
                LoggerUtil.log(LogType.INFO, "Successfully subscribed to the Redis Channels");
            });
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public @NonNull RedisFuture<Long> sendMessage(@NonNull Component message, @NonNull UUID senderUuid) {
        return publish(MessageMessaging.chatPayload(message, senderUuid, null));
    }

    @Override
    protected @NonNull RedisFuture<Long> publish(@NonNull String payload) {
        return async.publish(MESSAGE_CHANNEL_NAME, payload);
    }

    @Override
    public void onMessage() {
        connection.addListener(new RedisPubSubAdapter<>() {
            @Override
            public void message(String channel, String stringMessage) {
                if (channel.equals(MESSAGE_CHANNEL_NAME)) {
                    handleIncoming(stringMessage);
                }
            }
        });
    }

    @Override
    public void closeConnection() {
        if (async != null) {
            async.unsubscribe(MESSAGE_CHANNEL_NAME);
        }
        if (connection != null) {
            connection.close();
        }
        if (redisClient != null) {
            redisClient.close();
        }
        LoggerUtil.log(LogType.INFO, "Closed connection to Redis");
    }
}
