package com.sqdstudios.irene.util;

import com.google.common.base.Strings;
import com.sqdstudios.irene.IrenePlugin;
import com.sqdstudios.sqdlib.paper.dialog.SimpleDialog;
import com.sqdstudios.sqdlib.paper.util.ColorUtil;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.chat.SignedMessage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;

public class DeleteMessageUtil {

    private final IrenePlugin plugin;
    public volatile boolean isEnabled;

    private volatile Component deleteButtonTemplate = Component.empty();

    public DeleteMessageUtil(IrenePlugin plugin) {
        this.plugin = plugin;
        init();
    }

    public static void deleteAllChat() {
        Bukkit.getOnlinePlayers().forEach(player -> player.sendMessage(ColorUtil.parse(Strings.repeat(" <br>", 100))));
    }

    private void init() {
        this.isEnabled = plugin.getConfig().getBoolean("deletions.enabled", false);
        this.deleteButtonTemplate = ColorUtil.parse(
                plugin.getConfig().getString(
                        "deletions.delete-button",
                        "<b><dark_gray>[</dark_gray><red>X</red><dark_gray>]</dark_gray></b>"
                )
        );
    }

    public @NonNull Component createDeleteButton(SignedMessage messageSignature, Player player, Audience viewer) {
        if (!isEnabled) return Component.empty();
        if (!player.equals(viewer)) return Component.empty();

        Component deleteButton = deleteButtonTemplate.clickEvent(ClickEvent.callback(i -> {
            if (i.equals(player)) {
                if (!plugin.getConfig().getBoolean("deletions.use-dialog", true)) {
                    Bukkit.getServer().deleteMessage(messageSignature);
                } else {
                    SimpleDialog.getYesNo(ColorUtil.parse("Are you sure you want to delete the message?"), player, yes -> {
                        if (yes) {
                            Bukkit.getServer().deleteMessage(messageSignature);
                        }
                    });
                }
            }
        }));

        return Component.space().append(deleteButton);
    }

    public void reload() {
        init();
    }
}
