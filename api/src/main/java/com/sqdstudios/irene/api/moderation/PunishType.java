package com.sqdstudios.irene.api.moderation;

import net.chamosmp.sqdlib.paper.util.ColorUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.time.Duration;

public enum PunishType {
    MUTE,
    BAN,
    KICK,
    NONE;

    private final static boolean IS_LITEBANS = Bukkit.getPluginManager().isPluginEnabled("LiteBans");

    public static PunishType of(@Nullable String string) {
        if (string == null) return NONE;
        return switch (string.toUpperCase()) {
            case "MUTE" -> MUTE;
            case "BAN" -> BAN;
            case "KICK" -> KICK;
            default -> NONE;
        };
    }

    public void punish(@NonNull Player player, Plugin plugin, String reason, int time) {
        Bukkit.getServer().getGlobalRegionScheduler().run(plugin, _ -> {
            String liteBansTime = "";
            Duration duration = null;
            boolean isPermanent = time < 0;
            if (!isPermanent) {
                duration = Duration.ofHours(time);
                liteBansTime = time + "h";
            }

            switch (this) {
                case NONE -> { // Do nothing
                }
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
