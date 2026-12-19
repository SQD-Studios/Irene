package net.chamosmp.irene.listeners;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import net.chamosmp.irene.IrenePlugin;
import net.chamosmp.irene.channels.ChannelManager;
import net.chamosmp.irene.commands.CommandManager;
import net.chamosmp.irene.messaging.MessageMessaging;
import net.chamosmp.irene.util.ChatLoggerUtil;
import net.chamosmp.irene.util.ChatUtil;
import net.chamosmp.irene.util.LuckPermsUtil;
import net.chamosmp.irene.util.ModerationUtil;
import org.bukkit.Bukkit;
import org.geysermc.floodgate.api.FloodgateApi;
import org.jetbrains.annotations.Nullable;

public class GeyserChatListener extends ChatReportListener {

    private static final FloodgateApi api = FloodgateApi.getInstance();

    public GeyserChatListener(IrenePlugin plugin, ChatLoggerUtil logger, LuckPermsUtil luckPermsUtil, ChatUtil chatUtil,
                              CommandManager commandManager, @Nullable MessageMessaging messageMessaging,
                              ModerationUtil moderationUtil, @Nullable ChannelManager channelManager) {
        super(plugin, logger, luckPermsUtil, chatUtil, true, commandManager, messageMessaging, moderationUtil, channelManager);

        if (Bukkit.getServer().isEnforcingSecureProfiles()) {
            PacketEvents.getAPI().getEventManager().registerListener(this, PacketListenerPriority.LOW);
        }
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (!api.isFloodgatePlayer(event.getUser().getUUID())) return;
        super.onPacketReceive(event);
    }
}
