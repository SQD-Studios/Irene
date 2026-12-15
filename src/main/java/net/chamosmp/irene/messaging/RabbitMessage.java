package net.chamosmp.irene.messaging;

import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import com.rabbitmq.client.DeliverCallback;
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

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;

public class RabbitMessage implements MessageMessaging {

    private static final String CHANNEL_NAME = "irene-rabbitmq-message:";

    private final IrenePlugin plugin;
    private final ChatLoggerUtil logger;
    private final CommandManager commandManager;

    private Connection connection;
    private Channel channel;

    public RabbitMessage(IrenePlugin plugin, ChatLoggerUtil logger, CommandManager commandManager) {
        this.plugin = plugin;
        this.logger = logger;
        this.commandManager = commandManager;

        connect();
    }

    @Override
    public void connect() {
        try {
            ConnectionFactory factory = getConnectionFactory();


            connection = factory.newConnection();
            channel = connection.createChannel();
            channel.exchangeDeclare(CHANNEL_NAME, "fanout");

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
    public @NonNull Future<?> sendMessage(@NonNull Component message, @NonNull UUID senderUuid) {
        return CompletableFuture.runAsync(() -> {
            try {
                String stringMessage = ColorUtil.deParse(message) + MessageMessaging.temporaryServerUuid + senderUuid;
                byte[] messageBytes = stringMessage.getBytes(StandardCharsets.UTF_8);

                channel.basicPublish(CHANNEL_NAME, "", null, messageBytes);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    @Override
    public void onMessage() {
        try {
            String queueName = channel.queueDeclare().getQueue();
            channel.queueBind(queueName, CHANNEL_NAME, "");

            DeliverCallback deliverCallback = (_, delivery) -> {
                String stringMessage = new String(delivery.getBody(), StandardCharsets.UTF_8);
                if (MessageMessaging.isNotSameUuidAsMessage(stringMessage)) {
                    sendMessageToServer(logger, stringMessage, commandManager);
                }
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
            connection.close();
            LoggerUtil.log(LogType.INFO, "Closed connection to RabbitMQ");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
