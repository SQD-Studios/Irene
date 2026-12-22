package com.sqdstudios.irene.api.event;

import com.sqdstudios.irene.api.moderation.ModerationResult;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * This event is when a player private messages another player, remotely and locally
 */
@NullMarked
public class IrenePrivateMessageEvent extends AbstractModeratableEvent {
    private static final HandlerList HANDLER_LIST = new HandlerList();

    private final Player recipient;
    private final Component message;

    /**
     * The constructor
     *
     * @param player    the sender
     * @param recipient the recipient
     */
    public IrenePrivateMessageEvent(Player player, Player recipient, Component message, ModerationResult moderationResult) {
        super(player, player.getUniqueId(), moderationResult);
        this.recipient = recipient;
        this.message = message;
    }

    /**
     * The constructor
     *
     * @param recipient the recipient
     */
    public IrenePrivateMessageEvent(UUID playerUuid, Player recipient, Component message, ModerationResult moderationResult) {
        super(null, playerUuid, moderationResult);
        this.recipient = recipient;
        this.message = message;
    }

    /**
     * Get the handler list
     *
     * @return the handler list
     */
    public static HandlerList getHandlerList() {
        return HANDLER_LIST;
    }

    public Player getRecipient() {
        return recipient;
    }

    @Override
    public @Nullable Player getSender() {
        return super.sender;
    }

    @Override
    public UUID getSenderUUID() {
        return super.senderUUID;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLER_LIST;
    }

    @Override
    public Component message() {
        return message;
    }
}
