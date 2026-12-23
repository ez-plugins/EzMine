package com.github.ezplugins.ezmine.listener;

import com.github.ezplugins.ezmine.shop.CustomToolShop;
import com.github.ezplugins.ezmine.shop.CustomToolShopHolder;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

public class CustomToolShopListener implements Listener {

    private final CustomToolShop shop;

    public CustomToolShopListener(CustomToolShop shop) {
        this.shop = shop;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof CustomToolShopHolder holder)) {
            return;
        }

        event.setCancelled(true);

        // Only plain clicks on the shop itself buy anything, not number keys or dropping.
        if (event.getWhoClicked() instanceof Player player
                && (event.isLeftClick() || event.isRightClick())
                && event.getRawSlot() >= 0 && event.getRawSlot() < event.getInventory().getSize()) {
            this.shop.click(player, holder, event.getRawSlot());
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof CustomToolShopHolder) {
            event.setCancelled(true);
        }
    }
}
