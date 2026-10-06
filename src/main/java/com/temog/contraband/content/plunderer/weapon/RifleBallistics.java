package com.temog.contraband.content.plunderer.weapon;

import javax.annotation.Nullable;

import com.temog.contraband.content.plunderer.goal.CombatRangePolicy;

import org.joml.Vector3f;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Hitscan shared by the player's Flintlock Rifle and the Gunner, so both behave the same. */
public final class RifleBallistics {
    private RifleBallistics() {}

    /** The entity hit (or null) and the real end of the ray (block hit, entity hit or full range). */
    public record ShotResult(@Nullable Entity hit, Vec3 end) {}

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
        Vec3 end = origin.add(dir.scale(range));
        HitResult block = level.clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();

        EntityHitResult hit = ProjectileUtil.getEntityHitResult(level, shooter, origin, end,
                new AABB(origin, end).inflate(1.0),
                e -> e instanceof LivingEntity le && le.isAlive() && !e.isSpectator() && e != shooter && e.isPickable()
                        && !(shooter instanceof Mob m && CombatRangePolicy.isAllied(m, le)),
                0.3F);
        if (hit == null) return new ShotResult(null, end);

        Entity target = hit.getEntity();
        Vec3 stop = hit.getLocation();
        target.hurt(playerSource && shooter instanceof Player p ? level.damageSources().playerAttack(p)
                : level.damageSources().mobAttack(shooter), damage);
        if (target instanceof LivingEntity le) le.knockback(0.4, -dir.x, -dir.z);
        level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.ARROW_HIT_PLAYER,
                SoundSource.PLAYERS, 0.6F, 1.4F);
        return new ShotResult(target, stop);
    }

    /** Shot plus muzzle flash and tracer: what the player item does. */
    public static ShotResult fireAndTrace(ServerLevel level, LivingEntity shooter, Vec3 origin, Vec3 aimPoint,
                                          float damage, double range, boolean playerSource) {
        ShotResult r = shoot(level, shooter, origin, aimPoint, damage, range, playerSource);
        Vec3 dir = aimPoint.subtract(origin);
        if (dir.lengthSqr() > 1.0E-6) {
            dir = dir.normalize();
            muzzle(level, shooter, origin, dir);
            tracer(level, muzzlePos(shooter, dir), r.end());
        }
        return r;
    }

    public static void muzzle(ServerLevel level, LivingEntity shooter, Vec3 origin, Vec3 dir) {
        Vec3 p = origin.add(dir.scale(0.6)).subtract(0, 0.15, 0);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, p.x, p.y, p.z, 5, 0.1, 0.1, 0.1, 0.02);
        level.sendParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 3, 0.05, 0.05, 0.05, 0.02);
        level.playSound(null, p.x, p.y, p.z, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.HOSTILE, 1.4F, 0.7F);
        level.playSound(null, p.x, p.y, p.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.3F, 1.9F);
    }

    /** One crit every 1.5 blocks and one smoke every 3, at most 30 particles (a long ray draws only its nearer part). */
    public static void tracer(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        double len = d.length();
        if (len < 0.5) return;
        Vec3 step = d.scale(1.0 / len);
        int count = 0;
        for (int i = 0; i * 1.5 < len && count < 30; i++) {
            Vec3 p = from.add(step.scale(i * 1.5));
            level.sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 1, 0, 0, 0, 0);
            count++;
            if (i % 2 == 0 && count < 30) {
                level.sendParticles(ParticleTypes.SMOKE, p.x, p.y, p.z, 1, 0, 0, 0, 0);
                count++;
            }
        }
    }

    /** Thin red telegraph laser, a dust particle every 2 blocks, at most 12 per call. */
    public static void aimLine(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        double len = d.length();
        if (len < 0.5) return;
        Vec3 step = d.scale(1.0 / len);
        DustParticleOptions dust = new DustParticleOptions(new Vector3f(1.0F, 0.15F, 0.15F), 0.6F);
        for (int i = 0; i * 2.0 < len && i < 12; i++) {
            Vec3 p = from.add(step.scale(i * 2.0));
            level.sendParticles(dust, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
    }

    /** Visual muzzle point (the shot itself starts at the eye so cover cannot be shot through). */
    public static Vec3 muzzlePos(LivingEntity e, Vec3 dir) {
        return e.getEyePosition().add(dir.scale(0.5)).subtract(0, 0.15, 0);
    }
}
