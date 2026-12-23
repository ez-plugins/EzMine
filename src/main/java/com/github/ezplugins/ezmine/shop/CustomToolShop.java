package com.github.ezplugins.ezmine.shop;

import com.github.ezplugins.ezmine.EzMine;
import com.github.ezplugins.ezmine.config.CustomToolConfiguration;
import com.github.ezplugins.ezmine.config.CustomToolDefinition;
import com.github.ezplugins.ezmine.config.CustomToolShopSettings;
import com.github.ezplugins.ezmine.integration.VaultIntegration;
import com.google.common.collect.LinkedHashMultimap;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The pickaxe shop: an overview of the tools, a confirmation screen for paid ones and the purchase.
 */
public class CustomToolShop {

    private static final int ROW = 9;
    private static final int CONFIRM_SIZE = 3 * ROW;
    private static final int CONFIRM_SLOT = 11;
    private static final int PREVIEW_SLOT = 13;
    private static final int BACK_SLOT = 15;

    private final EzMine plugin;

    public CustomToolShop(EzMine plugin) {
        this.plugin = plugin;
    }

    /** Opens the shop, or returns false when there is nothing to sell. */
    public boolean open(Player player) {
        CustomToolConfiguration configuration = this.configuration();
        CustomToolShopSettings settings = configuration.getShopSettings();
        CustomToolShopHolder holder = new CustomToolShopHolder();
        Inventory inventory = Bukkit.createInventory(holder, settings.getRows() * ROW, settings.getTitle());
        holder.setInventory(inventory);

        for (CustomToolDefinition definition : configuration.getTools().values()) {
            if (!definition.isShopVisible()) {
                continue;
            }
            int slot = freeSlot(inventory, definition.getShopSlot());
            if (slot == -1) {
                break;
            }
            inventory.setItem(slot, this.toolIcon(player, definition, true));
            holder.addButton(slot, new CustomToolShopHolder.Button(
                CustomToolShopHolder.Kind.TOOL, definition.getId(), definition.getShopCost()));
        }
        if (!holder.hasTools()) {
            return false;
        }

        this.addControls(player, holder);
        fill(inventory, settings.getFiller());
        player.openInventory(inventory);
        return true;
    }

    /** Balance and close button go in the bottom row, wherever no tool was configured. */
    private void addControls(Player player, CustomToolShopHolder holder) {
        Inventory inventory = holder.getInventory();
        if (inventory.getSize() < 2 * ROW) {
            return;
        }
        int bottom = inventory.getSize() - ROW;
        Economy economy = this.economy();
        if (economy != null && inventory.getItem(bottom + 4) == null) {
            inventory.setItem(bottom + 4, icon(Material.GOLD_INGOT, ChatColor.GOLD + "Your balance",
                ChatColor.YELLOW + this.price(economy.getBalance(player))));
        }
        if (inventory.getItem(bottom + 8) == null) {
            inventory.setItem(bottom + 8, icon(Material.BARRIER, ChatColor.RED + "Close"));
            holder.addButton(bottom + 8,
                new CustomToolShopHolder.Button(CustomToolShopHolder.Kind.CLOSE, null, 0.0D));
        }
    }

    private void openConfirmation(Player player, CustomToolDefinition definition) {
        CustomToolShopSettings settings = this.configuration().getShopSettings();
        CustomToolShopHolder holder = new CustomToolShopHolder();
        Inventory inventory = Bukkit.createInventory(holder, CONFIRM_SIZE, ChatColor.DARK_GRAY + "Confirm purchase");
        holder.setInventory(inventory);

        double cost = definition.getShopCost();
        inventory.setItem(CONFIRM_SLOT, icon(Material.LIME_CONCRETE, ChatColor.GREEN + "Confirm",
            ChatColor.GRAY + "Pay " + ChatColor.GOLD + this.price(cost)));
        holder.addButton(CONFIRM_SLOT,
            new CustomToolShopHolder.Button(CustomToolShopHolder.Kind.CONFIRM, definition.getId(), cost));
        inventory.setItem(PREVIEW_SLOT, this.toolIcon(player, definition, false));
        inventory.setItem(BACK_SLOT, icon(Material.RED_CONCRETE, ChatColor.RED + "Back"));
        holder.addButton(BACK_SLOT,
            new CustomToolShopHolder.Button(CustomToolShopHolder.Kind.BACK, null, 0.0D));
        fill(inventory, settings.getFiller());
        player.openInventory(inventory);
    }

    /** Handles a click on a shop screen. */
    public void click(Player player, CustomToolShopHolder holder, int slot) {
        CustomToolShopHolder.Button button = holder.button(slot);
        CustomToolConfiguration configuration = this.configuration();
        if (button == null || !configuration.isEnabled() || !configuration.getShopSettings().isEnabled()) {
            return;
        }

        switch (button.kind()) {
            case CLOSE -> this.nextTick(player, player::closeInventory);
            case BACK -> this.nextTick(player, () -> this.open(player));
            default -> {
                CustomToolDefinition definition = configuration.getTool(button.toolId());
                // A reload may have changed the price since this screen was drawn.
                if (definition == null || definition.getShopCost() != button.price()) {
                    this.nextTick(player, () -> this.open(player));
                    return;
                }
                if (!this.canBuy(player, definition)) {
                    player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0F, 1.0F);
                } else if (button.kind() == CustomToolShopHolder.Kind.TOOL && definition.getShopCost() > 0.0D
                        && configuration.getShopSettings().isConfirmPurchase()) {
                    this.nextTick(player, () -> this.openConfirmation(player, definition));
                } else if (this.purchase(player, definition)) {
                    this.nextTick(player, () -> this.open(player));
                }
            }
        }
    }

    /** Checks everything that can stop a purchase, and tells the player what it is. */
    private boolean canBuy(Player player, CustomToolDefinition definition) {
        double cost = definition.getShopCost();
        if (cost > 0.0D) {
            Economy economy = this.economy();
            if (economy == null) {
                player.sendMessage(ChatColor.RED + "Vault economy is required to buy this tool.");
                return false;
            }
            if (!economy.has(player, cost)) {
                player.sendMessage(ChatColor.RED + "You do not have enough funds (" + this.price(cost) + " required).");
                return false;
            }
        }
        if (player.getInventory().firstEmpty() == -1) {
            player.sendMessage(ChatColor.RED + "Your inventory is full.");
            return false;
        }
        return true;
    }

    private boolean purchase(Player player, CustomToolDefinition definition) {
        double cost = definition.getShopCost();
        if (cost > 0.0D) {
            if (!this.economy().withdrawPlayer(player, cost).transactionSuccess()) {
                player.sendMessage(ChatColor.RED + "Failed to process payment. Please try again.");
                return false;
            }
            player.sendMessage(ChatColor.YELLOW + "Charged " + ChatColor.GOLD + this.price(cost) + ".");
        }

        player.getInventory().addItem(
            definition.createItemStack(this.plugin.getMineConfiguration().getCustomTextureSettings()));
        player.sendMessage(ChatColor.GREEN + "You received the EzMine tool '" + definition.getId() + "'.");
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7F, 1.4F);
        return true;
    }

    private ItemStack toolIcon(Player player, CustomToolDefinition definition, boolean forSale) {
        ItemStack item = definition.createItemStack(this.plugin.getMineConfiguration().getCustomTextureSettings());
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }

        List<String> lore = new ArrayList<>(definition.getLore());
        if (!definition.getActions().isEmpty()) {
            lore.add("");
            lore.add(ChatColor.WHITE + "Abilities");
            definition.getActions().stream().sorted().forEach(action ->
                lore.add(ChatColor.DARK_AQUA + "\u2022 " + ChatColor.AQUA + describe(action)));
        }

        if (forSale) {
            lore.add("");
            double cost = definition.getShopCost();
            Economy economy = this.economy();
            boolean affordable = cost <= 0.0D || (economy != null && economy.has(player, cost));
            lore.add(cost <= 0.0D ? ChatColor.GREEN + "Free"
                : ChatColor.GRAY + "Price: " + (affordable ? ChatColor.GOLD : ChatColor.RED) + this.price(cost));
            if (Arrays.stream(player.getInventory().getContents()).anyMatch(definition::matches)) {
                lore.add(ChatColor.DARK_GREEN + "\u2714 You already have this");
            }
            if (affordable) {
                lore.add(ChatColor.YELLOW + (cost > 0.0D ? "Click to buy" : "Click to claim"));
            } else {
                lore.add(ChatColor.RED + (economy == null ? "No economy available" : "You cannot afford this"));
            }
        }

        meta.setLore(lore);
        // An explicit empty set of modifiers is needed for the attack damage lines to stay hidden.
        meta.setAttributeModifiers(LinkedHashMultimap.create());
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        return item;
    }

    private static String describe(String action) {
        return switch (action) {
            case "3x3" -> "Mines a 3x3 area";
            case "auto-smelt" -> "Smelts ores as you mine";
            case "ore-searcher" -> "Points to nearby ores";
            case "vein-miner" -> "Mines whole veins";
            default -> Arrays.stream(action.split("-")).collect(Collectors.joining(" "));
        };
    }

    private static ItemStack icon(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            meta.setLore(Arrays.asList(lore));
            item.setItemMeta(meta);
        }
        return item;
    }

    private static void fill(Inventory inventory, Material material) {
        if (material == null || material.isAir()) {
            return;
        }
        ItemStack filler = icon(material, " ");
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            if (inventory.getItem(slot) == null) {
                inventory.setItem(slot, filler);
            }
        }
    }

    /** The configured slot, or the first free one when it is unset or taken; -1 when the shop is full. */
    private static int freeSlot(Inventory inventory, int preferred) {
        if (preferred >= 0 && preferred < inventory.getSize() && inventory.getItem(preferred) == null) {
            return preferred;
        }
        return inventory.firstEmpty();
    }

    private Economy economy() {
        VaultIntegration vault = this.plugin.getVaultIntegration();
        return this.configuration().getShopSettings().isVaultEnabled() && vault.isEnabled()
            ? vault.getEconomy() : null;
    }

    private String price(double amount) {
        return new DecimalFormat("#,##0.##").format(amount) + " "
            + this.configuration().getShopSettings().getCurrencyName();
    }

    private CustomToolConfiguration configuration() {
        return this.plugin.getMineConfiguration().getCustomToolConfiguration();
    }

    // Opening or closing an inventory from inside its own click event is not safe.
    private void nextTick(Player player, Runnable task) {
        Bukkit.getScheduler().runTask(this.plugin, () -> {
            if (player.isOnline()) {
                task.run();
            }
        });
    }
}
