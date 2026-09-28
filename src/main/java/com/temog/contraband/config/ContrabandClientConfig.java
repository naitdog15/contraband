package com.temog.contraband.config;

import com.temog.contraband.Contraband;
import net.mehvahdjukaar.moonlight.api.platform.configs.ConfigBuilder;
import net.mehvahdjukaar.moonlight.api.platform.configs.ConfigSpec;
import net.mehvahdjukaar.moonlight.api.platform.configs.ConfigType;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.loading.FMLEnvironment;

import java.util.function.Supplier;

/**
 * CLIENT config ({@code config/supplementaries-contraband-client.toml}, see
 * {@link Contraband#CONFIG_FILE_NAMESPACE} for why it's not {@code contraband-client.toml}), visuals only. Uses
 * no client-only class; it is guarded by {@link FMLEnvironment#dist} only so a dedicated server never writes a
 * client file.
 *
 * <p>Tree mirrors Supplementaries 3.9.9's {@code ClientConfigs.java} section layout (config-diff LEAD-DECISIONS
 * #1/#4, 2026-09-27), same as {@link ContrabandConfig}.</p>
 */
public final class ContrabandClientConfig {
    private ContrabandClientConfig() {}

    public static final ConfigSpec SPEC;

    static {
        if (!FMLEnvironment.dist.isClient()) {
            // same guard as Supplementaries' ClientConfigs
            throw new IllegalStateException("Contraband client config loaded on a dedicated server");
        }
        ConfigBuilder b = ConfigBuilder.create(
                new ResourceLocation(Contraband.CONFIG_FILE_NAMESPACE, "client"), ConfigType.CLIENT);
        // -> supplementaries-contraband-client.toml
        b.push("tweaks");
            Tweaks.init(b);
        b.pop();
        SPEC = b.buildAndRegister();   // no setSynced: Moonlight throws for CLIENT
        SPEC.loadFromFile();
    }

    /** Forces class-loading. Called from the Contraband constructor on the physical client only. */
    public static void init() {}

    /** Matches Supplementaries 3.9.9's flat CLIENT {@code tweaks} section (ClientConfigs.java:398). */
    public static final class Tweaks {
        public static Supplier<Boolean> ENDERMAN_AND_SPIDER_HEAD_TEXTURE_PACK_SUPPORT;

        static void init(ConfigBuilder b) {
            // Upstream key and default (3.9.9 CLIENT tweaks.enderman_and_spider_head_texture_pack_support). Only
            // Contraband's own Spider Head honours it here; Contraband does not touch Supplementaries' enderman
            // heads (those stay governed by Supplementaries' own tweaks.enderman_head_texture_pack_support on
            // 1.20.1, or this same upstream key once players run a Supplementaries build that has it).
            ENDERMAN_AND_SPIDER_HEAD_TEXTURE_PACK_SUPPORT = b.comment("Worn or placed Spider Heads use the vanilla "
                            + "spider texture instead of their own, for resource-pack support, as in Supplementaries "
                            + "1.21's tweaks.enderman_and_spider_head_texture_pack_support. Supplementaries 1.20.1's "
                            + "own tweaks.enderman_head_texture_pack_support only covers enderman heads.")
                    .define("enderman_and_spider_head_texture_pack_support", true);
        }
    }
}
