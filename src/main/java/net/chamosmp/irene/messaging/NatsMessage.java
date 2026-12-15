package net.chamosmp.irene.messaging;

import io.nats.client.Connection;
import io.nats.client.Dispatcher;
import io.nats.client.Nats;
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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;

public class NatsMessage implements MessageMessaging {

    private static final String CHANNEL_NAME = "irene-nats-message:";

    private final IrenePlugin plugin;
    private final ChatLoggerUtil logger;
    private final CommandManager commandManager;

    private Connection connection;

    public NatsMessage(IrenePlugin plugin, ChatLoggerUtil logger, CommandManager commandManager) {
        this.plugin = plugin;
        this.logger = logger;
        this.commandManager = commandManager;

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
        return CompletableFuture.runAsync(() -> {
            String messageAndUuid = ColorUtil.deParse(message) + MessageMessaging.temporaryServerUuid + senderUuid;
            byte[] messageInBytes = messageAndUuid.getBytes(StandardCharsets.UTF_8);
            connection.publish(CHANNEL_NAME, messageInBytes);
        });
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
        Dispatcher d = connection.createDispatcher(msg -> {
            String stringMessage = new String(msg.getData(), StandardCharsets.UTF_8);
            if (MessageMessaging.isNotSameUuidAsMessage(stringMessage)) {
                sendMessageToServer(logger, stringMessage, commandManager);
            }
        });
        d.subscribe(CHANNEL_NAME);
        LoggerUtil.log(LogType.INFO, "Successfully subscribed to the NATS Channels");
    }

    @Override
    public void closeConnection() {
        try {
            connection.close();
            LoggerUtil.log(LogType.INFO, "Closed connection to NATS");
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
    }
}
