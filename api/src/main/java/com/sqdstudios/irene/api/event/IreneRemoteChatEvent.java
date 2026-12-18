package com.sqdstudios.irene.api.event;

import com.sqdstudios.irene.api.moderation.ModerationResult;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.ApiStatus;

/**
 * @see IreneChatEvent
 */
public class IreneRemoteChatEvent extends IreneChatEvent {
    @ApiStatus.Internal
    public IreneRemoteChatEvent(Component fullMessage, ModerationResult moderationResult) {
        super(fullMessage, null, moderationResult, true);
    }
}