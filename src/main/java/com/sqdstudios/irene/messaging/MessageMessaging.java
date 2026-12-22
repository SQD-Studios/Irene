package com.sqdstudios.irene.messaging;

import com.google.errorprone.annotations.DoNotCall;
import com.sqdstudios.irene.api.IreneApi;
import com.sqdstudios.irene.api.channel.ChannelService;
import com.sqdstudios.irene.api.channel.ChatChannel;
import com.sqdstudios.irene.api.event.IreneRemoteChatEvent;
import com.sqdstudios.irene.api.moderation.ModerationResult;
import com.sqdstudios.irene.commands.CommandManager;
import com.sqdstudios.irene.util.ChatLoggerUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Future;

public interface MessageMessaging {
    String MESSAGE_CHANNEL_NAME = "irene-message:";

    String CHAT_MESSAGE_PREFIX = "__irene_chat__:";
    String PRIVATE_MESSAGE_PREFIX = "__irene_private_message__:";
    String PLAYER_ADD_PREFIX = "__irene_player_add__:";
    String PLAYER_REMOVE_PREFIX = "__irene_player_remove__:";
    String JSON_MESSAGE_PREFIX = "__irene_json__:";
    String temporaryServerUuid = UUID.randomUUID().toString();

    private static @Nullable ChannelService getChannelService() {
        try {
            IreneApi api = IreneApi.get();
            return api != null ? api.channelService() : null;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static @Nullable ChatChannel findChannel(@Nullable ChannelService service, @Nullable String name) {
        if (service == null || name == null || name.isEmpty()) {
            return null;
        }
        try {
            return service.fromName(name);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    static @NonNull String serializeMessage(@NonNull Component message) {
        return JSON_MESSAGE_PREFIX + GsonComponentSerializer.gson().serialize(message);
    }

    GsonComponentSerializer gson = GsonComponentSerializer.gson();

    static @NonNull Component deserializeMessage(@NonNull String payload) {
        if (payload.startsWith(JSON_MESSAGE_PREFIX)) {
            try {
                return gson.deserialize(payload.substring(JSON_MESSAGE_PREFIX.length()));
            } catch (RuntimeException ignored) {
                // Fall through to the legacy MiniMessage format for malformed/old payloads.
            }
        }
        return com.sqdstudios.sqdlib.paper.util.ColorUtil.parse(payload);
    }

    static @NonNull String chatPayload(@NonNull Component message, @NonNull UUID senderUuid,
                                       @Nullable String channelName) {
        String payload = serializeMessage(message) + temporaryServerUuid + senderUuid;
        if (channelName == null || channelName.isEmpty()) {
            return payload;
        }
        return CHAT_MESSAGE_PREFIX + channelName + "|" + payload;
    }

    static @NonNull String privateMessagePayload(@NonNull Component message, @NonNull UUID senderUuid,
                                                 @NonNull UUID recipientUuid, @Nullable String senderName) {
        String safeSenderName = senderName == null ? "" : senderName.replace("|", "");
        return PRIVATE_MESSAGE_PREFIX + recipientUuid + "|" + safeSenderName + "|" + serializeMessage(message)
                + temporaryServerUuid + senderUuid;
    }

    static @NonNull String playerUpdatePayload(@NonNull String prefix, @NonNull UUID playerUuid,
                                               @Nullable String playerName) {
        String safeName = playerName == null ? "" : playerName.replace("|", "");
        return prefix + playerUuid + "|" + safeName + temporaryServerUuid + playerUuid;
    }

    static @NonNull String removeUuidFromMessage(@NonNull String message) {
        // 36 Characters is the UUID length, and we have 2 UUIDs (the server one and the player one) so 72
        if (message.length() < 72) {
            return message;
        }
        return message.substring(0, message.length() - 72);
    }

    static @NonNull UUID getPlayerUuidFromMessage(@NonNull String message) {
        if (message.length() < 36) {
            return new UUID(0L, 0L);
        }
        try {
            return UUID.fromString(message.substring(message.length() - 36));
        } catch (IllegalArgumentException malformedUuid) {
            return new UUID(0L, 0L);
        }
    }

    static boolean isNotSameUuidAsMessage(@NonNull String message) {
        if (message.length() < 72) {
            return true;
        }
        // The payload is: message + serverUuid + playerUuid. Compare the server segment.
        return !message.substring(message.length() - 72, message.length() - 36)
                .equals(temporaryServerUuid);
    }

    void connect();

    @NonNull Future<?> sendMessage(@NonNull Component message, @NonNull UUID senderUuid);

    /**
     * Sends a chat message to the other servers, including the sender's channel (if any) so
     * remote servers can apply the same same-channel visibility rules as the local listeners.
     */
    default @NonNull Future<?> sendMessage(@NonNull Component message, @NonNull UUID senderUuid,
                                           @Nullable String channelName) {
        return sendMessage(message, senderUuid);
    }

    @NonNull Future<?> sendPrivateMessage(@NonNull Component message, @NonNull String senderUuid, @NonNull String recipientUuid);

    @NonNull Future<?> updateAddPlayer(@NonNull String uuid);

    @NonNull Future<?> updateRemovePlayer(@NonNull String uuid);

    @NonNull List<OfflinePlayer> getPlayersOnNetwork();

    @DoNotCall
    void onMessage();

    void closeConnection();

    default void sendMessageToServer(@NonNull ChatLoggerUtil logger, @NonNull String stringMessage, @NonNull CommandManager commandManager) {
        UUID senderUuid = getPlayerUuidFromMessage(stringMessage);

        String channelName = null;
        String rawMessage = removeUuidFromMessage(stringMessage);
        if (rawMessage.startsWith(CHAT_MESSAGE_PREFIX)) {
            String prefixed = rawMessage.substring(CHAT_MESSAGE_PREFIX.length());
            int separator = prefixed.indexOf('|');
            if (separator >= 0) {
                channelName = prefixed.substring(0, separator);
                rawMessage = prefixed.substring(separator + 1);
            } else {
                rawMessage = prefixed;
            }
            if (channelName != null && channelName.isEmpty()) {
                channelName = null;
            }
        }

        Component message = deserializeMessage(rawMessage);
        if (!new IreneRemoteChatEvent(message, ModerationResult.UNKNOWN, senderUuid).callEvent()) {
            return;
        }
        logger.remote(message);

        final ChannelService channelService = getChannelService();
        final ChatChannel senderChannel = findChannel(channelService, channelName == null ? "global" : channelName);
        Bukkit.getServer().forEachAudience(audience -> {
            if (audience instanceof Player viewer) {
                if (commandManager.getIgnoredUuids(viewer).contains(senderUuid)) {
                    return;
                }
                if (channelService == null || senderChannel == null) {
                    return;
                }
                ChatChannel viewerChannel = channelService.getChannel(viewer);
                if (!senderChannel.canAudienceSee(null, viewer, viewerChannel)) {
                    return;
                }
            }
            audience.sendMessage(message);
        });
    }
}
