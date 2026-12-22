package com.sqdstudios.irene.commands.message;

import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.commands.CommandManager;
import com.sqdstudios.irene.commands.suggestions.PrivateMessagingPlayers;
import com.sqdstudios.sqdlib.paper.util.ColorUtil;
import net.strokkur.commands.Command;
import net.strokkur.commands.Executes;
import net.strokkur.commands.arguments.StringArg;
import net.strokkur.commands.arguments.StringArgType;
import net.strokkur.commands.paper.Executor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.Map;

@Command("msg")
public class MessageCommand {

    private final IrenePlugin plugin;

    private final CommandManager storage;

    public MessageCommand(IrenePlugin plugin, CommandManager storage) {
        this.plugin = plugin;
        this.storage = storage;
    }

    @Executes
    public void execute(@Executor Player sender,
                        @PrivateMessagingPlayers @StringArg(StringArgType.WORD) String player,
                        @StringArg(StringArgType.GREEDY) String message) {
        Player localTarget = Bukkit.getPlayerExact(player);
        if (localTarget == null) {
            localTarget = Bukkit.getPlayer(player);
        }

        if (localTarget != null) {
            if (!localTarget.isOnline() || !sender.canSee(localTarget)) {
                sendNotOnline(sender, player);
                return;
            }
            storage.sendMessage(localTarget, sender, message);
            return;
        }

        OfflinePlayer remoteTarget = storage.findNetworkPlayer(player);
        if (remoteTarget != null && !(remoteTarget instanceof Player)) {
            storage.sendRemoteMessage(remoteTarget, sender, message);
            return;
        }

        sendNotOnline(sender, player);
    }

    private void sendNotOnline(Player sender, String playerName) {
        sender.sendMessage(ColorUtil.parse(
                sender,
                plugin.getConfig().getString("private-message.player-not-online", "<gray>%player% is not online"),
                Map.of("player", playerName)
        ));
    }
}
