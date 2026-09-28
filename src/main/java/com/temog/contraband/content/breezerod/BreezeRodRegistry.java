// (own class; no provenance header)
package com.temog.contraband.content.breezerod;

import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;

public final class BreezeRodRegistry {
    private BreezeRodRegistry() {}

    public static final String NTRIALS = "ntrials";
    public static final ResourceLocation NTRIALS_BREEZE_ROD = new ResourceLocation(NTRIALS, "breeze_rod");
    public static final boolean NTRIALS_LOADED = ModList.get().isLoaded(NTRIALS);

    /** Always registered: not tied to ntrials, and the client provider registration needs it present. */
    public static final RegistryObject<SimpleParticleType> WIND_SWIRL =
            ContrabandRegistries.PARTICLE_TYPES.register("wind_swirl", () -> new SimpleParticleType(false));

    /** Null without ntrials: the one mod-presence registration gate CONVENTIONS s4 allows. No BlockItem. */
    @Nullable
    public static final RegistryObject<Block> BREEZE_ROD_BLOCK = NTRIALS_LOADED
            ? ContrabandRegistries.BLOCKS.register("breeze_rod", () -> new BreezeRodBlock(
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_LIGHT_BLUE)
                            .strength(0.25F, 0F)
                            .sound(SoundType.GLASS)))
            : null;

    private static Item ntrialsRod;

    /**
     * The ntrials rod, cached after the first hit. Moonlight re-runs placement listeners while Forge rebuilds the
     * item registry from a world save (AdditionalItemPlacementsAPI.java:122-130), where a name lookup can return
     * AIR; the Item instance itself survives the rebuild. A miss is never cached.
     */
    public static Item ntrialsBreezeRod() {
        Item cached = ntrialsRod;
        if (cached != null) return cached;
        Item found = ForgeRegistries.ITEMS.getValue(NTRIALS_BREEZE_ROD);
        if (found != null && found != Items.AIR) ntrialsRod = found;
        return found;
    }

    /** Forces class init (creates the RegistryObjects before RegisterEvent). */
    static void touch() {}
}
