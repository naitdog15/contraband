// Restock, boat leg (new, no upstream equivalent; LEAD-PLAN-r3.md D4). Runs only for the Plunderer controlling a
// CannonBoatEntity while every mob passenger is target-free; sails the boat to a waterside contraband:cannonball_pile
// POI and tops slot 1 up from the water, reusing the block-restock goal's claim/mobGriefing/reach patterns
// (RestockCannonGoal) and the boat-driving navigation swap ReturnToShipGoal/UseCannonBoatGoal already rely on.
package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.cannonboat.CannonBoatEntity;
import com.temog.contraband.content.plunderer.PlundererCannonsFeature;
import com.temog.contraband.content.plunderer.PlundererCannonsRegistry;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.core.cannon.CannonClaimManager;
import com.temog.contraband.core.cannon.CannonMount;
import com.temog.contraband.core.cannon.MobCannonSupply;
import net.mehvahdjukaar.supplementaries.common.block.blocks.CannonBallBlock;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.function.BooleanSupplier;

import static com.temog.contraband.content.plunderer.goal.PlundererAICommon.*;

public class BoatRestockGoal extends Goal {

    private record PileTarget(BlockPos pile, BlockPos berth) {}

    private final PlundererEntity mob;
    private final double speedModifier;
    private final BooleanSupplier enabled;

    private long nextStartGameTime;
    private int tryTicks;
    // C6 (Astra r3): counts ticks docked-and-trying without an accepted transfer, bounding how long a persistently
    // denied mobGriefing check or obstructed line of sight can hold this goal's claim/MOVE/LOOK.
    private int stuckTicks;
    private boolean reachedBerth;
    private boolean claimed;
    // C3 (Astra r3): latches a refill operation across multiple pile visits so ammo left between the low-ammo
    // trigger and the refill target (e.g. 5-7 after one partial pile) is topped up by a second pile instead of
    // being stranded until it drops back to the trigger threshold. Cleared at target, on incompatible ammo, or on
    // a boat change (see canUse()).
    private boolean refillActive;
    @Nullable private CannonBoatEntity refillBoat;

    @Nullable private CannonBoatEntity boat;
    @Nullable private BlockPos pilePos;
    @Nullable private BlockPos berthPos;
    // C2 (Astra r3): the claimed mount id, stored independently of pilePos. transfer() and the invalid-pile branch
    // null pilePos to end the leg *before* stop() runs, so releasing by re-deriving the id from pilePos in stop()
    // would silently skip the release on every successful/invalidated trip; this field survives that.
    @Nullable private CannonMount.Id claimedPileId;

    public BoatRestockGoal(PlundererEntity mob, double speedModifier, BooleanSupplier enabled) {
        this.mob = mob;
        this.speedModifier = speedModifier;
        this.enabled = enabled;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    // Fine-grained recheck (mobGriefing/pile/capacity/targets) every tick, same reasoning as RestockCannonGoal.
    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public boolean canUse() {
        if (this.mob.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        if (!PlundererCannonsFeature.isActive() || !this.enabled.getAsBoolean()) return false;
        if (!this.mob.usesCrewBoatAi()) return false;   // v3 boats: the Plunderlord is not boat crew
        if (!(this.mob.getControlledVehicle() instanceof CannonBoatEntity candidate) || !candidate.isAlive()) return false;
        if (this.mob.level().getGameTime() < this.nextStartGameTime) return false;
        // C4 (Astra r3): the quiet window is observed once per real server tick by PlundererEntity, independently of
        // whether this goal's own canUse() gets invoked that tick - a higher-priority MOVE/LOOK goal (e.g. combat)
        // can block canUse() entirely while running, so a counter advanced only inside canUse() would freeze mid-
        // combat and resume from its pre-combat value the instant combat ends. isBoatRestockQuiet() cannot do that:
        // it re-derives from a timestamp that combat itself resets every tick it is observed.
        if (!this.mob.isBoatRestockQuiet(candidate, BOAT_RESTOCK_NO_TARGET_TICKS)) return false;

        if (!isBelowTarget(candidate.getItem(1))) {
            // At/above target, or an incompatible item now occupies the slot: no operation is or can be in progress.
            this.refillActive = false;
            this.refillBoat = null;
            return false;
        }
        if (this.refillBoat != candidate) {
            this.refillActive = false;
            this.refillBoat = candidate;
        }
        if (!this.refillActive) {
            // C3 (Astra r3): only the *first* leg of a refill requires the low-ammo trigger; once latched, further
            // legs continue as long as ammo remains compatible and below target (see the isBelowTarget guard above).
            if (!needsRestockStart(candidate)) return false;
            this.refillActive = true;
        }
        if (!(this.mob.level() instanceof ServerLevel level)) return false;

        PileTarget target = findWatersidePile(level, candidate);
        if (target == null) return false;

        this.boat = candidate;
        this.pilePos = target.pile();
        this.berthPos = target.berth();
        return true;
    }

    @Override
    public void start() {
        this.tryTicks = 0;
        this.stuckTicks = 0;
        this.reachedBerth = false;
        this.claimed = false;
        this.claimedPileId = null;

        if (this.pilePos != null) {
            CannonMount.Id id = CannonMount.Id.ofBlock(this.mob.level(), this.pilePos);
            this.claimed = CannonClaimManager.tryClaim(id, this.mob);
            if (this.claimed) this.claimedPileId = id;
        }
        if (this.claimed) moveToBerth();
    }

    @Override
    public boolean canContinueToUse() {
        if (this.mob.isRifleTaskActive()) return false;   // exclusive gunner rifle task
        if (!PlundererCannonsFeature.isActive() || !this.enabled.getAsBoolean()) return false;
        if (!this.claimed || this.boat == null || this.pilePos == null || this.berthPos == null) return false;
        if (!(this.mob.getControlledVehicle() instanceof CannonBoatEntity current) || current != this.boat || !current.isAlive()) {
            return false;
        }
        if (hasAnyPassengerTarget(current)) return false;
        if (!(this.mob.level() instanceof ServerLevel level)) return false;
        if (!isValidPile(level, this.pilePos)) return false;
        if (!CannonClaimManager.isAvailableTo(CannonMount.Id.ofBlock(level, this.pilePos), this.mob)) return false;
        if (!isBelowTarget(current.getItem(1))) return false;
        return this.tryTicks <= BOAT_RESTOCK_GIVE_UP_TICKS;
    }

    @Override
    public void stop() {
        // C2 (Astra r3): release by the id captured at claim time, not by re-deriving one from pilePos - transfer()
        // and the invalid-pile branch in tick() null pilePos to end the leg *before* this runs, which would
        // otherwise skip the release and leave a stale lease for the full CannonClaimManager.LEASE_TICKS.
        if (this.claimed && this.claimedPileId != null) {
            CannonClaimManager.release(this.claimedPileId, this.mob);
        }
        this.mob.getNavigation().stop();
        this.claimed = false;
        this.claimedPileId = null;
        this.boat = null;
        this.pilePos = null;
        this.berthPos = null;
        this.reachedBerth = false;
        this.tryTicks = 0;
        this.stuckTicks = 0;
        // One retry cooldown for every stop reason (arrival, give-up, or an interruption): avoids an instant
        // re-selection loop on the same tick a target clears or a trip ends. A game-time deadline (not a
        // decrementing counter) so it can't be under-observed the same way the old canUse()-only counter could.
        this.nextStartGameTime = this.mob.level().getGameTime() + BOAT_RESTOCK_RETRY_DELAY;
    }

    @Override
    public void tick() {
        CannonBoatEntity currentBoat = this.boat;
        BlockPos pile = this.pilePos;
        BlockPos berth = this.berthPos;
        if (currentBoat == null || pile == null || berth == null) return;
        CannonMount.Id id = CannonMount.Id.ofBlock(this.mob.level(), pile);
        if (!CannonClaimManager.tryClaim(id, this.mob)) return;
        this.claimedPileId = id;

        this.mob.getLookControl().setLookAt(berth.getX() + 0.5D, berth.getY() + 0.5D, berth.getZ() + 0.5D);

        boolean withinReach = Vec3.atCenterOf(pile).closerThan(currentBoat.position(), BOAT_RESTOCK_REACH_DISTANCE);
        boolean nearlyStationary = currentBoat.getDeltaMovement().horizontalDistanceSqr() < BOAT_RESTOCK_STATIONARY_SPEED_SQR;

        if (!withinReach || !nearlyStationary) {
            this.reachedBerth = false;
            this.tryTicks++;
            if (this.tryTicks % BOAT_RESTOCK_REPATH_INTERVAL == 0) moveToBerth();
            return;
        }

        if (!this.reachedBerth) {
            this.reachedBerth = true;
            this.tryTicks = 0;
        }

        // C6 (Astra r3): bounded no-progress timer. Once docked, every tick this leg fails to accept a transfer
        // counts toward give-up (only a successful transfer() call resets it, below), so a persistently denied
        // mobGriefing check or an obstructed line of sight cannot hold this goal's claim/MOVE/LOOK forever.
        this.stuckTicks++;
        if (this.stuckTicks > BOAT_RESTOCK_GIVE_UP_TICKS) {
            this.pilePos = null;   // canContinueToUse() ends the goal on the next check
            return;
        }

        // Recheck everything immediately before acting: canContinueToUse() only re-ran at the top of this same
        // GoalSelector pass, and requiresUpdateEveryTick() only guarantees that check runs every tick, not that
        // nothing changed between it and this transfer attempt.
        if (!(this.mob.getControlledVehicle() instanceof CannonBoatEntity boat) || boat != currentBoat) return;
        if (hasAnyPassengerTarget(boat)) return;
        if (!(this.mob.level() instanceof ServerLevel level)) return;
        if (!ForgeEventFactory.getMobGriefingEvent(level, this.mob)) {
            // C6 (Astra r3): a denied check ends this leg immediately (RestockCannonGoal.collectFromPile() does the
            // same) rather than sitting docked, claim renewed, until the stuckTicks bound above finally trips.
            this.pilePos = null;
            return;
        }
        if (!isValidPile(level, pile)) {
            this.pilePos = null;   // canContinueToUse() ends the goal on the next check
            return;
        }
        if (!isBelowTarget(boat.getItem(1))) return;
        if (!hasLineOfSight(level, boat, pile)) return;

        transfer(level, boat, pile);
    }

    /**
     * Merges as many balls as the pile can spare and the slot has room for (respecting {@link #BOAT_RESTOCK_REFILL_TARGET}
     * and whatever {@link MobCannonSupply#insertProjectile} actually accepts), decrements/removes the pile block by
     * exactly the accepted count (no drops), and ends this leg either way - one transfer attempt per approach,
     * mirroring RestockCannonGoal.deliverToCannon(). A short trip (pile ran dry before reaching 8) is picked back up
     * by a fresh {@link #canUse()} selection after the retry cooldown.
     */
    private void transfer(ServerLevel level, CannonBoatEntity boat, BlockPos pile) {
        BlockState state = level.getBlockState(pile);
        Block cannonball = ModRegistry.CANNONBALL.get();
        if (!state.is(cannonball)) {
            this.pilePos = null;
            return;
        }

        ItemStack current = boat.getItem(1);
        int currentCount = current.isEmpty() ? 0 : current.getCount();
        int room = BOAT_RESTOCK_REFILL_TARGET - currentCount;
        if (room <= 0) {
            this.pilePos = null;
            return;
        }

        int available = state.getValue(CannonBallBlock.BALLS);
        int offered = Math.min(available, room);
        if (offered <= 0) {
            this.pilePos = null;
            return;
        }

        ItemStack leftover = MobCannonSupply.insertProjectile(boat, new ItemStack(ModRegistry.CANNONBALL_ITEM.get(), offered));
        int accepted = offered - leftover.getCount();
        if (accepted > 0) {
            int remaining = available - accepted;
            if (remaining <= 0) {
                level.removeBlock(pile, false);
            } else {
                level.setBlock(pile, state.setValue(CannonBallBlock.BALLS, remaining), Block.UPDATE_CLIENTS);
            }
            this.stuckTicks = 0;   // C6 (Astra r3): progress made; only relevant if a future change re-enters this leg
        }
        this.pilePos = null;   // one attempt per trip; canContinueToUse() ends the goal on the next check
    }

    private void moveToBerth() {
        BlockPos berth = this.berthPos;
        if (berth != null) {
            this.mob.getNavigation().moveTo(berth.getX() + 0.5D, berth.getY(), berth.getZ() + 0.5D, this.speedModifier);
        }
    }

    /** Owner ruling (LEAD-PLAN-r3.md D4): empty or <= 4 triggers a fresh trip; an incompatible item is never touched. */
    private static boolean needsRestockStart(CannonBoatEntity boat) {
        ItemStack ammo = boat.getItem(1);
        if (ammo.isEmpty()) return true;
        if (!ammo.is(ModRegistry.CANNONBALL_ITEM.get())) return false;
        return ammo.getCount() <= BOAT_RESTOCK_LOW_AMMO_THRESHOLD;
    }

    /** Continuation condition once a trip is underway: keep going until 8, an incompatible item never counts. */
    private static boolean isBelowTarget(ItemStack ammo) {
        if (ammo.isEmpty()) return true;
        if (!ammo.is(ModRegistry.CANNONBALL_ITEM.get())) return false;
        return ammo.getCount() < BOAT_RESTOCK_REFILL_TARGET;
    }

    private static boolean isValidPile(ServerLevel level, BlockPos pos) {
        return level.hasChunkAt(pos) && level.getBlockState(pos).is(ModRegistry.CANNONBALL.get());
    }

    private boolean hasLineOfSight(ServerLevel level, CannonBoatEntity boat, BlockPos pile) {
        Vec3 from = boat.getEyePosition();
        Vec3 to = Vec3.atCenterOf(pile);
        ClipContext ctx = new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, boat);
        BlockHitResult hit = level.clip(ctx);
        // C5 (Astra r3): the ray's own endpoint is the pile's collision geometry, so a hit exactly on the pile
        // being approached is the destination, not an obstruction - only a hit on some other block in between
        // should count as blocked.
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(pile);
    }

    /**
     * contraband:cannonball_pile POIs within {@link #BOAT_RESTOCK_PILE_SEARCH_RANGE} of the plunderer's recorded
     * ShipHomePos (fallback: the boat's own position), nearest to the boat, that are waterside (LEAD-PLAN-r3.md D4:
     * open water within {@link #BOAT_RESTOCK_WATERSIDE_RADIUS} blocks horizontally at the pile's Y or Y-1, air
     * above - deck piles fail this filter naturally) and not claimed by another mount.
     */
    @Nullable
    private PileTarget findWatersidePile(ServerLevel level, CannonBoatEntity boat) {
        BlockPos home = this.mob.getShipHomePos();
        BlockPos origin = home != null ? home : boat.blockPosition();
        BlockPos boatPos = boat.blockPosition();
        PoiType pile = PlundererCannonsRegistry.CANNONBALL_PILE.get();

        return level.getPoiManager()
                .getInRange(holder -> holder.value() == pile, origin, BOAT_RESTOCK_PILE_SEARCH_RANGE, PoiManager.Occupancy.ANY)
                .map(PoiRecord::getPos)
                .filter(pos -> isValidPile(level, pos))
                .filter(pos -> CannonClaimManager.isAvailableTo(CannonMount.Id.ofBlock(level, pos), this.mob))
                // Extra (lead review of round 3): the berth lookup is PlundererAICommon.findWatersideCell, shared
                // with RestockCannonGoal's isWatersidePile so both goals agree on what counts as the boat loading
                // station.
                .map(pos -> {
                    BlockPos berth = findWatersideCell(level, pos);
                    return berth == null ? null : new PileTarget(pos, berth);
                })
                .filter(t -> t != null)
                .min(Comparator.comparingDouble(t -> t.pile().distSqr(boatPos)))
                .orElse(null);
    }
}
