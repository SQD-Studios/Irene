package com.sqdstudios.irene.api.channel;

import net.chamosmp.sqdlib.lang.value.DoubleValue;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.function.BiPredicate;
import java.util.function.Predicate;

public interface ChatChannel {
    /**
     * The channel name as a string
     */
    @NonNull String name();

    /**
     * If it should be the separate command from e.g., {@code /channel}.
     * <p>
     * You are managing that command, and we won't register it for you
     */
    boolean isSeparateCommand();

    /**
     * If it's not a separate command, this is how it will be the subcommand
     */
    @NonNull String setCommand();

    /**
     * Gets the display name as the component Can be null
     *
     * @apiNote Use {@link #displayName()} to get the display name
     */
    @ApiStatus.OverrideOnly
    @Nullable Component trulySetDisplayName();

    /**
     * A Predicate if an {@link Audience} can see the message
     *
     * @return A {@link Predicate<DoubleValue<Player, Audience>>} where the {@link Player} is the sender and the {@link Audience} is the viewer
     */
    @NonNull BiPredicate<Player, Audience> canAudienceSee();

    /**
     * Can a {@link Player} send a message?
     */
    @NonNull Predicate<Player> canPlayerSend();

    /**
     * Is it enabled?
     */
    boolean isEnabled();

    /**
     * Gets the {@link #trulySetDisplayName()} if not null, otherwise gets the {@link #name()}
     */
    default @NonNull Component displayName() {
        if (trulySetDisplayName() == null) {
            return Component.text(name());
        } else {
            return displayName();
        }
    }
}