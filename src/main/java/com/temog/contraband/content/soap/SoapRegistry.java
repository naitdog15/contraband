package com.temog.contraband.content.soap;

import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraftforge.registries.RegistryObject;

/** F2.8 registry entries (CONVENTIONS s4). Registered unconditionally; recipe JSON conditions gate the recipes. */
public final class SoapRegistry {
    private SoapRegistry() {}

    /** Soap + a written book with antique ink (data/contraband/recipes/antique_book_clean.json). */
    public static final RegistryObject<SimpleCraftingRecipeSerializer<AntiqueBookCleanRecipe>> ANTIQUE_BOOK_CLEAN =
            ContrabandRegistries.RECIPE_SERIALIZERS.register("antique_book_clean",
                    () -> new SimpleCraftingRecipeSerializer<>(AntiqueBookCleanRecipe::new));

    /** Soap + an antique filled map (data/contraband/recipes/antique_map_clean.json). */
    public static final RegistryObject<SimpleCraftingRecipeSerializer<AntiqueMapCleanRecipe>> ANTIQUE_MAP_CLEAN =
            ContrabandRegistries.RECIPE_SERIALIZERS.register("antique_map_clean",
                    () -> new SimpleCraftingRecipeSerializer<>(AntiqueMapCleanRecipe::new));

    /** Called first from SoapFeature.init: loads this class, so both serializers are queued before RegisterEvent. */
    static void bootstrap() {}
}
