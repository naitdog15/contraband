// New (Captain mini-boss). Telegraphed summon of a few temporary crew members; capped per fight and per encounter.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererVariant;
import com.temog.contraband.content.plunderer.weapon.ShadowStep;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class CaptainCrewCallGoal extends CaptainAbilityGoal {
    private static final int WARMUP = 40;
    private static final int TOTAL_CAP = 8;
    /** Alive plunderers (crew or not) within 32 blocks at which he stops calling more. */
    private static final int ENCOUNTER_CAP = 9;
    private static final int SKIP_COOLDOWN = 100;

    private final List<Vec3> spots = new ArrayList<>();

    public CaptainCrewCallGoal(PlundererEntity captain) {
        super(captain);
    }

    @Override
    public boolean canUse() {
        boolean forced = this.captain.isCrewCallForced();
        // Forced (phase change): ignores the throttle, the global gap and this goal's cooldown; never the rest.
        // (The selector already polls canUse only every 2nd tick, so the forced path needs no extra throttle.)
        if (!forced && !this.evalDue()) return false;
        if (!forced && this.captain.level().getGameTime() < this.cooldownUntil) return false;
        if (!ContrabandConfig.Plunderer.CAPTAIN_CREW_CALL.get()) {
            this.captain.setCrewCallForced(false);
            return false;
        }
        if (!this.baseCanUse(forced, false)) return false;
        if (this.captain.distanceTo(this.captain.getTarget()) > 20.0) return false;
        // One 64 block query per attempt: a skip below costs a 100 tick cooldown, so it cannot repeat every poll.
        int count = this.planSpots();
        this.captain.setCrewCallForced(false);
        if (count <= 0) {
            this.cooldownUntil = this.captain.level().getGameTime() + SKIP_COOLDOWN;
            return false;
        }
        return true;
    }

    /** Applies the caps, then marks up to that many spawn spots. Returns how many spots were marked. */
    private int planSpots() {
        this.spots.clear();
        PlundererEntity c = this.captain;
        int total = c.getCrewSummonedTotal();
        if (total >= TOTAL_CAP) return 0;
        List<PlundererEntity> around = CaptainCrew.plunderersAround(c);
        UUID id = c.getUUID();
        List<PlundererEntity> crew = CaptainCrew.aliveCrew(around, id);
        boolean enraged = c.isEnraged();
        int want = Math.min(Math.min(enraged ? 3 : 2, (enraged ? 4 : 3) - crew.size()), TOTAL_CAP - total);
        if (want <= 0 || CaptainCrew.countWithin(around, c, 32.0) >= ENCOUNTER_CAP) return 0;
        BlockPos home = c.getShipHomePos();
        int reach = PlundererAICommon.SHIP_HOME_RESTRICT_RADIUS + 4;
        for (int i = 0; i < want; i++) {
            for (int attempt = 0; attempt < 12; attempt++) {
                double a = c.getRandom().nextDouble() * Math.PI * 2.0;
                double r = 2.0 + c.getRandom().nextDouble() * 2.0;
                Vec3 stand = ShadowStep.findStand(c.level(), c, c.getX() + Math.cos(a) * r, c.getY(), c.getZ() + Math.sin(a) * r);
                if (stand == null) continue;
                if (home != null && stand.distanceToSqr(Vec3.atCenterOf(home)) > (double) (reach * reach)) continue;
                boolean crowded = false;
                for (Vec3 other : this.spots) if (other.distanceToSqr(stand) < 1.0) crowded = true;
                if (crowded) continue;
                this.spots.add(stand);
                break;
            }
        }
        return this.spots.size();
    }

    @Override
    public void start() {
        this.begin(PlundererEntity.ACTION_CAST_CREW, WARMUP, SoundEvents.EVOKER_PREPARE_SUMMON, 1.0F);
    }

    @Override
    public void tick() {
        if (this.done) return;
        this.faceAndHold();
        this.trackLineOfSight();
        if (this.isCancelled()) return;
        this.warmupTick++;
        if (this.warmupTick % 4 == 0) {
            for (Vec3 spot : this.spots) this.ring(ParticleTypes.CRIT, spot.add(0.0, 0.1, 0.0), 8, 0.6);
        }
        if (this.warmupTick >= WARMUP) this.perform();
    }

    private void perform() {
        this.done = true;
        PlundererEntity c = this.captain;
        LivingEntity target = c.getTarget();
        c.playSound(SoundEvents.EVOKER_CAST_SPELL, 1.0F, 1.0F);
        // Fresh variant pool inputs (a crew Gunner may have died or spawned during the warmup).
        boolean gunnerAlive = false;
        for (PlundererEntity e : CaptainCrew.aliveCrew(CaptainCrew.plunderersAround(c), c.getUUID()))
            if (e.getVariant() == PlundererVariant.GUNNER) gunnerAlive = true;
        for (Vec3 spot : this.spots) {
            Vec3 stand = ShadowStep.findStand(c.level(), c, spot.x, spot.y, spot.z);   // drop spots that went bad
            if (stand == null) continue;
            PlundererEntity crew = CaptainCrew.spawnCrew(this.serverLevel(), c, stand, target, gunnerAlive);
            // One crew Gunner at a time, also within a single cast.
            if (crew != null && crew.getVariant() == PlundererVariant.GUNNER) gunnerAlive = true;
        }
        this.cooldownUntil = c.level().getGameTime() + this.scaledCooldown(500);
        c.setNextAbilityTick(c.level().getGameTime() + 30);
    }

    @Override
    public void stop() {
        super.stop();
        this.spots.clear();
    }
}
