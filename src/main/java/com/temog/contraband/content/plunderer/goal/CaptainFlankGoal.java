// New (plunderer v2, lord lane). Port of Chocolate Quest's AIHumanAttackAggressiveBackstab for the Plunderlord: circle to the
// target's back, de-cloak with an 8 tick tell, then cut. The cutlass backstab bonus is applied by CutlassEvents, never here.
package com.temog.contraband.content.plunderer.goal;

import java.util.EnumSet;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererVariant;
import com.temog.contraband.content.plunderer.weapon.CutlassCombat;
import com.temog.contraband.content.plunderer.weapon.ShadowStep;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

public class CaptainFlankGoal extends Goal {
    private static final int REPATH = 5;
    /** Ticks between becoming visible and the stab (Astra: visible at the cue, the cut lands 0.4 s later). */
    private static final int DECLOAK_TELL = 8;
    private static final int PATIENCE_P1 = 30;
    private static final int PATIENCE_P2 = 20;
    private static final int COOLDOWN_P1 = 20;
    private static final int COOLDOWN_P2 = 14;
    private static final double DECLOAK_DIST = 3.0;

    private final PlundererEntity captain;
    private int attackCooldown;
    private int inRangeTicks;
    private int repath;
    private long strikeNotBefore = -1;

    public CaptainFlankGoal(PlundererEntity captain) {
        this.captain = captain;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    /**
     * Unthrottled on purpose: this goal shares priority 4 with the generic melee, and equal priorities never interrupt, so
     * the generic melee yields to the Plunderlord while this holds (PlundererEntity.registerGoals). Every check is cheap.
     */
    public static boolean eligibleFor(PlundererEntity c) {
        if (c.getVariant() != PlundererVariant.CAPTAIN || c.isDecoy() || !ContrabandConfig.Plunderer.CAPTAIN_MINIBOSS.get()) return false;
        if (!c.isAlive() || c.isPassenger() || c.isInWaterOrBubble() || c.isHiding() || c.isCaptainHoldingBack()) return false;
        LivingEntity t = c.getTarget();
        if (t == null || !t.isAlive()) return false;
        if (CombatRangePolicy.isAllied(c, t) || !CombatRangePolicy.meleeEligible(c, t)) return false;
        // Ship leash, identical to CaptainAbilityGoal.baseCanUse.
        return CaptainShipBounds.withinLeash(c);
    }

    @Override
    public boolean canUse() {
        return eligibleFor(this.captain);
    }

    @Override
    public boolean canContinueToUse() {
        return eligibleFor(this.captain);
    }

    @Override
    public void start() {
        this.attackCooldown = 0;
        this.inRangeTicks = 0;
        this.repath = 0;
        this.strikeNotBefore = -1;
        this.captain.setAggressive(true);
    }

    @Override
    public void tick() {
        PlundererEntity c = this.captain;
        LivingEntity t = c.getTarget();
        if (t == null) return;
        c.getLookControl().setLookAt(t, 30.0F, 30.0F);
        long now = c.level().getGameTime();

        if (--this.repath <= 0) {
            this.repath = REPATH;
            Vec3 back = CutlassCombat.backDirection(t);
            double vx = c.getX() - t.getX();
            double vz = c.getZ() - t.getZ();
            double len = Math.sqrt(vx * vx + vz * vz);
            // 0 = already behind the target, 180 = dead ahead of it.
            double angle = len < 1e-4 ? 180.0
                    : Math.toDegrees(Math.acos(Mth.clamp((vx * back.x + vz * back.z) / len, -1.0, 1.0)));
            // CQ AIHumanAttackAggressiveBackstab:26, with a 0.8 floor so he never paths into the target.
            double d = Mth.clamp(angle / 60.0, 0.8, 2.5);
            Vec3 p = t.position().add(back.scale(d));
            Vec3 stand = ShadowStep.findStand(c.level(), c, p.x, t.getY(), p.z);
            Vec3 goal = stand != null ? stand : t.position();
            c.getNavigation().moveTo(goal.x, goal.y, goal.z, c.isMirageInvisible() ? 1.15D : 1.0D);
        }

        if (this.attackCooldown > 0) this.attackCooldown--;
        double reachSqr = (c.getBbWidth() * 2.0F) * (c.getBbWidth() * 2.0F) + t.getBbWidth();
        boolean inReach = c.distanceToSqr(t) <= reachSqr && c.hasLineOfSight(t);
        this.inRangeTicks = inReach ? this.inRangeTicks + 1 : 0;
        boolean behind = CutlassCombat.isBackstab(c, t);

        // De-cloak, the fairness cue: he becomes visible AT the cue and the stab is held for DECLOAK_TELL ticks.
        if (c.isMirageInvisible() && c.distanceTo(t) <= DECLOAK_DIST && (behind || inReach)) {
            c.removeEffect(MobEffects.INVISIBILITY);
            CaptainFx.decloak((ServerLevel) c.level(), c);   // Astra E5 visual + decloak sound, same tick
            this.strikeNotBefore = now + DECLOAK_TELL;
        }

        int patience = c.isEnraged() ? PATIENCE_P2 : PATIENCE_P1;
        if (inReach && this.attackCooldown == 0 && !c.isMirageInvisible() && now >= this.strikeNotBefore
                && (behind || this.inRangeTicks >= patience)) {
            c.swing(InteractionHand.MAIN_HAND);
            c.doHurtTarget(t);   // the cutlass backstab bonus is applied by CutlassEvents, never here
            this.attackCooldown = c.isEnraged() ? COOLDOWN_P2 : COOLDOWN_P1;
            this.inRangeTicks = 0;
        }
    }

    @Override
    public void stop() {
        this.captain.getNavigation().stop();
        this.captain.setAggressive(false);
        this.strikeNotBefore = -1;
    }
}
