// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/entities/controllers/BoatNodeEvaluator.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.plunderer.control;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.Target;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class BoatNodeEvaluator extends NodeEvaluator {

    // a floating hull bottom sits roughly this far above the water block bottom
    private static final double HULL_DRAFT = 0.4;
    private static final int MAX_DROP = 3;
    private static final float WATER_MALUS = 0;
    private static final float IMPASSABLE = -1;

    private final Long2ObjectMap<BlockPathTypes> pathTypeCache = new Long2ObjectOpenHashMap<>();
    private final Node[] straightNeighbors = new Node[4];   // Direction.Plane has no length() on 1.20.1
    private Entity boat;

    @Override
    public void prepare(PathNavigationRegion level, Mob mob) {
        super.prepare(level, mob);
        Entity vehicle = mob.getVehicle();
        this.boat = vehicle != null ? vehicle : mob;
        this.entityWidth = Mth.floor(this.boat.getBbWidth() + 1.0F);
        this.entityDepth = this.entityWidth;
        // headroom is for the rider. The hull itself is short
        this.entityHeight = Mth.floor(mob.getBbHeight() + 1.0F);
    }

    @Override
    public void done() {
        this.pathTypeCache.clear();
        this.boat = null;
        super.done();
    }

    @Override
    public Node getStart() {
        int x = footprintOrigin(this.boat.getX());
        int z = footprintOrigin(this.boat.getZ());
        int y = findSurfaceY(this.boat.getBlockX(), this.boat.getBlockY(), this.boat.getBlockZ());
        Node node = this.getNode(x, y, z);
        node.type = getCachedPathType(x, y, z);
        node.costMalus = malus(node.type);
        return node;
    }

    // node whose footprint center is closest to the given coordinate. Same convention as Path.getEntityPosAtNode
    private int footprintOrigin(double coord) {
        return Mth.floor(coord - this.entityWidth * 0.5 + 0.5);
    }

    // top water block of the column, or the block itself when the boat is beached
    private int findSurfaceY(int x, int y, int z) {
        BlockGetter level = this.level;   // 1.21: currentContext.level()
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
        if (!level.getFluidState(pos).is(FluidTags.WATER)) {
            // hull resting on the bottom in shallow water
            if (level.getFluidState(pos.move(Direction.DOWN)).is(FluidTags.WATER)) {
                y--;
            } else {
                return y;
            }
        }
        while (level.getFluidState(pos.set(x, y + 1, z)).is(FluidTags.WATER)) {
            y++;
        }
        return y;
    }

    @Override   // 1.21: getTarget -> getTargetNodeAt
    public Target getGoal(double x, double y, double z) {
        return this.getTargetFromNode(this.getNode(Mth.floor(x), Mth.floor(y), Mth.floor(z)));
    }

    @Override
    public int getNeighbors(Node[] outputArray, Node node) {
        int count = 0;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            Node neighbor = findNeighbor(node.x + dir.getStepX(), node.y, node.z + dir.getStepZ());
            this.straightNeighbors[dir.get2DDataValue()] = neighbor;
            if (isNeighborValid(neighbor)) {
                outputArray[count++] = neighbor;
            }
        }
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            Direction clockWise = dir.getClockWise();
            Node side1 = this.straightNeighbors[dir.get2DDataValue()];
            Node side2 = this.straightNeighbors[clockWise.get2DDataValue()];
            if (canCutDiagonal(node, side1) && canCutDiagonal(node, side2)) {
                Node neighbor = findNeighbor(node.x + dir.getStepX() + clockWise.getStepX(), node.y,
                        node.z + dir.getStepZ() + clockWise.getStepZ());
                if (isNeighborValid(neighbor)) {
                    outputArray[count++] = neighbor;
                }
            }
        }
        return count;
    }

    private static boolean isNeighborValid(@Nullable Node neighbor) {
        return neighbor != null && !neighbor.closed && neighbor.costMalus >= 0;
    }

    // the hull would clip the corner block otherwise
    private static boolean canCutDiagonal(Node from, @Nullable Node side) {
        return side != null && side.costMalus >= 0 && side.y == from.y;
    }

    private Node findNeighbor(int x, int y, int z) {
        BlockPathTypes type = getCachedPathType(x, y, z);
        if (type == BlockPathTypes.WATER) {
            return getNodeWithType(x, y, z, type);
        }
        if (type == BlockPathTypes.OPEN) {
            for (int drop = 1; drop <= MAX_DROP; drop++) {
                BlockPathTypes below = getCachedPathType(x, y - drop, z);
                if (below == BlockPathTypes.WATER) {
                    return getNodeWithType(x, y - drop, z, below);
                }
                if (below != BlockPathTypes.OPEN) break;
            }
        }
        return getNodeWithType(x, y, z, type);
    }

    private Node getNodeWithType(int x, int y, int z, BlockPathTypes type) {
        Node node = this.getNode(x, y, z);
        node.type = type;
        node.costMalus = Math.max(node.costMalus, malus(type));
        return node;
    }

    /** Replaces upstream getPathfindingMalus(PathType, Mob); read by PlundererEntity.getPathfindingMalus. */
    public static float malus(BlockPathTypes type) {
        return type == BlockPathTypes.WATER ? WATER_MALUS : IMPASSABLE;
    }

    private BlockPathTypes getCachedPathType(int x, int y, int z) {
        return this.pathTypeCache.computeIfAbsent(BlockPos.asLong(x, y, z),
                l -> this.getBlockPathType(this.level, x, y, z, this.mob));
    }

    @Override   // 1.21 getPathType(PathfindingContext, x, y, z)
    public BlockPathTypes getBlockPathType(BlockGetter level, int x, int y, int z) {
        return getColumnType(level, x, y, z);
    }

    // WATER: hull floats here and the rider has headroom. OPEN: same but dry. BLOCKED: anything else
    @Override   // 1.21 getPathTypeOfMob(PathfindingContext, x, y, z, Mob)
    public BlockPathTypes getBlockPathType(BlockGetter level, int x, int y, int z, Mob mob) {
        boolean anyWater = false;
        for (int dx = 0; dx < this.entityWidth; dx++) {
            for (int dz = 0; dz < this.entityDepth; dz++) {
                BlockPathTypes column = getColumnType(level, x + dx, y, z + dz);
                if (column == BlockPathTypes.BLOCKED) return BlockPathTypes.BLOCKED;
                anyWater |= column == BlockPathTypes.WATER;
            }
        }
        return anyWater ? BlockPathTypes.WATER : BlockPathTypes.OPEN;
    }

    private BlockPathTypes getColumnType(BlockGetter level, int x, int y, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
        BlockState state = level.getBlockState(pos);
        FluidState fluid = state.getFluidState();
        boolean isWater = fluid.is(FluidTags.WATER);
        if (!isWater && !fluid.isEmpty()) return BlockPathTypes.BLOCKED;
        if (!hullClears(state, level, pos)) return BlockPathTypes.BLOCKED;
        for (int dy = 1; dy < this.entityHeight; dy++) {
            pos.set(x, y + dy, z);
            if (!isHeadroom(level.getBlockState(pos), level, pos)) return BlockPathTypes.BLOCKED;
        }
        return isWater ? BlockPathTypes.WATER : BlockPathTypes.OPEN;
    }

    // lily pads, carpets and such sit below the floating hull. Slabs and fences dont
    private static boolean hullClears(BlockState state, BlockGetter level, BlockPos pos) {
        VoxelShape shape = state.getCollisionShape(level, pos);
        return shape.isEmpty() || shape.max(Direction.Axis.Y) <= HULL_DRAFT;
    }

    // water above means the surface is higher there, which the boat cant reach
    private static boolean isHeadroom(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty();
    }
}
