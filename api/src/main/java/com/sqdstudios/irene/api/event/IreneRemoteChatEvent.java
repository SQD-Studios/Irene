package com.sqdstudios.irene.api.event;

import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.ApiStatus;

/**
 * @see IreneChatEvent
 */
public class IreneRemoteChatEvent extends IreneChatEvent {
    @ApiStatus.Internal
    public IreneRemoteChatEvent(Component fullMessage) {
        super(fullMessage, null, true);
    }
}