package com.github.ezplugins.ezmine.listener;

import com.github.ezplugins.ezmine.config.CustomToolDefinition;
import com.github.ezplugins.ezmine.config.MineConfiguration;
import com.github.ezplugins.ezmine.config.OreSearcherSettings;
import com.github.ezplugins.ezmine.config.VeinMinerSettings;
import com.github.ezplugins.ezmine.integration.EzSkillsIntegration;
import com.github.ezplugins.ezmine.integration.LuckyPermsIntegration;
import com.github.ezplugins.ezmine.integration.McMMOIntegration;
import com.github.ezplugins.ezmine.integration.WorldGuardIntegration;
import com.github.ezplugins.ezmine.tool.AreaMineUtil;
import com.github.ezplugins.ezmine.tool.CustomToolManager;
import com.github.ezplugins.ezmine.tool.ExtraBlockBreakEvent;
import com.github.ezplugins.ezmine.tool.VeinMineUtil;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class RankedMiningListener implements Listener {

    private final MineConfiguration configuration;
    private final EzSkillsIntegration ezSkills;
    private final McMMOIntegration mcMMO;
    private final WorldGuardIntegration worldGuard;
    private final LuckyPermsIntegration luckyPermsIntegration;
    private final CustomToolManager customToolManager;
    private final PlacedBlockTracker placedBlocks;
    private final Map<Material, Boolean> blockEntities = new EnumMap<>(Material.class);

    public RankedMiningListener(MineConfiguration configuration,
                                EzSkillsIntegration ezSkills,
                                McMMOIntegration mcMMO,
                                WorldGuardIntegration worldGuard,
                                LuckyPermsIntegration luckyPermsIntegration,
                                CustomToolManager customToolManager,
                                PlacedBlockTracker placedBlocks) {
        this.configuration = configuration;
        this.ezSkills = ezSkills;
        this.mcMMO = mcMMO;
        this.worldGuard = worldGuard;
        this.luckyPermsIntegration = luckyPermsIntegration;
        this.customToolManager = customToolManager;
        this.placedBlocks = placedBlocks;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        // Our own permission checks for extra blocks must not be processed again.
        if (event instanceof ExtraBlockBreakEvent) {
            return;
        }
        if (this.mcMMO != null && this.mcMMO.isPluginPresent() && this.mcMMO.isFakeBlockBreakEvent(event)) {
            return;
        }

        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }

        Block block = event.getBlock();
        String worldName = block.getWorld().getName();
        if (!this.configuration.isWorldEnabled(worldName)) {
            return;
        }

        if (this.worldGuard != null && !this.worldGuard.isMiningAllowed(block.getLocation())) {
            return;
        }

        CustomToolDefinition tool = this.resolveActiveTool(player);
        List<Block> extras = tool == null ? Collections.emptyList() : this.collectExtraBlocks(player, block, tool);
        boolean oreSearcher = tool != null && tool.hasAction("ore-searcher");
        boolean primaryTracked = this.isBoosted(block);
        if (!primaryTracked && extras.isEmpty() && !oreSearcher) {
            return;
        }

        if (oreSearcher) {
            this.showOres(player, block, this.configuration.getOreSearcherSettings());
        }
        if (!primaryTracked && extras.isEmpty()) {
            return;
        }

        Harvest harvest = this.startHarvest(player, block, tool);
        for (Block target : extras) {
            this.harvestExtra(harvest, target);
        }
        if (primaryTracked) {
            this.harvestPrimary(harvest, event);
        }
        this.finishHarvest(harvest, block);
    }

    /** Looks up everything that is the same for all blocks broken by this one swing. */
    private Harvest startHarvest(Player player, Block origin, CustomToolDefinition tool) {
        String worldName = origin.getWorld().getName();
        Collection<String> regions = this.worldGuard != null && this.configuration.usesRegionProfiles()
            ? this.worldGuard.getApplicableRegions(origin.getLocation())
            : Collections.emptyList();

        boolean useEzSkills = this.ezSkills != null && this.ezSkills.isEnabled();
        boolean useMcMMO = !useEzSkills && this.mcMMO != null && this.mcMMO.isEnabled();
        int skillLevel = 0;
        if (useEzSkills) {
            skillLevel = this.ezSkills.getSkillLevel(player, worldName);
        } else if (useMcMMO) {
            skillLevel = this.mcMMO.getSkillLevel(player, worldName);
        }

        return new Harvest(player, worldName, this.configuration.resolveProfileName(worldName, regions),
            skillLevel, useEzSkills || useMcMMO, this.resolveLuckPermsGroup(player),
            tool != null && tool.hasAction("auto-smelt"));
    }

    private void harvestExtra(Harvest harvest, Block target) {
        if (this.worldGuard != null && !this.worldGuard.isMiningAllowed(target.getLocation())) {
            return;
        }
        boolean placed = this.placedBlocks.isPlaced(target);
        if (!this.isBreakable(target) || !this.mayBreak(harvest.player, target)) {
            return;
        }
        if (!this.isBoosted(target)) {
            // Untracked blocks and block entities keep vanilla drops (and container contents).
            target.breakNaturally(harvest.held);
            this.placedBlocks.forget(target);
            return;
        }
        Material material = target.getType();
        MineConfiguration.AppliedSettings settings = this.settingsFor(harvest, material, placed);
        Collection<ItemStack> drops = target.getDrops(harvest.toolFor(settings), harvest.player);
        if (drops.isEmpty()) {
            return;
        }
        this.collectDrops(harvest, material, drops, settings);
        target.setType(Material.AIR);
        this.placedBlocks.forget(target);
        harvest.reward(material, settings.experienceMultiplier());
    }

    private void harvestPrimary(Harvest harvest, BlockBreakEvent event) {
        Block block = event.getBlock();
        Material material = block.getType();
        MineConfiguration.AppliedSettings settings =
            this.settingsFor(harvest, material, this.placedBlocks.isPlaced(block));

        // Without a bonus, leave the drops to the server: cheaper, and other plugins still see them.
        boolean vanillaDrops = settings.dropMultiplier() == 1.0D && !settings.autoSmelt()
            && !harvest.smeltOverride && harvest.toolFor(settings) == harvest.held;
        if (vanillaDrops && settings.experienceMultiplier() == 1.0D && !this.hasSkillRewards()) {
            return;
        }

        Collection<ItemStack> drops = block.getDrops(harvest.toolFor(settings), harvest.player);
        if (drops.isEmpty()) {
            return;
        }
        if (!vanillaDrops && event.isDropItems()) {
            event.setDropItems(false);
            this.collectDrops(harvest, material, drops, settings);
        }
        harvest.reward(material, settings.experienceMultiplier());
        event.setExpToDrop((int) Math.max(0, Math.round(event.getExpToDrop() * settings.experienceMultiplier())));
    }

    private MineConfiguration.AppliedSettings settingsFor(Harvest harvest, Material material, boolean placed) {
        MineConfiguration.AppliedSettings settings = harvest.settings.computeIfAbsent(material,
            type -> this.configuration.resolveSettings(harvest.player, type, harvest.skillLevel,
                harvest.enforceSkill, harvest.profileName, harvest.luckPermsGroup));
        return placed ? settings.withoutBonus() : settings;
    }

    private void collectDrops(Harvest harvest, Material source, Collection<ItemStack> drops,
                              MineConfiguration.AppliedSettings settings) {
        for (ItemStack drop : drops) {
            ItemStack processed = this.processDrop(drop, source, settings, harvest.smeltOverride);
            if (processed != null) {
                harvest.add(processed);
            }
        }
    }

    /** Drops everything as full stacks, so a big vein does not leave dozens of item entities behind. */
    private void finishHarvest(Harvest harvest, Block origin) {
        for (ItemStack stack : harvest.drops) {
            int remaining = stack.getAmount();
            int stackSize = Math.max(1, stack.getMaxStackSize());
            while (remaining > 0) {
                ItemStack part = stack.clone();
                part.setAmount(Math.min(remaining, stackSize));
                remaining -= part.getAmount();
                origin.getWorld().dropItemNaturally(origin.getLocation(), part);
            }
        }
        harvest.rewards.forEach((reward, blocks) -> this.awardSkillExperience(
            harvest.player, harvest.worldName, reward.material(), reward.multiplier(), blocks));
    }

    /** The held custom tool, or null when there is none or its abilities are toggled off. */
    private CustomToolDefinition resolveActiveTool(Player player) {
        if (this.customToolManager == null || !this.customToolManager.isEnabled(player.getUniqueId())) {
            return null;
        }
        return this.configuration.getCustomToolConfiguration().match(player.getInventory().getItemInMainHand());
    }

    private List<Block> collectExtraBlocks(Player player, Block origin, CustomToolDefinition tool) {
        Set<Block> extras = new LinkedHashSet<>();
        if (tool.hasAction("3x3")) {
            BlockFace face = BlockFace.UP;
            if (this.customToolManager.isVertical(player.getUniqueId())) {
                // Upright square facing the player.
                BlockFace facing = player.getFacing();
                face = facing == BlockFace.EAST || facing == BlockFace.WEST ? BlockFace.EAST : BlockFace.NORTH;
            }
            extras.addAll(AreaMineUtil.square3x3(origin, face));
        }
        VeinMinerSettings veinSettings = this.configuration.getVeinMinerSettings();
        if (tool.hasAction("vein-miner") && veinSettings.enabled()) {
            extras.addAll(VeinMineUtil.findVein(origin, veinSettings.maxBlocks()));
        }
        extras.remove(origin);
        return new ArrayList<>(extras);
    }

    private boolean isBoosted(Block block) {
        Material material = block.getType();
        // Block entities (chests, shulker boxes, ...) are never multiplied: that would duplicate contents.
        // Reading a block state is costly and the answer depends only on the material, so remember it.
        return this.configuration.isTracked(material)
            && !this.blockEntities.computeIfAbsent(material, type -> block.getState() instanceof TileState);
    }

    private boolean isBreakable(Block block) {
        Material type = block.getType();
        return !type.isAir() && !block.isLiquid() && type.getHardness() >= 0;
    }

    /** Lets protection and logging plugins veto every extra block. */
    private boolean mayBreak(Player player, Block block) {
        BlockBreakEvent check = new ExtraBlockBreakEvent(block, player);
        Bukkit.getPluginManager().callEvent(check);
        return !check.isCancelled();
    }

    private boolean hasSkillRewards() {
        return (this.ezSkills != null && this.ezSkills.hasExperienceRewards())
            || (this.mcMMO != null && this.mcMMO.hasExperienceRewards());
    }

    private void awardSkillExperience(Player player, String worldName, Material material,
                                      double multiplier, int blocks) {
        if (this.ezSkills != null && this.ezSkills.hasExperienceRewards()) {
            this.ezSkills.awardExperience(player, worldName, material, multiplier, blocks);
        } else if (this.mcMMO != null && this.mcMMO.hasExperienceRewards()) {
            this.mcMMO.awardExperience(player, worldName, material, multiplier, blocks);
        }
    }

    private ItemStack removeFortune(ItemStack tool) {
        ItemStack clone = tool.clone();
        clone.removeEnchantment(Enchantment.FORTUNE);
        return clone;
    }

    private ItemStack processDrop(
            ItemStack originalDrop, Material sourceMaterial,
            MineConfiguration.AppliedSettings settings, boolean autoSmeltOverride) {
        if (originalDrop == null) {
            return null;
        }

        ItemStack clone = originalDrop.clone();
        int adjustedAmount = (int) Math.max(0, Math.round(clone.getAmount() * settings.dropMultiplier()));
        if (adjustedAmount <= 0) {
            return null;
        }
        clone.setAmount(adjustedAmount);

        if (settings.autoSmelt() || autoSmeltOverride) {
            Material smeltedType = this.configuration.resolveAutoSmeltResult(clone.getType(), sourceMaterial);
            if (smeltedType != null) {
                clone.setType(smeltedType);
            }
        }

        return clone;
    }

    private void showOres(Player player, Block origin, OreSearcherSettings settings) {
        if (settings == null || !settings.enabled()
            || !this.customToolManager.tryOreSearch(player.getUniqueId(), settings.cooldownMillis())) {
            return;
        }

        List<Location> matches = this.findOres(origin, settings);
        if (matches.isEmpty()) {
            return;
        }

        // Ores are usually buried, so each hint is a short trail right in front of the player's eyes
        // that points towards the ore. Only the miner sees and hears it.
        Location eyes = player.getEyeLocation();
        for (Location target : matches) {
            Vector direction = target.toVector().subtract(eyes.toVector());
            if (direction.lengthSquared() < 0.01D) {
                continue;
            }
            direction.normalize();
            for (double traveled = 1.2D; traveled <= settings.particleDistance(); traveled += 0.2D) {
                Location point = eyes.clone().add(direction.clone().multiply(traveled));
                player.spawnParticle(settings.particle(), point, settings.particleCount(), 0.02D, 0.02D, 0.02D, 0.0D);
            }
            player.playSound(target, Sound.BLOCK_NOTE_BLOCK_BELL, 1.0f, 2.0f);
        }
    }

    /** The nearest target blocks, looking outwards from the origin and stopping once there are enough. */
    private List<Location> findOres(Block origin, OreSearcherSettings settings) {
        World world = origin.getWorld();
        List<Location> matches = new ArrayList<>(settings.maxResults());
        for (int[] offset : settings.searchOffsets()) {
            int x = origin.getX() + offset[0];
            int y = origin.getY() + offset[1];
            int z = origin.getZ() + offset[2];
            // Never load chunks just to look for ores.
            if (y < world.getMinHeight() || y >= world.getMaxHeight() || !world.isChunkLoaded(x >> 4, z >> 4)) {
                continue;
            }
            if (settings.isTarget(world.getType(x, y, z))) {
                matches.add(new Location(world, x + 0.5D, y + 0.5D, z + 0.5D));
                if (matches.size() >= settings.maxResults()) {
                    break;
                }
            }
        }
        return matches;
    }

    private String resolveLuckPermsGroup(Player player) {
        if (this.luckyPermsIntegration == null || !this.luckyPermsIntegration.isEnabled()) {
            return null;
        }
        return this.luckyPermsIntegration.getPrimaryGroup(player).orElse(null);
    }

    private record Reward(Material material, double multiplier) {
    }

    /** One swing of the pickaxe: the player's circumstances plus what has been collected so far. */
    private final class Harvest {
        private final Player player;
        private final String worldName;
        private final String profileName;
        private final int skillLevel;
        private final boolean enforceSkill;
        private final String luckPermsGroup;
        private final boolean smeltOverride;
        private final ItemStack held;
        private ItemStack withoutFortune;
        private final Map<Material, MineConfiguration.AppliedSettings> settings = new EnumMap<>(Material.class);
        private final List<ItemStack> drops = new ArrayList<>();
        private final Map<Reward, Integer> rewards = new HashMap<>();

        private Harvest(Player player, String worldName, String profileName, int skillLevel,
                        boolean enforceSkill, String luckPermsGroup, boolean smeltOverride) {
            this.player = player;
            this.worldName = worldName;
            this.profileName = profileName;
            this.skillLevel = skillLevel;
            this.enforceSkill = enforceSkill;
            this.luckPermsGroup = luckPermsGroup;
            this.smeltOverride = smeltOverride;
            this.held = player.getInventory().getItemInMainHand();
        }

        /** The held item, or a copy without fortune when the rank does not allow it. */
        private ItemStack toolFor(MineConfiguration.AppliedSettings applied) {
            if (applied.fortuneEnabled() || !this.held.containsEnchantment(Enchantment.FORTUNE)) {
                return this.held;
            }
            if (this.withoutFortune == null) {
                this.withoutFortune = RankedMiningListener.this.removeFortune(this.held);
            }
            return this.withoutFortune;
        }

        private void add(ItemStack stack) {
            for (ItemStack existing : this.drops) {
                if (existing.isSimilar(stack)) {
                    existing.setAmount(existing.getAmount() + stack.getAmount());
                    return;
                }
            }
            this.drops.add(stack);
        }

        private void reward(Material material, double multiplier) {
            this.rewards.merge(new Reward(material, multiplier), 1, Integer::sum);
        }
    }
}
