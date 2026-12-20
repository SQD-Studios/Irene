package com.sqdstudios.irene.api.channel;

import net.chamosmp.sqdlib.lang.value.DoubleValue;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * An interface for creating Chat Channels
 */
public interface ChatChannel {
    /**
     * The channel name as a string
     *
     * @return the name
     */
    @NonNull String name();

    /**
     * If it should be the separate command from e.g., {@code /channel}.
     * <p>
     * You are managing that command, and we won't register it for you
     *
     * @return the result
     */
    boolean isSeparateCommand();

    /**
     * If it's not a separate command, this is how it will be the subcommand
     *
     * @return the set command
     */
    @NonNull String setCommand();

    /**
     * Gets the display name as the component Can be null
     *
     * @return the trult set display name
     * @apiNote Use {@link #displayName()} to get the display name
     */
    @ApiStatus.OverrideOnly
    @Nullable Component trulySetDisplayName();

    /**
     * A Predicate if an {@link Audience} can see the message
     *
     * @return A {@link BiPredicate<Player, Audience>} where the {@link Player} is the sender and the {@link Audience} is the viewer
     */
    @NonNull BiPredicate<@Nullable Player, @NonNull Audience> canAudienceSee();

    /**
     * For MessageMessaging, where players can be in different servers but in the same channel it should still be able to see the messages
     *
     * @param sender          the sender, or {@code null} when checking a remote message
     * @param audience        the viewer
     * @param audienceChannel the channel the viewer is currently in, if any
     * @return {@code true} if the audience can see the message
     */
    default boolean canAudienceSee(@Nullable Player sender, @NonNull Audience audience, @Nullable ChatChannel audienceChannel) {
        if (!(audience instanceof Player)) {
            return true;
        }
        if (!this.equals(audienceChannel)) {
            return false;
        }
        return canAudienceSee().test(sender, audience);
    }

    /**
     * Can a {@link Player} send a message?
     *
     * @return the predicate
     */
    @NonNull Predicate<Player> canPlayerSend();

    /**
     * The message sent to a player when they enter this channel.
     *
     * @return the message
     */
    @NonNull Component enterMessage();

    /**
     * Is it enabled?
     *
     * @return The status
     */
    boolean isEnabled();

    /**
     * Gets the {@link #trulySetDisplayName()} if not null, otherwise gets the {@link #name()}
     *
     * @return the display name
     */
    default @NonNull Component displayName() {
        return Objects.requireNonNullElseGet(trulySetDisplayName(), () -> Component.text(name()));
    }
}