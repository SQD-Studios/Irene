package com.sqdstudios.irene.commands;

import com.sqdstudios.irene.api.event.IrenePrivateMessageEvent;
import com.sqdstudios.irene.api.moderation.ModerationResult;
import com.sqdstudios.irene.messaging.MessageMessaging;
import com.sqdstudios.irene.util.ModerationUtil;
import com.sqdstudios.sqdlib.lang.value.DoubleValue;
import com.sqdstudios.sqdlib.lang.value.DoubleValueList;
import com.sqdstudios.sqdlib.paper.util.ColorUtil;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public class CommandManager {

    public final NamespacedKey ignoredKey;
    public final List<Audience> spies = new CopyOnWriteArrayList<>();
    private final Plugin plugin;
    private final ModerationUtil moderationUtil;
    private final Map<UUID, Set<UUID>> ignoredCache = new ConcurrentHashMap<>();
    // Reverse index: target UUID -> viewers who ignore that target.
    private final Map<UUID, Set<UUID>> ignorersByTarget = new ConcurrentHashMap<>();
    private final Map<UUID, ConversationTarget> conversations = new ConcurrentHashMap<>();
    public DoubleValueList<Player, Player> messageMap = DoubleValueList.of();
    private @Nullable MessageMessaging messageMessaging;

    public CommandManager(Plugin plugin, ModerationUtil moderationUtil) {
        this.plugin = plugin;
        this.moderationUtil = moderationUtil;
        this.ignoredKey = new NamespacedKey(plugin, "ignoredPlayers");
    }

    public void setMessageMessaging(@Nullable MessageMessaging messageMessaging) {
        this.messageMessaging = messageMessaging;
    }

    public @Nullable ConversationTarget getConversationTarget(Player player) {
        return conversations.get(player.getUniqueId());
    }

    public void setRemoteReplyTarget(Player recipient, UUID senderUuid, @Nullable String senderName) {
        if (recipient == null || senderUuid == null) return;
        String name = senderName;
        if (name == null || name.isEmpty()) {
            OfflinePlayer sender = findNetworkPlayer(senderUuid, null);
            if (sender != null) name = sender.getName();
        }
        conversations.put(recipient.getUniqueId(), new ConversationTarget(senderUuid, name));
    }

    public @Nullable OfflinePlayer findNetworkPlayer(@Nullable String name) {
        MessageMessaging messaging = this.messageMessaging;
        if (messaging == null || name == null || name.isEmpty()) {
            return null;
        }
        for (OfflinePlayer player : messaging.getPlayersOnNetwork()) {
            if (player == null) continue;
            String playerName = player.getName();
            if (playerName != null && playerName.equalsIgnoreCase(name)) {
                return player;
            }
        }
        return null;
    }

    public @Nullable OfflinePlayer findNetworkPlayer(UUID uuid, @Nullable String name) {
        MessageMessaging messaging = this.messageMessaging;
        if (messaging == null || uuid == null) {
            return name != null && !name.isEmpty() ? findNetworkPlayer(name) : null;
        }
        for (OfflinePlayer player : messaging.getPlayersOnNetwork()) {
            if (player != null && uuid.equals(player.getUniqueId())) {
                return player;
            }
        }
        return name != null && !name.isEmpty() ? findNetworkPlayer(name) : null;
    }

    /**
     * Warms the cache on join.
     */
    public void loadIgnored(Player player) {
        UUID viewerUuid = player.getUniqueId();
        Set<UUID> ignored = readIgnored(player);
        Set<UUID> previous = ignoredCache.put(viewerUuid, ignored);
        unindexIgnored(viewerUuid, previous);
        indexIgnored(viewerUuid, ignored);
    }

    public void unloadIgnored(UUID uuid) {
        Set<UUID> previous = ignoredCache.remove(uuid);
        unindexIgnored(uuid, previous);
        conversations.remove(uuid);
    }

    public Set<UUID> getIgnoredUuids(Player player) {
        UUID viewerUuid = player.getUniqueId();
        Set<UUID> cached = ignoredCache.get(viewerUuid);
        if (cached != null) {
            return cached;
        }
        Set<UUID> loaded = readIgnored(player);
        Set<UUID> existing = ignoredCache.putIfAbsent(viewerUuid, loaded);
        if (existing != null) {
            return existing;
        }
        indexIgnored(viewerUuid, loaded);
        return loaded;
    }

    /**
     * @return the viewers that currently ignore {@code targetUuid}, or an empty set when nobody does.
     */
    public Set<UUID> getIgnorers(UUID targetUuid) {
        Set<UUID> ignorers = ignorersByTarget.get(targetUuid);
        return ignorers != null ? ignorers : Set.of();
    }

    private void indexIgnored(UUID viewerUuid, Set<UUID> ignoredTargets) {
        if (ignoredTargets.isEmpty()) {
            return;
        }
        for (UUID targetUuid : ignoredTargets) {
            ignorersByTarget.compute(targetUuid, (_, ignorers) -> {
                Set<UUID> set = ignorers != null ? ignorers : ConcurrentHashMap.newKeySet();
                set.add(viewerUuid);
                return set;
            });
        }
    }

    private void unindexIgnored(UUID viewerUuid, @Nullable Set<UUID> ignoredTargets) {
        if (ignoredTargets == null || ignoredTargets.isEmpty()) {
            return;
        }
        for (UUID targetUuid : ignoredTargets) {
            ignorersByTarget.computeIfPresent(targetUuid, (_, ignorers) -> {
                ignorers.remove(viewerUuid);
                return ignorers.isEmpty() ? null : ignorers;
            });
        }
    }

    public void addIgnoredPlayer(Player player, OfflinePlayer toIgnore) {
        Set<UUID> ignored = new HashSet<>(getIgnoredUuids(player));
        if (!ignored.add(toIgnore.getUniqueId())) {
            return;
        }
        writeIgnored(player, ignored);
    }

    public void removeIgnoredPlayer(Player player, OfflinePlayer toRemove) {
        Set<UUID> ignored = new HashSet<>(getIgnoredUuids(player));
        if (!ignored.remove(toRemove.getUniqueId())) {
            return;
        }
        writeIgnored(player, ignored);
    }

    private Set<UUID> readIgnored(OfflinePlayer player) {
        List<String> list = player.getPersistentDataContainer().get(ignoredKey, PersistentDataType.LIST.strings());
        if (list == null || list.isEmpty()) {
            return Set.of();
        }
        Set<UUID> ignored = new HashSet<>(list.size());
        for (String stringUuid : list) {
            try {
                ignored.add(UUID.fromString(stringUuid));
            } catch (IllegalArgumentException _) {
            }
        }
        return Collections.unmodifiableSet(ignored);
    }

    private void writeIgnored(Player player, Set<UUID> ignored) {
        List<String> list = ignored.stream().map(UUID::toString).toList();
        player.getPersistentDataContainer().set(ignoredKey, PersistentDataType.LIST.strings(), new ArrayList<>(list));
        UUID viewerUuid = player.getUniqueId();
        Set<UUID> newIgnored = Set.copyOf(ignored);
        Set<UUID> previous = ignoredCache.put(viewerUuid, newIgnored);
        unindexIgnored(viewerUuid, previous);
        indexIgnored(viewerUuid, newIgnored);
    }

    public void sendMessage(Player receiver, Player sender, String message) {
        if (checkSamePlayer(receiver, sender)) return;

        ModerationResult moderationResult = moderationUtil.moderatePrivateMessage(sender, message);
        IrenePrivateMessageEvent privateMessageEvent = new IrenePrivateMessageEvent(
                sender, receiver, Component.text(message), moderationResult
        );
        privateMessageEvent.callEvent();
        if (privateMessageEvent.isCancelled()) return;
        if (!privateMessageEvent.originalModerationResult().shouldBlockMessage()
                && privateMessageEvent.moderationResult().shouldBlockMessage()) {
            Component moderationMessage = privateMessageEvent.moderationMessage();
            if (moderationMessage != null) {
                if (privateMessageEvent.shouldAddPrefixToModerationMessage) {
                    moderationMessage = moderationUtil.messagePrefix.append(moderationMessage);
                }
                sender.sendMessage(moderationMessage);
            }
            return;
        } else if (privateMessageEvent.originalModerationResult().shouldBlockMessage()) {
            return;
        }

        messageMap.add(new DoubleValue<>(receiver, sender));

        String format = plugin.getConfig().getString("private-message.format", "<#FF00FF>MSG %sending_player% to %receiving_player%</#FF00FF>| <#FF00FF>%message%");
        String youString = plugin.getConfig().getString("private-message.you-string", "You");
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

        placeholders.put("sending_player_you", sender.getName());
        placeholders.put("receiving_player_you", youString);

        boolean ignored = getIgnoredUuids(receiver).contains(sender.getUniqueId());
        if (!ignored) {
            receiver.sendMessage(ColorUtil.parse(
                    receiver,
                    format,
                    placeholders
            ));
        }

        String ignoredLabel = ignored ? "(Ignored by " + receiver.getName() + ") " : "";

        sendMessageToSpies(spies, ColorUtil.parse(
                receiver,
                "<red><b>ISPY<reset>| " + ignoredLabel + format,
                placeholders
        ));

        conversations.put(sender.getUniqueId(), new ConversationTarget(receiver.getUniqueId(), receiver.getName()));
        conversations.put(receiver.getUniqueId(), new ConversationTarget(sender.getUniqueId(), sender.getName()));
    }

    /**
     * Sends a private message to a player connected to another server through the messaging backend.
     * The message has already passed moderation on this server before it is published.
     */
    public void sendRemoteMessage(OfflinePlayer receiver, Player sender, String message) {
        if (receiver == null) return;
        UUID receiverUuid = receiver.getUniqueId();
        if (receiverUuid.equals(sender.getUniqueId()) && checkSamePlayer(sender, sender)) {
            return;
        }
        if (moderationUtil.moderatePrivateMessage(sender, message).shouldBlockMessage()) return;

        MessageMessaging messaging = this.messageMessaging;
        if (messaging == null) return;

        String receiverName = receiver.getName() != null ? receiver.getName() : "";
        String format = plugin.getConfig().getString("private-message.format", "<#FF00FF>MSG %sending_player% to %receiving_player%</#FF00FF>| <#FF00FF>%message%");
        String youString = plugin.getConfig().getString("private-message.you-string", "You");
        Map<String, String> placeholders = new HashMap<>(
                Map.of("sending_player", sender.getName(), "message", message, "receiving_player", receiverName)
        );

        placeholders.put("sending_player_you", youString);
        placeholders.put("receiving_player_you", receiverName);
        sender.sendMessage(ColorUtil.parse(
                sender,
                format,
                placeholders
        ));

        Map<String, String> receiverPlaceholders = new HashMap<>(placeholders);
        receiverPlaceholders.put("sending_player_you", sender.getName());
        receiverPlaceholders.put("receiving_player_you", youString);
        Component receiverMessage = ColorUtil.parse(null, format, receiverPlaceholders);
        messaging.sendPrivateMessage(receiverMessage, sender.getUniqueId().toString(), receiverUuid.toString());

        placeholders.put("sending_player_you", sender.getName());
        placeholders.put("receiving_player_you", youString);
        sendMessageToSpies(spies, ColorUtil.parse(
                sender,
                "<red><b>ISPY<reset>| " + format,
                placeholders
        ));

        conversations.put(sender.getUniqueId(), new ConversationTarget(receiverUuid, receiverName));
    }

    private void sendMessageToSpies(List<Audience> spies, Component message) {
        for (Audience spy : spies) {
            spy.sendMessage(message);
        }
    }

    private boolean checkSamePlayer(Player receiver, Player sender) {
        if (plugin.getConfig().getBoolean("private-message.allow-players-to-self-message")) return false;
        if (sender.equals(receiver)) {
            sender.sendMessage(ColorUtil.parse(
                    plugin.getConfig().getString("you-cannot-message-yourself", "<red>You cannot message yourself!")
            ));
            return true;
        }
        return false;
    }

    public record ConversationTarget(UUID uuid, @Nullable String name) {
    }
}
