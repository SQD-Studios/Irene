package com.sqdstudios.irene.api.event;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.UnknownNullability;
import org.jspecify.annotations.NullMarked;

/**
 * This event is fired after moderation just when the renderer is set {@link AsyncChatEvent#renderer(ChatRenderer)} and
 * before the message has been logged (And if it's not remote send to all of the servers)
 */
@NullMarked
public class IreneChatEvent extends Event implements Cancellable {
    private static final HandlerList HANDLER_LIST = new HandlerList();

    private final Component fullMessage;
    private final @UnknownNullability Player player;

    private final boolean isRemote;

    @ApiStatus.Internal
    public IreneChatEvent(Component fullMessage, @UnknownNullability Player player) {
        this.fullMessage = fullMessage;
        this.player = player;
        this.isRemote = false;
    }

    @ApiStatus.Internal
    protected IreneChatEvent(Component fullMessage, @UnknownNullability Player player, boolean isRemote) {
        this.fullMessage = fullMessage;
        this.player = player;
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
     * The fully rendered message
     *
     * @return the message
     */
    public Component message() {
        return fullMessage;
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