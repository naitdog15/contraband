// B3: one entry point for spawning a cannon shot; player path = Supplementaries, mob path = PendingShooter
package com.temog.contraband.core.cannon;

import com.temog.contraband.Contraband;
import com.temog.contraband.config.ContrabandConfig;
import net.mehvahdjukaar.supplementaries.common.block.blocks.CannonBlock;
import net.mehvahdjukaar.supplementaries.common.block.fire_behaviors.IFireItemBehavior;
import net.mehvahdjukaar.supplementaries.common.block.tiles.CannonBlockTile;
import net.mehvahdjukaar.supplementaries.common.items.CannonBallItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

public final class CannonFireService {
    private CannonFireService() {}

    /**
     * Spawns the shot for {@code projectile} from {@code firePos} along {@code direction}. Does not mutate
     * {@code projectile} and does not consume ammo; the mount does that when this returns {@code true}.
     *
     * <p>A null or player shooter uses Supplementaries' normal player-owner path. Any other entity is subject to the
     * mob-ammunition allowlist and fires ownerless inside {@link PendingShooter}, allowing the join listener to assign
     * the entity as the projectile owner.
     */
    public static boolean shoot(ServerLevel level, ItemStack projectile, Vec3 firePos, Vec3 direction,
                                float power, int inaccuracy, @Nullable Entity shooter) {
        if (projectile.isEmpty()) return false;

        IFireItemBehavior behavior = CannonBlock.getCannonBehavior(projectile.getItem());
        ItemStack copy = projectile.copy();

        if (shooter == null || shooter instanceof Player) {
            return behavior.fire(copy, level, firePos, direction, power, inaccuracy, (Player) shooter);
        }

        if (!isAmmoAllowedFor(shooter, projectile)) {
            Contraband.LOGGER.debug(
                    "[Contraband] {} may not fire {} from a cannon (cannon_fire.mob_ammo)",
                    shooter,
                    ForgeRegistries.ITEMS.getKey(projectile.getItem())
            );
            return false;
        }

        // Q-MG (owner, 2026-09-26): a mob-fired cannonball respects mobGriefing.
        applyMobGriefingRule(level, copy, shooter);

        return PendingShooter.callAs(shooter, level,
                () -> behavior.fire(copy, level, firePos, direction, power, inaccuracy, null));
    }

    /** Players and ownerless shots may use any ammo; other entities are restricted to the configured allowlist. */
    public static boolean isAmmoAllowedFor(@Nullable Entity shooter, ItemStack projectile) {
        if (projectile.isEmpty()) return false;
        if (shooter == null || shooter instanceof Player) return true;
        return isMobAmmoAllowed(projectile);
    }

    /**
     * The {@code cannon_fire.mob_ammo} allowlist check on its own, with no live shooter entity required. S3-3:
     * a mob-origin shot whose igniter has since died/unloaded still has a known non-player provenance (recorded
     * before the fuse ends), so the allowlist must still apply even though there is no {@link Entity} to pass to
     * {@link #isAmmoAllowedFor}.
     */
    public static boolean isMobAmmoAllowed(ItemStack projectile) {
        if (projectile.isEmpty()) return false;

        ResourceLocation id = ForgeRegistries.ITEMS.getKey(projectile.getItem());
        for (String entry : ContrabandConfig.CannonFire.MOB_AMMO.get()) {
            if (entry.startsWith("#")) {
                ResourceLocation tag = ResourceLocation.tryParse(entry.substring(1));
                if (tag != null && projectile.is(TagKey.create(Registries.ITEM, tag))) {
                    return true;
                }
            } else if (id != null && entry.equals(id.toString())) {
                return true;
            }
        }
        return false;
    }

    /**
     * S3-2/S3-3: an empty (non-null) break whitelist on {@code stack} makes CannonBallExplosion break nothing
     * once CannonBallEntity reads it back on impact (A/common/block/tiles/CannonBlockTile.java:407-410,
     * common/entities/CannonBallEntity.java:178; A/common/misc/explosion/CannonBallExplosion.java:47,97).
     * Uses Forge's per-entity {@link net.minecraftforge.event.entity.living.EntityMobGriefingEvent} hook (falls
     * back to the raw gamerule when {@code shooter} is null) instead of reading the gamerule directly, so mods
     * that allow/deny griefing per mob are respected. Player-origin and ordinary ownerless shots never reach
     * this from {@link #shoot}; callers must not apply it indiscriminately to those paths.
     */
    public static void applyMobGriefingRule(ServerLevel level, ItemStack stack, @Nullable Entity shooter) {
        if (stack.getItem() instanceof CannonBallItem && !ForgeEventFactory.getMobGriefingEvent(level, shooter)) {
            CannonBlockTile.saveBreakWhitelist(Set.of(), stack.getOrCreateTag());
        }
    }

    /** Creative players fire without consuming ammunition; all other shooters consume it. */
    public static boolean consumesAmmo(@Nullable Entity shooter) {
        return !(shooter instanceof Player player && player.isCreative());
    }

    /** Validates {@code cannon_fire.mob_ammo} entries expressed as an item id or a {@code #item_tag}. */
    public static boolean isValidAmmoEntry(Object value) {
        if (!(value instanceof String entry) || entry.isEmpty()) return false;
        return ResourceLocation.isValidResourceLocation(entry.startsWith("#") ? entry.substring(1) : entry);
    }
}
