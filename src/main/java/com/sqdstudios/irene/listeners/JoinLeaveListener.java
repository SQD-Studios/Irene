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
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.*;

@NullMarked
public class JoinLeaveListener implements Listener {

    private final IrenePlugin plugin;
    private final LuckPermsUtil util;
    private final CommandManager commandManager;
    private final ModerationUtil moderationUtil;
    private final @Nullable MessageMessaging messageMessaging;
    private final ChannelManager channelManager;

    private final Object offlineHeadLock = new Object();
    private @Nullable Set<String> offlineHeadNames;
    private @Nullable String cachedOfflineHeadsCharacter;
    private @Nullable List<String> cachedOfflineHeads;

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
            List<String> joiningPing = List.of(pingChar + player.getName());
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (!online.equals(player)) {
                    online.addCustomChatCompletions(joiningPing);
                }
            }
        }

        if (emojiPlayerHeadCompletionsEnabled()) {
            String emojiChar = emojiCharacter();
            String playerName = player.getName();
            List<String> offlineHeads;
            boolean wasOffline;
            synchronized (offlineHeadLock) {
                Set<String> names = ensureOfflineHeadNamesLocked();
                wasOffline = names.remove(playerName);
                if (wasOffline) {
                    cachedOfflineHeads = null;
                }
                offlineHeads = offlineHeadCompletionsLocked(emojiChar);
            }
            if (wasOffline) {
                // The joining player is no longer an offline head emoji for anyone.
                List<String> ownHead = List.of(emojiChar + playerName + emojiChar);
                for (Player online : Bukkit.getOnlinePlayers()) {
                    online.removeCustomChatCompletions(ownHead);
                }
            }
            if (!offlineHeads.isEmpty()) {
                player.addCustomChatCompletions(offlineHeads);
            }
        }

        FileConfiguration config = plugin.getConfig();
        boolean firstJoin = !player.hasPlayedBefore();
        boolean joinAndLeaveEnabled = config.getBoolean("join-and-leave-messages.enabled");
        boolean firstJoinMessagesEnabled = firstJoin && config.getBoolean("first-join-message.enabled");
        boolean joinMessagesEnabled = config.getBoolean("join-message.enabled")
                && (!firstJoin || config.getBoolean("join-message.send-on-first-join"));
        if (!joinAndLeaveEnabled && !firstJoinMessagesEnabled && !joinMessagesEnabled) {
            return;
        }

        Map<String, String> placeholders = getPlaceholders(player);

        if (joinAndLeaveEnabled) {
            String join = config.getString("join-and-leave-messages.join");

            if (join != null) {
                event.joinMessage(ColorUtil.parse(player, join, placeholders));
            }
        }

        if (firstJoinMessagesEnabled) { // On first join
            List<String> messages = config.getStringList("first-join-message.messages");
            sendMultipleMessages(messages, player, placeholders);
        }

        if (joinMessagesEnabled) {
            List<String> messages = config.getStringList("join-message.messages");
            sendMultipleMessages(messages, player, placeholders);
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

        if (config.getBoolean("pings.enabled", true) && config.getBoolean("pings.chat-complete", true)) { // Some weird stuff
            String pingChar = config.getString("pings.ping-character", "@");
            player.removeCustomChatCompletions(
                    Bukkit.getServer().getOnlinePlayers().stream()
                            .map(Player::getName)
                            .map(playerName -> pingChar + playerName)
                            .toList()
            );
            List<String> leavingPing = List.of(pingChar + player.getName());
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (!online.equals(player)) {
                    online.removeCustomChatCompletions(leavingPing);
                }
            }
        }

        if (emojiPlayerHeadCompletionsEnabled()) {
            String emojiChar = emojiCharacter();
            String playerName = player.getName();
            if (PlayerHeadObjectContents.isValidName(playerName)) {
                synchronized (offlineHeadLock) {
                    Set<String> names = ensureOfflineHeadNamesLocked();
                    if (names.add(playerName)) {
                        cachedOfflineHeads = null;
                    }
                }
            }
            // Now that the player is leaving, their head emoji becomes an offline completion.
            List<String> leavingHead = List.of(emojiChar + playerName + emojiChar);
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (!online.equals(player)) {
                    online.addCustomChatCompletions(leavingHead);
                }
            }
        }

        if (config.getBoolean("join-and-leave-messages.enabled")) {
            String leave = config.getString("join-and-leave-messages.leave");

            if (leave != null) {
                event.quitMessage(ColorUtil.parse(player, leave, getPlaceholders(player)));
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

    private Set<String> ensureOfflineHeadNamesLocked() {
        Set<String> names = offlineHeadNames;
        if (names != null) {
            return names;
        }
        names = new LinkedHashSet<>();
        for (OfflinePlayer offlinePlayer : Bukkit.getOfflinePlayers()) {
            if (offlinePlayer.isOnline()) {
                continue;
            }
            String name = offlinePlayer.getName();
            if (name == null || name.isEmpty() || !PlayerHeadObjectContents.isValidName(name)) {
                continue;
            }
            names.add(name);
        }
        offlineHeadNames = names;
        return names;
    }

    private List<String> offlineHeadCompletionsLocked(String emojiChar) {
        List<String> cached = cachedOfflineHeads;
        if (cached != null && emojiChar.equals(cachedOfflineHeadsCharacter)) {
            return cached;
        }
        Set<String> names = offlineHeadNames;
        if (names == null || names.isEmpty()) {
            cached = List.of();
        } else {
            List<String> completions = new ArrayList<>(names.size());
            for (String name : names) {
                completions.add(emojiChar + name + emojiChar);
            }
            cached = List.copyOf(completions);
        }
        cachedOfflineHeadsCharacter = emojiChar;
        cachedOfflineHeads = cached;
        return cached;
    }

    private void sendMultipleMessages(List<String> messages, Player player, @Nullable Map<?, ?> placeholders) {
        for (String message : messages) {
            if (placeholders == null) placeholders = Map.of();
            player.sendMessage(ColorUtil.parse(player, message, placeholders));
        }
    }

    private Map<String, String> getPlaceholders(Player player) {
        return Map.of(
                "name", player.getName(),
                "prefix", util.getPrefix(player),
                "suffix", util.getSuffix(player)
        );
    }
}
