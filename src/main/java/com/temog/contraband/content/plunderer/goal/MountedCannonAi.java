// Ported from Supplementaries 3.9.9 common/entities/goals/PlundererAICommon.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.galleon.GalleonShips;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.core.cannon.BlockCannonAdapter;
import com.temog.contraband.core.cannon.CannonFireService;
import com.temog.contraband.core.cannon.CannonMount;
import com.temog.contraband.core.cannon.MobCannonSupply;
import com.temog.contraband.core.cannon.ballistics.BallisticTrajectory3D;
import com.temog.contraband.core.cannon.ballistics.Ballistics;
import com.temog.contraband.core.cannon.ballistics.ShootingMode;
import net.mehvahdjukaar.moonlight.api.util.math.MthUtils;
import net.mehvahdjukaar.supplementaries.common.block.fire_behaviors.IBallisticBehavior;
import net.mehvahdjukaar.supplementaries.reg.ModEntities;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

public final class MountedCannonAi {
    private MountedCannonAi() {}

    public static final int MAX_USE_CANNON_BOAT = 20 * 15;
    public static final int MAX_TIME_WITHOUT_SHOOTING = 300;
    public static final int MIN_CANNON_RANGE = 16;
    public static final int SHOOTING_COOLDOWN_MIN = 50;
    public static final int SHOOTING_COOLDOWN_MAX = 80;

    private static final float AIM_TOLERANCE_DEG = 0.5F;

    private static final int LINE_OF_FIRE_MAX_TICKS = 200;
    private static final double LINE_OF_FIRE_OVERSHOOT = 6.0D;   // blocks past the target (horizontally) before the replay gives up
    private static final double LINE_OF_FIRE_FALL = 16.0D;       // blocks below the target before the replay gives up
    private static final int LINE_OF_FIRE_RECHECK = 5;           // ticks a rejected cannon is not re-simulated
    private static final double AIM_HEIGHT = 0.6D;               // aimAndShoot aims this far above the target's feet
    private static final float WATER_INERTIA = 0.6F;             // ImprovedProjectileEntity.getWaterInertia (CannonBallEntity keeps it)
    private static final Map<Level, Long2LongOpenHashMap> REJECTED_FIRE_LINES = new WeakHashMap<>();
    private static final Map<CannonMount.Id, Long> REJECTED_MOUNT_FIRE_LINES = new HashMap<>();   // v3 boats: cannon boats, keyed by mount id
    private static final int GALLEON_MARGIN = 2;      // v3 boats: blocks of water/air around a galleon's box that no cannon fires into
    private static final int TARGET_SHIP_TTL = 20;    // v3 boats: ticks a "is this target on some galleon" answer is reused
    private static final Map<Level, Int2ObjectOpenHashMap<CachedShip>> TARGET_SHIP_CACHE = new WeakHashMap<>();

    private record CachedShip(long until, long posKey, boolean onShip) {}

    public static boolean aimAndShoot(
            CannonMount cannon,
            Mob shooter,
            LivingEntity target,
            boolean canShoot
    ) {
        // C4 (Astra consult): once a fuse is burning, do not keep rewriting its power/aim - Supplementaries reads
        // the tile's *current* power/yaw/pitch only when the fuse ends, so a shooter that stays in aimAndShoot's
        // per-tick loop while isFiring() would otherwise retarget an already-ignited shot (changing how much fuel
        // it needs, or where it points) out from under it.
        // Plunderers keep tracking the target through the cooldown (owner S4: aim is frozen only while a fuse burns);
        // Pillagers keep the earlier early return. Ignition during cooldown is still refused below.
        if (cannon.isFiring() || (!(shooter instanceof PlundererEntity) && cannon.isOnCooldown())) return false;

        Vec3 origin = cannon.pivotPosition();
        Vec3 targetLocation = target.position();
        float distance = (float) targetLocation.distanceTo(origin);

        int power;
        if (distance > 64.0F) {
            power = 4;
        } else if (distance > 32.0F) {
            power = 3;
        } else if (distance > 16.0F) {
            power = 2;
        } else {
            power = 1;
        }

        // Predict movement using the same distance-scaled lead as the upstream Plunderer AI.
        targetLocation = targetLocation
                .add(target.getDeltaMovement().scale(distance * 0.2D))
                .add(0.0D, AIM_HEIGHT, 0.0D);

        // Q-RS (owner, LEAD-PLAN decision 1): a fuel-ignoring shooter (Plunderer) is never clamped down to what
        // fuel can currently afford; canBeFiredBy()/fire() below permit ignition on projectile alone, and the fuel
        // deficit for whatever power is set here is covered right at fuse completion (C3, Astra consult - see
        // MobCannonSupply).
        boolean ignoresFuel = MobCannonSupply.mobIgnoresFuel(shooter);
        if (!ignoresFuel) {
            power = Math.min(power, cannon.maxAffordablePowerLevel());
        }
        if (power < CannonMount.MIN_POWER) return false;
        cannon.setPowerLevel(power);

        CannonMount.AimLimits limits = cannon.aimLimits();
        BallisticTrajectory3D solution = Ballistics.solve(
                origin,
                targetLocation,
                cannon.ballisticData(),
                cannon.firePower(),
                ShootingMode.DOWN,
                limits.minPitch(),
                limits.maxPitch()
        );
        if (solution == null) return false;

        float wantedYaw = solution.yaw() * Mth.RAD_TO_DEG;
        float wantedPitch = solution.trajectory().pitch() * Mth.RAD_TO_DEG;
        // Owner report 2026-10-18: a ship cannon swung across the deck to the target on the far side, so both guns
        // pointed the same way. A ship cannon only ever shoots outboard; checked before setAim so it is never turned.
        if (cannon instanceof BlockCannonAdapter && shooter instanceof PlundererEntity p && isInboardShot(p, cannon, wantedYaw)) {
            return false;
        }
        cannon.setAim(wantedYaw, wantedPitch);

        if (!canShoot || cannon.isOnCooldown()) return false;

        // Read the restrained aim back from the mount; an unreachable yaw or pitch must not fire.
        if (Math.abs(Mth.wrapDegrees(cannon.aimYaw() - wantedYaw)) > AIM_TOLERANCE_DEG
                || Math.abs(cannon.aimPitch() - wantedPitch) > AIM_TOLERANCE_DEG) {
            return false;
        }

        Vec3 hitLocation = solution.trajectory().getHitLocation(
                origin,
                cannon.aimYaw() * Mth.DEG_TO_RAD
        );
        if (hitLocation.distanceTo(targetLocation) < 0.1D) {
            // Never fire a shot whose real path clips a block (own hull/rail/mast) short of the target. Block cannons always;
            // cannon boats only for a Plunderer gunner (v3 boats lane: the hull-holing boat shot), Pillager boats (A3b) unchanged.
            if (cannon instanceof BlockCannonAdapter) {
                if (!lineOfFireClearCached(cannon, target, targetLocation)) return false;
            } else if (shooter instanceof PlundererEntity && !mountLineOfFireClearCached(cannon, target, targetLocation)) {
                return false;
            }
            // v3 boats lane: no Plunderer cannon shot lands in or on a galleon.
            if (shooter instanceof PlundererEntity p && isGalleonUnsafeTarget(p, target, targetLocation)) return false;
            // Q-RS: canBeFiredBy()/fire() permit a fuel-ignoring shooter to ignite on projectile alone (no real
            // fuel required yet); a no-op distinction for every other shooter (Pillagers A3b, players), who still
            // need real fuel up front as before.
            if (cannon.canBeFiredBy(shooter) && cannon.fire(shooter)) {
                if (shooter instanceof Raider raider) {
                    raider.playSound(raider.getCelebrateSound(), 2.5F, 1.0F);
                }
                return true;
            }
        }

        return false;
    }

    /**
     * Galleon rim fix: Ballistics.solve treats the shot as a point leaving the pivot and never looks at the world,
     * so a floor-mounted (facing=UP: full yaw, 20 deg depression) ship cannon accepted solutions that leave through
     * its own deck-edge stairs / rail posts or across its own deck, and the 0.75-block cannonball broke them.
     * Replays the real shot (muzzle offset, cannonball box, power * drag * initialSpeed, then ImprovedProjectileEntity's
     * move -> drag -> gravity tick order) with Moonlight's own swept-AABB collider.
     * Strict (Sol review): the shot is clear only if the ball's swept path touches the target's (lead-shifted) hitbox
     * before it touches ANY block; a block contact first, an overshoot, a fall past the target or running out of ticks
     * all reject (fail closed). Water is modelled (inertia 0.6 instead of 0.99 once the ball is in water), so a shot
     * that dives into the sea short of a swimmer rejects instead of being replayed on an air arc.
     * W1 checks (Supplementaries 3.1.43 / Moonlight 2.16.35 sources, the versions on the build classpath):
     * - the cannonball item resolves to SimpleProjectileBehavior (extends GenericProjectileBehavior, registered in
     *   FireBehaviorsManager); fireInner does shoot(facing, scaledPower, inaccuracy 0) then setPos(firePos), so the
     *   spawn is the box's bottom-centre at pivot + 0.5 * aim (= muzzlePosition()) with no spread. The mob path
     *   (CannonBlockTileMixin.fireAsMob) only wraps that same call.
     * - ImprovedProjectileEntity.tick: move(SELF, v) with collider AABB (CannonBallEntity does not override it) ->
     *   MthUtils.collideWithSweptAABB(this, v, 2), where 2 is the max sub-step length in blocks and the hit location is
     *   the entity position at contact; then v *= (isInWater ? getWaterInertia 0.6 : getInertia 0.99), then v -= getGravity().
     */
    static boolean isLineOfFireClear(CannonMount cannon, LivingEntity target, Vec3 aimPoint) {
        IBallisticBehavior.Data data = cannon.ballisticData();
        Level level = cannon.level();
        Vec3 pivot = cannon.pivotPosition();
        Vec3 pos = cannon.muzzlePosition();
        Vec3 vel = cannon.aimDirection().scale(cannon.firePower() * data.drag() * data.initialSpeed());
        EntityDimensions dims = ModEntities.CANNONBALL.get().getDimensions();
        double halfW = dims.width / 2.0D;
        double halfH = dims.height / 2.0D;
        AABB box = dims.makeBoundingBox(pos);
        // The target hitbox at the predicted position (aimPoint = position + lead + AIM_HEIGHT), grown by the ball's half
        // extents so the ball's centre path can be clipped against it.
        Vec3 shift = aimPoint.subtract(target.position()).subtract(0.0D, AIM_HEIGHT, 0.0D);
        AABB reach = target.getBoundingBox().move(shift).inflate(halfW, halfH, halfW);
        double horizTarget = Math.hypot(aimPoint.x - pivot.x, aimPoint.z - pivot.z);
        double floorY = Math.min(aimPoint.y, reach.minY) - LINE_OF_FIRE_FALL;
        for (int t = 0; t < LINE_OF_FIRE_MAX_TICKS; t++) {
            BlockHitResult hit = MthUtils.collideWithSweptAABB(pos, box, vel, level, 2);
            boolean blocked = hit.getType() != HitResult.Type.MISS;
            Vec3 end = blocked ? hit.getLocation() : pos.add(vel);
            Vec3 c0 = pos.add(0.0D, halfH, 0.0D);
            if (reach.contains(c0) || reach.clip(c0, end.add(0.0D, halfH, 0.0D)).isPresent()) return true;
            if (blocked) return false;
            pos = end;
            box = box.move(vel);
            if (Math.hypot(pos.x - pivot.x, pos.z - pivot.z) > horizTarget + LINE_OF_FIRE_OVERSHOOT || pos.y < floorY) return false;
            boolean inWater = level.getFluidState(BlockPos.containing(pos.x, pos.y + halfH, pos.z)).is(FluidTags.WATER)
                    || level.getFluidState(BlockPos.containing(pos)).is(FluidTags.WATER);
            vel = vel.scale(inWater ? WATER_INERTIA : data.drag()).subtract(0.0D, data.gravity(), 0.0D);
        }
        return false;
    }

    /**
     * isLineOfFireClear behind a short per-cannon rejection memory: a blocked, ready cannon is polled every tick for up to
     * 61 ticks by every crew member that picked it, so a rejection is shared (keyed by the cannon block, any shooter) and
     * not re-simulated for LINE_OF_FIRE_RECHECK ticks. Accepted shots are never cached (they fire immediately).
     */
    private static boolean lineOfFireClearCached(CannonMount cannon, LivingEntity target, Vec3 aimPoint) {
        Level level = cannon.level();
        long now = level.getGameTime();
        long key = BlockPos.containing(cannon.pivotPosition()).asLong();
        Long2LongOpenHashMap rejected = REJECTED_FIRE_LINES.computeIfAbsent(level, l -> new Long2LongOpenHashMap());
        if (rejected.get(key) > now) return false;   // default return value 0 = never rejected
        if (isLineOfFireClear(cannon, target, aimPoint)) return true;
        if (rejected.size() > 128) rejected.long2LongEntrySet().removeIf(e -> e.getLongValue() <= now);
        rejected.put(key, now + LINE_OF_FIRE_RECHECK);
        return false;
    }

    /**
     * Same rejection memory for a non-block mount (a cannon boat), keyed by the mount's own id: a moving boat churns the
     * pivot-block key the block version uses. Plunderer gunners only; server thread only.
     */
    private static boolean mountLineOfFireClearCached(CannonMount cannon, LivingEntity target, Vec3 aimPoint) {
        long now = cannon.level().getGameTime();
        CannonMount.Id id = cannon.mountId();
        Long until = REJECTED_MOUNT_FIRE_LINES.get(id);
        if (until != null && until > now) return false;
        if (isLineOfFireClear(cannon, target, aimPoint)) return true;
        if (REJECTED_MOUNT_FIRE_LINES.size() > 128) REJECTED_MOUNT_FIRE_LINES.values().removeIf(t -> t <= now);
        REJECTED_MOUNT_FIRE_LINES.put(id, now + LINE_OF_FIRE_RECHECK);
        return false;
    }

    /**
     * True when a cannon inside the shooter's ship would fire toward the ship's centreline side instead of out to sea:
     * the beam axis is the shorter horizontal axis of the ship box, and the shot must leave on the cannon's own side of
     * it. False for a cannon outside any ship (player-placed, ashore). {@code yawDeg} is the entity-convention aim yaw
     * (0 = +z), as {@link CannonMount#aimYaw()}.
     */
    static boolean isInboardShot(PlundererEntity shooter, CannonMount cannon, float yawDeg) {
        BoundingBox box = shooter.getShipBox();
        if (box == null) return false;
        Vec3 pivot = cannon.pivotPosition();
        if (!box.isInside(BlockPos.containing(pivot))) return false;
        double rad = yawDeg * Mth.DEG_TO_RAD;
        boolean beamIsX = box.getXSpan() < box.getZSpan();
        double side = beamIsX ? pivot.x - (box.minX() + box.maxX() + 1) * 0.5D : pivot.z - (box.minZ() + box.maxZ() + 1) * 0.5D;
        double out = beamIsX ? -Math.sin(rad) : Math.cos(rad);
        return side * out <= 0.0D;
    }

    /**
     * v3 boats lane (owner: a cannon boat holed its own galleon): true when the target, or the lead-shifted aim point, is
     * inside a galleon's box (2-block margin). The box includes the water margin around the hull, so a target in a boat
     * alongside counts too. The shooter's current and home ship are checked first (cached boxes); any other galleon
     * through a short per-target cache. {@code aimPoint} may be null (the goals' canUse pre-check has none yet).
     */
    public static boolean isGalleonUnsafeTarget(PlundererEntity shooter, LivingEntity target, @Nullable Vec3 aimPoint) {
        if (!(shooter.level() instanceof ServerLevel sl)) return false;
        BlockPos targetPos = target.blockPosition();
        BlockPos aimPos = aimPoint != null ? BlockPos.containing(aimPoint) : null;
        BoundingBox own = shooter.getShipBox();
        if (own != null && inflatedContains(own, targetPos, aimPos)) return true;
        StructureStart home = shooter.getHomeShip();
        if (home != null && inflatedContains(home.getBoundingBox(), targetPos, aimPos)) return true;

        long now = sl.getGameTime();
        long posKey = targetPos.asLong();
        Int2ObjectOpenHashMap<CachedShip> perLevel = TARGET_SHIP_CACHE.computeIfAbsent(sl, l -> new Int2ObjectOpenHashMap<>());
        CachedShip cached = perLevel.get(target.getId());
        if (cached != null && cached.until() > now && cached.posKey() == posKey) return cached.onShip();
        boolean onShip = GalleonShips.shipAt(sl, targetPos) != null;
        if (perLevel.size() > 128) perLevel.values().removeIf(c -> c.until() <= now);
        perLevel.put(target.getId(), new CachedShip(now + TARGET_SHIP_TTL, posKey, onShip));
        return onShip;
    }

    private static boolean inflatedContains(BoundingBox box, BlockPos targetPos, @Nullable BlockPos aimPos) {
        BoundingBox big = box.inflatedBy(GALLEON_MARGIN);
        return big.isInside(targetPos) || (aimPos != null && big.isInside(aimPos));
    }

    /** Q-RS: a fuel-ignoring shooter (Plunderer) only needs a usable projectile; fuel is ignored entirely. */
    public static boolean hasUsableAmmo(CannonMount cannon, Mob shooter) {
        if (MobCannonSupply.mobIgnoresFuel(shooter)) {
            return MobCannonSupply.hasProjectile(cannon)
                    && CannonFireService.isAmmoAllowedFor(shooter, cannon.projectile());
        }
        return cannon.maxAffordablePowerLevel() >= CannonMount.MIN_POWER
                && CannonFireService.isAmmoAllowedFor(shooter, cannon.projectile());
    }

    public static boolean hasValidTargetInCannonRange(Mob mob, int minCannonRange) {
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return false;

        return mob.distanceToSqr(target)
                > (double) minCannonRange * (double) minCannonRange;
    }
}