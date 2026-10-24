// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/entities/goals/AbandonShipGoal.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits). Changes: ContrabandTags, BlockPathTypes, protected mob field (A3a.md:180 drops its own duplicate).
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.registry.ContrabandTags;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

public class AbandonShipGoal extends Goal {
    protected final Mob mob;
    private final int ticksToDismount;

    private int tickOnEdge = 0;
    // SB1 (LEAD-PLAN-shared-boat.md): true while the currently-passing canUse() call is the player-boat escape
    // valve (a Plunderer-only case; see isPlayerBoatEscape), so start() can skip the ordinary countdown - the wait
    // already happened in PlundererEntity#getPlayerBoatEscapeTicks, counted every real server tick independently of
    // this goal's own canUse()/tick() (which never run while the "my captain my captain" style checks below never
    // even get a chance to fire, since a Player is never in #can_steer_boats).
    private boolean playerBoatEscape = false;

    public AbandonShipGoal(Mob mob, int ticksToDismount) {
        this.mob = mob;
        this.ticksToDismount = ticksToDismount;
    }

    public AbandonShipGoal(Mob mob) {
        this(mob, PlundererAICommon.TIME_TO_DISMOUNT_BOAT);
    }

    @Override
    public boolean canUse() {
        Entity vehicle = this.mob.getVehicle();
        if (vehicle != null && vehicle.getType().is(ContrabandTags.CAN_ENTITY_DISMOUNT_FROM)) {
            LivingEntity captain = vehicle.getControllingPassenger();
            if (captain != null && captain != this.mob && captain.getType().is(ContrabandTags.CAN_STEER_BOATS)) {
                //my captain my captain
                return false;
            }
            // SB1 escape valve: a Plunderer that is a non-controlling passenger under a Player captain, with no
            // live target riding that same boat, leaves once PlundererAICommon.TIME_TO_LEAVE_PLAYER_BOAT real server
            // ticks have passed - regardless of the navigation-based checks below, which never trip for a boat a
            // player is calmly floating around in (closes the trap exploit: a Player is never tagged
            // #can_steer_boats, so the veto above never fires for one, but a passive rider also never paths and so
            // never satisfies nav.isStuck() either).
            this.playerBoatEscape = isPlayerBoatEscape(captain);
            if (this.playerBoatEscape) return true;
            // flyers like vexes never navigate, so the stuck checks below cant free them
            if (this.mob.isNoGravity()) return true;
            if (!vehicle.isInWater()) return true;
            if (vehicle.onGround()) return true;
            PathNavigation nav = this.mob.getNavigation();
            Path path = nav.getPath();
            //arrg, abandon ship!
            return nav.isStuck() || (path != null && !path.isDone() && path.getNextNode().type != BlockPathTypes.WATER);
        }
        return false;
    }

    /** SB1: only ever true for a {@link PlundererEntity} (a Pillager via {@code SmartBoatDismountGoal} always gets
     * {@code false} here, leaving its own behaviour unchanged). */
    private boolean isPlayerBoatEscape(LivingEntity captain) {
        return captain instanceof Player && captain != this.mob
                && this.mob instanceof PlundererEntity plunderer
                && plunderer.getPlayerBoatEscapeTicks() >= PlundererAICommon.TIME_TO_LEAVE_PLAYER_BOAT;
    }

    @Override
    public void start() {
        // SB1: the wait already happened externally (real ticks); leave right away instead of re-running the
        // ordinary ticksToDismount countdown.
        this.tickOnEdge = this.playerBoatEscape ? this.ticksToDismount : 0;
    }

    @Override
    public void stop() {
        this.tickOnEdge = 0;
        this.playerBoatEscape = false;
    }

    @Override
    public void tick() {
        if (this.tickOnEdge++ >= this.ticksToDismount) {
            doStopRiding();
        }
    }

    protected void doStopRiding() {
        Vec3 oldPos = this.mob.position();
        Entity vehicle = this.mob.getVehicle();
        this.mob.stopRiding();
        if (this.mob instanceof PlundererEntity p && !p.level().getFluidState(p.blockPosition()).is(FluidTags.WATER)) p.stowOwnedBoat(vehicle);
        if (this.mob instanceof EnderMan em) {
            //same as teleport but without the valid position checks for current pos
            Level level = em.level();
            if (!level.isClientSide() && em.isAlive()) {
                em.setPos(oldPos);

                RandomSource random = em.getRandom();
                double x = em.getX() + (random.nextDouble() - 0.5) * 64.0;
                double y = em.getY() + (double) (random.nextInt(64) - 32);
                double z = em.getZ() + (random.nextDouble() - 0.5) * 64.0;
                boolean bl3 = em.randomTeleport(x, y, z, true);
                if (bl3) {
                    level.gameEvent(GameEvent.TELEPORT, oldPos, GameEvent.Context.of(em));
                    if (!em.isSilent()) {
                        level.playSound(null, em.xo, em.yo, em.zo, SoundEvents.ENDERMAN_TELEPORT, em.getSoundSource(), 1.0F, 1.0F);
                        em.playSound(SoundEvents.ENDERMAN_TELEPORT, 1.0F, 1.0F);
                    }
                }
            }
        }
    }
}
