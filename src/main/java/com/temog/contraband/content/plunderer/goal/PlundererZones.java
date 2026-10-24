package com.temog.contraband.content.plunderer.goal;

import com.temog.contraband.content.galleon.GalleonShips;
import com.temog.contraband.content.plunderer.PlundererEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;

public final class PlundererZones {
    private PlundererZones() {}

    public enum PlundererZone { SEAS, LAND, ABOARD }

    public static PlundererZone classify(LivingEntity entity) {
        return classify(entity, PlundererZone.LAND);
    }

    public static PlundererZone classify(LivingEntity entity, PlundererZone previous) {
        if (entity.isInWater() || PlundererAICommon.isAtSea(entity)) return PlundererZone.SEAS;
        Entity support = entity.getRootVehicle();
        if (support instanceof Boat boat && boat.isInWater()) return PlundererZone.SEAS;
        if (entity.isFallFlying() || CombatRangePolicy.isFlying(entity)) return PlundererZone.LAND;
        if (!support.onGround()) return previous;

        BoundingBox box;
        if (support instanceof PlundererEntity plunderer) {
            box = plunderer.getShipBox();
        } else if (support.level() instanceof ServerLevel level) {
            StructureStart ship = GalleonShips.shipAt(level, support.blockPosition());
            box = ship == null ? null : ship.getBoundingBox();
        } else {
            return PlundererZone.LAND;
        }
        // A dry, grounded vehicle inside the hull counts as ship support for its passengers.
        return box != null && box.isInside(support.blockPosition()) && box.isInside(entity.blockPosition())
                ? PlundererZone.ABOARD : PlundererZone.LAND;
    }
}
