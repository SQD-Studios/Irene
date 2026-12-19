package com.sqdstudios.irene.api.event;

import com.sqdstudios.irene.api.moderation.ModerationResult;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.ApiStatus;

import java.util.UUID;

/**
 * @see IreneChatEvent
 */
public class IreneRemoteChatEvent extends IreneChatEvent {
    @ApiStatus.Internal
    public IreneRemoteChatEvent(Component fullMessage, ModerationResult moderationResult, UUID playerUuid) {
        super(fullMessage, null, playerUuid, moderationResult, true);
    }
}