/*
 * WorldGuard, a suite of tools for Minecraft
 * Copyright (C) sk89q <http://www.sk89q.com>
 * Copyright (C) WorldGuard team and contributors
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as published by the
 * Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public License
 * for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package com.sk89q.worldguard.bukkit.listener;

import com.destroystokyo.paper.event.block.BlockDestroyEvent;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.bukkit.util.Entities;
import com.sk89q.worldguard.protection.association.RegionAssociable;
import com.sk89q.worldguard.protection.flags.Flags;
import io.papermc.paper.event.player.PlayerItemFrameChangeEvent;
import io.papermc.paper.event.player.PlayerOpenSignEvent;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LeashHitch;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event.Result;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerInteractEvent;

import javax.annotation.Nullable;

/**
 * Egoverse: keeps decorations in place where {@code kokonut-decor-protect} is on.
 *
 * <p>Accidental damage (stepping, lost support, liquids, explosions, ...) is stopped for everyone,
 * including players who bypass regions. Deliberate changes by hand are left to bypassing players.
 * Plain block breaking and placing stays with the build flags.</p>
 */
public class DecorProtectionListener extends AbstractListener {

    public DecorProtectionListener(WorldGuardPlugin plugin) {
        super(plugin);
    }

    private static boolean isProtected(Location location) {
        return isRegionSupportEnabled(location.getWorld())
                && Boolean.TRUE.equals(WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery()
                        .queryValue(BukkitAdapter.adapt(location), (RegionAssociable) null, Flags.KOKONUT_DECOR_PROTECT));
    }

    private static boolean isProtected(Block block) {
        return isProtected(block.getLocation());
    }

    private static boolean mayEdit(@Nullable Entity entity) {
        if (entity instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
            entity = shooter;
        }
        if (!(entity instanceof Player player)) {
            return false;
        }
        LocalPlayer localPlayer = getPlugin().wrapPlayer(player);
        return WorldGuard.getInstance().getPlatform().getSessionManager().hasBypass(localPlayer, localPlayer.getWorld());
    }

    private static boolean breaksWhenSteppedOn(Material type) {
        return type == Material.BIG_DRIPLEAF || type == Material.FARMLAND || type == Material.TURTLE_EGG;
    }

    /* ---- Accidental damage: stopped for everyone ---- */

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityStep(EntityInteractEvent event) {
        if (breaksWhenSteppedOn(event.getBlock().getType()) && isProtected(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        Block block = event.getBlock();
        Entity entity = event.getEntity();
        if (entity instanceof Player) {
            // Other changes by players (stripping logs, tilling, ...) belong to the build flags
            if (!breaksWhenSteppedOn(block.getType())) return;
        } else if (entity instanceof FallingBlock falling
                && falling.getBlockData().getMaterial() != block.getType()) {
            return; // Landing; only the start of a fall is stopped
        }
        if (isProtected(block)) {
            event.setCancelled(true);
        }
    }

    /** A block popping off because its support is gone. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockDestroy(BlockDestroyEvent event) {
        Block block = event.getBlock();
        Material type = block.getType();
        if (type == Material.PISTON_HEAD || type == Material.NETHER_PORTAL
                || type == Material.FIRE || type == Material.SOUL_FIRE || isOrphanedHalf(block)) {
            return;
        }
        if (isProtected(block)) {
            event.setCancelled(true);
        }
    }

    /** Whether the other half of a door, tall plant or bed is gone, so that no half is left standing. */
    private static boolean isOrphanedHalf(Block block) {
        BlockData data = block.getBlockData();
        if (data instanceof Bed bed) {
            Block other = block.getRelative(bed.getPart() == Bed.Part.FOOT
                    ? bed.getFacing() : bed.getFacing().getOppositeFace());
            return other.getType() != block.getType();
        }
        if (data instanceof Bisected bisected && !(data instanceof Stairs) && !(data instanceof TrapDoor)) {
            Block other = block.getRelative(0, bisected.getHalf() == Bisected.Half.BOTTOM ? 1 : -1, 0);
            return other.getType() != block.getType();
        }
        return false;
    }

    /** Liquids washing decorations away, and the dragon egg teleporting. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockFromTo(BlockFromToEvent event) {
        Block target = event.getBlock().getType() == Material.DRAGON_EGG ? event.getBlock() : event.getToBlock();
        Material type = target.getType();
        if (type.isAir() || target.isLiquid() || type != Material.DRAGON_EGG && type.isSolid()) return;
        if (isProtected(target)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(DecorProtectionListener::isProtected);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(DecorProtectionListener::isProtected);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBurn(BlockBurnEvent event) {
        if (isProtected(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLeavesDecay(LeavesDecayEvent event) {
        if (isProtected(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockFade(BlockFadeEvent event) {
        // Fire going out and redstone ore turning off are fades as well, so list what counts as decoration
        Material type = event.getBlock().getType();
        boolean decoration = switch (type) {
            case SNOW, ICE, FARMLAND, GRASS_BLOCK, MYCELIUM, CRIMSON_NYLIUM, WARPED_NYLIUM -> true;
            default -> Tag.CORAL_BLOCKS.isTagged(type) || Tag.CORALS.isTagged(type) || Tag.WALL_CORALS.isTagged(type);
        };
        if (decoration && isProtected(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    /* ---- Deliberate changes: only for players who bypass regions ---- */

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakEvent event) {
        if (event.getEntity() instanceof LeashHitch) return;
        if (event instanceof HangingBreakByEntityEvent byEntity && mayEdit(byEntity.getRemover())) return;
        if (isProtected(event.getEntity().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        Entity entity = event.getEntity();
        if (!(entity instanceof ArmorStand) && !(entity instanceof ItemFrame) || Entities.isNPC(entity)) return;
        switch (event.getCause()) {
            case KILL, VOID, CUSTOM -> {
                return; // Commands and plugins
            }
            default -> { }
        }
        if (event instanceof EntityDamageByEntityEvent byEntity && mayEdit(byEntity.getDamager())) return;
        if (isProtected(entity.getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onItemFrameChange(PlayerItemFrameChangeEvent event) {
        if (!mayEdit(event.getPlayer()) && isProtected(event.getItemFrame().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArmorStandManipulate(PlayerArmorStandManipulateEvent event) {
        if (!mayEdit(event.getPlayer()) && isProtected(event.getRightClicked().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onOpenSign(PlayerOpenSignEvent event) {
        if (!mayEdit(event.getPlayer()) && isProtected(event.getSign().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (block == null || event.useInteractedBlock() == Result.DENY) return;
        Material type = block.getType();

        if (event.getAction() == Action.PHYSICAL) {
            if (breaksWhenSteppedOn(type) && isProtected(block)) {
                event.setCancelled(true);
            }
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        boolean candle = Tag.CANDLES.isTagged(type) || Tag.CANDLE_CAKES.isTagged(type);
        if (!candle && !changesWhenUsed(type) && !(Tag.ALL_SIGNS.isTagged(type) && altersSign(event.getMaterial()))) {
            return;
        }
        if (!mayEdit(event.getPlayer()) && isProtected(block)) {
            event.setUseInteractedBlock(Result.DENY);
            if (candle) {
                event.setUseItemInHand(Result.DENY); // Lighting is done by the item, not the block
            }
        }
    }

    private static boolean changesWhenUsed(Material type) {
        return switch (type) {
            case CAKE, SWEET_BERRY_BUSH, CAVE_VINES, CAVE_VINES_PLANT, CHISELED_BOOKSHELF, DECORATED_POT, DRAGON_EGG -> true;
            default -> Tag.FLOWER_POTS.isTagged(type);
        };
    }

    private static boolean altersSign(Material item) {
        return item == Material.INK_SAC || item == Material.GLOW_INK_SAC || item == Material.HONEYCOMB
                || item.name().endsWith("_DYE");
    }

}
