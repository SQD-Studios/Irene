package com.sqdstudios.irene.api.event;

import com.sqdstudios.irene.api.moderation.ModerationResult;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.UnknownNullability;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * This event is fired just after moderation is checked, and before the moderation is enforced
 */
@NullMarked
public class IreneChatEvent extends Event implements Cancellable {
    private static final HandlerList HANDLER_LIST = new HandlerList();

    private final Component fullMessage;
    private final @UnknownNullability Player player;

    private final ModerationResult originalModerationResult;

    private ModerationResult moderationResult;

    private final boolean isRemote;

    private @Nullable Component moderationMessage;

    @ApiStatus.Internal
    public boolean shouldAddPrefixToModerationMessage = true;

    @ApiStatus.Internal
    public IreneChatEvent(Component fullMessage, @UnknownNullability Player player, ModerationResult moderationResult) {
        super(true);
        this.fullMessage = fullMessage;
        this.player = player;
        this.originalModerationResult = moderationResult;
        this.moderationResult = moderationResult;
        this.isRemote = false;
    }

    @ApiStatus.Internal
    protected IreneChatEvent(Component fullMessage, @UnknownNullability Player player, ModerationResult moderationResult, boolean isRemote) {
        super(false);
        this.fullMessage = fullMessage;
        this.player = player;
        this.originalModerationResult = moderationResult;
        this.moderationResult = moderationResult;
        this.isRemote = isRemote;
    }

    /**
     * The player may be null because we got no way for now to send the player's identity information over Redis/RabbitMQ/Nats yet
     * <p>
     * For this reason we recommend either checking if it is null OR doing {@link #isRemote()}
     *
     * @return The player, if it was not send by a remote server
     */
    public @UnknownNullability Player getPlayer() {
        return player;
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

    /**
     * This message is the moderation message set by a PLUGIN, not Irene, by using {@link #moderationResult(ModerationResult, Component, boolean)}
     *
     * @return the moderation message
     */
    public @Nullable Component moderationMessage() {
        return moderationMessage;
    }

    /**
     *
     * Gets the moderation result. This result won't have been changed by a plugin, and is the result Irene made
     *
     * @see #moderationResult(ModerationResult, Component, boolean) Change the moderation result
     * @see #moderationResult() Check the (may have changed) moderation result
     */
    public ModerationResult originalModerationResult() {
        return originalModerationResult;
    }

    /**
     *
     * Gets the moderation result. This result may have been changed by a plugin
     *
     * @see #moderationResult(ModerationResult, Component, boolean) Change the moderation result
     * @see #originalModerationResult() Check the original moderation result
     */
    public ModerationResult moderationResult() {
        return moderationResult;
    }

    /**
     *
     * Sets a new moderation result
     *
     * @param moderationResult                The new moderation result
     * @param failMessage                     The message to send if it needs to block the result. It may be null if you don't want to send it
     * @param shouldAppendPrefixToFailMessage If it should add the prefix to the {@code failMessage}
     * @apiNote If any moderation checks failed, and the message was set the message was still sent
     * @see #moderationResult() Check the moderation result
     * @see #originalModerationResult() Check the original moderation result
     */
    public void moderationResult(ModerationResult moderationResult, @Nullable Component failMessage, boolean shouldAppendPrefixToFailMessage) {
        this.moderationResult = moderationResult;
        this.shouldAddPrefixToModerationMessage = shouldAppendPrefixToFailMessage;
        this.moderationMessage = failMessage;
    }

    private boolean cancelled;

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        cancelled = cancel;
    }

    /**
     * @return the handler list
     */
    public static HandlerList getHandlerList() {
        return HANDLER_LIST;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLER_LIST;
    }
}