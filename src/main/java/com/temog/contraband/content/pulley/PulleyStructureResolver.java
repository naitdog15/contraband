// Ported from Supplementaries 3.9.9 common/misc/block_movement/PulleyStructureResolver.java (Supplementaries Team
// License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.pulley;

import com.google.common.collect.Lists;
import net.mehvahdjukaar.supplementaries.common.utils.RopeHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;

import java.util.*;

// pulley version of PistonStructureResolver. resolves all cooperating rope columns in one pass so a
// structure hanging off several ropes moves as one. ropes are free and never sticky
public class PulleyStructureResolver {

    public record RopeColumn(BlockPos pulleyPos, Block ropeBlock, Direction ropeHangDirection, boolean extending) {
        public Direction pushDirection() {
            return extending ? ropeHangDirection : ropeHangDirection.getOpposite();
        }
    }

    private final Level level;
    private final List<RopeColumn> pulleys;
    private final Set<BlockPos> pulleyPositions;
    private final Direction pushDirection;
    private final boolean extending;
    private final int totalPushLimit;

    private final List<BlockPos> toPush = Lists.newArrayList();
    private final Set<BlockPos> toPushSet = new HashSet<>();
    private int nonRopeCount;
    private final List<BlockPos> toDestroy = Lists.newArrayList();

    private final Set<BlockPos> ropePositions = new HashSet<>();
    private final Set<BlockPos> ropesRetractedIntoPulleys = new HashSet<>();
    private final Set<BlockPos> pulleysWhoseColumnMoves = new HashSet<>();
    private final Map<BlockPos, BlockState> ropesPlacedWithoutAnimation = new HashMap<>();
    private final Set<BlockPos> ropesRemovedWithoutAnimation = new HashSet<>();

    private boolean touchedUnloaded;

    public PulleyStructureResolver(Level level, List<RopeColumn> pulleys, int totalPushLimit) {
        if (pulleys.isEmpty()) throw new IllegalArgumentException("need at least one pulley");
        RopeColumn first = pulleys.get(0);
        for (RopeColumn p : pulleys) {
            if (p.pushDirection() != first.pushDirection() || p.extending() != first.extending()) {
                throw new IllegalArgumentException("all pulleys must share push direction and extending mode");
            }
        }
        this.level = level;
        this.pulleys = pulleys;
        this.pulleyPositions = new HashSet<>();
        for (RopeColumn p : pulleys) this.pulleyPositions.add(p.pulleyPos());
        this.pushDirection = first.pushDirection();
        this.extending = first.extending();
        this.totalPushLimit = totalPushLimit;
    }

    // Loaded/ticking guard: refuse moves that would touch an unloaded or non-ticking chunk. On a ServerLevel,
    // getBlockState on an unloaded position loads the chunk synchronously, and a moving block entity that lands
    // in a non-ticking chunk would never settle. The client's shouldTickBlocksAt is always true, so there the
    // check is just "chunk present".
    private BlockState stateAt(BlockPos p) {
        if (!level.isLoaded(p) || !level.shouldTickBlocksAt(p)) {
            touchedUnloaded = true;
            return Blocks.BEDROCK.defaultBlockState();
        }
        return level.getBlockState(p);
    }

    private void addToPush(BlockPos pos) {
        toPush.add(pos);
        toPushSet.add(pos);
        if (!ropePositions.contains(pos)) nonRopeCount++;
    }

    public boolean resolve() {
        touchedUnloaded = false;
        toPush.clear();
        toPushSet.clear();
        nonRopeCount = 0;
        toDestroy.clear();
        ropePositions.clear();
        ropesRetractedIntoPulleys.clear();
        pulleysWhoseColumnMoves.clear();
        ropesPlacedWithoutAnimation.clear();
        ropesRemovedWithoutAnimation.clear();

        for (RopeColumn pulley : pulleys) {
            if (!addRopeColumnAndWhatHangsOnIt(pulley)) return false;
            if (touchedUnloaded) return false;
        }
        //indexed on purpose, addBranchingBlocks appends to toPush while we walk it
        //noinspection ForLoopReplaceableByForEach
        for (int i = 0; i < toPush.size(); i++) {
            BlockPos pos = toPush.get(i);
            if (ropePositions.contains(pos)) continue;
            if (PulleyMovementRules.isSticky(stateAt(pos)) && !addBranchingBlocks(pos)) {
                return false;
            }
            if (touchedUnloaded) return false;
        }
        return !touchedUnloaded;
    }

    public boolean hasNothingToMove() {
        return toPush.isEmpty() && toDestroy.isEmpty() && ropesPlacedWithoutAnimation.isEmpty()
                && ropesRemovedWithoutAnimation.isEmpty();
    }

    private boolean addRopeColumnAndWhatHangsOnIt(RopeColumn pulley) {
        int sizeBefore = toPush.size();
        Direction ropeDir = pulley.ropeHangDirection();
        BlockPos firstSlot = pulley.pulleyPos().relative(ropeDir);
        BlockPos walkPos = firstSlot;
        boolean hasRopeToRetract = false;
        if (!extending) {
            hasRopeToRetract = RopeHelper.isCorrectRope(pulley.ropeBlock(), stateAt(firstSlot), ropeDir);
            if (!hasRopeToRetract) return true;
            ropesRetractedIntoPulleys.add(firstSlot);
            walkPos = firstSlot.relative(ropeDir);
        }
        while (RopeHelper.isCorrectRope(pulley.ropeBlock(), stateAt(walkPos), ropeDir)) {
            if (!toPushSet.contains(walkPos)) {
                ropePositions.add(walkPos);
                addToPush(walkPos);
            }
            walkPos = walkPos.relative(ropeDir);
        }

        BlockPos anchorPos = walkPos;
        BlockState anchorState = stateAt(anchorPos);
        boolean anchorIsAir = anchorState.isAir();
        boolean nothingHangsOnRope = anchorIsAir || pulleyPositions.contains(anchorPos);
        if (nothingHangsOnRope) {
            boolean movedSomeRope = toPush.size() > sizeBefore;
            if (movedSomeRope) {
                pulleysWhoseColumnMoves.add(pulley.pulleyPos());
            } else if (extending && anchorIsAir) {
                ropesPlacedWithoutAnimation.put(firstSlot, pulley.ropeBlock().defaultBlockState());
                pulleysWhoseColumnMoves.add(pulley.pulleyPos());
            } else if (!extending && hasRopeToRetract && anchorIsAir) {
                // D2-U3: the sole rope block just retracts into the pulley with nothing else to carry it in -
                // there is no moving block entity for it to ride, so clear it directly instead of leaving it stuck.
                ropesRemovedWithoutAnimation.add(firstSlot);
                pulleysWhoseColumnMoves.add(pulley.pulleyPos());
            }
            return true;
        }
        if (!PulleyMovementRules.isPullable(anchorState, level, anchorPos, pushDirection, false, ropeDir)) return false;

        if (!toPushSet.contains(anchorPos) && !addBlockLine(anchorPos, pushDirection)) return false;
        pulleysWhoseColumnMoves.add(pulley.pulleyPos());
        return true;
    }

    //vanilla addBlockLine but pulley bodies are walls and ropes don't count toward the limit
    private boolean addBlockLine(BlockPos originPos, Direction approachDir) {
        BlockState currentState = stateAt(originPos);

        if (currentState.isAir()) return true;
        if (!PulleyMovementRules.isPullable(currentState, this.level, originPos, this.pushDirection, false, approachDir))
            return true;
        if (this.pulleyPositions.contains(originPos)) return true;
        if (this.ropesRetractedIntoPulleys.contains(originPos)) return true;
        if (this.toPushSet.contains(originPos)) return true;

        int trailingCount = 1;
        if (this.nonRopeCount + trailingCount > this.totalPushLimit) return false;

        BlockState prevTrailingState;
        while (PulleyMovementRules.isSticky(currentState)) {
            BlockPos trailingPos = originPos.relative(this.pushDirection.getOpposite(), trailingCount);
            prevTrailingState = currentState;
            currentState = stateAt(trailingPos);
            if (currentState.isAir()
                    || !PulleyMovementRules.canStickToEachOther(prevTrailingState, currentState)
                    || !PulleyMovementRules.isPullable(currentState, this.level, trailingPos, this.pushDirection, false, this.pushDirection.getOpposite())
                    || this.pulleyPositions.contains(trailingPos)
                    //else a sticky anchor would drag the rope above it along
                    || this.ropePositions.contains(trailingPos)
                    || this.ropesRetractedIntoPulleys.contains(trailingPos)) {
                break;
            }
            trailingCount++;
            if (this.nonRopeCount + trailingCount > this.totalPushLimit) return false;
        }

        int addedToThisLine = 0;
        for (int i1 = trailingCount - 1; i1 >= 0; i1--) {
            addToPush(originPos.relative(this.pushDirection.getOpposite(), i1));
            addedToThisLine++;
        }

        int forwardScanStep = 1;
        while (true) {
            BlockPos forwardPos = originPos.relative(this.pushDirection, forwardScanStep);

            boolean reachedPulleyMouth = this.ropesRetractedIntoPulleys.contains(forwardPos);
            if (reachedPulleyMouth) return true;

            boolean alreadyQueued = this.toPushSet.contains(forwardPos);
            int collisionIndex = alreadyQueued ? this.toPush.indexOf(forwardPos) : -1;
            if (collisionIndex > -1) {
                this.reorderListAtCollision(addedToThisLine, collisionIndex);
                for (int k = 0; k <= collisionIndex + addedToThisLine; k++) {
                    BlockPos mergedPos = this.toPush.get(k);
                    if (this.ropePositions.contains(mergedPos)) continue;
                    if (PulleyMovementRules.isSticky(stateAt(mergedPos)) && !this.addBranchingBlocks(mergedPos)) {
                        return false;
                    }
                }
                return true;
            }

            currentState = stateAt(forwardPos);
            if (currentState.isAir()) return true;

            if (!PulleyMovementRules.isPullable(currentState, this.level, forwardPos, this.pushDirection, true, this.pushDirection)
                    || this.pulleyPositions.contains(forwardPos)) {
                return false;
            }

            if (currentState.getPistonPushReaction() == PushReaction.DESTROY) {
                this.toDestroy.add(forwardPos);
                return true;
            }

            if (this.nonRopeCount >= this.totalPushLimit) return false;

            addToPush(forwardPos);
            addedToThisLine++;
            forwardScanStep++;
        }
    }

    private void reorderListAtCollision(int newBlockCount, int collisionIndex) {
        List<BlockPos> beforeCollision = new ArrayList<>(this.toPush.subList(0, collisionIndex));
        List<BlockPos> newlyAdded = new ArrayList<>(this.toPush.subList(this.toPush.size() - newBlockCount, this.toPush.size()));
        List<BlockPos> afterCollisionOld = new ArrayList<>(this.toPush.subList(collisionIndex, this.toPush.size() - newBlockCount));
        this.toPush.clear();
        this.toPush.addAll(beforeCollision);
        this.toPush.addAll(newlyAdded);
        this.toPush.addAll(afterCollisionOld);
        // membership (toPushSet) does not change on a reorder
    }

    private boolean addBranchingBlocks(BlockPos fromPos) {
        BlockState fromState = stateAt(fromPos);
        for (Direction direction : Direction.values()) {
            if (direction.getAxis() != this.pushDirection.getAxis()) {
                BlockPos neighborPos = fromPos.relative(direction);
                BlockState neighborState = stateAt(neighborPos);
                if (PulleyMovementRules.canStickToEachOther(neighborState, fromState)
                        && !this.addBlockLine(neighborPos, direction)) {
                    return false;
                }
            }
        }
        return true;
    }

    public Direction getPushDirection() {
        return this.pushDirection;
    }

    public List<BlockPos> getToPush() {
        return this.toPush;
    }

    public List<BlockPos> getToDestroy() {
        return this.toDestroy;
    }

    public Set<BlockPos> getRopesRetractedIntoPulleys() {
        return this.ropesRetractedIntoPulleys;
    }

    public Map<BlockPos, BlockState> getRopesEmergingFromPulleys() {
        Map<BlockPos, BlockState> emergingRopes = new HashMap<>();
        if (!extending) return emergingRopes;
        for (RopeColumn p : pulleys) {
            BlockPos firstSlot = p.pulleyPos().relative(p.ropeHangDirection());
            if (toPushSet.contains(firstSlot)) {
                emergingRopes.put(firstSlot, p.ropeBlock().defaultBlockState());
            }
        }
        return emergingRopes;
    }

    public Set<BlockPos> getPulleysWhoseColumnMoves() {
        return this.pulleysWhoseColumnMoves;
    }

    public Map<BlockPos, BlockState> getRopesPlacedWithoutAnimation() {
        return this.ropesPlacedWithoutAnimation;
    }

    public Set<BlockPos> getRopesRemovedWithoutAnimation() {
        return this.ropesRemovedWithoutAnimation;
    }
}
