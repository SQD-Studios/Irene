package com.sqdstudios.irene.channels.generic;

import com.sqdstudios.irene.api.channel.ChatChannel;
import net.kyori.adventure.audience.Audience;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;

import java.util.function.BiPredicate;
import java.util.function.Predicate;

public interface GenericChatChannel extends ChatChannel {
    void reload(ConfigurationSection section);

    String permission();

    @Override
    default @NonNull Predicate<Player> canPlayerSend() {
        return p -> {
            if (!permission().isEmpty())
                return p.hasPermission(permission());
            return true;
        };
    }

    @Override
    default @NonNull BiPredicate<Player, Audience> canAudienceSee() {
        return (_, _) -> true;
    }

    /**
     * Whether {@link #canAudienceSee()} accepts every audience unconditionally. Channels that can
     * restrict visibility (for example by distance) must keep the default {@code false}.
     */
    default boolean hasUnrestrictedVisibility() {
        return false;
    }
}
