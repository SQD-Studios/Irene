package com.sqdstudios.irene.messaging;

import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.commands.CommandManager;
import com.sqdstudios.irene.util.ChatLoggerUtil;
import com.sqdstudios.sqdlib.paper.util.LoggerUtil;
import com.sqdstudios.sqdlib.util.log.LogType;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.Messenger;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.jspecify.annotations.NonNull;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;

/**
 * Sends Irene messages to the Velocity relay plugin through plugin messaging.
 * The Velocity relay rebroadcasts the payload to every other server on the proxy.
 */
public class VelocityMessage extends AbstractMessageMessaging {

    /**
     * Must match the channel registered by the Velocity relay plugin.
     */
    public static final String CHANNEL_NAME = "irene:message";

    public VelocityMessage(IrenePlugin plugin, ChatLoggerUtil logger, CommandManager commandManager) {
        super(plugin, logger, commandManager);
        connect();
    }

    @Override
    public void connect() {
        try {
            Messenger messenger = Bukkit.getMessenger();
            if (!messenger.isOutgoingChannelRegistered(plugin, CHANNEL_NAME)) {
                messenger.registerOutgoingPluginChannel(plugin, CHANNEL_NAME);
            }
            if (!messenger.isIncomingChannelRegistered(plugin, CHANNEL_NAME)) {
                messenger.registerIncomingPluginChannel(plugin, CHANNEL_NAME, new Listener());
            }
            LoggerUtil.log(LogType.INFO, "Connected to Velocity relay through plugin messaging");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public @NonNull Future<?> sendMessage(@NonNull Component message, @NonNull UUID senderUuid) {
        return publish(MessageMessaging.chatPayload(message, senderUuid, null));
    }

    @Override
    protected @NonNull Future<?> publish(@NonNull String payload) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        byte[] data = payload.getBytes(StandardCharsets.UTF_8);

        // Plugin messages have to be sent from a player connection, and on the owning region thread.
        Bukkit.getGlobalRegionScheduler().execute(plugin, () -> {
            try {
                Collection<? extends Player> players = Bukkit.getOnlinePlayers();
                if (players.isEmpty()) {
                    future.complete(null);
                    return;
                }
                Player carrier = players.iterator().next();
                carrier.sendPluginMessage(plugin, CHANNEL_NAME, data);
                future.complete(null);
            } catch (Exception e) {
                future.completeExceptionally(e);
                e.printStackTrace();
            }
        });
        return future;
    }

    @Override
    public void onMessage() {
        // Handled by the incoming plugin channel listener.
    }

    @Override
    public void closeConnection() {
        try {
            Messenger messenger = Bukkit.getMessenger();
            if (messenger.isOutgoingChannelRegistered(plugin, CHANNEL_NAME)) {
                messenger.unregisterOutgoingPluginChannel(plugin, CHANNEL_NAME);
            }
            if (messenger.isIncomingChannelRegistered(plugin, CHANNEL_NAME)) {
                messenger.unregisterIncomingPluginChannel(plugin, CHANNEL_NAME);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        LoggerUtil.log(LogType.INFO, "Closed connection to Velocity relay");
    }

    private final class Listener implements PluginMessageListener {
        @Override
        public void onPluginMessageReceived(@NonNull String channel, @NonNull Player sender, byte @NonNull [] message) {
            if (!CHANNEL_NAME.equals(channel)) {
                return;
            }
            handleIncoming(new String(message, StandardCharsets.UTF_8));
        }
    }
}
