package com.sqdstudios.irene.model;

import com.sqdstudios.sqdlib.paper.util.ColorUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public record HoverConfig(
        @Nullable String command,
        @Nullable String hoverMessage
) {
    public Component getCompletedHover() {
        if (command == null || hoverMessage == null) return Component.empty();
        return Component
                .empty()
                .clickEvent(
                        ClickEvent.clickEvent(
                                ClickEvent.Action.SUGGEST_COMMAND, ClickEvent.Payload.string(command)
                        )
                )
                .hoverEvent(
                        HoverEvent.hoverEvent(HoverEvent.Action.SHOW_TEXT, ColorUtil.parse(hoverMessage))
                );
    }
}