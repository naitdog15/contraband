package com.temog.contraband.core.worldgen;

/** A worldgen-spawned vehicle that stores a Moonlight wood type besides Boat.getVariant(). */
public interface WoodTypedVehicle {
    void setWorldgenWoodType(net.mehvahdjukaar.moonlight.api.set.wood.WoodType wood);
}
