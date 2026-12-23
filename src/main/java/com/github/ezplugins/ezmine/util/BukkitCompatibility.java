package com.github.ezplugins.ezmine.util;

import org.bukkit.Material;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

public final class BukkitCompatibility {

    private static final Method MATCH_MATERIAL_WITH_FLAG;
    private static final Method MATCH_MATERIAL_SIMPLE;

    static {
        Method matchWithFlag = null;
        Method matchSimple = null;
        try {
            matchWithFlag = Material.class.getMethod("matchMaterial", String.class, boolean.class);
        } catch (NoSuchMethodException ignored) {
            // Older Bukkit versions do not expose the boolean overload.
        }
        try {
            matchSimple = Material.class.getMethod("matchMaterial", String.class);
        } catch (NoSuchMethodException ignored) {
            // Fallback to Material#getMaterial in matchMaterial method.
        }
        MATCH_MATERIAL_WITH_FLAG = matchWithFlag;
        MATCH_MATERIAL_SIMPLE = matchSimple;
    }

    private BukkitCompatibility() {
    }

    public static Material matchMaterial(String name) {
        if (name == null || name.trim().isEmpty()) {
            return null;
        }

        try {
            if (MATCH_MATERIAL_WITH_FLAG != null) {
                return (Material) MATCH_MATERIAL_WITH_FLAG.invoke(null, name, false);
            }
            if (MATCH_MATERIAL_SIMPLE != null) {
                return (Material) MATCH_MATERIAL_SIMPLE.invoke(null, name);
            }
        } catch (IllegalAccessException | InvocationTargetException ignored) {
            // Fall through to legacy resolution.
        }

        return Material.getMaterial(name);
    }
}
