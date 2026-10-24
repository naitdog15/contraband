package com.temog.contraband.content.plunderer.weapon;

import java.util.List;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Shared cutlass rules: ability gate, backstab geometry, mob/player melee strike, and the player's Lunge and Shadow Step. */
public final class CutlassCombat {
    private CutlassCombat() {}

    /** Damage multiplier for a cutlass hit from behind. Applied once, in CutlassEvents only: callers never multiply again. */
    public static final float BACKSTAB_MULTIPLIER = 2.0F;
    /** Per-attacker backstab lockout; shorter than a full-charge cutlass swing (~11 ticks) so every proper swing counts. */
    public static final int BACKSTAB_LOCKOUT_TICKS = 10;
    public static final int LUNGE_COOLDOWN = 40;
    public static final int STEP_COOLDOWN = 50;
    public static final double STEP_RANGE = 4.0;
    private static final double BEHIND_COS = -0.6428;      // cos(130 deg): within 50 deg of straight behind the body
    private static final double BACKSTAB_REACH = 4.5;      // horizontal, measured to the target's edge
    private static final double BACKSTAB_MAX_DY = 2.5;

    /** Cheap, side-independent gate for the player's active abilities (the server also checks WEAPONS_ENABLED). */
    public static boolean canUseAbilities(Player player) {
        return player.isAlive() && !player.isPassenger() && !player.isInWaterOrBubble() && !player.isInLava()
                && !player.isFallFlying() && !player.getAbilities().flying;
    }

    /**
     * Full backstab test for a melee hit: the target has a facing, the attacker is within 50 deg of straight behind its
     * body AND outside the front half of its head's view (a target that looks at you cannot be backstabbed), within
     * 4.5 blocks of its edge and 2.5 blocks of its height. Riders and their mounts never backstab each other.
     */
    public static boolean isBackstab(LivingEntity attacker, LivingEntity target) {
        if (attacker == null || target == null || attacker == target || !target.isAlive()) return false;
        if (attacker.getVehicle() == target || target.getVehicle() == attacker) return false;
        double vx = attacker.getX() - target.getX();
        double vz = attacker.getZ() - target.getZ();
        double len = Math.sqrt(vx * vx + vz * vz);
        if (len - target.getBbWidth() * 0.5 > BACKSTAB_REACH || Math.abs(attacker.getY() - target.getY()) > BACKSTAB_MAX_DY) return false;
        return isBehindPosition(target, attacker.getX(), attacker.getZ());
    }

    /** Cone-only test with no reach cap, for AI landing checks: is world point (x, z) on the target's back side? */
    public static boolean isBehindPosition(LivingEntity target, double x, double z) {
        if (!hasFacing(target)) return false;
        double vx = x - target.getX();
        double vz = z - target.getZ();
        double len = Math.sqrt(vx * vx + vz * vz);
        if (len < 0.05) return false;
        vx /= len;
        vz /= len;
        Vec3 back = backDirection(target);
        if (-(back.x * vx + back.z * vz) > BEHIND_COS) return false;   // body forward . v must be <= cos(130 deg)
        float head = target.getYHeadRot() * ((float) Math.PI / 180F);
        return -Math.sin(head) * vx + Math.cos(head) * vz <= 0.0;      // and not in front of the head
    }

    /** Unit horizontal vector out of the target's back (opposite its body yaw). Landing spot: target.position().add(backDirection(t).scale(d)). */
    public static Vec3 backDirection(LivingEntity target) {
        float yaw = target.yBodyRot * ((float) Math.PI / 180F);
        return new Vec3(Math.sin(yaw), 0.0, -Math.cos(yaw));
    }

    /** @deprecated use {@link #isBackstab}; kept so older callers keep compiling. */
    @Deprecated
    public static boolean isBehind(LivingEntity attacker, LivingEntity target) {
        return isBackstab(attacker, target);
    }

    /** Sleepers, shulkers and the dragon have no meaningful back. */
    private static boolean hasFacing(LivingEntity target) {
        return !target.isSleeping() && !(target instanceof Shulker) && !(target instanceof EnderDragon);
    }

    /**
     * Melee hit for mob abilities (Flurry) and the player's lunge. Optionally clears i-frames first so quick swings all
     * land; adds 0.3 knockback and a sweep particle. Backstab applies through {@link CutlassEvents} (never multiply here).
     */
    public static boolean strike(LivingEntity attacker, LivingEntity target, float damage, boolean resetIframes) {
        if (!(attacker.level() instanceof ServerLevel level)) return false;
        if (resetIframes) target.invulnerableTime = 0;
        boolean hit = target.hurt(attacker instanceof Player p ? level.damageSources().playerAttack(p)
                : level.damageSources().mobAttack(attacker), damage);
        if (hit) {
            target.knockback(0.3, attacker.getX() - target.getX(), attacker.getZ() - target.getZ());
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY(0.5), target.getZ(), 1, 0, 0, 0, 0);
        }
        return hit;
    }

    /** Boarding Lunge: a grounded hop forward plus an instant strike on the nearest hostile in front. */
    public static boolean lunge(ServerPlayer player, net.minecraft.world.item.ItemStack stack) {
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle();
        double hl = Math.sqrt(look.x * look.x + look.z * look.z);
        if (hl < 0.1) return false;
        Vec3 dir = new Vec3(look.x / hl, 0, look.z / hl);

        // pick the target before moving so the strike is judged from where the player stood
        Vec3 origin = player.position().add(0, 0.9, 0);
        AABB box = new AABB(origin, origin.add(dir.scale(3.5))).inflate(0.9, 0.5, 0.9);
        List<LivingEntity> found = level.getEntitiesOfClass(LivingEntity.class, box, e -> e != player && e.isAlive()
                && player.hasLineOfSight(e) && !player.isAlliedTo(e) && isHostileTo(player, e));
        LivingEntity victim = null;
        double best = Double.MAX_VALUE;
        for (LivingEntity e : found) {
            double d = e.distanceToSqr(player);
            if (d < best) { best = d; victim = e; }
        }

        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 1.0F, 1.3F);
        level.sendParticles(ParticleTypes.POOF, player.getX(), player.getY() + 0.1, player.getZ(), 6, 0.3, 0.05, 0.3, 0.02);
        player.setDeltaMovement(dir.x * 0.9, 0.25, dir.z * 0.9);
        player.hurtMarked = true;
        player.connection.send(new ClientboundSetEntityMotionPacket(player));

        if (victim != null) {
            float damage = 0.75F * (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
            if (victim.hurt(level.damageSources().playerAttack(player), damage)) {
                victim.knockback(0.4, -dir.x, -dir.z);
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, victim.getX(), victim.getY(0.5), victim.getZ(), 1, 0, 0, 0, 0);
            }
        }
        return true;
    }

    /** Shadow Step: horizontal blink up to 4 blocks along the look direction, then a 1.5 s cutlass-breakable invisibility. */
    public static boolean shadowStep(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle();
        double hl = Math.sqrt(look.x * look.x + look.z * look.z);
        Vec3 dest = null;
        if (hl >= 0.1) dest = ShadowStep.findLanding(level, player, new Vec3(look.x / hl, 0, look.z / hl), STEP_RANGE);
        if (dest == null) {
            playSound(level, player, SoundEvents.DISPENSER_FAIL);
            return false;
        }
        ShadowStep.blink(level, player, dest, true);
        return true;
    }

    private static void playSound(ServerLevel level, LivingEntity at, SoundEvent sound) {
        level.playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    /** Hostile-ish only: monsters, mobs already targeting the player, and other players (hurt() enforces PvP rules). */
    private static boolean isHostileTo(Player player, LivingEntity e) {
        if (e instanceof Enemy) return true;
        if (e instanceof Mob m && m.getTarget() == player) return true;
        return e instanceof Player && player.getServer() != null && player.getServer().isPvpAllowed();
    }
}
