package com.sqdstudios.irene.commands;

import com.sqdstudios.sqdlib.paper.util.ColorUtil;
import net.strokkur.commands.Command;
import net.strokkur.commands.Executes;
import net.strokkur.commands.paper.Executor;
import net.strokkur.commands.permission.Permission;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Command("toggleping")
@Permission("irene.pingtoggle")
public class PingToggleCommand {

    private static final Map<UUID, Boolean> PING_STATES = new ConcurrentHashMap<>();
    public static volatile NamespacedKey PING_PDC;
    private final Plugin plugin;

    public PingToggleCommand(Plugin plugin) {
        this.plugin = plugin;

        init(plugin);
    }

    public static void init(Plugin plugin) {
        if (PING_PDC == null) {
            PING_PDC = new NamespacedKey(plugin, "pings_enabled");
        }
    }

    /**
     * Warms the cache on join.
     */
    public static void load(Player player) {
        if (PING_PDC == null) {
            return;
        }
        Boolean value = player.getPersistentDataContainer().get(PING_PDC, PersistentDataType.BOOLEAN);
        PING_STATES.put(player.getUniqueId(), value != null && value);
    }

    public static boolean isPingEnabled(Player player) {
        Boolean cached = PING_STATES.get(player.getUniqueId());
        if (cached != null) {
            return cached;
        }
        if (PING_PDC == null) {
            return false;
        }
        Boolean value = player.getPersistentDataContainer().get(PING_PDC, PersistentDataType.BOOLEAN);
        boolean enabled = value != null && value;
        PING_STATES.put(player.getUniqueId(), enabled);
        return enabled;
    }

    public static void unload(UUID uuid) {
        PING_STATES.remove(uuid);
    }

    @Executes
    public void execute(@Executor Player sender) {
        if (!sender.getPersistentDataContainer().has(PING_PDC, PersistentDataType.BOOLEAN)) {
            sender.getPersistentDataContainer().set(PING_PDC, PersistentDataType.BOOLEAN, false);
        }

        boolean currentStatus = Boolean.TRUE.equals(sender.getPersistentDataContainer().get(PING_PDC, PersistentDataType.BOOLEAN));
        boolean newStatus = !currentStatus;
        sender.getPersistentDataContainer().set(PING_PDC, PersistentDataType.BOOLEAN, newStatus);
        PING_STATES.put(sender.getUniqueId(), newStatus);

        sender.sendMessage(ColorUtil.parse(
                plugin.getConfig().getString("pings.toggle-ping.toggle-message", "")
        ));
    }
}
