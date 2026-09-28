package com.temog.contraband.content.confetti;

import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * E3: registrations owned by the confetti litter + dyeable popper feature (HEAD-created shared type: see
 * {@code _reference/contraband/docs/impl/E3/HEAD-PLAN.md}).
 */
public final class ConfettiRegistry {
    private ConfettiRegistry() {}

    /**
     * Supplementaries' own item; Supplementaries is a mandatory dependency (mods.toml), so no presence check is
     * needed (CONVENTIONS s16 is for optional mods only).
     */
    public static final ResourceLocation POPPER_ID = new ResourceLocation("supplementaries", "confetti_popper");

    private static Item popper;

    /**
     * Cached after the first hit. Moonlight re-runs placement listeners while Forge rebuilds the item registry from
     * a world save (AdditionalItemPlacementsAPI.java:122-130); a name lookup there can return AIR, and Moonlight
     * throws on AIR (:109-115). The Item instance itself survives the rebuild. A miss is never cached.
     */
    public static Item popper() {
        Item cached = popper;
        if (cached != null) return cached;
        Item found = ForgeRegistries.ITEMS.getValue(POPPER_ID);
        if (found != null && found != Items.AIR) popper = found;
        return found;
    }

    // H/reg/ModRegistry.java:123-131 (+ pushReaction, noLootTable: T10; upstream has no loot table, drops nothing)
    public static final RegistryObject<Block> CONFETTI_LITTER = ContrabandRegistries.BLOCKS.register("confetti_litter",
            () -> new ConfettiLitterBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE)
                    .sound(SoundType.AZALEA_LEAVES)
                    .strength(0, 0)
                    .forceSolidOff()
                    .noOcclusion()
                    .pushReaction(PushReaction.DESTROY)
                    .noLootTable()));

    // H/reg/ModParticles.java:35-38 (upstream paths kept)
    public static final RegistryObject<DyedParticleType> CONFETTI_DYED =
            ContrabandRegistries.PARTICLE_TYPES.register("confetti_dyed", () -> new DyedParticleType(false));
    public static final RegistryObject<DyedParticleType> STREAMER_DYED =
            ContrabandRegistries.PARTICLE_TYPES.register("streamer_dyed", () -> new DyedParticleType(false));

    // H/reg/ModRecipes.java:34-35
    public static final RegistryObject<RecipeSerializer<ConfettiDyeRecipe>> CONFETTI_DYE =
            ContrabandRegistries.RECIPE_SERIALIZERS.register("confetti_dye", ConfettiDyeRecipe.Serializer::new);

    /** Forces class-loading (creates the RegistryObjects above before RegisterEvent). Called from ConfettiFeature.init. */
    static void load() {}
}
