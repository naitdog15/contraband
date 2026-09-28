// Mirrors Supplementaries' own net/mehvahdjukaar/supplementaries/integration/forge/CompatHandlerClientImpl.java +
// configured/ModConfigSelectScreen.java (Supplementaries Team License 1.5; redistribution permitted by the owner,
// see README credits): register Contraband's config with the standalone "Configured" mod's in-game screen, the
// same Forge ConfigScreenHandler.ConfigScreenFactory extension point Moonlight's own CustomConfigSelectScreen
// wires up, so the vanilla mods list "Config" button opens it.
package com.temog.contraband.client.configured;

import com.temog.contraband.Contraband;
import com.temog.contraband.config.ContrabandClientConfig;
import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.plunderer.PlundererRegistry;
import net.mehvahdjukaar.moonlight.api.integration.configured.CustomConfigSelectScreen;
import net.minecraftforge.fml.ModList;

/**
 * Class-loading isolation: this class must only be LOADED when "configured" is installed. Bytecode verification of
 * the lambda below loads Moonlight's CustomConfigSelectScreen (returned as a Screen), which extends a Configured
 * class, so an in-method guard alone is not enough. ContrabandClient checks ModList before calling init(); the inner
 * check is a second guard. Configured is compileOnly in build.gradle, never a required or runtime dependency.
 */
public final class ConfiguredCompat {
    private ConfiguredCompat() {}

    /** Called from {@code ContrabandClient.init} only when "configured" is loaded. */
    public static void init() {
        if (ModList.get().isLoaded("configured")) {
            CustomConfigSelectScreen.registerConfigScreen(Contraband.MODID, parent ->
                    new CustomConfigSelectScreen(Contraband.MODID,
                            PlundererRegistry.PLUNDERER_SPAWN_EGG.get().getDefaultInstance(),
                            "Contraband", null, parent, ContrabandConfigScreen::new,
                            ContrabandConfig.SPEC, ContrabandClientConfig.SPEC));
        }
    }
}
