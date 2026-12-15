package net.chamosmp.irene.channels.generic;

import net.chamosmp.sqdlib.lang.value.DoubleValue;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.function.Predicate;

public class LocalChatChannel implements GenericChatChannel {

    private ConfigurationSection config;

    public LocalChatChannel(ConfigurationSection config) {
        this.config = config.getConfigurationSection("local");
    }

    @Override
    public @NonNull String name() {
        return config.getString("name", "local");
    }

    @Override
    public boolean isSeparateCommand() {
        return config.getBoolean("is-seperate-command");
    }

    @Override
    public @NonNull String setCommand() {
        return config.getString("set-command", "local");
    }

    @Override
    public @Nullable Component trulySetDisplayName() {
        return config.getRichMessage("display-name");
    }

    @Override
    public @NonNull Predicate<DoubleValue<Player, Audience>> canAudienceSee() {
        return (doubleValue) -> {
            Player sender = doubleValue.getFirst();
            if (doubleValue.getSecond() instanceof Player viewer) {
                int blockRadius = config.getInt("block-radius");
                return sender.getLocation().distance(viewer.getLocation()) <= blockRadius;
            }
            return false;
        };
    }

    @Override
    public @NonNull Predicate<Player> canPlayerSend() {
        return Objects::nonNull;
    }

    @Override
    public boolean isEnabled() {
        return config.getBoolean("enabled");
    }

    @Override
    public void reload(ConfigurationSection section) {
        this.config = section.getConfigurationSection("local");
    }
}
