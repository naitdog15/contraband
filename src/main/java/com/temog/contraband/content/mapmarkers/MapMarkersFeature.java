package com.temog.contraband.content.mapmarkers;

import com.temog.contraband.config.ContrabandConfig;
import net.mehvahdjukaar.moonlight.api.map.MapDataRegistry;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * F2.3 map markers for vanilla signs, hanging signs and spawners, plus ntrials trial spawners (MapMarkersRegistry,
 * VanillaBlockMarkers), and the adventurer-map price fix (RandomAdventurerMapListingMixin).
 */
@SuppressWarnings("removal") // MapDataRegistry.registerCustomType(T): the Moonlight 1.20 singleton form, as Supplementaries 3.1.43 ModMapMarkers.init
public final class MapMarkersFeature {
    private MapMarkersFeature() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(MapMarkersFeature::onCommonSetup);
    }

    /**
     * Read at use time (CONVENTIONS s6). COMMON config, synced on login, so the client's click prediction agrees with the
     * server. Supplementaries checks its own tweaks.map_tweaks.block_map_markers before a click toggles anything.
     */
    public static boolean markersActive() {
        return ContrabandConfig.Maps.ENABLED.get();
    }

    /** Runs inside Supplementaries' listing, which exists only while its tweaks.map_tweaks.random_adventurer_maps is on. */
    public static boolean priceFixActive() {
        return ContrabandConfig.Maps.ENABLED.get() && ContrabandConfig.Maps.ADVENTURER_MAP_PRICE_FIX.get();
    }

    private static void onCommonSetup(FMLCommonSetupEvent event) {
        // main thread, after the parallel construct and setup work: Moonlight keeps code types in an unsynchronised map
        event.enqueueWork(MapMarkersFeature::registerMarkerTypes);
    }

    /**
     * Both sides, before any world load or login: the marker registry is a synced datapack registry, so the client decodes
     * every custom_type too, and an unregistered one aborts world load. One call per type; each JSON under
     * data/contraband/moonlight/map_markers names exactly one of them.
     */
    private static void registerMarkerTypes() {
        MapDataRegistry.registerCustomType(MapMarkersRegistry.SIGN);
        MapDataRegistry.registerCustomType(MapMarkersRegistry.HANGING_SIGN);
        MapDataRegistry.registerCustomType(MapMarkersRegistry.SPAWNER);
        MapDataRegistry.registerCustomType(MapMarkersRegistry.TRIAL_SPAWNER);
    }
}
