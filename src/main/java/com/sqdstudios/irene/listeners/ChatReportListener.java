package com.sqdstudios.irene.listeners;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientChatMessage;
import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.irene.api.channel.ChatChannel;
import com.sqdstudios.irene.api.event.IreneChatEvent;
import com.sqdstudios.irene.api.moderation.ModerationResult;
import com.sqdstudios.irene.channels.ChannelManager;
import com.sqdstudios.irene.commands.CommandManager;
import com.sqdstudios.irene.messaging.MessageMessaging;
import com.sqdstudios.irene.renderer.IreneChatRenderer;
import com.sqdstudios.irene.util.*;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Set;
import java.util.UUID;

@NullMarked
public class ChatReportListener implements PacketListener {
    private final IrenePlugin plugin;
    private final ChatLoggerUtil logger;
    private final LuckPermsUtil luckPermsUtil;
    private final ChatUtil chatUtil;
    private final CommandManager commandManager;
    private final @Nullable MessageMessaging messageMessaging;
    private final ModerationUtil moderationUtil;
    private final @Nullable ChannelManager channelManager;

    public ChatReportListener(IrenePlugin plugin, ChatLoggerUtil logger, LuckPermsUtil luckPermsUtil, ChatUtil chatUtil,
                              CommandManager commandManager, @Nullable MessageMessaging messageMessaging,
                              ModerationUtil moderationUtil, @Nullable ChannelManager channelManager) {
        this.plugin = plugin;
        this.logger = logger;
        this.luckPermsUtil = luckPermsUtil;
        this.chatUtil = chatUtil;
        this.commandManager = commandManager;
        this.messageMessaging = messageMessaging;
        this.moderationUtil = moderationUtil;
        this.channelManager = channelManager;

        PacketEvents.getAPI().getEventManager().registerListener(this, PacketListenerPriority.LOW);
    }

    protected ChatReportListener(IrenePlugin plugin, ChatLoggerUtil logger, LuckPermsUtil luckPermsUtil, ChatUtil chatUtil,
                                 boolean isBedrock, CommandManager commandManager,
                                 @Nullable MessageMessaging messageMessaging, ModerationUtil moderationUtil,
                                 @Nullable ChannelManager channelManager) {
        this.plugin = plugin;
        this.logger = logger;
        this.luckPermsUtil = luckPermsUtil;
        this.chatUtil = chatUtil;
        this.commandManager = commandManager;
        this.messageMessaging = messageMessaging;
        this.moderationUtil = moderationUtil;
        this.channelManager = channelManager;

        if (!isBedrock)
            PacketEvents.getAPI().getEventManager().registerListener(this, PacketListenerPriority.LOW);
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (event.getPacketType() != PacketType.Play.Client.CHAT_MESSAGE) return;

        String message = new WrapperPlayClientChatMessage(event).getMessage();
        Player player = event.getPlayer();

        event.setCancelled(true);

        Bukkit.getGlobalRegionScheduler().run(plugin, _ -> handle(player, message));
    }

    private void handle(Player player, String message) {
        ChatChannel channel = channelManager != null ? channelManager.getChannel(player) : null;
        // A renderer per message avoids the signature race when multiple players chat concurrently.
        IreneChatRenderer renderer = new IreneChatRenderer(plugin, luckPermsUtil, chatUtil, null, moderationUtil, true, channel);

        Component renderedOnce = renderer.render(player, Component.text(message));
        FakeSignedMessage baseMessage = new FakeSignedMessage(renderedOnce, message, player);
        renderer.setSignature(baseMessage);

        ModerationResult moderationResult = moderationUtil.moderateMessage(player, message, channel);
        IreneChatEvent ireneChatEvent = new IreneChatEvent(Component.text(message), player, moderationResult);
        ireneChatEvent.callEvent();

        if (ireneChatEvent.isCancelled()) {
            return;
        }

        if (!ireneChatEvent.originalModerationResult().shouldBlockMessage() && ireneChatEvent.moderationResult().shouldBlockMessage()) {
            Component moderationMessage = ireneChatEvent.moderationMessage();
            if (moderationMessage != null) {
                if (ireneChatEvent.shouldAddPrefixToModerationMessage)
                    moderationMessage = moderationUtil.messagePrefix.append(moderationMessage);
                player.sendMessage(moderationMessage);
            }
            return;
        } else if (ireneChatEvent.originalModerationResult().shouldBlockMessage()) {
            return;
        }

        if (messageMessaging != null) {
            messageMessaging.sendMessage(renderedOnce, player.getUniqueId(), channel != null ? channel.name() : null);
        }
        logger.normal(renderedOnce);

        // The delete button is only shown to the sender, so the per-viewer render is needed at most once.
        FakeSignedMessage senderMessage = baseMessage;
        if (chatUtil.isEnabled) {
            Component withDeleteButton = renderer.render(player, player.displayName(), renderedOnce, player);
            senderMessage = new FakeSignedMessage(baseMessage, withDeleteButton);
        }

        FakeSignedMessage finalSenderMessage = senderMessage;
        Set<UUID> ignorers = commandManager.getIgnorers(player.getUniqueId());
        boolean skipChannelFilter = channel == null || channelManager == null
                || channelManager.canSkipAudienceFiltering(channel);
        Bukkit.getServer().forEachAudience(audience -> {
            if (audience instanceof Player viewerPlayer) {
                if (!ignorers.isEmpty() && ignorers.contains(viewerPlayer.getUniqueId())) {
                    return;
                }

                if (!skipChannelFilter && !channel.canAudienceSee(player, audience, channelManager.getChannel(viewerPlayer))) {
                    return;
                }
            }

            FakeSignedMessage outgoing = audience instanceof Player viewer && viewer.equals(player)
                    ? finalSenderMessage
                    : baseMessage;
            audience.sendMessage(outgoing, outgoing);
        });
    }
}
