package com.sqdstudios.irene.messaging;

import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.api.event.IrenePrivateMessageEvent;
import com.sqdstudios.irene.api.moderation.ModerationResult;
import com.sqdstudios.irene.commands.CommandManager;
import com.sqdstudios.irene.util.ChatLoggerUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;

abstract class AbstractMessageMessaging implements MessageMessaging {

    private static final UUID EMPTY_UUID = new UUID(0L, 0L);
    protected final IrenePlugin plugin;
    protected final ChatLoggerUtil logger;
    protected final CommandManager commandManager;
    private final Map<UUID, NetworkPlayer> networkPlayers = new ConcurrentHashMap<>();

    protected AbstractMessageMessaging(IrenePlugin plugin, ChatLoggerUtil logger, CommandManager commandManager) {
        this.plugin = plugin;
        this.logger = logger;
        this.commandManager = commandManager;
    }

    private static OfflinePlayer createRemoteOfflinePlayer(UUID uuid, String name,
                                                           @Nullable OfflinePlayer delegate) {
        ClassLoader classLoader = OfflinePlayer.class.getClassLoader();
        InvocationHandler handler = (proxy, method, args) -> {
            switch (method.getName()) {
                case "getUniqueId" -> {
                    return uuid;
                }
                case "getName" -> {
                    return name;
                }
                case "isOnline", "isConnected" -> {
                    return false;
                }
                case "getSender" -> {
                    return null;
                }
                case "equals" -> {
                    if (args == null || args.length != 1) return false;
                    Object other = args[0];
                    if (other == proxy) return true;
                    return other instanceof OfflinePlayer otherPlayer
                            && uuid.equals(otherPlayer.getUniqueId());
                }
                case "hashCode" -> {
                    return uuid.hashCode();
                }
                case "toString" -> {
                    return "RemotePlayer[uuid=" + uuid + ", name=" + name + "]";
                }
                default -> {
                }
            }

            if (delegate != null) {
                try {
                    Method delegateMethod = delegate.getClass().getMethod(method.getName(), method.getParameterTypes());
                    return delegateMethod.invoke(delegate, args);
                } catch (InvocationTargetException exception) {
                    Throwable cause = exception.getCause();
                    if (cause instanceof RuntimeException runtimeException) throw runtimeException;
                    if (cause instanceof Error error) throw error;
                    throw exception;
                } catch (ReflectiveOperationException ignored) {
                }
            }

            Class<?> returnType = method.getReturnType();
            if (returnType == boolean.class) return false;
            if (returnType == int.class) return 0;
            if (returnType == long.class) return 0L;
            if (returnType == double.class) return 0.0D;
            if (returnType == float.class) return 0.0F;
            if (returnType == short.class) return (short) 0;
            if (returnType == byte.class) return (byte) 0;
            if (returnType == char.class) return '\0';
            return null;
        };
        return (OfflinePlayer) Proxy.newProxyInstance(classLoader, new Class<?>[]{OfflinePlayer.class}, handler);
    }

    private static @Nullable UUID parseUuid(@Nullable String uuid) {
        if (uuid == null || uuid.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(uuid);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    protected abstract @NonNull Future<?> publish(@NonNull String payload);

    @Override
    public @NonNull Future<?> sendMessage(@NonNull Component message, @NonNull UUID senderUuid,
                                          @Nullable String channelName) {
        if (channelName != null && !channelName.isEmpty() && !isCrossServerChannelsEnabled()) {
            return CompletableFuture.completedFuture(null);
        }
        return publish(MessageMessaging.chatPayload(message, senderUuid, channelName));
    }

    private boolean isCrossServerChannelsEnabled() {
        return plugin.getConfig().getBoolean("messaging.cross-server-channels", true);
    }

    @Override
    public @NonNull Future<?> sendPrivateMessage(@NonNull Component message, @NonNull String senderUuid,
                                                 @NonNull String recipientUuid) {
        UUID sender = parseUuid(senderUuid);
        UUID recipient = parseUuid(recipientUuid);
        if (sender == null || recipient == null) {
            return CompletableFuture.completedFuture(null);
        }
        String senderName = resolveName(sender);
        return publish(MessageMessaging.privateMessagePayload(message, sender, recipient, senderName));
    }

    @Override
    public @NonNull Future<?> updateAddPlayer(@NonNull String uuid) {
        UUID playerUuid = parseUuid(uuid);
        if (playerUuid == null) {
            return CompletableFuture.completedFuture(null);
        }
        String name = resolveName(playerUuid);
        addKnownPlayer(playerUuid, name);
        return publish(MessageMessaging.playerUpdatePayload(MessageMessaging.PLAYER_ADD_PREFIX, playerUuid, name));
    }

    @Override
    public @NonNull Future<?> updateRemovePlayer(@NonNull String uuid) {
        UUID playerUuid = parseUuid(uuid);
        if (playerUuid == null) {
            return CompletableFuture.completedFuture(null);
        }
        networkPlayers.remove(playerUuid);
        return publish(MessageMessaging.playerUpdatePayload(MessageMessaging.PLAYER_REMOVE_PREFIX, playerUuid, null));
    }

    @Override
    public @NonNull List<OfflinePlayer> getPlayersOnNetwork() {
        Map<UUID, OfflinePlayer> players = new LinkedHashMap<>();
        for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
            players.put(onlinePlayer.getUniqueId(), onlinePlayer);
        }
        for (NetworkPlayer networkPlayer : networkPlayers.values()) {
            if (players.containsKey(networkPlayer.uuid())) {
                continue;
            }
            OfflinePlayer offlinePlayer = toOfflinePlayer(networkPlayer);
            if (offlinePlayer != null) {
                players.put(networkPlayer.uuid(), offlinePlayer);
            }
        }
        return List.copyOf(players.values());
    }

    /**
     * Processes a payload received from one of the messaging backends.
     */
    protected void handleIncoming(@NonNull String payload) {
        if (!MessageMessaging.isNotSameUuidAsMessage(payload)) {
            return;
        }
        if (payload.startsWith(MessageMessaging.CHAT_MESSAGE_PREFIX) && !isCrossServerChannelsEnabled()) {
            return;
        }
        if (payload.startsWith(MessageMessaging.PRIVATE_MESSAGE_PREFIX)) {
            handlePrivateMessage(payload);
            return;
        }
        if (payload.startsWith(MessageMessaging.PLAYER_ADD_PREFIX)) {
            handlePlayerUpdate(payload, MessageMessaging.PLAYER_ADD_PREFIX, true);
            return;
        }
        if (payload.startsWith(MessageMessaging.PLAYER_REMOVE_PREFIX)) {
            handlePlayerUpdate(payload, MessageMessaging.PLAYER_REMOVE_PREFIX, false);
            return;
        }
        sendMessageToServer(logger, payload, commandManager);
    }

    private void handlePlayerUpdate(@NonNull String payload, @NonNull String prefix, boolean add) {
        String body = MessageMessaging.removeUuidFromMessage(payload);
        if (body.startsWith(prefix)) {
            body = body.substring(prefix.length());
        }
        String[] parts = body.split("\\|", 2);
        UUID playerUuid = parseUuid(parts[0]);
        if (playerUuid == null) {
            playerUuid = MessageMessaging.getPlayerUuidFromMessage(payload);
        }
        if (playerUuid.equals(EMPTY_UUID)) {
            return;
        }
        if (add) {
            String name = parts.length > 1 && !parts[1].isEmpty() ? parts[1] : null;
            addKnownPlayer(playerUuid, name);
        } else {
            networkPlayers.remove(playerUuid);
        }
    }

    private void handlePrivateMessage(@NonNull String payload) {
        String body = MessageMessaging.removeUuidFromMessage(payload);
        if (!body.startsWith(MessageMessaging.PRIVATE_MESSAGE_PREFIX)) {
            return;
        }
        String[] parts = body.substring(MessageMessaging.PRIVATE_MESSAGE_PREFIX.length()).split("\\|", 3);
        if (parts.length < 3) {
            return;
        }
        UUID recipientUuid = parseUuid(parts[0]);
        if (recipientUuid == null) {
            return;
        }
        Player recipient = Bukkit.getPlayer(recipientUuid);
        if (recipient == null) {
            return;
        }
        UUID senderUuid = MessageMessaging.getPlayerUuidFromMessage(payload);
        if (senderUuid.equals(EMPTY_UUID)) {
            return;
        }
        String senderName = parts[1].isEmpty() ? resolveName(senderUuid) : parts[1];
        Component message = MessageMessaging.deserializeMessage(parts[2]);
        recipient.getScheduler().run(plugin, _ -> {
            IrenePrivateMessageEvent privateMessageEvent = new IrenePrivateMessageEvent(
                    senderUuid, recipient, message, ModerationResult.UNKNOWN
            );
            privateMessageEvent.callEvent();
            if (privateMessageEvent.isCancelled()
                    || commandManager.getIgnoredUuids(recipient).contains(senderUuid)) {
                return;
            }
            commandManager.setRemoteReplyTarget(recipient, senderUuid, senderName);
            recipient.sendMessage(message);
        }, null);
    }

    private void addKnownPlayer(@NonNull UUID uuid, @Nullable String name) {
        String resolvedName = name;
        if (resolvedName == null || resolvedName.isEmpty()) {
            Player online = Bukkit.getPlayer(uuid);
            if (online != null) {
                resolvedName = online.getName();
            } else {
                resolvedName = resolveName(uuid);
            }
        }
        networkPlayers.put(uuid, new NetworkPlayer(uuid, resolvedName == null ? "" : resolvedName));
    }

    private @Nullable String resolveName(@NonNull UUID uuid) {
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            return online.getName();
        }
        try {
            OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);
            return offline != null ? offline.getName() : null;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private @Nullable OfflinePlayer toOfflinePlayer(@NonNull NetworkPlayer networkPlayer) {
        OfflinePlayer cached = networkPlayer.resolved;
        if (cached != null) {
            return cached;
        }
        UUID uuid = networkPlayer.uuid();
        String name = networkPlayer.name();

        OfflinePlayer delegate = null;
        try {
            delegate = Bukkit.getOfflinePlayer(uuid);
        } catch (RuntimeException ignored) {
        }

        if (name == null || name.isEmpty()) {
            if (delegate != null && delegate.getName() != null) {
                networkPlayer.resolved = delegate;
                return delegate;
            }
            return null;
        }
        if (delegate != null && name.equals(delegate.getName())) {
            networkPlayer.resolved = delegate;
            return delegate;
        }
        OfflinePlayer proxy = createRemoteOfflinePlayer(uuid, name, delegate);
        networkPlayer.resolved = proxy;
        return proxy;
    }

    private static final class NetworkPlayer {
        private final UUID uuid;
        private final String name;
        private volatile @Nullable OfflinePlayer resolved;

        private NetworkPlayer(UUID uuid, String name) {
            this.uuid = uuid;
            this.name = name;
        }

        private UUID uuid() {
            return uuid;
        }

        private String name() {
            return name;
        }
    }
}
