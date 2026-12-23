package com.github.ezplugins.ezmine.shop;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;

/** Marks an inventory as a shop screen and remembers what each of its buttons does. */
public class CustomToolShopHolder implements InventoryHolder {

    /** What a button does. */
    enum Kind { TOOL, CONFIRM, BACK, CLOSE }

    /** A clickable slot, with the tool and price it was showing when the screen was built. */
    record Button(Kind kind, String toolId, double price) {
    }

    private final Map<Integer, Button> buttons = new HashMap<>();
    private Inventory inventory;

    void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return this.inventory;
    }

    void addButton(int slot, Button button) {
        this.buttons.put(slot, button);
    }

    Button button(int slot) {
        return this.buttons.get(slot);
    }

    boolean hasTools() {
        return this.buttons.values().stream().anyMatch(button -> button.kind() == Kind.TOOL);
    }
}
