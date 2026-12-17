package com.temog.contraband.compat;

import com.temog.notminelegacy.structure.VillageKeyService;
import com.temog.notminelegacy.structure.VillageKeyService.BoundsMode;

import java.util.List;

/**
 * Structure-owner bridge to Not Mine Legacy. The ONLY class here that imports the NML structure API; it is touched
 * solely from {@link #init()}, which the caller guards with {@code ModList.isLoaded("notminelegacy")}
 * (separate from the Concord guard: Concord presence is not NML presence).
 * <p>
 * Plunderers spawned by worldgen on a ship are bound to that ship's NML structure key when they join the level.
 * Ships have water between pieces, so the whole start bounding box is the containment test (the same rule as
 * {@code GalleonShips.shipAt}). Plunderers outside any generated ship (commands, eggs, spawners, {@code /place}d
 * ships, which record no structure start) stay untagged. The existing owner tags ({@code ContrabandLivingOwner},
 * {@code ContrabandFirstOwner}, {@code contraband_owner}, {@code crewOwner}) are entity UUIDs and are not touched.
 */
public final class ContrabandNmlBridge {

    /** Mirrors data/contraband/tags/worldgen/structure/plunderer_ships.json. */
    private static final List<String> SHIP_STRUCTURES = List.of(
            "contraband:galleon",
            "contraband:pirate_sloop",
            "contraband:pirate_brigantine",
            "contraband:pirate_cutter",
            "contraband:pirate_schooner",
            "contraband:pirate_frigate",
            "contraband:pirate_flagship");

    private ContrabandNmlBridge() {}

    public static void init() {
        for (String id : SHIP_STRUCTURES) {
            VillageKeyService.registerTrackedStructureId(id);
        }
        VillageKeyService.registerBindableEntity("contraband:plunderer", SHIP_STRUCTURES, BoundsMode.START_BBOX);
    }
}
