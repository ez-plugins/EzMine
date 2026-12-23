package com.github.ezplugins.ezmine.listener;

import com.github.ezplugins.ezmine.config.CustomToolConfiguration;
import com.github.ezplugins.ezmine.config.CustomToolDefinition;
import com.github.ezplugins.ezmine.tool.CustomToolManager;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class CustomToolListener implements Listener {

    private final CustomToolConfiguration configuration;
    private final CustomToolManager toolManager;

    public CustomToolListener(CustomToolConfiguration configuration, CustomToolManager toolManager) {
        this.configuration = configuration;
        this.toolManager = toolManager;
    }

    // Not ignoreCancelled: Bukkit reports right-clicks in the air as already cancelled.
    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (!this.configuration.isEnabled() || event.getHand() != EquipmentSlot.HAND
            || (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK)) {
            return;
        }

        CustomToolDefinition definition = this.configuration.match(event.getItem());
        if (definition == null || definition.getActions().isEmpty()) {
            return;
        }

        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();
        event.setCancelled(true);

        if (player.isSneaking() && definition.hasAction("3x3")) {
            boolean vertical = this.toolManager.toggleVertical(playerId);
            player.sendMessage(ChatColor.AQUA + "3x3 mining direction: "
                + (vertical ? ChatColor.LIGHT_PURPLE + "Vertical" : ChatColor.YELLOW + "Horizontal"));
            return;
        }

        boolean enabled = this.toolManager.toggle(playerId);
        List<String> actions = new ArrayList<>(definition.getActions());
        Collections.sort(actions);
        player.sendMessage((enabled ? ChatColor.GREEN + "Enabled: " : ChatColor.YELLOW + "Disabled: ")
            + ChatColor.AQUA + String.join(ChatColor.GRAY + ", " + ChatColor.AQUA, actions));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemHeld(PlayerItemHeldEvent event) {
        if (!this.configuration.isEnabled()) {
            return;
        }

        Player player = event.getPlayer();
        this.toolManager.resetToggle(player.getUniqueId());
        CustomToolDefinition definition =
            this.configuration.match(player.getInventory().getItem(event.getNewSlot()));
        if (definition == null || definition.getActions().isEmpty()) {
            return;
        }

        List<String> actions = new ArrayList<>(definition.getActions());
        Collections.sort(actions);
        player.sendMessage(ChatColor.GOLD + "EzMine tool active: "
            + ChatColor.AQUA + String.join(ChatColor.GRAY + ", " + ChatColor.AQUA, actions));
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        this.toolManager.clear(event.getPlayer().getUniqueId());
    }
}
