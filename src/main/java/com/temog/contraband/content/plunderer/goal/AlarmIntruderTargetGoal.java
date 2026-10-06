// New (DESIGN2 s6.7). While the ship alarm is up every Plunderer aboard knows where the intruders are, through walls,
// sneaking and invisibility: the AI equivalent of "the intruder glows for the crew". Villagers are NOT intruders (the brig
// may hold captives), so the normal villager goals still apply. Same priority as, and registered before, the sight-based
// player goal; HurtByTargetGoal (1) still wins.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

public class AlarmIntruderTargetGoal extends TargetGoal {
    private static final int EVAL_INTERVAL = 10;
    private static final double SCAN_RADIUS = 48.0D;
    private static final double FOLLOW = 64.0D;
    // The Captain rings for a threat up to 24 blocks away, so the crew must find intruders on a perimeter around the hull,
    // not just inside it (Sol review). Keep > scan so a target at the edge does not flip-flop.
    private static final int SCAN_INFLATE = 12;
    private static final int KEEP_INFLATE = 16;
    private static final TargetingConditions CONDITIONS =
            TargetingConditions.forCombat().range(FOLLOW).ignoreLineOfSight().ignoreInvisibilityTesting();

    private final PlundererEntity crew;
    private long nextEval;
    @Nullable private LivingEntity intruder;

    public AlarmIntruderTargetGoal(PlundererEntity crew) {
        super(crew, false);   // mustSee false: TargetGoal never runs its 60-tick unseen timeout, so walls do not drop him
        this.crew = crew;
        this.setFlags(EnumSet.of(Flag.TARGET));
    }

    static boolean isIntruderType(LivingEntity e) {
        if (e instanceof Player p) return !p.isCreative() && !p.isSpectator();
        return e instanceof IronGolem;
    }

    @Override
    public boolean canUse() {
        long now = this.crew.level().getGameTime();
        if (now < this.nextEval) return false;
        this.nextEval = now + EVAL_INTERVAL;
        if (!ContrabandConfig.Plunderer.SHIP_ALARM.get() || !this.crew.isAlarmed()) return false;
        BoundingBox box = this.crew.getAlarmBox();
        if (box == null) return false;
        // Already on an intruder: nothing to do. A captive-villager target (or none) is dropped for one.
        LivingEntity current = this.crew.getTarget();
        if (current != null && current.isAlive() && isIntruderType(current)) return false;
        AABB area = AABB.of(box).inflate(SCAN_INFLATE).intersect(this.crew.getBoundingBox().inflate(SCAN_RADIUS));
        List<LivingEntity> found = this.crew.level().getEntitiesOfClass(LivingEntity.class, area, e ->
                isIntruderType(e) && e.isAlive() && this.crew.canAttack(e)
                        && !CombatRangePolicy.isAllied(this.crew, e) && CONDITIONS.test(this.crew, e));
        this.intruder = found.stream().min(Comparator.comparingDouble(this.crew::distanceToSqr)).orElse(null);
        return this.intruder != null;
    }

    @Override
    public void start() {
        this.targetMob = this.intruder;
        this.crew.setTarget(this.intruder);
        super.start();
    }

    @Override
    public boolean canContinueToUse() {
        LivingEntity target = this.crew.getTarget();
        BoundingBox box = this.crew.getAlarmBox();
        if (!this.crew.isAlarmed() || box == null || target == null) return false;
        if (!box.inflatedBy(KEEP_INFLATE).isInside(target.blockPosition())) return false;
        return super.canContinueToUse();
    }

    @Override
    public void stop() {
        super.stop();   // clears the target; the normal sight-based goals then take over (the "downgrade")
        this.intruder = null;
    }

    @Override
    protected double getFollowDistance() {
        return FOLLOW;
    }
}
