// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/misc/map_markers/ModMapMarkers.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.mapmarkers;

import com.temog.contraband.Contraband;
import net.mehvahdjukaar.moonlight.api.map.CustomMapDecoration;
import net.mehvahdjukaar.moonlight.api.map.markers.SimpleMapBlockMarker;
import net.mehvahdjukaar.moonlight.api.map.type.CustomDecorationType;
import net.minecraft.resources.ResourceLocation;

/**
 * The code-defined map marker types, one instance each (3.9.9 factory ids sign and hanging_sign, plus spawner and
 * trial_spawner). MapMarkersFeature registers each once; exactly one JSON of the same name under
 * data/contraband/moonlight/map_markers names it, and its icon is textures/map_marker/(name).png. The same instance then
 * sits in the server's and the client's copy of Moonlight's synced registry (the Supplementaries 3.1.43 form).
 */
@SuppressWarnings("removal") // withWorldMarker(ResourceLocation, ...): the Moonlight 1.20 singleton form, as Supplementaries 3.1.43 ModMapMarkers:24-39
public final class MapMarkersRegistry {
    private MapMarkersRegistry() {}

    public static final ResourceLocation SIGN_ID = Contraband.id("sign");
    public static final ResourceLocation HANGING_SIGN_ID = Contraband.id("hanging_sign");
    public static final ResourceLocation SPAWNER_ID = Contraband.id("spawner");
    public static final ResourceLocation TRIAL_SPAWNER_ID = Contraband.id("trial_spawner");

    // Each marker factory names its own field through the class name: legal inside the initialiser, and it only runs
    // when Moonlight creates a marker, long after this class is initialised.
    public static final CustomDecorationType<CustomMapDecoration, SimpleMapBlockMarker> SIGN =
            CustomDecorationType.withWorldMarker(SIGN_ID, () -> new SimpleMapBlockMarker(MapMarkersRegistry.SIGN),
                    VanillaBlockMarkers::sign, CustomMapDecoration::new);
    public static final CustomDecorationType<CustomMapDecoration, SimpleMapBlockMarker> HANGING_SIGN =
            CustomDecorationType.withWorldMarker(HANGING_SIGN_ID, () -> new SimpleMapBlockMarker(MapMarkersRegistry.HANGING_SIGN),
                    VanillaBlockMarkers::hangingSign, CustomMapDecoration::new);
    public static final CustomDecorationType<CustomMapDecoration, SimpleMapBlockMarker> SPAWNER =
            CustomDecorationType.withWorldMarker(SPAWNER_ID, () -> new SimpleMapBlockMarker(MapMarkersRegistry.SPAWNER),
                    VanillaBlockMarkers::spawner, CustomMapDecoration::new);
    public static final CustomDecorationType<CustomMapDecoration, SimpleMapBlockMarker> TRIAL_SPAWNER =
            CustomDecorationType.withWorldMarker(TRIAL_SPAWNER_ID, () -> new SimpleMapBlockMarker(MapMarkersRegistry.TRIAL_SPAWNER),
                    VanillaBlockMarkers::trialSpawner, CustomMapDecoration::new);
}
