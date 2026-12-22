package com.sqdstudios.irene.inventory;

import com.sqdstudios.sqdlib.paper.chamogui.listener.GuiListener;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.jspecify.annotations.NullMarked;

@NullMarked
public class InventoryInventory implements GuiListener.ChamoGui {

    private final Inventory inventory;

    public InventoryInventory(Player player) {
        inventory = Bukkit.createInventory(
                this, 54, Component.text(player.getName() + "'s Inventory").color(NamedTextColor.DARK_GRAY)
        );

        PlayerInventory playerInventory = player.getInventory();
        inventory.setItem(0, playerInventory.getHelmet());
        inventory.setItem(1, playerInventory.getChestplate());
        inventory.setItem(2, playerInventory.getLeggings());
        inventory.setItem(3, playerInventory.getBoots());

        inventory.setItem(5, playerInventory.getItemInOffHand());

        int current = 18;
        for (ItemStack item : playerInventory.getContents()) {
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
