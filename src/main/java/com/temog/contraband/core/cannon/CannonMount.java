// B3: cannon core seam (Sol cannon boundary, review/sol-plan-review.md:86-99; H8). Frozen API: B1's boat and
// A2c's BlockCannonAdapter implement it; A2c/A2d/A3b goals and B1's control handler consume it. Server-side
// semantics only; must not import client classes (CONVENTIONS s14).
package com.temog.contraband.core.cannon;

import net.mehvahdjukaar.supplementaries.common.block.fire_behaviors.IBallisticBehavior;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public interface CannonMount {

    int MIN_POWER = 1;
    int MAX_POWER = 4;

    /** Stable identity; the key for A2c's CannonClaimManager lease. Exactly one of pos/entity is non-null. */
    record Id(ResourceKey<Level> dimension, @Nullable BlockPos pos, @Nullable UUID entity) {
        public static Id ofBlock(Level level, BlockPos pos) { return new Id(level.dimension(), pos.immutable(), null); }
        public static Id ofEntity(Entity e) { return new Id(e.level().dimension(), null, e.getUUID()); }
    }

    /** World-space limits in degrees (vanilla Entity convention). Yaw limits spanning >= 360 mean unrestricted. */
    record AimLimits(float minYaw, float maxYaw, float minPitch, float maxPitch) {
        public static final AimLimits UNRESTRICTED = new AimLimits(-180f, 180f, -90f, 90f);

        public float clampYaw(float yaw) {
            float span = maxYaw - minYaw;
            if (span >= 360f) return Mth.wrapDegrees(yaw);
            float centre = minYaw + span / 2f;
            float d = Mth.wrapDegrees(yaw - centre);
            return Mth.wrapDegrees(centre + Mth.clamp(d, -span / 2f, span / 2f));
        }

        public float clampPitch(float pitch) { return Mth.clamp(pitch, minPitch, maxPitch); }
    }

    // --- identity ---
    Id mountId();
    Level level();
    /** False once the boat is removed / the block entity is removed or replaced. Callers drop the mount then. */
    boolean isMountValid();

    // --- geometry (world space) ---
    /** Rotation origin of the barrel; the ballistics solver's start point (B2s). */
    Vec3 pivotPosition();
    /** Where the projectile is spawned (pivot + barrel offset along the aim). */
    Vec3 muzzlePosition();
    float aimYaw();
    float aimPitch();
    default Vec3 aimDirection() { return Vec3.directionFromRotation(aimPitch(), aimYaw()); }
    AimLimits aimLimits();
    /** Clamps to aimLimits(); returns true if the stored aim changed. Implementations sync to clients only on change. */
    boolean setAim(float yawDeg, float pitchDeg);

    // --- power ---
    int powerLevel();
    /** Clamps to MIN_POWER..MAX_POWER; returns true if changed. */
    boolean setPowerLevel(int level);
    /** Highest level the loaded fuel can pay for right now (0 when empty). */
    default int maxAffordablePowerLevel() { return Mth.clamp(fuel().getCount(), 0, MAX_POWER); }
    /** Speed scalar handed to IFireItemBehavior: pow(level, CANNON_FIRE_POWER), as CannonBlockTile.getFirePower. */
    default float firePower() {
        return (float) Math.pow(powerLevel(), CommonConfigs.Functional.CANNON_FIRE_POWER.get());
    }

    // --- ammunition (fuel()/projectile()/ballisticData() are read-only views: callers never mutate them) ---
    ItemStack fuel();
    ItemStack projectile();
    /** Ballistic data for the loaded projectile (IBallisticBehavior.LINE when not ballistic or empty). */
    IBallisticBehavior.Data ballisticData();
    default boolean hasFuelAndProjectile() {
        return !projectile().isEmpty() && fuel().getCount() >= powerLevel();
    }
    /**
     * Sets the loaded fuel stack directly, bypassing canPlaceItem/insert semantics. Used only by each mount's own
     * fuse-completion fuel top-up for the unlimited-gunpowder ruling (Lane 1, cannon-restock LEAD-PLAN decision 1;
     * C3, Astra consult - see {@code MobCannonSupply}); never called from player-facing code.
     */
    void setFuel(ItemStack stack);

    // --- state ---
    boolean isOnCooldown();
    /** Fuse burning. */
    boolean isFiring();
    /** No cooldown, no fuse, fuel and projectile present (1.20.1 tile: readyToFire, CannonBlockTile.java:157-159). */
    boolean readyToFire();

    /**
     * Mob callers check this before fire(); rejects ammo outside the mob allowlist. Q-RS / C3 (Astra consult): a
     * fuel-ignoring shooter (Plunderer) is granted ignition on projectile alone - no cooldown, no fuse already
     * burning, a projectile loaded - without needing real fuel to already be present; the deficit is covered by
     * each mount's own fire()/ignite() only at the instant it is actually consumed. Every other shooter still needs
     * {@link #readyToFire()} (real fuel included) up front, unchanged.
     */
    default boolean canBeFiredBy(@Nullable Entity shooter) {
        boolean ignoresFuel = shooter instanceof LivingEntity living && MobCannonSupply.mobIgnoresFuel(living);
        boolean ready = ignoresFuel
                ? !isOnCooldown() && !isFiring() && !projectile().isEmpty()
                : readyToFire();
        return ready && CannonFireService.isAmmoAllowedFor(shooter, projectile());
    }

    /**
     * Requests a shot: starts the fuse and records the shooter. When the fuse ends the implementation calls
     * CannonFireService.shoot(...) with the recorded shooter and, if it returns true, consumes
     * powerLevel() fuel + 1 projectile unless CannonFireService.consumesAmmo(shooter) is false.
     * Returns false when nothing was started.
     */
    boolean fire(@Nullable Entity shooter);
}
