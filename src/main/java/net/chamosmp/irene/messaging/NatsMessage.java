package net.chamosmp.irene.messaging;

import io.nats.client.Connection;
import io.nats.client.Dispatcher;
import io.nats.client.Nats;
import net.chamosmp.irene.IrenePlugin;
import net.chamosmp.irene.commands.CommandManager;
import net.chamosmp.irene.util.ChatLoggerUtil;
import net.chamosmp.sqdlib.paper.util.LoggerUtil;
import net.chamosmp.sqdlib.util.LogType;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.FileConfiguration;
import org.jspecify.annotations.NonNull;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;

public class NatsMessage extends AbstractMessageMessaging {

    private Connection connection;

    public NatsMessage(IrenePlugin plugin, ChatLoggerUtil logger, CommandManager commandManager) {
        super(plugin, logger, commandManager);
        connect();
    }

    @Override
    public void connect() {
        try {
            FileConfiguration config = plugin.getConfig();
            String host = config.getString("messaging.host", "localhost");
            int port = config.getInt("messaging.port", 4222);

            connection = Nats.connect("nats://" + host + ":" + port);

            LoggerUtil.log(LogType.INFO, "Connected to NATS");

            onMessage();
        } catch (IOException | InterruptedException e) {
            e.printStackTrace();
        }
    }

    @Override
    public @NonNull Future<?> sendMessage(@NonNull Component message, @NonNull UUID senderUuid) {
        return publish(MessageMessaging.chatPayload(message, senderUuid, null));
    }

    @Override
    protected @NonNull Future<?> publish(@NonNull String payload) {
        return CompletableFuture.runAsync(() -> {
            if (connection == null) {
                return;
            }
            byte[] messageInBytes = payload.getBytes(StandardCharsets.UTF_8);
            connection.publish(MESSAGE_CHANNEL_NAME, messageInBytes);
        });
    }

    @Override
    public void onMessage() {
        Dispatcher d = connection.createDispatcher(msg -> {
            String stringMessage = new String(msg.getData(), StandardCharsets.UTF_8);
            handleIncoming(stringMessage);
        });
        d.subscribe(MESSAGE_CHANNEL_NAME);
        LoggerUtil.log(LogType.INFO, "Successfully subscribed to the NATS Channels");
    }

    @Override
    public void closeConnection() {
        try {
            if (connection != null) {
                connection.close();
            }
            LoggerUtil.log(LogType.INFO, "Closed connection to NATS");
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
    }
}
