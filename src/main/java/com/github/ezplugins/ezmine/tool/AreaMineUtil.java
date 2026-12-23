package com.github.ezplugins.ezmine.tool;

import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

import java.util.ArrayList;
import java.util.List;

public final class AreaMineUtil {

    private AreaMineUtil() {
    }

    /**
     * Returns the eight blocks surrounding the center in a 3x3 square. UP/DOWN gives a horizontal
     * square, NORTH/SOUTH an upright X/Y square and EAST/WEST an upright Z/Y square.
     */
    public static List<Block> square3x3(Block center, BlockFace face) {
        List<Block> blocks = new ArrayList<>(8);
        if (center == null) {
            return blocks;
        }
        for (int a = -1; a <= 1; a++) {
            for (int b = -1; b <= 1; b++) {
                if (a == 0 && b == 0) {
                    continue;
                }
                if (face == BlockFace.NORTH || face == BlockFace.SOUTH) {
                    blocks.add(center.getRelative(a, b, 0));
                } else if (face == BlockFace.EAST || face == BlockFace.WEST) {
                    blocks.add(center.getRelative(0, b, a));
                } else {
                    blocks.add(center.getRelative(a, 0, b));
                }
            }
        }
        return blocks;
    }
}
