package com.sqdstudios.irene.commands.message;

import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.commands.CommandManager;
import com.sqdstudios.sqdlib.paper.util.ColorUtil;
import net.kyori.adventure.text.Component;
import net.strokkur.commands.Command;
import net.strokkur.commands.Executes;
import net.strokkur.commands.arguments.StringArg;
import net.strokkur.commands.arguments.StringArgType;
import net.strokkur.commands.paper.Executor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.Map;

@Command("r")
public class RespondCommand {
    private final IrenePlugin plugin;

    private final CommandManager storage;

    public RespondCommand(IrenePlugin plugin, CommandManager storage) {
        this.plugin = plugin;
        this.storage = storage;
    }

    @Executes
    public void execute(@Executor Player player, @StringArg(StringArgType.GREEDY) String message) {
        Component notInAConversation = ColorUtil.parse(
                plugin.getConfig().getString("private-message.respond.not-in-conversation", "<red>You are not in a conversation!")
        );

        CommandManager.ConversationTarget target = storage.getConversationTarget(player);
        if (target == null) {
            player.sendMessage(notInAConversation);
            return;
        }

        Player localTarget = Bukkit.getPlayer(target.uuid());
        if (localTarget != null) {
            if (!localTarget.isOnline() || !player.canSee(localTarget)) {
                sendNotOnline(player, localTarget.getName());
                return;
            }
            storage.sendMessage(localTarget, player, message);
            return;
        }

        OfflinePlayer remoteTarget = storage.findNetworkPlayer(target.uuid(), target.name());
        if (remoteTarget != null && !(remoteTarget instanceof Player)) {
            storage.sendRemoteMessage(remoteTarget, player, message);
            return;
        }

        String targetName = target.name();
        if (targetName == null || targetName.isEmpty()) {
            targetName = target.uuid().toString();
        }
        sendNotOnline(player, targetName);
    }

    private void sendNotOnline(Player player, String targetName) {
        player.sendMessage(ColorUtil.parse(
                player,
                plugin.getConfig().getString("private-message.player-not-online", "<gray>%player% is not online"),
                Map.of("player", targetName)
        ));
    }
}
