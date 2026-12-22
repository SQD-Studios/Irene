package com.sqdstudios.irene.channels.generic;

import net.kyori.adventure.text.Component;
import org.bukkit.configuration.ConfigurationSection;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

public class CustomChatChannel implements GenericChatChannel {

    private final String key;
    private @Nullable ConfigurationSection config;

    public CustomChatChannel(String key, ConfigurationSection rootConfig) {
        this.key = key;
        reload(rootConfig);
    }

    @Override
    public @NonNull String name() {
        return getString("name", key);
    }

    @Override
    public boolean isSeparateCommand() {
        return getBoolean("is-separate-command");
    }

    @Override
    public @NonNull String setCommand() {
        return getString("set-command", key);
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
    public boolean isEnabled() {
        return getBoolean("enabled");
    }

    @Override
    public boolean hasUnrestrictedVisibility() {
        return true;
    }

    @Override
    public void reload(ConfigurationSection section) {
        this.config = section.getConfigurationSection("custom-channels." + key);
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
