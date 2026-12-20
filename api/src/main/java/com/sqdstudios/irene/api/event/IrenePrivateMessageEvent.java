package com.sqdstudios.irene.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;

/**
 * This event is when a player private messages another player, remotely and locally
 */
public class IrenePrivateMessageEvent extends PlayerEvent {
    private static final HandlerList HANDLER_LIST = new HandlerList();

    private final Player recipient;

    /**
     * The constructor
     *
     * @param player    the sender
     * @param recipient the recipient
     */
    public IrenePrivateMessageEvent(@NotNull Player player, Player recipient) {
        super(player);
        this.recipient = recipient;
    }

    /**
     * Get the handler list
     *
     * @return the handler list
     */
    public static HandlerList getHandlerList() {
        return HANDLER_LIST;
    }

    @Override
    public @NonNull HandlerList getHandlers() {
        return HANDLER_LIST;
    }
}
