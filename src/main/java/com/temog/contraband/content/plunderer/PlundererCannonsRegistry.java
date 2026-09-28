// A2c: POI over every supplementaries:cannon state (upstream H/reg/ModEntities.java:102-104). Id kept as
// contraband:cannon, the upstream path, per CONVENTIONS s5 "keep the upstream path" (the card's
// contraband:usable_cannon name is superseded; see docs/translation/A2c.md s3.3.1).
package com.temog.contraband.content.plunderer;

import com.google.common.collect.ImmutableSet;
import com.temog.contraband.registry.ContrabandRegistries;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraftforge.registries.RegistryObject;

public final class PlundererCannonsRegistry {
    private PlundererCannonsRegistry() {}

    /** Used only to find nearby cannons quickly; never occupied (tickets unused, goals query with Occupancy.ANY). */
    public static final RegistryObject<PoiType> USABLE_CANNON = ContrabandRegistries.POI_TYPES.register("cannon",
            () -> new PoiType(ImmutableSet.copyOf(ModRegistry.CANNON.get().getStateDefinition().getPossibleStates()), 1, 1));

    /**
     * Restock (new, no upstream equivalent; LEAD-PLAN.md decision 3): POI over every supplementaries:cannonball
     * state, same shape as USABLE_CANNON (never occupied; RestockCannonGoal queries with Occupancy.ANY). Id is
     * contraband:cannonball_pile, the exact id LEAD-PLAN.md decision 3 specifies.
     */
    public static final RegistryObject<PoiType> CANNONBALL_PILE = ContrabandRegistries.POI_TYPES.register("cannonball_pile",
            () -> new PoiType(ImmutableSet.copyOf(ModRegistry.CANNONBALL.get().getStateDefinition().getPossibleStates()), 1, 1));

    /** Forces class-load (and so DeferredRegister.register(...) above) before RegisterEvent fires. */
    static void init() {}
}
