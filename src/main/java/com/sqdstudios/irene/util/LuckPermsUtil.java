package com.sqdstudios.irene.util;

import com.sqdstudios.sqdlib.exceptions.plugin.PluginNotFoundException;
import com.sqdstudios.sqdlib.paper.util.LoggerUtil;
import com.sqdstudios.sqdlib.util.log.LogType;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.cacheddata.CachedMetaData;
import net.luckperms.api.model.user.User;
import net.luckperms.api.model.user.UserManager;
import net.luckperms.api.platform.PlayerAdapter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

public record LuckPermsUtil(LuckPerms luckPerms, PlayerAdapter<Player> playerAdapter, UserManager userManager) {
    public LuckPermsUtil(Plugin plugin) {
        final RegisteredServiceProvider<LuckPerms> luckPermsProvider = plugin.getServer().getServicesManager().getRegistration(LuckPerms.class);

        if (luckPermsProvider == null) {
            LoggerUtil.log(LogType.SEVERE, "LuckPerms is not available! Irene will not function properly.");
            throw new PluginNotFoundException("Irene needs LuckPerms to function! This may (And is) an api mistake from LuckPerms");
        }
        LoggerUtil.log(LogType.INFO, "LuckPerms found, using it for chat formatting.");

        LuckPerms lp = luckPermsProvider.getProvider();
        this(lp, lp.getPlayerAdapter(Player.class), lp.getUserManager());
    }

    /**
     * Gets the prefix.
     * This method uses the rules defined by the {@linkplain CachedMetaData#getPrefixStackDefinition() prefix stack} to produce a {@link String} output.
     * Assuming the default configuration is used, this will usually be the value of the holder's highest priority prefix node.
     * If the resultant prefix stack contained no elements, an empty string is returned
     *
     * @param player The player to get the prefix from
     * @return the prefix
     */
    public @NotNull String getPrefix(@NotNull Player player) {
        String prefix = getCachedMetaData(player).getPrefix();
        return Objects.requireNonNullElse(prefix, "");
    }

    /**
     * Gets the suffix.
     * This method uses the rules defined by the {@linkplain CachedMetaData#getSuffixStackDefinition() suffix stack} to produce a {@link String} output.
     * Assuming the default configuration is used, this will usually be the value of the holder's highest priority suffix node.
     * If the resultant suffix stack contained no elements, an empty string is returned
     *
     * @param player The player to get the prefix from
     * @return the suffix
     */
    public @NotNull String getSuffix(@NotNull Player player) {
        String suffix = getCachedMetaData(player).getSuffix();
        return Objects.requireNonNullElse(suffix, "");
    }

    @Override
    public @NotNull LuckPerms luckPerms() {
        return luckPerms;
    }

    public @NotNull CachedMetaData getCachedMetaData(@NotNull Player player) {
        User user = userManager.getUser(player.getUniqueId());
        if (user != null)
            return user.getCachedData().getMetaData();
        else
            return playerAdapter.getMetaData(player);
    }
}
