package com.github.ezplugins.ezmine.tool;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;

/**
 * Asks other plugins whether an extra block (3x3 or vein mining) may be broken. It reaches every
 * BlockBreakEvent listener; EzMine uses the type to recognise its own question.
 */
public class ExtraBlockBreakEvent extends BlockBreakEvent {

    public ExtraBlockBreakEvent(Block block, Player player) {
        super(block, player);
    }
}
