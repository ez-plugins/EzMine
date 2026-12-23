package com.github.ezplugins.ezmine.listener;

import com.github.ezplugins.ezmine.tool.ExtraBlockBreakEvent;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Directional;
import org.bukkit.block.PistonMoveReaction;
import org.bukkit.entity.FallingBlock;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Remembers which blocks players placed, so that placing and mining the same block over and over
 * cannot duplicate it through drop multipliers. The marks are stored in the chunk and survive restarts.
 */
public class PlacedBlockTracker implements Listener {

    private static final int WORDS = 16 * 16 / Long.SIZE;

    private final Map<Integer, NamespacedKey> layerKeys = new HashMap<>();
    private final Plugin plugin;
    private final NamespacedKey fallingKey;

    public PlacedBlockTracker(Plugin plugin) {
        this.plugin = plugin;
        this.fallingKey = new NamespacedKey(plugin, "placed");
    }

    public boolean isPlaced(Block block) {
        long[] bits = this.read(block);
        int index = index(block);
        return bits != null && (bits[index >> 6] & (1L << index)) != 0;
    }

    public void mark(Block block) {
        long[] bits = this.read(block);
        if (bits == null) {
            bits = new long[WORDS];
        }
        int index = index(block);
        if ((bits[index >> 6] & (1L << index)) == 0) {
            bits[index >> 6] |= 1L << index;
            this.data(block).set(this.key(block), PersistentDataType.LONG_ARRAY, bits);
        }
    }

    public void forget(Block block) {
        long[] bits = this.read(block);
        int index = index(block);
        // Only write when something changes, so that untouched chunks are not saved again.
        if (bits == null || (bits[index >> 6] & (1L << index)) == 0) {
            return;
        }
        bits[index >> 6] &= ~(1L << index);
        if (Arrays.stream(bits).allMatch(word -> word == 0L)) {
            this.data(block).remove(this.key(block));
        } else {
            this.data(block).set(this.key(block), PersistentDataType.LONG_ARRAY, bits);
        }
    }

    private long[] read(Block block) {
        long[] bits = this.data(block).get(this.key(block), PersistentDataType.LONG_ARRAY);
        return bits != null && bits.length == WORDS ? bits : null;
    }

    private PersistentDataContainer data(Block block) {
        return block.getChunk().getPersistentDataContainer();
    }

    /** One entry per block layer of the chunk, holding one bit per block: small to store and to copy. */
    private NamespacedKey key(Block block) {
        return this.layerKeys.computeIfAbsent(block.getY(),
            y -> new NamespacedKey(this.plugin, "placed." + y));
    }

    private static int index(Block block) {
        return (block.getZ() & 15) << 4 | (block.getX() & 15);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (event instanceof BlockMultiPlaceEvent multi) {
            for (BlockState state : multi.getReplacedBlockStates()) {
                this.mark(state.getBlock());
            }
            return;
        }
        this.mark(event.getBlockPlaced());
    }

    // MONITOR runs after the mining listener has read the mark.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        // Extra blocks are not necessarily broken; the mining listener forgets those itself.
        if (!(event instanceof ExtraBlockBreakEvent)) {
            this.forget(event.getBlock());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        this.forget(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().forEach(this::forget);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().forEach(this::forget);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFlow(BlockFromToEvent event) {
        Block to = event.getToBlock();
        if (!to.getType().isAir()) {
            this.forget(to);
        }
    }

    // Grown crops, cane, trees and so on are a harvest again, not the block that was placed.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGrow(BlockGrowEvent event) {
        // Forming and spreading have their own handler below.
        if (!(event instanceof BlockFormEvent)) {
            this.forget(event.getBlock());
        }
    }

    // Only new blocks in empty space (cobblestone generators, snow, vines) are natural. Grass spreading
    // over placed dirt or concrete powder hardening is still the block the player placed.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onForm(BlockFormEvent event) {
        this.forgetIfEmpty(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent event) {
        this.forgetIfEmpty(event.getBlock());
    }

    private void forgetIfEmpty(Block block) {
        if (block.getType().isAir() || block.isLiquid()) {
            this.forget(block);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFertilize(BlockFertilizeEvent event) {
        event.getBlocks().forEach(state -> this.forget(state.getBlock()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onStructureGrow(StructureGrowEvent event) {
        event.getBlocks().forEach(state -> this.forget(state.getBlock()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        this.move(event.getBlocks(), facing(event.getBlock()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        this.move(event.getBlocks(), facing(event.getBlock()).getOppositeFace());
    }

    private static BlockFace facing(Block piston) {
        return ((Directional) piston.getBlockData()).getFacing();
    }

    private void move(List<Block> blocks, BlockFace direction) {
        List<Block> destinations = new ArrayList<>();
        List<Block> marked = blocks.stream().filter(this::isPlaced).toList();
        for (Block block : marked) {
            if (block.getPistonMoveReaction() != PistonMoveReaction.BREAK) {
                destinations.add(block.getRelative(direction));
            }
        }
        marked.forEach(this::forget);
        destinations.forEach(this::mark);
    }

    // Sand, gravel and concrete powder keep their mark while falling.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        Block block = event.getBlock();
        if (!(event.getEntity() instanceof FallingBlock falling)) {
            this.forget(block);
        } else if (event.getTo().isAir()) {
            if (this.isPlaced(block)) {
                falling.getPersistentDataContainer().set(this.fallingKey, PersistentDataType.BYTE, (byte) 1);
                this.forget(block);
            }
        } else if (falling.getPersistentDataContainer().has(this.fallingKey, PersistentDataType.BYTE)) {
            this.mark(block);
        }
    }
}
