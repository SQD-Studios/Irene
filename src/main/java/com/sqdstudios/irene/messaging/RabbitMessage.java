package com.sqdstudios.irene.messaging;

import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.DeliverCallback;
import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.commands.CommandManager;
import com.sqdstudios.irene.util.ChatLoggerUtil;
import com.sqdstudios.sqdlib.paper.util.LoggerUtil;
import com.sqdstudios.sqdlib.util.log.LogType;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.FileConfiguration;
import org.jspecify.annotations.NonNull;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;

public class RabbitMessage extends AbstractMessageMessaging {

    private Connection connection;
    private Channel channel;

    public RabbitMessage(IrenePlugin plugin, ChatLoggerUtil logger, CommandManager commandManager) {
        super(plugin, logger, commandManager);
        connect();
    }

    @Override
    public void connect() {
        try {
            ConnectionFactory factory = getConnectionFactory();

            connection = factory.newConnection();
            channel = connection.createChannel();
            channel.exchangeDeclare(MESSAGE_CHANNEL_NAME, "fanout");

            LoggerUtil.log(LogType.INFO, "Connected to RabbitMQ");

            onMessage();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private @NonNull ConnectionFactory getConnectionFactory() {
        FileConfiguration config = plugin.getConfig();
        String host = config.getString("messaging.host", "localhost");
        int port = config.getInt("messaging.port", 5672);
        String password = config.getString("messaging.password");
        String user = config.getString("messaging.rabbitmq-user");

        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(host);
        factory.setUsername(user);
        factory.setPassword(password);
        factory.setPort(port);
        return factory;
    }

    @Override
    public @NonNull Future<?> sendMessage(@NonNull Component message, @NonNull UUID senderUuid) {
        return publish(MessageMessaging.chatPayload(message, senderUuid, null));
    }

    @Override
    protected @NonNull Future<?> publish(@NonNull String payload) {
        return CompletableFuture.runAsync(() -> {
            try {
                if (channel == null) {
                    return;
                }
                byte[] messageBytes = payload.getBytes(StandardCharsets.UTF_8);
                channel.basicPublish(MESSAGE_CHANNEL_NAME, "", null, messageBytes);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    @Override
    public void onMessage() {
        try {
            String queueName = channel.queueDeclare().getQueue();
            channel.queueBind(queueName, MESSAGE_CHANNEL_NAME, "");

            DeliverCallback deliverCallback = (_, delivery) -> {
                String stringMessage = new String(delivery.getBody(), StandardCharsets.UTF_8);
                handleIncoming(stringMessage);
            };
            channel.basicConsume(queueName, true, deliverCallback, _ -> {
            });
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public void closeConnection() {
        try {
            if (connection != null) {
                connection.close();
            }
            LoggerUtil.log(LogType.INFO, "Closed connection to RabbitMQ");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
