package com.sqdstudios.irene.listeners;

import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.channels.ChannelManager;
import com.sqdstudios.irene.commands.CommandManager;
import com.sqdstudios.irene.commands.PingToggleCommand;
import com.sqdstudios.irene.messaging.MessageMessaging;
import com.sqdstudios.irene.util.LuckPermsUtil;
import com.sqdstudios.irene.util.ModerationUtil;
import com.sqdstudios.sqdlib.paper.util.ColorUtil;
import net.kyori.adventure.text.object.PlayerHeadObjectContents;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public class JoinLeaveListener implements Listener {

    private final IrenePlugin plugin;
    private final LuckPermsUtil util;
    private final CommandManager commandManager;
    private final ModerationUtil moderationUtil;
    private final @Nullable MessageMessaging messageMessaging;
    private final ChannelManager channelManager;

    public JoinLeaveListener(IrenePlugin plugin, LuckPermsUtil util, CommandManager commandManager,
                             ModerationUtil moderationUtil, @Nullable MessageMessaging messageMessaging,
                             ChannelManager channelManager) {
        this.plugin = plugin;
        this.util = util;
        this.commandManager = commandManager;
        this.moderationUtil = moderationUtil;
        this.messageMessaging = messageMessaging;
        this.channelManager = channelManager;

        Bukkit.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        commandManager.loadIgnored(player);
        PingToggleCommand.load(player);
        if (messageMessaging != null) {
            messageMessaging.updateAddPlayer(player.getUniqueId().toString());
        }

        if (plugin.getConfig().getBoolean("pings.enabled", true) && plugin.getConfig().getBoolean("pings.chat-complete", true)) { // Some weird stuff
            String pingChar = plugin.getConfig().getString("pings.ping-character", "@");
            player.addCustomChatCompletions(
                    Bukkit.getServer().getOnlinePlayers().stream()
                            .map(Player::getName)
                            .map(playerName -> pingChar + playerName)
                            .toList()
            );
            Bukkit.getServer().getOnlinePlayers().stream()
                    .filter(pl -> !pl.equals(player))
                    .forEach(pl -> pl.addCustomChatCompletions(List.of(pingChar + player.getName())));
        }

        if (emojiPlayerHeadCompletionsEnabled()) {
            String emojiChar = emojiCharacter();
            // The joining player is no longer an offline head emoji for anyone.
            List<String> ownHead = List.of(emojiChar + player.getName() + emojiChar);
            for (Player online : Bukkit.getOnlinePlayers()) {
                online.removeCustomChatCompletions(ownHead);
            }
            List<String> offlineHeads = offlineHeadCompletions(emojiChar);
            if (!offlineHeads.isEmpty()) {
                player.addCustomChatCompletions(offlineHeads);
            }
        }

        FileConfiguration config = plugin.getConfig();

        Map<String, String> placeholders = getPlaceholders(player);

        if (config.getBoolean("join-and-leave-messages.enabled")) {
            String join = config.getString("join-and-leave-messages.join");

            if (join != null) {
                event.joinMessage(ColorUtil.parse(player, join, placeholders));
            }
        }

        if (!player.hasPlayedBefore() && config.getBoolean("first-join-message.enabled")) { // On first join
            List<String> messages = config.getStringList("first-join-message.messages");
            sendMultipleMessages(messages, player, placeholders);
        }

        if (config.getBoolean("join-message.enabled")) {
            if (player.hasPlayedBefore() || config.getBoolean("join-message.send-on-first-join")) {
                List<String> messages = config.getStringList("join-message.messages");
                sendMultipleMessages(messages, player, placeholders);
            }
        }
    }

    @EventHandler
    public void onLeave(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        commandManager.unloadIgnored(player.getUniqueId());
        PingToggleCommand.unload(player.getUniqueId());
        moderationUtil.cleanup(player.getUniqueId());
        channelManager.removeFromChatChannels(player);
        if (messageMessaging != null) {
            messageMessaging.updateRemovePlayer(player.getUniqueId().toString());
        }
        FileConfiguration config = plugin.getConfig();
        Map<String, String> placeholders = getPlaceholders(player);

        if (config.getBoolean("pings.enabled", true) && config.getBoolean("pings.chat-complete", true)) { // Some weird stuff
            String pingChar = config.getString("pings.ping-character", "@");
            player.removeCustomChatCompletions(
                    Bukkit.getServer().getOnlinePlayers().stream()
                            .map(Player::getName)
                            .map(playerName -> pingChar + playerName)
                            .toList()
            );
            Bukkit.getServer().getOnlinePlayers().stream()
                    .filter(pl -> !pl.equals(player))
                    .forEach(pl -> pl.removeCustomChatCompletions(List.of(pingChar + player.getName())));
        }

        if (emojiPlayerHeadCompletionsEnabled()) {
            String emojiChar = emojiCharacter();
            // Now that the player is leaving, their head emoji becomes an offline completion.
            List<String> leavingHead = List.of(emojiChar + player.getName() + emojiChar);
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (!online.equals(player)) {
                    online.addCustomChatCompletions(leavingHead);
                }
            }
        }

        if (config.getBoolean("join-and-leave-messages.enabled")) {
            String leave = config.getString("join-and-leave-messages.leave");

            if (leave != null) {
                event.quitMessage(ColorUtil.parse(player, leave, placeholders));
            }
        }
    }

    private boolean emojiPlayerHeadCompletionsEnabled() {
        FileConfiguration config = plugin.getConfig();
        return config.getBoolean("emojis.enabled", true)
                && config.getBoolean("emojis.player-heads", true);
    }

    private String emojiCharacter() {
        String character = plugin.getConfig().getString("emojis.character", ":");
        return character == null || character.isEmpty() ? ":" : character;
    }

    private List<String> offlineHeadCompletions(String emojiChar) {
        Set<String> completions = new LinkedHashSet<>();
        for (OfflinePlayer offlinePlayer : Bukkit.getOfflinePlayers()) {
            if (offlinePlayer.isOnline()) {
                continue;
            }
            String name = offlinePlayer.getName();
            if (name == null || name.isEmpty() || !PlayerHeadObjectContents.isValidName(name)) {
                continue;
            }
            completions.add(emojiChar + name + emojiChar);
        }
        return new ArrayList<>(completions);
    }

    private void sendMultipleMessages(@NotNull List<String> messages, @NotNull Player player, @Nullable Map<?, ?> placeholders) {
        for (String message : messages) {
            if (placeholders == null) placeholders = Map.of();
            player.sendMessage(ColorUtil.parse(player, message, placeholders));
        }
    }

    private Map<String, String> getPlaceholders(@NotNull Player player) {
        return Map.of(
                "name", player.getName(),
                "prefix", util.getPrefix(player),
                "suffix", util.getSuffix(player)
        );
    }
}
