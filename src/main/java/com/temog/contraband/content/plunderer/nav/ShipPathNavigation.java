// W2 (DESIGN2 s3.2): the Plunderer's land navigation. Longer searches and wooden-door opening aboard a galleon.
package com.temog.contraband.content.plunderer.nav;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererEntity;
import com.temog.contraband.content.plunderer.goal.CombatRangePolicy;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.pathfinder.Path;

import javax.annotation.Nullable;
import java.util.Set;

public class ShipPathNavigation extends GroundPathNavigation {
    /** Smallest path search reach aboard a galleon, vs the 18-block FOLLOW_RANGE (CombatRangePolicy also reads it). */
    public static final float MIN_SEARCH_RANGE = 32.0F;
    /** Largest reach: the search area and node budget grow with it, so it is capped (a 47-block galleon needs 48). */
    public static final float MAX_SEARCH_RANGE = 48.0F;

    // canPassDoors is already true (GroundPathNavigation#createPathFinder). Do NOT override createPathFinder: it runs
    // inside the PathNavigation constructor, before any subclass state exists, and a fixed budget would ignore config.
    public ShipPathNavigation(Mob mob, Level level) {
        super(mob, level);
    }

    /**
     * Reach for a ship box: its longest horizontal side (the walked-distance cap of a path from one end to the other),
     * clamped to [MIN_SEARCH_RANGE, MAX_SEARCH_RANGE].
     */
    public static float searchRange(BoundingBox box) {
        return Mth.clamp((float) Math.max(box.getXSpan(), box.getZSpan()) + 1.0F, MIN_SEARCH_RANGE, MAX_SEARCH_RANGE);
    }

    @Nullable
    @Override
    protected Path createPath(Set<BlockPos> targets, int regionOffset, boolean offsetUpward, int accuracy) {
        // Every createPath overload (entity, BlockPos, GroundPathNavigation's surface-snapped BlockPos) lands here.
        // Config is read here, lazily and server-side, never in the constructor (it also runs on the client).
        // Ship settings apply only while the mob is inside a galleon's box; ashore it is plain vanilla pathing, and
        // the state below is re-set on every path creation, so leaving the ship (or the config) reverts it.
        float shipRange = 0.0F;
        if (ContrabandConfig.Plunderer.SHIP_PATHING.get() && this.mob instanceof PlundererEntity plunderer) {
            BoundingBox box = plunderer.getShipBox();
            if (box != null) shipRange = searchRange(box);
        }
        boolean ship = shipRange > 0.0F;
        this.setCanOpenDoors(ship);   // wooden doors only (vanilla isWoodenDoor: BlockSetType.canOpenByHand)
        // The PathFinder's node budget is fixed at construction (18 * 16 = 288); the public multiplier lifts it
        // (512 at the 32 minimum, 768 at the 48 cap) only aboard, so ashore / "off" really is vanilla.
        this.setMaxVisitedNodesMultiplier(ship ? shipRange / (float) CombatRangePolicy.FOLLOW_RANGE : 1.0F);
        float range = (float) this.mob.getAttributeValue(Attributes.FOLLOW_RANGE);
        return this.createPath(targets, regionOffset, offsetUpward, accuracy, ship ? Math.max(range, shipRange) : range);
    }
}
