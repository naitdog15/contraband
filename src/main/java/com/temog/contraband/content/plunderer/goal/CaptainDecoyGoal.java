// New (plunderer v2, lord lane). Decoy behaviour: walk at the target from the front and swing for show; never deals damage.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.weapon.CutlassCombat;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

public class CaptainDecoyGoal extends Goal {
    private final PlundererEntity decoy;
    private int swingCooldown;
    private int repath;

    public CaptainDecoyGoal(PlundererEntity decoy) {
        this.decoy = decoy;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public boolean canUse() {
        LivingEntity t = this.decoy.getTarget();
        return this.decoy.isDecoy() && t != null && t.isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        return this.canUse();
    }

    @Override
    public void start() {
        this.decoy.setAggressive(true);
        this.swingCooldown = 10 + this.decoy.getRandom().nextInt(10);
        this.repath = 0;
    }

    @Override
    public void tick() {
        LivingEntity target = this.decoy.getTarget();
        if (target == null) return;
        if (this.decoy.tickCount % 20 == 0 && this.decoy.level() instanceof ServerLevel sl
                && sl.getEntity(this.decoy.getDecoyOwner()) instanceof PlundererEntity o && o.getTarget() != null) {
            this.decoy.setTarget(o.getTarget());
            target = o.getTarget();
        }
        this.decoy.getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (--this.repath <= 0) {
            this.repath = 10;
            Vec3 front = target.position().add(CutlassCombat.backDirection(target).scale(-2.0));
            this.decoy.getNavigation().moveTo(front.x, front.y, front.z, 0.9D);
        }
        if (this.swingCooldown > 0) {
            this.swingCooldown--;
        } else if (this.decoy.distanceTo(target) <= 2.5) {
            this.decoy.swing(InteractionHand.MAIN_HAND);
            this.swingCooldown = 25 + this.decoy.getRandom().nextInt(11);
        }
    }

    @Override
    public void stop() {
        this.decoy.getNavigation().stop();
        this.decoy.setAggressive(false);
    }
}
