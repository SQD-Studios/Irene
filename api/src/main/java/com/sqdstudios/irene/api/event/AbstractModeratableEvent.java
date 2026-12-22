package com.sqdstudios.irene.api.event;

import com.sqdstudios.irene.api.moderation.ModerationResult;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * A class to share methods for events that revolve around moderation
 */
@NullMarked
public abstract class AbstractModeratableEvent extends Event implements Cancellable {

    /**
     * the sender
     */
    protected final @Nullable Player sender;

    /**
     * the sender uuid
     */
    protected final UUID senderUUID;

    private final ModerationResult originalModerationResult;

    /**
     * If it should add the prefix to the custom moderation message
     */
    @ApiStatus.Internal
    public boolean shouldAddPrefixToModerationMessage = true;

    private ModerationResult moderationResult;
    private @Nullable Component moderationMessage;
    private boolean cancelled;

    /**
     * the constructor
     *
     * @param sender                   the sender
     * @param senderUUID               the sender uuid
     * @param originalModerationResult the original moderation result
     */
    protected AbstractModeratableEvent(@Nullable Player sender, UUID senderUUID, ModerationResult originalModerationResult) {
        this.sender = sender;
        this.senderUUID = senderUUID;
        this.originalModerationResult = originalModerationResult;
        this.moderationResult = originalModerationResult;
    }

    /**
     * the constructor
     *
     * @param async                    is it async?
     * @param sender                   the sender
     * @param senderUUID               the sender uuid
     * @param originalModerationResult the original moderation result
     */
    protected AbstractModeratableEvent(boolean async, @Nullable Player sender, UUID senderUUID, ModerationResult originalModerationResult) {
        super(async);

        this.sender = sender;
        this.senderUUID = senderUUID;
        this.originalModerationResult = originalModerationResult;
        this.moderationResult = originalModerationResult;
    }

    /**
     * Gets the sender player instance, if it exists
     *
     * @return the sender
     */
    public abstract @Nullable Player getSender();

    /**
     * Get the sender's uuid if the player instance doesn't exist
     *
     * @return the sender's uuid
     */
    public abstract UUID getSenderUUID();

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
     * @return the moderation result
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
     * @return the moderation result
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

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        cancelled = cancel;
    }

    @Override
    public abstract HandlerList getHandlers();

    /**
     * The message
     *
     * @return the message
     */
    public abstract Component message();
}
