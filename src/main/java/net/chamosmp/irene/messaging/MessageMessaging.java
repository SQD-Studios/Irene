package net.chamosmp.irene.messaging;

import com.google.errorprone.annotations.DoNotCall;
import com.sqdstudios.irene.api.event.IreneRemoteChatEvent;
import com.sqdstudios.irene.api.moderation.ModerationResult;
import net.chamosmp.irene.commands.CommandManager;
import net.chamosmp.irene.util.ChatLoggerUtil;
import net.chamosmp.sqdlib.paper.util.ColorUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.jspecify.annotations.NonNull;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Future;

public interface MessageMessaging {
    String MESSAGE_CHANNEL_NAME = "irene-message:";

    void connect();

    @NonNull Future<?> sendMessage(@NonNull Component message, @NonNull UUID senderUuid);

    // TODO

    @NonNull Future<?> sendPrivateMessage(@NonNull Component message, @NonNull String senderUuid, @NonNull String recipientUuid);

    @NonNull Future<?> updateAddPlayer(@NonNull String uuid);

    @NonNull Future<?> updateRemovePlayer(@NonNull String uuid);

    @NonNull List<OfflinePlayer> getPlayersOnNetwork();

    @DoNotCall
    void onMessage();

    void closeConnection();

    default void sendMessageToServer(@NonNull ChatLoggerUtil logger, @NonNull String stringMessage, @NonNull CommandManager commandManager) {
        Component message = ColorUtil.parse(removeUuidFromMessage(stringMessage));
        if (new IreneRemoteChatEvent(message, ModerationResult.UNKNOWN).callEvent()) {
            logger.remote(message);
            Bukkit.getServer().forEachAudience(audience -> {
                boolean ignored = false;
                if (audience instanceof OfflinePlayer offlinePlayer) {
                    List<OfflinePlayer> players = commandManager.getIgnoredPlayers(offlinePlayer);
                    ignored = players != null && players.contains(Bukkit.getOfflinePlayer(getPlayerUuidFromMessage(stringMessage)));
                }
                if (!ignored)
                    audience.sendMessage(message);
            });
        }
    }

    String temporaryServerUuid = UUID.randomUUID().toString();

    static @NonNull String removeUuidFromMessage(@NonNull String message) {
        // 36 Characters is the UUID length, and we have 2 UUIDs (The server one and player one) so 76
        return message.replace(message.substring(message.length() - 72), "");
    }

    static @NonNull UUID getPlayerUuidFromMessage(@NonNull String message) {
        return UUID.fromString(message.substring(message.length() - 36));
    }

    static boolean isNotSameUuidAsMessage(@NonNull String message) {
        return !message.substring(message.length() - 36).equals(temporaryServerUuid);
    }
}