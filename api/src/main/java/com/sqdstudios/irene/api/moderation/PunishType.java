package com.sqdstudios.irene.api.moderation;

import com.sqdstudios.sqdlib.paper.util.ColorUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.time.Duration;

/**
 * An Enum with all punish types that could be used in moderation
 */
@NullMarked
public enum PunishType {
    /**
     * Mutes the player, only on Litebans (for now)
     */
    MUTE,
    /**
     * Bans the player, works on vanilla
     */
    BAN,
    /**
     * Kicks the player, works on vanilla
     */
    KICK,
    /**
     * If it should do nothing
     */
    NONE;

    private final static boolean IS_LITEBANS = Bukkit.getPluginManager().isPluginEnabled("LiteBans");

    /**
     * Get the punish type from the string
     *
     * @param string the string
     * @return the punish type
     */
    public static PunishType of(@Nullable String string) {
        if (string == null) return NONE;
        return switch (string.toUpperCase()) {
            case "MUTE" -> MUTE;
            case "BAN" -> BAN;
            case "KICK" -> KICK;
            default -> NONE;
        };
    }

    /**
     * Punishes the player
     *
     * @param player the player
     * @param plugin the plugin
     * @param reason the reason
     * @param time   for how much time
     */
    public void punish(Player player, Plugin plugin, @Nullable String reason, int time) {
        if (this.equals(NONE)) return;

        Bukkit.getServer().getGlobalRegionScheduler().run(plugin, _ -> {
            String liteBansTime = "";
            Duration duration = null;
            boolean isPermanent = time < 0;
            if (!isPermanent) {
                duration = Duration.ofHours(time);
                liteBansTime = time + "h";
            }

            switch (this) {
                // Do nothing
                case BAN -> {
                    if (IS_LITEBANS) {
                        Bukkit.getServer().dispatchCommand(Bukkit.getConsoleSender(), "ipban " + player.getName() + liteBansTime + "--sender=Irene " + reason);
                    } else {
                        player.ban(reason, duration, "Irene");
                    }
                }
                case KICK -> {
                    if (IS_LITEBANS) {
                        Bukkit.getServer().dispatchCommand(Bukkit.getConsoleSender(), "kick " + player.getName() + liteBansTime + "--sender=Irene " + reason);
                    } else {
                        player.kick(ColorUtil.parse(player, reason));
                    }
                }
                case MUTE -> {
                    if (IS_LITEBANS) {
                        Bukkit.getServer().dispatchCommand(Bukkit.getConsoleSender(), "ipmute " + player.getName() + liteBansTime + "--sender=Irene " + reason);
                    }
                }
            }
        });
    }
}
