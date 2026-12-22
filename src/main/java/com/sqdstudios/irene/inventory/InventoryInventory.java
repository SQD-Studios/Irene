package com.sqdstudios.irene.inventory;

import com.sqdstudios.sqdlib.paper.chamogui.listener.GuiListener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.jspecify.annotations.NullMarked;

@NullMarked
public class InventoryInventory implements GuiListener.ChamoGui {

    private Inventory inventory;

    @Override
    public void handleClick(InventoryClickEvent event) {

    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
