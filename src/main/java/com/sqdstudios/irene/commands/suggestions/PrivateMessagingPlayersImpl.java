package com.sqdstudios.irene.commands.suggestions;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.messaging.MessageMessaging;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public class PrivateMessagingPlayersImpl {
    @PrivateMessagingPlayers
    public static CompletableFuture<Suggestions> provide(CommandContext<CommandSourceStack> ctx, SuggestionsBuilder builder) {
        Set<String> names = new LinkedHashSet<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (ctx.getSource().getSender() instanceof Player viewer && !viewer.canSee(player)) {
                continue;
            }
            names.add(player.getName());
        }

        if (Bukkit.getPluginManager().getPlugin("Irene") instanceof IrenePlugin plugin) {
            MessageMessaging messaging = plugin.messageMessaging();
            if (messaging != null) {
                for (OfflinePlayer player : messaging.getPlayersOnNetwork()) {
                    if (player == null) continue;
                    String name = player.getName();
                    if (name != null && !name.isEmpty()) {
                        names.add(name);
                    }
                }
            }
        }

        for (String name : names) {
            builder.suggest(name);
        }
        return builder.buildFuture();
    }
}