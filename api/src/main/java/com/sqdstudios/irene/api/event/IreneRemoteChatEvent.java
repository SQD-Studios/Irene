package com.sqdstudios.irene.api.event;

import com.sqdstudios.irene.api.moderation.ModerationResult;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.NullMarked;

import java.util.UUID;

/**
 * This event is only fired when a message comes from a remote server
 *
 * @see IreneChatEvent
 */
@NullMarked
public class IreneRemoteChatEvent extends IreneChatEvent {
    /**
     * The constructor
     *
     * @param fullMessage      the message
     * @param moderationResult the moderation result
     * @param playerUuid       the player's uuid
     */
    @ApiStatus.Internal
    public IreneRemoteChatEvent(Component fullMessage, ModerationResult moderationResult, UUID playerUuid) {
        super(fullMessage, playerUuid, moderationResult);
    }
}