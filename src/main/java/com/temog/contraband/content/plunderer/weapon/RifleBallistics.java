package com.temog.contraband.content.plunderer.weapon;

import javax.annotation.Nullable;

import com.temog.contraband.content.plunderer.goal.CombatRangePolicy;

import org.joml.Vector3f;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Hitscan shared by the player's Flintlock Rifle and the Gunner, so both behave the same. Also the one place the
 * rifle's server-side sound cues ({@link #cue}), shot effects and the choke spill ({@link #dropBall}) live; the visual
 * muzzle sits to the weapon side of the shooter's eye so smoke stays out of their own view.
 */
public final class RifleBallistics {
    private RifleBallistics() {}

    /** Non-shot rifle sounds, shared by the player item and the Gunner. */
    public enum Cue { LOAD_START, LOAD_MIDDLE, LOAD_END, COCK, LOCK, DRY_FIRE }

    /** The entity hit (or null) and the real end of the ray (block hit, entity hit or full range). */
    public record ShotResult(@Nullable Entity hit, Vec3 end) {}

    /** Plays a non-shot rifle sound at the source; server only. */
    public static void cue(Level level, LivingEntity source, Cue cue) {
        if (level.isClientSide) return;
        SoundEvent event;
        float volume;
        float base = 1.0F;
        float spread;
        switch (cue) {
            case LOAD_START -> { event = RifleRegistry.LOAD_START.get(); volume = 0.70F; spread = 0.030F; }
            case LOAD_MIDDLE -> { event = RifleRegistry.LOAD_MIDDLE.get(); volume = 0.75F; spread = 0.025F; }
            case LOAD_END -> { event = RifleRegistry.LOAD_END.get(); volume = 0.75F; spread = 0.025F; }
            // volume > 1 only widens audible range: 1.5 = 24 blocks, past the Gunner's 18-block aim start (CombatRangePolicy.rifleEligible)
            case COCK -> { event = RifleRegistry.COCK.get(); volume = source instanceof Player ? 0.90F : 1.5F; spread = 0.025F; }
            case LOCK -> { event = RifleRegistry.LOCK.get(); volume = 1.50F; spread = 0.015F; }
            default -> { event = RifleRegistry.DRY_FIRE.get(); volume = 0.80F; spread = 0.025F; }
        }
        float pitch = base + (level.random.nextFloat() * 2.0F - 1.0F) * spread;
        level.playSound(null, source.getX(), source.getY(), source.getZ(), event, category(source), volume, pitch);
    }

    private static SoundSource category(Entity e) {
        return e instanceof Player ? SoundSource.PLAYERS : SoundSource.HOSTILE;
    }

    /** Hitscan from {@code origin} (pass the shooter's eye, not the muzzle) toward {@code aimPoint}; returns the entity hit or null. */
    @Nullable
    public static Entity fire(ServerLevel level, LivingEntity shooter, Vec3 origin, Vec3 aimPoint, float damage,
                              double range, boolean playerSource) {
        return shoot(level, shooter, origin, aimPoint, damage, range, playerSource).hit();
    }

    public static ShotResult shoot(ServerLevel level, LivingEntity shooter, Vec3 origin, Vec3 aimPoint, float damage,
                                   double range, boolean playerSource) {
        Vec3 delta = aimPoint.subtract(origin);
        if (delta.lengthSqr() < 1.0E-6) return new ShotResult(null, origin);
        Vec3 dir = delta.normalize();
        ShotResult found = locate(level, shooter, origin, dir, range);
        if (found.hit() == null) return found;
        Entity target = found.hit();
        target.hurt(playerSource && shooter instanceof Player p ? level.damageSources().playerAttack(p)
                : level.damageSources().mobAttack(shooter), damage);
        if (target instanceof LivingEntity le) le.knockback(0.4, -dir.x, -dir.z);
        level.playSound(null, target.getX(), target.getY(), target.getZ(), RifleRegistry.IMPACT.get(),
                category(shooter), 0.65F, 1.0F + (level.random.nextFloat() * 2.0F - 1.0F) * 0.04F);
        return found;
    }

    /** What a ray from {@code origin} along unit {@code dir} would hit (nothing is damaged): the entity (or null) and where the ray ends. */
    public static ShotResult locate(ServerLevel level, LivingEntity shooter, Vec3 origin, Vec3 dir, double range) {
        Vec3 end = origin.add(dir.scale(range));
        HitResult block = level.clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();

        EntityHitResult hit = ProjectileUtil.getEntityHitResult(level, shooter, origin, end,
                new AABB(origin, end).inflate(1.0),
                e -> e instanceof LivingEntity le && le.isAlive() && !e.isSpectator() && e != shooter && e.isPickable()
                        && !(shooter instanceof Mob m && CombatRangePolicy.isAllied(m, le)),
                0.3F);
        return hit == null ? new ShotResult(null, end) : new ShotResult(hit.getEntity(), hit.getLocation());
    }

    /**
     * Shot plus muzzle effects and block-hit flecks: what the player item does. Particle budget per shot: 10 at the
     * muzzle and pan, plus 7 on a block hit, so 17 at most.
     */
    public static ShotResult fireAndTrace(ServerLevel level, LivingEntity shooter, Vec3 origin, Vec3 aimPoint,
                                          float damage, double range, boolean playerSource) {
        ShotResult r = shoot(level, shooter, origin, aimPoint, damage, range, playerSource);
        Vec3 dir = aimPoint.subtract(origin);
        if (dir.lengthSqr() > 1.0E-6) {
            dir = dir.normalize();
            muzzle(level, shooter, origin, dir);   // no tracer: a lead ball leaves no glowing trail (Astra particle brief)
            if (r.hit() == null) blockImpact(level, shooter, r.end(), dir);
        }
        return r;
    }

    /** Fleck and smoke burst where a shot ended against a block ({@code end} is the point the ray stopped). */
    static void blockImpact(ServerLevel level, LivingEntity shooter, Vec3 end, Vec3 dir) {
        BlockHitResult bh = level.clip(new ClipContext(end.subtract(dir.scale(0.1)), end.add(dir.scale(0.1)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        if (bh.getType() != HitResult.Type.BLOCK) return;
        BlockState state = level.getBlockState(bh.getBlockPos());
        if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE) return;
        Vec3 n = Vec3.atLowerCornerOf(bh.getDirection().getNormal());
        Vec3 h = bh.getLocation();
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                h.x + 0.04 * n.x, h.y + 0.04 * n.y, h.z + 0.04 * n.z, 6, 0.035, 0.035, 0.035, 0.045);
        puff(level, RifleRegistry.SMOKE.get(), h.add(n.scale(0.06)), n.scale(0.055).add(0, 0.025, 0));
    }

    /**
     * The player's shot with its nugget: instant for iron and gold (gold through a random cone); a slow ball (copper
     * and other nuggets) is resolved after its travel time. Muzzle effects fire straight away either way.
     */
    public static void firePlayerShot(ServerLevel level, LivingEntity shooter, Vec3 eye, Vec3 look, RifleAmmo.Stats ammo, double range) {
        Vec3 dir = ammo.spreadDegrees() > 0.0F ? spread(level, look, ammo.spreadDegrees()) : look;
        if (ammo.speed() <= 0.0) {
            fireAndTrace(level, shooter, eye, eye.add(dir.scale(range)), ammo.damage(), range, true);
            return;
        }
        muzzle(level, shooter, eye, dir);
        // the ray is fixed now; the delay is the travel time to what it is aimed at, so a mover can step out of the line
        double distance = eye.distanceTo(locate(level, shooter, eye, dir, range).end());
        RifleDelayedShots.schedule(level, shooter, eye, dir, ammo.damage(), range, Math.max(1, (int) Math.ceil(distance / ammo.speed())));
    }

    /** {@code dir} bent by a uniformly random offset inside a cone of the given half-angle. */
    private static Vec3 spread(ServerLevel level, Vec3 dir, float degrees) {
        Vec3 d = dir.normalize();
        Vec3 side = Math.abs(d.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0).cross(d).normalize();
        Vec3 up = d.cross(side);
        double radius = Math.tan(Math.toRadians(degrees)) * Math.sqrt(level.random.nextDouble());
        double angle = level.random.nextDouble() * Math.PI * 2.0;
        return d.add(side.scale(Math.cos(angle) * radius)).add(up.scale(Math.sin(angle) * radius)).normalize();
    }

    /** A misfire: the pan flashes and fizzles but the charge does not go off. Sound, flash and a little smoke at the lock. */
    public static void choke(ServerLevel level, LivingEntity shooter) {
        Vec3 look = shooter.getLookAngle();
        Vec3 pan = muzzlePos(shooter, look).subtract(look.scale(0.70));
        cue(level, shooter, Cue.DRY_FIRE);
        puff(level, RifleRegistry.FLASH.get(), pan, Vec3.ZERO);
        puff(level, RifleRegistry.SMOKE.get(), pan, look.scale(0.03).add(0, 0.06, 0));
        puff(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, pan, new Vec3(0, 0.04, 0));
    }

    /** One directional particle: count 0 makes the client read the offsets as the velocity. */
    private static void puff(ServerLevel level, ParticleOptions type, Vec3 pos, Vec3 v) {
        level.sendParticles(type, pos.x, pos.y, pos.z, 0, v.x, v.y, v.z, 1.0);
    }

    /** Muzzle flash, smoke, flecks and the shot sound. */
    public static void muzzle(ServerLevel level, LivingEntity shooter, Vec3 origin, Vec3 dir) {
        Vec3 l = dir;
        Vec3 r = weaponSide(shooter);
        Vec3 m = muzzlePos(shooter, l);
        Vec3 p = m.subtract(l.scale(0.70));
        ParticleOptions flash = RifleRegistry.FLASH.get();
        ParticleOptions smoke = RifleRegistry.SMOKE.get();
        DustParticleOptions fleck = new DustParticleOptions(new Vector3f(0.78F, 0.55F, 0.28F), 0.30F);
        puff(level, flash, m, Vec3.ZERO);
        puff(level, smoke, m.add(l.scale(0.04)), l.scale(0.18).add(r.scale(0.035)).add(0, 0.075, 0));
        puff(level, smoke, m.add(l.scale(0.08)).add(r.scale(0.025)), l.scale(0.22).add(r.scale(0.055)).add(0, 0.095, 0));
        puff(level, smoke, m.add(l.scale(0.12)).add(0, -0.020, 0), l.scale(0.26).add(r.scale(0.025)).add(0, 0.060, 0));
        puff(level, fleck, m.add(l.scale(0.06)).add(r.scale(0.025)), l.scale(0.24).add(r.scale(0.070)).add(0, 0.090, 0));
        puff(level, fleck, m.add(l.scale(0.06)).subtract(r.scale(0.020)), l.scale(0.20).subtract(r.scale(0.040)).add(0, 0.055, 0));
        // two small campfire wisps that hang and rise after the shot (count 0: velocity from the offsets)
        puff(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, m.add(l.scale(0.10)), l.scale(0.01).add(0, 0.045, 0));
        puff(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, p.add(r.scale(0.03)), r.scale(0.004).add(0, 0.040, 0));
        // priming-pan flash at the lock, behind the muzzle
        puff(level, flash, p, Vec3.ZERO);
        puff(level, smoke, p.add(r.scale(0.035)), l.scale(0.16).add(r.scale(0.090)).add(0, 0.100, 0));
        // volume 3.0 gives a 48-block range
        level.playSound(null, m.x, m.y, m.z, RifleRegistry.FIRE.get(), category(shooter), 3.0F,
                1.0F + (level.random.nextFloat() * 2.0F - 1.0F) * 0.025F);
    }

    /** A choked ball rolls out of the barrel: a dropped item at the lock, tipped forward like a toss. Server only. */
    public static void dropBall(ServerLevel level, LivingEntity shooter, ItemStack ball) {
        if (ball.isEmpty()) return;
        Vec3 look = shooter.getLookAngle();
        Vec3 pan = muzzlePos(shooter, look).subtract(look.scale(0.70));   // same lock point choke() uses
        ItemEntity item = new ItemEntity(level, pan.x, pan.y, pan.z, ball);
        item.setDeltaMovement(look.x * 0.2, 0.1, look.z * 0.2);
        item.setDefaultPickUpDelay();
        level.addFreshEntity(item);
    }

    /** The entity's weapon side as a unit vector (yaw 0 faces +Z, so its right is yaw + 90). */
    private static Vec3 weaponSide(LivingEntity e) {
        Vec3 right = Vec3.directionFromRotation(0.0F, e.getYRot() + 90.0F);
        return right.scale(e.getMainArm() == HumanoidArm.RIGHT ? 1.0 : -1.0);
    }

    /**
     * Visual muzzle point: 0.9 ahead, 0.25 to the weapon side, 0.18 below the eye. Visual only; the shot still starts
     * at the eye so cover cannot be shot through, and the offset keeps smoke out of the shooter's own view.
     */
    public static Vec3 muzzlePos(LivingEntity e, Vec3 dir) {
        return e.getEyePosition().add(dir.scale(0.9)).add(weaponSide(e).scale(0.25)).subtract(0, 0.18, 0);
    }
}
