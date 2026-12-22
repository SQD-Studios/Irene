package com.sqdstudios.irene.api.event;

import com.sqdstudios.irene.api.moderation.ModerationResult;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * This event is fired just after moderation is checked, and before the moderation is enforced
 *
 * @apiNote This event will be run Asynchronously if it is fired by Irene
 */
@NullMarked
public class IreneChatEvent extends AbstractModeratableEvent {
    private static final HandlerList HANDLER_LIST = new HandlerList();

    private final Component fullMessage;

    private final boolean isRemote;

    /**
     * The default constructor
     *
     * @param fullMessage      the message
     * @param player           the player
     * @param moderationResult the moderation result
     */
    @ApiStatus.Internal
    public IreneChatEvent(Component fullMessage, Player player, ModerationResult moderationResult) {
        super(true, player, player.getUniqueId(), moderationResult);

        this.fullMessage = fullMessage;
        this.isRemote = false;
    }

    /**
     * A version of the constructor with more advanced options
     *
     * @param fullMessage      the full message
     * @param playerUUID       the player's uuid
     * @param moderationResult the moderation result
     */
    @ApiStatus.Internal
    protected IreneChatEvent(Component fullMessage, UUID playerUUID, ModerationResult moderationResult) {
        super(true, null, playerUUID, moderationResult);

        this.fullMessage = fullMessage;
        this.isRemote = true;
    }

    /**
     * The handler list
     *
     * @return the handler list
     */
    public static HandlerList getHandlerList() {
        return HANDLER_LIST;
    }

    /**
     * The player may be null because we got no way for now to send the player object information over Redis/RabbitMQ/Nats
     * <p>
     * For this reason we recommend either checking if it is null OR doing {@link #isRemote()}
     *
     * @return The player, if it was not send by a remote server
     * @apiNote If you only need to identify the player by the {@link UUID}, you can use {@link #getSenderUUID()}
     */
    public @Nullable Player getSender() {
        return super.sender;
    }

    /**
     * Get the player's UUID
     * <p>
     * This exists because we cannot send the player object over servers, but we can send this minimal piece of information
     *
     * @return the uuid
     */
    public UUID getSenderUUID() {
        return super.senderUUID;
    }

    /**
     * Is the message send by a remote server?
     *
     * @return {@code true} if yes, {@code false} if otherwise
     */
    public boolean isRemote() {
        return isRemote;
    }

    /**
     * The original message the player send
     *
     * @return the message
     */
    public Component message() {
        return fullMessage;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLER_LIST;
    }
}