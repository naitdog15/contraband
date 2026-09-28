package com.temog.contraband.client.barnacles;

import com.temog.contraband.Contraband;
import com.temog.contraband.content.barnacles.BarnaclesRegistry;
import net.mehvahdjukaar.moonlight.api.client.model.NestedModelLoader;
import net.mehvahdjukaar.moonlight.api.platform.ClientHelper;
import net.minecraft.client.renderer.RenderType;
import net.minecraftforge.eventbus.api.IEventBus;

/**
 * C3 client bootstrap: the contraband:random_rotation geometry loader (H/reg/ClientRegistry.java:474) and the
 * block's cutout render type (H/reg/ClientRegistry.java:238). Reached only from ContrabandClient.init, itself only
 * reached through DistExecutor from the Contraband constructor, so Moonlight's init-phase assert holds.
 */
public final class BarnaclesClient {
    private BarnaclesClient() {}

    public static void init(IEventBus modBus) {
        ClientHelper.addModelLoaderRegistration(e -> e.register(Contraband.id("random_rotation"),
                new NestedModelLoader("model", RandomRotationModel::new)));
        // The block does not exist until the registry event fires, which is after the mod constructor returns, so
        // resolve it in client setup (H/reg/ClientRegistry.java wraps its render types in addClientSetup the same way).
        ClientHelper.addClientSetup(() ->
                ClientHelper.registerRenderType(BarnaclesRegistry.BARNACLES.get(), RenderType.cutout()));
    }
}
