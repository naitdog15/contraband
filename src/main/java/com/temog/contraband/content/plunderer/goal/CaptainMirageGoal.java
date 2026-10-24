// New (plunderer v2, lord lane). Chocolate Quest pirate-captain mirage: bait swap in place, blink behind the target,
// go invisible and leave decoys in front so the player cannot tell which Plunderlord is real.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererRegistry;
import com.temog.contraband.content.plunderer.weapon.CutlassCombat;
import com.temog.contraband.content.plunderer.weapon.ShadowStep;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class CaptainMirageGoal extends CaptainAbilityGoal {
    private static final int WARMUP = 10;
    private static final int INVIS_P1 = 100;
    private static final int INVIS_P2 = 140;
    /** Decoy lifetime in ticks, plus 0..40 random. */
    private static final int DECOY_LIFE = 160;
    /** CQ fires the mirage below 450/500 health. */
    private static final float HEALTH_GATE = 0.9F;
    /** CQ invisibleCD 200 plus the warmup. */
    private static final int BASE_COOLDOWN = 240;
    private static final double MAX_RANGE = 16.0;
    private static final int EXTRA_DECOYS_P1 = 1;
    private static final int EXTRA_DECOYS_P2 = 2;
    private static final double BAIT_RANGE = 40.0;
    private static final int[] BACK_OFFSETS = {0, 25, -25, 45, -45};
    private static final double[] BACK_DISTS = {4.0, 3.0, 5.0};
    private static final int[] FRONT_ANGLES = {0, 60, -60, 100, -100};
    private static final double[] FRONT_DISTS = {3.5, 4.5};

    @Nullable
    private Vec3 landing;

    public CaptainMirageGoal(PlundererEntity captain) {
        super(captain);
    }

    @Override
    public boolean canUse() {
        if (!this.evalDue()) return false;
        PlundererEntity c = this.captain;
        long now = c.level().getGameTime();
        if (now < c.getMirageReadyAt() || now < this.cooldownUntil || !this.baseCanUse()) return false;
        if (c.getHealth() >= c.getMaxHealth() * HEALTH_GATE || c.hasEffect(MobEffects.INVISIBILITY)) return false;
        LivingEntity t = c.getTarget();
        if (c.distanceTo(t) > MAX_RANGE) return false;
        return this.planLanding(t) != null;
    }

    @Override
    public void start() {
        this.begin(PlundererEntity.ACTION_CAST_STEP, WARMUP, SoundEvents.ILLUSIONER_PREPARE_MIRROR, 1.0F);
        this.landing = this.planLanding(this.captain.getTarget());
    }

    @Override
    public void tick() {
        LivingEntity target = this.captain.getTarget();
        if (target == null || this.done) return;
        this.faceAndHold();
        this.trackLineOfSight();
        if (this.isCancelled()) return;
        if (++this.warmupTick >= WARMUP) this.perform(target);
    }

    private void perform(LivingEntity target) {
        this.done = true;
        PlundererEntity c = this.captain;
        ServerLevel sl = this.serverLevel();
        long now = sl.getGameTime();
        Vec3 dest = this.landing == null ? null : CaptainShipBounds.findShipStand(c, this.landing.x, this.landing.y, this.landing.z);
        if (dest == null) dest = this.planLanding(target);
        if (dest == null) {
            c.setMirageReadyAt(now + 60);
            c.setNextAbilityTick(now + 30);
            return;
        }
        Vec3 origin = c.position();
        float yaw = c.getYRot();
        List<Vec3> spots = this.planDecoySpots(target, dest, c.isEnraged() ? EXTRA_DECOYS_P2 : EXTRA_DECOYS_P1);
        popDecoys(sl, c);
        CaptainFx.mirageCast(sl, c);
        // CQ bait: an exact copy left at his old spot; no materialize fx (the cast fx is its spawn treatment).
        PlundererEntity bait = spawnDecoy(sl, c, origin, yaw, false);
        if (bait != null) {
            for (Mob m : sl.getEntitiesOfClass(Mob.class, c.getBoundingBox().inflate(BAIT_RANGE, 8.0, BAIT_RANGE),
                    m -> m != c && !(m instanceof PlundererEntity) && m.getTarget() == c)) {
                m.setTarget(bait);
            }
        }
        ShadowStep.blink(sl, c, dest, false, false);
        c.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, c.isEnraged() ? INVIS_P2 : INVIS_P1, 0, false, false, false));
        float face = yawToward(dest, target);
        c.setYRot(face);
        c.setYHeadRot(face);
        c.setYBodyRot(face);
        for (Vec3 s : spots) spawnDecoy(sl, c, s, yawToward(s, target), true);
        long cd = now + this.scaledCooldown(BASE_COOLDOWN);
        c.setMirageReadyAt(cd);
        this.cooldownUntil = cd;
        c.setNextAbilityTick(now + 30);   // no Flurry queued: CaptainFlankGoal drives approach, decloak and strike
    }

    /** A ship-bound stand behind the target (by its body yaw) with a clear line to it; null if none. */
    @Nullable
    private Vec3 planLanding(@Nullable LivingEntity target) {
        if (target == null) return null;
        Vec3 back = CutlassCombat.backDirection(target);
        for (double d : BACK_DISTS) {
            for (int off : BACK_OFFSETS) {
                Vec3 r = rotate(back, off);
                Vec3 s = CaptainShipBounds.findShipStand(this.captain, target.getX() + r.x * d, target.getY(), target.getZ() + r.z * d);
                if (s == null || Math.abs(s.y - target.getY()) > 1.5) continue;
                if (!CutlassCombat.isBehindPosition(target, s.x, s.z)) continue;
                if (this.captain.level().clip(new ClipContext(s.add(0.0, 1.0, 0.0), target.getEyePosition(),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this.captain)).getType() != HitResult.Type.MISS) continue;
                return s;
            }
        }
        return null;
    }

    /** Stands in front of the target for the extra decoys (the real one is behind). */
    private List<Vec3> planDecoySpots(LivingEntity target, Vec3 dest, int count) {
        List<Vec3> out = new ArrayList<>();
        Vec3 front = CutlassCombat.backDirection(target).scale(-1.0);
        for (int ang : FRONT_ANGLES) {
            for (double d : FRONT_DISTS) {
                if (out.size() >= count) return out;
                Vec3 r = rotate(front, ang);
                Vec3 s = CaptainShipBounds.findShipStand(this.captain, target.getX() + r.x * d, target.getY(), target.getZ() + r.z * d);
                if (s == null || Math.abs(s.y - target.getY()) > 1.5) continue;
                if (s.distanceTo(dest) < 1.5) continue;
                boolean close = false;
                for (Vec3 o : out) {
                    if (s.distanceTo(o) < 1.5) { close = true; break; }
                }
                if (close) continue;
                out.add(s);
            }
        }
        return out;
    }

    private static Vec3 rotate(Vec3 v, int degrees) {
        double a = Math.toRadians(degrees);
        double cos = Math.cos(a);
        double sin = Math.sin(a);
        return new Vec3(v.x * cos - v.z * sin, 0.0, v.x * sin + v.z * cos);
    }

    @Nullable
    private static PlundererEntity spawnDecoy(ServerLevel sl, PlundererEntity owner, Vec3 feet, float yaw, boolean fx) {
        PlundererEntity d = PlundererRegistry.PLUNDERER.get().create(sl);
        if (d == null) return null;
        d.moveTo(feet.x, feet.y, feet.z, yaw, 0.0F);
        d.setYHeadRot(yaw);
        d.setYBodyRot(yaw);
        d.becomeDecoy(owner, DECOY_LIFE + sl.getRandom().nextInt(41));
        d.setTarget(owner.getTarget());
        if (fx) CaptainFx.decoyMaterialize(sl, feet);
        sl.addFreshEntity(d);
        return d;
    }

    /** Pops every decoy this captain owns (also called when he dies or re-casts). */
    public static void popDecoys(ServerLevel sl, PlundererEntity owner) {
        UUID id = owner.getUUID();
        for (PlundererEntity e : sl.getEntitiesOfClass(PlundererEntity.class, owner.getBoundingBox().inflate(48.0),
                e -> id.equals(e.getDecoyOwner()))) {
            e.popDecoy();
        }
    }

    private static float yawToward(Vec3 from, LivingEntity to) {
        return (float) (Mth.atan2(to.getZ() - from.z, to.getX() - from.x) * (180.0F / (float) Math.PI)) - 90.0F;
    }

    @Override
    public void stop() {
        super.stop();
        this.landing = null;
    }
}
