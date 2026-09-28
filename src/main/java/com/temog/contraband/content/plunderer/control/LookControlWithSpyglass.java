// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/entities/controllers/LookControlWithSpyglass.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.plunderer.control;

import com.temog.contraband.content.plunderer.ISpyglassMob;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.LookControl;

public class LookControlWithSpyglass<M extends Mob & ISpyglassMob> extends LookControl {
    private final M spyglassMob;

    private int useSpyglassDuration = 0;

    public LookControlWithSpyglass(M mob) {
        super(mob);
        this.spyglassMob = mob;
    }

    @Override
    public void setLookAt(double x, double y, double z, float deltaYaw, float deltaPitch) {
        super.setLookAt(x, y, z, deltaYaw, deltaPitch);

        double dist = this.mob.distanceToSqr(x, y, z);
        double startUsingSpyglassDist = this.spyglassMob.getStartUsingSpyglassDistance();
        boolean shouldUseSpyglass = dist >= startUsingSpyglassDist * startUsingSpyglassDist;
        this.spyglassMob.setUsingSpyglass(shouldUseSpyglass);
        if (shouldUseSpyglass) {
            this.useSpyglassDuration = 10; //after 10 ticks pull out spyglass
        } else {
            this.useSpyglassDuration = 0;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.useSpyglassDuration > 0) {
            this.useSpyglassDuration--;
            if (this.useSpyglassDuration == 0) {
                this.spyglassMob.setUsingSpyglass(false);
            }
        }
    }
}
