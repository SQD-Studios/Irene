package net.chamosmp.irene.channels.generic;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.function.BiPredicate;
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
        return config.getBoolean("is-separate-command");
    }

    @Override
    public @NonNull String setCommand() {
        return config.getString("set-command", "local");
    }

    @Override
    public @Nullable Component trulySetDisplayName() {
        return config.getRichMessage("display-name", null);
    }

    @Override
    public @NonNull BiPredicate<Player, Audience> canAudienceSee() {
        return (sender, audienceViewer) -> {
            if (audienceViewer instanceof Player viewer) {
                int blockRadius = config.getInt("block-radius");

                if (!sender.getWorld().equals(viewer.getWorld())) return false;

                Location senderLocation = sender.getLocation();
                Location viewerLocation = viewer.getLocation();

                double dx = senderLocation.getX() - viewerLocation.getX();
                double dy = senderLocation.getY() - viewerLocation.getY();
                double dz = senderLocation.getZ() - viewerLocation.getZ();

                return Math.abs(dx) <= blockRadius && Math.abs(dy) <= blockRadius && Math.abs(dz) <= blockRadius;
            }
            return false;
        };
    }

    @Override
    public boolean isEnabled() {
        return config.getBoolean("enabled");
    }

    @Override
    public void reload(ConfigurationSection section) {
        this.config = section.getConfigurationSection("local");
    }

    @Override
    public String permission() {
        return config.getString("permission", "");
    }
}
