// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/entities/goals/IAmTheCaptainGoal.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits). Changes: warn-once instead of a spawn-time crash, tag test moved into canUse, config enable supplier.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.Contraband;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.registry.ContrabandTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

public class IAmTheCaptainGoal extends Goal {
    private static final Set<EntityType<?>> WARNED = ConcurrentHashMap.newKeySet();
    private final Mob mob;
    private final BooleanSupplier enabled;

    public IAmTheCaptainGoal(Mob mob) {
        this(mob, () -> true);
    }

    public IAmTheCaptainGoal(Mob mob, BooleanSupplier enabled) {
        this.mob = mob;
        this.enabled = enabled;
        // upstream Preconditions.checkArgument crashes every spawn when the tag is misfiled (REVIEWED-PLAN s8)
        if (!mob.getType().is(ContrabandTags.CAN_STEER_BOATS) && WARNED.add(mob.getType())) {
            Contraband.LOGGER.warn("[Contraband] {} is not in #{}; it will never take the helm of a boat",
                    EntityType.getKey(mob.getType()), ContrabandTags.CAN_STEER_BOATS.location());
        }
    }

    @Override
    public boolean canUse() {
        if (!(this.mob.getVehicle() instanceof Boat b)) return false;
        if (this.mob instanceof PlundererEntity p && !p.usesCrewBoatAi()) return false;   // v3 boats: the Plunderlord never takes the helm
        if (!this.enabled.getAsBoolean() || !this.mob.getType().is(ContrabandTags.CAN_STEER_BOATS)) return false;
        LivingEntity captain = b.getControllingPassenger();
        if (captain == null || captain == this.mob) return false;
        // SB1 (LEAD-PLAN-shared-boat.md): never hijack a player's boat, idle or not - only crew reclaims the wheel.
        if (captain instanceof Player) return false;
        // someone who can't steer took the front seat
        return !captain.getType().is(ContrabandTags.CAN_STEER_BOATS);
    }

    @Override
    public void start() {
        if (this.mob.getVehicle() instanceof Boat b) {
            List<Entity> allPassengers = b.getPassengers();   // immutable snapshot (Entity.java:148,2882)
            b.ejectPassengers();
            this.mob.startRiding(b, true);
            for (Entity other : allPassengers) {
                if (other != this.mob) {
                    other.startRiding(b, true);
                }
            }
        }
    }
}
