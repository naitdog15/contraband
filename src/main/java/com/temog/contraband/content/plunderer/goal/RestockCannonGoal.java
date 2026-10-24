// Restock (new, no upstream equivalent; LEAD-PLAN.md decision 2). Two-leg goal (TO_PILE -> TO_CANNON) that carries
// cannonballs from a contraband:cannonball_pile POI to a claimable contraband:cannon POI whose projectile slot is
// empty. Movement/claim pattern mirrors UseCannonBlockGoal (read that goal first); ammo insertion goes through
// Lane 1's core.cannon.MobCannonSupply (hasProjectile/insertProjectile) rather than touching CannonBlockTile here.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.plunderer.PlundererCannonsFeature;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.PlundererCannonsRegistry;
import com.temog.contraband.core.cannon.BlockCannonAdapter;
import com.temog.contraband.core.cannon.CannonClaimManager;
import com.temog.contraband.core.cannon.MobCannonSupply;
import net.mehvahdjukaar.supplementaries.common.block.blocks.CannonBallBlock;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.ForgeEventFactory;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

import static com.temog.contraband.content.plunderer.goal.PlundererAICommon.*;

public class RestockCannonGoal extends Goal {

    private enum Leg { TO_PILE, TO_CANNON }

    private final PathfinderMob mob;
    private final double speedModifier;
    private final int cannonSearchRange;
    private final int cannonballSearchRange;
    private final int maxGoToTime;
    private final double reachDistance;
    private final int goalInterval;

    private int nextStartTick;
    private int tryTicks;
    private boolean reachedTarget;
    private Leg leg = Leg.TO_PILE;

    @Nullable
    private BlockPos cannonPos;
    @Nullable
    private BlockPos pilePos;
    @Nullable
    private BlockCannonAdapter cannon;

    public RestockCannonGoal(PathfinderMob mob, double speedModifier) {
        this(
                mob,
                speedModifier,
                CANNON_SEARCH_RANGE,
                CANNONBALL_SEARCH_RANGE,
                RESTOCK_MAX_GO_TO_TIME,
                RESTOCK_REACH_DISTANCE,
                RESTOCK_GOAL_INTERVAL
        );
    }

    public RestockCannonGoal(
            PathfinderMob mob,
            double speedModifier,
            int cannonSearchRange,
            int cannonballSearchRange,
            int maxGoToTime,
            double reachDistance,
            int goalInterval
    ) {
        this.mob = mob;
        this.speedModifier = speedModifier;
        this.cannonSearchRange = cannonSearchRange;
        this.cannonballSearchRange = cannonballSearchRange;
        this.maxGoToTime = maxGoToTime;
        this.reachDistance = reachDistance;
        this.goalInterval = goalInterval;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    // MoveToBlockGoal (which UseCannonBlockGoal extends) forces this true; without it canContinueToUse() would only
    // be re-checked roughly once per 20 ticks (GoalSelector.tickRunningGoals), too coarse for the claim/mobGriefing
    // re-checks below.
    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public boolean canUse() {
        if (this.mob instanceof PlundererEntity rifleP && rifleP.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        if (!PlundererCannonsFeature.isActive()) return false;
        if (this.mob.isPassenger()) return false;
        if (this.nextStartTick > 0) {
            this.nextStartTick--;
            return false;
        }
        this.nextStartTick = reducedTickDelay(this.goalInterval);

        if (!(this.mob.level() instanceof ServerLevel level)) return false;

        if (isCarryingCannonballs()) {
            // Interrupted trip: already holding cannonballs, skip straight back to a (possibly different) cannon.
            BlockPos foundCannon = findNearestRestockableCannon(level);
            if (foundCannon == null) return false;
            this.cannonPos = foundCannon;
            this.pilePos = null;
            this.leg = Leg.TO_CANNON;
            return true;
        }

        if (!ForgeEventFactory.getMobGriefingEvent(level, this.mob)) return false;

        // Owner rule: refill only when the cannon it wants to use is empty. Not ambient (a freshly loaded ship's empty
        // cannons are left alone): it needs a target a cannon should engage, and no loaded cannon to engage it with.
        if (this.mob instanceof PlundererEntity p) {
            var shotTarget = p.getTarget();
            if (!UseCannonBlockGoal.wantsCannonFor(p, shotTarget) || UseCannonBlockGoal.hasUsableCannonFor(p, shotTarget)) return false;
        }

        // C5 (Astra consult): the nearest eligible cannon may have no pile nearby while a farther one does
        // (LEAD-PLAN.md's own galleon note: 2 of 4 fixed cannons have no guaranteed nearby pile) - walk the
        // sorted candidates and take the first one that actually has a reachable pile.
        CannonPileTarget target = findRestockableCannonWithPile(level);
        if (target == null) return false;

        this.cannonPos = target.cannon();
        this.pilePos = target.pile();
        this.leg = Leg.TO_PILE;
        return true;
    }

    @Override
    public void start() {
        this.tryTicks = 0;
        this.reachedTarget = false;
        this.cannon = null;

        if (this.cannonPos != null && this.mob.level() instanceof ServerLevel level) {
            BlockCannonAdapter found = BlockCannonAdapter.of(level, this.cannonPos);
            if (found != null && CannonClaimManager.tryClaim(found.mountId(), this.mob)) {
                this.cannon = found;
            }
        }
        moveToLegTarget();
    }

    @Override
    public boolean canContinueToUse() {
        if (this.mob instanceof PlundererEntity rifleP && rifleP.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        if (!PlundererCannonsFeature.isActive()) return false;
        if (this.mob.isPassenger()) return false;
        if (this.cannon == null || !this.cannon.isMountValid()) return false;
        // C6 (Astra consult): a player can start operating the cannon mid-trip; selection alone (isRestockableCannon)
        // only checks this once, so re-check it every tick or the goal keeps carrying the trip through to delivery.
        if (this.cannon.isPlayerUsing()) return false;
        if (!CannonClaimManager.isAvailableTo(this.cannon.mountId(), this.mob)) return false;
        if (this.tryTicks > this.maxGoToTime) return false;

        if (this.leg == Leg.TO_PILE) {
            return this.pilePos != null
                    && isValidPile(this.mob.level(), this.pilePos)
                    && ForgeEventFactory.getMobGriefingEvent(this.mob.level(), this.mob);
        }
        return this.cannonPos != null;
    }

    @Override
    public void stop() {
        if (this.cannon != null) {
            CannonClaimManager.release(this.cannon.mountId(), this.mob);
            this.cannon = null;
        }
        this.cannonPos = null;
        this.pilePos = null;
    }

    @Override
    public void tick() {
        if (!PlundererCannonsFeature.isActive()) return;
        if (this.cannon == null || !this.cannon.isMountValid()) return;
        if (!CannonClaimManager.tryClaim(this.cannon.mountId(), this.mob)) return;

        BlockPos target = this.leg == Leg.TO_PILE ? this.pilePos : this.cannonPos;
        if (target == null) return;

        this.mob.getLookControl().setLookAt(
                target.getX() + 0.5D, target.getY() + 0.5D, target.getZ() + 0.5D);

        if (!target.closerToCenterThan(this.mob.position(), this.reachDistance)) {
            this.reachedTarget = false;
            this.tryTicks++;
            if (this.tryTicks % 40 == 0) {
                moveToBlock(target);
            }
            return;
        }

        if (!this.reachedTarget) {
            this.reachedTarget = true;
            this.tryTicks = 0;
        }

        // C6 (Astra consult): re-check immediately before acting, in case a player started editing the cannon this
        // same tick (canContinueToUse() already re-checks it, but only at the top of the next GoalSelector pass).
        if (this.cannon.isPlayerUsing()) return;

        if (this.leg == Leg.TO_PILE) {
            collectFromPile();
        } else {
            deliverToCannon();
        }
    }

    /**
     * At the pile: re-check mobGriefing (LEAD-PLAN.md decision 2) and that OFFHAND is still free (C1, Astra
     * consult - never clobber an item equipped mid-trip), remove the block (only granting balls when the removal
     * actually happened - C1), carry the balls in offhand, and make the carrier persistent with a guaranteed
     * offhand drop (C2, Astra consult): these are real items taken from the world, so an ordinary despawn or a
     * reload of a save from before this feature existed must not silently delete them.
     */
    private void collectFromPile() {
        BlockPos pos = this.pilePos;
        if (pos == null || !(this.mob.level() instanceof ServerLevel level)) {
            this.pilePos = null;
            return;
        }
        if (!ForgeEventFactory.getMobGriefingEvent(level, this.mob)) {
            this.pilePos = null;   // canContinueToUse() ends the goal on the next check
            return;
        }
        if (!this.mob.getItemBySlot(EquipmentSlot.OFFHAND).isEmpty()) {
            // Offhand got occupied mid-trip (e.g. loot pickup) - never overwrite existing equipment.
            this.pilePos = null;
            return;
        }

        BlockState state = level.getBlockState(pos);
        Block cannonball = ModRegistry.CANNONBALL.get();
        if (!state.is(cannonball)) {
            this.pilePos = null;
            return;
        }

        int balls = state.getValue(CannonBallBlock.BALLS);
        if (!level.removeBlock(pos, false)) {
            this.pilePos = null;
            return;
        }

        this.mob.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(ModRegistry.CANNONBALL_ITEM.get(), balls));
        this.mob.setPersistenceRequired();
        this.mob.setDropChance(EquipmentSlot.OFFHAND, 2.0F);

        this.pilePos = null;
        this.leg = Leg.TO_CANNON;
        this.reachedTarget = false;
        this.tryTicks = 0;
        if (this.cannonPos != null) moveToBlock(this.cannonPos);
    }

    /**
     * At the cannon: insert via MobCannonSupply.insertProjectile (merges into the projectile slot respecting max
     * stack + CANNON_BLACKLIST), keep any leftover in offhand, release the claim. Edge (LEAD-PLAN.md decision 2):
     * an incompatible item already loaded means insertProjectile hands the stack straight back unchanged -> end
     * the goal, keep carrying rather than looping on it. C1 (Astra consult): require the offhand to actually be
     * cannonballs before inserting - the projectile slot accepts anything not on CANNON_BLACKLIST (a blacklist,
     * not a whitelist), so inserting an unchecked OFFHAND stack could load an arbitrary item as ammunition.
     */
    private void deliverToCannon() {
        if (this.cannon == null || !isCarryingCannonballs()) {
            this.cannonPos = null;
            return;
        }

        ItemStack carried = this.mob.getItemBySlot(EquipmentSlot.OFFHAND);
        ItemStack leftover = MobCannonSupply.insertProjectile(this.cannon, carried);
        this.mob.setItemSlot(EquipmentSlot.OFFHAND, leftover);
        this.cannonPos = null;   // one insert attempt per trip; canContinueToUse() ends the goal on the next check
    }

    private void moveToLegTarget() {
        BlockPos target = this.leg == Leg.TO_PILE ? this.pilePos : this.cannonPos;
        if (target != null) moveToBlock(target);
    }

    private void moveToBlock(BlockPos target) {
        this.mob.getNavigation().moveTo(
                target.getX() + 0.5D, target.getY(), target.getZ() + 0.5D, this.speedModifier);
    }

    private boolean isCarryingCannonballs() {
        ItemStack held = this.mob.getItemBySlot(EquipmentSlot.OFFHAND);
        return !held.isEmpty() && held.is(ModRegistry.CANNONBALL_ITEM.get());
    }

    private boolean isValidPile(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel serverLevel) || !serverLevel.hasChunkAt(pos)) return false;
        return serverLevel.getBlockState(pos).is(ModRegistry.CANNONBALL.get());
    }

    /**
     * All claimable, not-player-in-use placed cannons within {@link #cannonSearchRange} whose projectile slot is
     * empty (LEAD-PLAN.md decision 2, trigger), nearest first. Same POI + sort pattern as
     * UseCannonBlockGoal.findNearestBlock.
     */
    private List<BlockPos> sortedEligibleCannons(ServerLevel level) {
        BlockPos origin = this.mob.blockPosition();
        PoiType usable = PlundererCannonsRegistry.USABLE_CANNON.get();
        return level.getPoiManager()
                .getInRange(
                        holder -> holder.value() == usable,
                        origin,
                        this.cannonSearchRange,
                        PoiManager.Occupancy.ANY
                )
                .map(PoiRecord::getPos)
                .filter(pos -> this.mob.isWithinRestriction(pos) && isRestockableCannon(level, pos))
                .sorted(Comparator.comparingDouble((BlockPos pos) -> pos.distSqr(origin)))
                .toList();
    }

    /** Nearest eligible cannon, no pile required (used for an interrupted trip that is already carrying balls). */
    @Nullable
    private BlockPos findNearestRestockableCannon(ServerLevel level) {
        List<BlockPos> found = sortedEligibleCannons(level);
        return found.isEmpty() ? null : found.get(0);
    }

    /**
     * C5 (Astra consult): the nearest eligible cannon may have no pile within range while a farther one does (the
     * plan's own galleon note: 2 of the 4 fixed cannons on the base piece have no guaranteed nearby pile) - walking
     * the sorted candidates and taking the first with a reachable pile avoids permanently starving the mob of a
     * trigger just because its closest empty cannon happens to be pile-less.
     */
    @Nullable
    private CannonPileTarget findRestockableCannonWithPile(ServerLevel level) {
        for (BlockPos cannonPos : sortedEligibleCannons(level)) {
            BlockPos pile = findNearestPile(level, cannonPos);
            if (pile != null) return new CannonPileTarget(cannonPos, pile);
        }
        return null;
    }

    private record CannonPileTarget(BlockPos cannon, BlockPos pile) {}

    private boolean isRestockableCannon(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return false;
        BlockCannonAdapter candidate = BlockCannonAdapter.of(level, pos);
        if (candidate == null || !candidate.isMountValid()) return false;
        // owner 2026-10-18: never load the across-deck gun for the current target (it could not fire at it anyway)
        if (this.mob instanceof PlundererEntity p) {
            var shotTarget = p.getTarget();
            if (shotTarget != null && shotTarget.isAlive() && !UseCannonBlockGoal.facesTarget(p, candidate, shotTarget)) return false;
        }
        return !candidate.isPlayerUsing()
                && CannonClaimManager.isAvailableTo(candidate.mountId(), this.mob)
                && !MobCannonSupply.hasProjectile(candidate);
    }

    /**
     * Nearest cannonball-pile POI to {@code cannonPos} (not to the mob) within {@link #cannonballSearchRange}.
     * Extra (lead review of round 3): waterside piles are the boat loading station (D2), reserved for
     * {@link BoatRestockGoal} - skipped here via the same {@link PlundererAICommon#isWatersidePile} predicate that
     * goal uses for its own berth lookup, so a deck plunderer never targets it.
     */
    @Nullable
    private BlockPos findNearestPile(ServerLevel level, BlockPos cannonPos) {
        PoiType pile = PlundererCannonsRegistry.CANNONBALL_PILE.get();
        return level.getPoiManager()
                .getInRange(
                        holder -> holder.value() == pile,
                        cannonPos,
                        this.cannonballSearchRange,
                        PoiManager.Occupancy.ANY
                )
                .map(PoiRecord::getPos)
                .filter(pos -> isValidPile(level, pos) && !isWatersidePile(level, pos))
                .min(Comparator.comparingDouble((BlockPos pos) -> pos.distSqr(cannonPos)))
                .orElse(null);
    }
}
