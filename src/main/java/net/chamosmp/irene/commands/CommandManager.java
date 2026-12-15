package net.chamosmp.irene.commands;

import net.chamosmp.irene.util.ModerationUtil;
import net.chamosmp.sqdlib.lang.value.DoubleValueList;
import net.chamosmp.sqdlib.paper.util.ColorUtil;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.*;

public class CommandManager {

    private final Plugin plugin;

    // TODO Implement moderation on DMs
    private final ModerationUtil moderationUtil;

    public DoubleValueList<Player, Player> messageMap = DoubleValueList.of();

    public final NamespacedKey ignoredKey;

    public final List<Audience> spies = new ArrayList<>();

    public CommandManager(Plugin plugin, ModerationUtil moderationUtil) {
        this.plugin = plugin;
        this.moderationUtil = moderationUtil;
        this.ignoredKey = new NamespacedKey(plugin, "ignoredPlayers");
    }

    public void addIgnoredPlayer(Player player, OfflinePlayer toIgnore) {
        if (player.getPersistentDataContainer().has(ignoredKey)) {
            List<String> old = player.getPersistentDataContainer().get(ignoredKey, PersistentDataType.LIST.strings());
            if (old != null) {
                old.add(toIgnore.getUniqueId().toString());
                player.getPersistentDataContainer().set(ignoredKey, PersistentDataType.LIST.strings(), old);
            }
        } else {
            player.getPersistentDataContainer().set(ignoredKey, PersistentDataType.LIST.strings(), new ArrayList<>(List.of(toIgnore.getUniqueId().toString())));
        }
    }

    public void removeIgnoredPlayer(Player player, OfflinePlayer toRemove) {
        if (player.getPersistentDataContainer().has(ignoredKey)) {
            List<String> old = player.getPersistentDataContainer().get(ignoredKey, PersistentDataType.LIST.strings());
            if (old != null) {
                old.remove(toRemove.getUniqueId().toString());
                player.getPersistentDataContainer().set(ignoredKey, PersistentDataType.LIST.strings(), old);
            }
        }
    }

    public List<OfflinePlayer> getIgnoredPlayers(OfflinePlayer player) {
        List<String> list = player.getPersistentDataContainer().get(ignoredKey, PersistentDataType.LIST.strings());
        if (list == null) {
            return Collections.emptyList();
        }
        return list.stream()
                .map(stringUuid -> Bukkit.getOfflinePlayer(UUID.fromString(stringUuid)))
                .filter(i -> !(i.getLastLogin() == 0))
                .toList();
    }

    public void sendMessage(Player receiver, Player sender, String message) {
        if (checkSamePlayer(receiver, sender)) return;
        String format = plugin.getConfig().getString("private-message.format", "<#FF00FF>MSG %sending_player% to %receiving_player%</#FF00FF>| <#FF00FF>%message%");
        String youString = plugin.getConfig().getString("private-message.you-string");
        Map<String, String> placeholders = new HashMap<>(
                Map.of("sending_player", sender.getName(), "message", message, "receiving_player", receiver.getName())
        );

        placeholders.put("sending_player_you", youString);
        placeholders.put("receiving_player_you", receiver.getName());
        sender.sendMessage(ColorUtil.parse(
                sender,
                format,
                placeholders
        ));

        placeholders.remove("sending_player_you");
        placeholders.remove("receiving_player_you");


        placeholders.put("sending_player_you", sender.getName());
        placeholders.put("receiving_player_you", youString);

        List<OfflinePlayer> ignoredPlayer = getIgnoredPlayers(sender);
        if (ignoredPlayer != null && ignoredPlayer.contains(sender)) {
            receiver.sendMessage(ColorUtil.parse(
                    receiver,
                    format,
                    placeholders
            ));
        }

        String ignored = ignoredPlayer != null && ignoredPlayer.contains(sender) ?
                "(Ignored by" + receiver.getName() + ") " :
                "";

        sendMessageToSpies(spies, ColorUtil.parse(
                receiver,
                "<red><b>ISPY<reset>| " + ignored + format,
                placeholders
        ));
    }

    private void sendMessageToSpies(List<Audience> spies, Component message) {
        for (Audience spy : spies) {
            spy.sendMessage(message);
        }
    }

    private boolean checkSamePlayer(Player sender, Player receiver) {
        if (plugin.getConfig().getBoolean("private-message.allow-players-to-self-message")) return false;
        else {
            if (sender.equals(receiver)) {
                sender.sendMessage(ColorUtil.parse(
                        plugin.getConfig().getString("you-cannot-message-yourself", "<red>You cannot message yourself!")
                ));
                return true;
            } else {
                return false;
            }
        }
    }
}