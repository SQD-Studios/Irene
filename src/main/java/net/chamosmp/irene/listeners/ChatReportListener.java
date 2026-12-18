package net.chamosmp.irene.listeners;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientChatMessage;
import com.sqdstudios.irene.api.event.IreneChatEvent;
import com.sqdstudios.irene.api.moderation.ModerationResult;
import net.chamosmp.irene.commands.CommandManager;
import net.chamosmp.irene.messaging.MessageMessaging;
import net.chamosmp.irene.renderer.IreneChatRenderer;
import net.chamosmp.irene.util.ChatLoggerUtil;
import net.chamosmp.irene.util.FakeSignedMessage;
import net.chamosmp.irene.util.ModerationUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class ChatReportListener implements PacketListener {
    private final Plugin plugin;
    private final ChatLoggerUtil logger;
    private final IreneChatRenderer ireneChatRenderer;
    private final CommandManager commandManager;
    private final @Nullable MessageMessaging messageMessaging;
    private final ModerationUtil moderationUtil;

    public ChatReportListener(Plugin plugin, ChatLoggerUtil logger, IreneChatRenderer ireneChatRenderer, CommandManager commandManager, @Nullable MessageMessaging messageMessaging, ModerationUtil moderationUtil) {
        this.plugin = plugin;
        this.logger = logger;
        this.ireneChatRenderer = ireneChatRenderer;
        this.commandManager = commandManager;
        this.messageMessaging = messageMessaging;
        this.moderationUtil = moderationUtil;

        PacketEvents.getAPI().getEventManager().registerListener(this, PacketListenerPriority.LOW);
    }

    protected ChatReportListener(Plugin plugin, ChatLoggerUtil logger, IreneChatRenderer ireneChatRenderer, boolean isBedrock, CommandManager commandManager, @Nullable MessageMessaging messageMessaging, ModerationUtil moderationUtil) {
        this.plugin = plugin;
        this.logger = logger;
        this.ireneChatRenderer = ireneChatRenderer;
        this.commandManager = commandManager;
        this.messageMessaging = messageMessaging;
        this.moderationUtil = moderationUtil;

        if (!isBedrock)
            PacketEvents.getAPI().getEventManager().registerListener(this, PacketListenerPriority.LOW);
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (event.getPacketType() != PacketType.Play.Client.CHAT_MESSAGE) return;

        String message = new WrapperPlayClientChatMessage(event).getMessage();
        event.setCancelled(true);

        Bukkit.getGlobalRegionScheduler().run(plugin, _ -> {
            Player player = event.getPlayer();

            Component renderedOnce = ireneChatRenderer.render(player, Component.text(message));
            FakeSignedMessage sm = new FakeSignedMessage(
                    renderedOnce,
                    message,
                    player
            );
            ireneChatRenderer.setSignature(sm);

            ModerationResult moderationResult = moderationUtil.moderateMessage(player, message);
            IreneChatEvent ireneChatEvent = new IreneChatEvent(Component.text(message), player, moderationResult);
            ireneChatEvent.callEvent();

            if (ireneChatEvent.isCancelled()) {
                event.setCancelled(true);
                return;
            }

            if (!ireneChatEvent.originalModerationResult().shouldBlockMessage() && ireneChatEvent.moderationResult().shouldBlockMessage()) {
                event.setCancelled(true); // Cancels the event if the moderation check fails.
                Component moderationMessage = ireneChatEvent.moderationMessage();
                if (moderationMessage != null) {
                    if (ireneChatEvent.shouldAddPrefixToModerationMessage)
                        moderationMessage = moderationUtil.messagePrefix.append(moderationMessage);
                    player.sendMessage(moderationMessage);
                }
                return;
            } else if (ireneChatEvent.originalModerationResult().shouldBlockMessage()) {
                event.setCancelled(true);
                return;
            }
            if (messageMessaging != null) {
                messageMessaging.sendMessage(renderedOnce, player.getUniqueId());
            }
            logger.normal(renderedOnce);

            event.setCancelled(true);

            Bukkit.getServer().forEachAudience(audience -> {
                boolean ignored = false;
                if ((audience instanceof Player viewerPlayer)) {
                    List<OfflinePlayer> players = commandManager.getIgnoredPlayers(viewerPlayer);
                    ignored = players != null && players.contains(player);
                }

                if (!ignored) {
                    Component rendered = ireneChatRenderer.render(
                            player,
                            player.displayName(),
                            renderedOnce,
                            audience
                    );

                    sm.setMessage(rendered);
                    audience.sendMessage(sm, sm);
                }
            });
        });
    }
}
