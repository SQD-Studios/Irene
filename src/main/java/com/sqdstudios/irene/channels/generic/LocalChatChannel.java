package com.sqdstudios.irene.channels.generic;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.function.BiPredicate;

public class LocalChatChannel implements GenericChatChannel {

    private volatile int blockRadius = 10;

    private final BiPredicate<Player, Audience> visibility = (sender, audienceViewer) -> {
        if (audienceViewer instanceof Player viewer) {
            if (sender == null) return false;
            int radius = blockRadius;

            if (!sender.getWorld().equals(viewer.getWorld())) return false;

            Location senderLocation = sender.getLocation();
            Location viewerLocation = viewer.getLocation();

            double dx = senderLocation.getX() - viewerLocation.getX();
            double dy = senderLocation.getY() - viewerLocation.getY();
            double dz = senderLocation.getZ() - viewerLocation.getZ();

            return Math.abs(dx) <= radius && Math.abs(dy) <= radius && Math.abs(dz) <= radius;
        }
        return false;
    };
    private @Nullable ConfigurationSection config;

    public LocalChatChannel(ConfigurationSection config) {
        reload(config);
    }

    @Override
    public @NonNull String name() {
        return getString("name", "local");
    }

    @Override
    public boolean isSeparateCommand() {
        return getBoolean("is-separate-command");
    }

    @Override
    public @NonNull String setCommand() {
        return getString("set-command", "local");
    }

    @Override
    public @Nullable Component trulySetDisplayName() {
        if (config == null) return null;
        return config.getRichMessage("display-name", null);
    }

    @Override
    public @NonNull Component enterMessage() {
        if (config == null) return Component.empty();
        return config.getRichMessage("enter-message", Component.empty());
    }

    @Override
    public @NonNull BiPredicate<Player, Audience> canAudienceSee() {
        return visibility;
    }

    @Override
    public boolean isEnabled() {
        return getBoolean("enabled");
    }

    @Override
    public void reload(ConfigurationSection section) {
        this.config = section.getConfigurationSection("local");
        if (config != null)
            this.blockRadius = config.getInt("block-radius", 10);
    }

    @Override
    public String permission() {
        return getString("permission", "");
    }

    private String getString(String path, String fallback) {
        if (config == null) return fallback;
        return config.getString(path, fallback);
    }

    private boolean getBoolean(String path) {
        if (config == null) return false;
        return config.getBoolean(path, false);
    }
}
