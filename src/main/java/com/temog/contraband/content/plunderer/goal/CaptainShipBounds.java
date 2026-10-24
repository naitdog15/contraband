// New (plunderer v2, lord lane; v3 adds explicit-ship overloads and the leash; pirate ships: per-ship hull heights). Validates that a Plunderlord teleport target is on the ship's hull, not in air, water, terrain or rigging.
package com.temog.contraband.content.plunderer.goal;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import com.temog.contraband.content.galleon.GalleonShips;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.weapon.ShadowStep;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.phys.Vec3;

/** Ship-bounds rule for every Plunderlord teleport: hull deck only, never air, water, rigging or shore terrain. */
public final class CaptainShipBounds {
    private CaptainShipBounds() {}

    // The hull top and main deck heights come from the ship profile (GalleonStructure.ShipProfile): galleon 15 and 8.

    @Nullable
    public static Vec3 findShipStand(PlundererEntity c, double x, double yHint, double z) {
        return findShipStand(c, x, yHint, z, c.getCurrentShip());
    }

    /** As above against an explicit galleon (the one he is bound to), for a lord in the water beside it or in a boat. */
    @Nullable
    public static Vec3 findShipStand(PlundererEntity c, double x, double yHint, double z, @Nullable StructureStart ship) {
        Vec3 f = ShadowStep.findStand(c.level(), c, x, yHint, z);
        return f != null && isValidStand(c, f, ship) ? f : null;
    }

    /** Every captain teleport target must pass this. */
    public static boolean isValidStand(PlundererEntity c, Vec3 feet) {
        return isValidStand(c, feet, c.getCurrentShip());
    }

    public static boolean isValidStand(PlundererEntity c, Vec3 feet, @Nullable StructureStart ship) {
        if (!(c.level() instanceof ServerLevel sl)) return false;
        BlockPos feetPos = BlockPos.containing(feet);
        BlockPos support = BlockPos.containing(feet.x, feet.y - 0.5D, feet.z);
        BlockState s = sl.getBlockState(support);
        if (!s.getFluidState().isEmpty() || !sl.getFluidState(feetPos).isEmpty() || isTerrainOrRail(s)) return false;
        if (ship == null) {
            // Spawn-egg / command captain, or a /place galleon (no StructureStart): fall back to the home-radius rule.
            BlockPos home = c.getShipHomePos();
            int reach = PlundererAICommon.SHIP_HOME_RESTRICT_RADIUS + 4;
            if (home != null && feet.distanceToSqr(Vec3.atCenterOf(home)) > (double) (reach * reach)) return false;
            return Math.abs(feet.y - c.getY()) <= 2.5D;
        }
        if (!ship.getBoundingBox().isInside(feetPos)) return false;
        StructureStart onPiece = GalleonShips.shipWithPieceAt(sl, support);
        if (onPiece == null || !onPiece.getChunkPos().equals(ship.getChunkPos())) return false;
        return feet.y <= hullTopY(ship) + 1.0E-3D;
    }

    /**
     * Ship leash for his abilities and flank: inside his own galleon's box (his home is in the stern quarters, so a distance
     * from home would cut off the bow). Without a ship, the old home-radius rule.
     */
    public static boolean withinLeash(PlundererEntity c) {
        StructureStart ship = c.getBoardingShip();
        if (ship != null) return ship.getBoundingBox().inflatedBy(4).isInside(c.blockPosition());
        BlockPos home = c.getShipHomePos();
        int leash = PlundererAICommon.SHIP_HOME_RESTRICT_RADIUS;
        return home == null || c.distanceToSqr(Vec3.atCenterOf(home)) <= (double) (leash * leash);
    }

    /**
     * Highest allowed feet Y: the start piece's minY plus the profile's hull top (above it is mast and rigging). The jigsaw
     * start piece (galleon.nbt, or the pirate ship template) is always first. Galleon: minY + 15.
     */
    public static int hullTopY(StructureStart ship) {
        return ship.getPieces().get(0).getBoundingBox().minY() + GalleonShips.profile(ship).hullTop();
    }

    /** Feet Y of the open main deck: the start piece's minY plus the profile's main deck. Galleon: minY + 8 (hull top - 7). */
    public static int mainDeckY(StructureStart ship) {
        return ship.getPieces().get(0).getBoundingBox().minY() + GalleonShips.profile(ship).mainDeck();
    }

    /** Boxes of the template pieces (incl. dry single-pool variants); feature-pool pieces (boats, crew spawns) are excluded. */
    public static List<BoundingBox> hullBoxes(StructureStart ship) {
        List<BoundingBox> out = new ArrayList<>();
        for (var piece : ship.getPieces()) {
            if (piece instanceof PoolElementStructurePiece pe && pe.getElement() instanceof SinglePoolElement) {
                out.add(pe.getBoundingBox());
            }
        }
        return out;
    }

    private static boolean isTerrainOrRail(BlockState s) {
        return s.is(BlockTags.FENCES) || s.is(BlockTags.WALLS) || s.is(BlockTags.FENCE_GATES) || s.is(BlockTags.LEAVES)
                || s.is(BlockTags.SAND) || s.is(BlockTags.DIRT) || s.is(BlockTags.BASE_STONE_OVERWORLD)
                || s.is(Blocks.GRAVEL) || s.is(BlockTags.ICE);
    }
}
