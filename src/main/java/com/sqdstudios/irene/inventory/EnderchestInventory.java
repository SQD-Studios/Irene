package com.sqdstudios.irene.inventory;

import com.sqdstudios.sqdlib.paper.chamogui.listener.GuiListener;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.NullMarked;

@NullMarked
public class EnderchestInventory implements GuiListener.ChamoGui {

    private final Inventory inventory;

    public EnderchestInventory(Player player) {
        this.inventory = Bukkit.createInventory(
                this,
                player.getEnderChest().getSize(),
                Component.text(player.getName() + "'s Enderchest").color(NamedTextColor.DARK_GRAY)
        );

        int current = 0;
        for (ItemStack item : player.getEnderChest().getContents()) {
            if (item != null)
                inventory.setItem(current, item);
            current++;
        }
    }

    public void open(Player player) {
        player.openInventory(inventory);
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
