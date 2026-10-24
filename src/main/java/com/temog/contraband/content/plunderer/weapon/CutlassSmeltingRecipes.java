package com.temog.contraband.content.plunderer.weapon;

import com.google.gson.JsonObject;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SmeltingRecipe;

/**
 * Smelting or blasting the cutlass gives one iron OR one gold nugget. The pick is a pure function of the input's damage
 * (dropped cutlasses carry random damage, Mob#dropCustomDeathLoot) because the furnace calls assemble() in both canBurn
 * and burn and loses the result if the two disagree. Serializers delegate to vanilla's cooking serializers.
 */
public final class CutlassSmeltingRecipes {
    private CutlassSmeltingRecipes() {}

    static ItemStack pick(ItemStack input) {
        return new ItemStack((input.getDamageValue() & 1) == 0 ? Items.IRON_NUGGET : Items.GOLD_NUGGET);
    }

    public static final class Smelting extends SmeltingRecipe {
        Smelting(SmeltingRecipe base) {
            super(base.getId(), base.getGroup(), base.category(), base.getIngredients().get(0),
                    base.getResultItem(RegistryAccess.EMPTY).copy(), base.getExperience(), base.getCookingTime());
        }

        @Override
        public ItemStack assemble(Container container, RegistryAccess access) {
            return pick(container.getItem(0));
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return PlundererWeaponRegistry.CUTLASS_SMELTING.get();
        }
    }

    public static final class Blasting extends BlastingRecipe {
        Blasting(BlastingRecipe base) {
            super(base.getId(), base.getGroup(), base.category(), base.getIngredients().get(0),
                    base.getResultItem(RegistryAccess.EMPTY).copy(), base.getExperience(), base.getCookingTime());
        }

        @Override
        public ItemStack assemble(Container container, RegistryAccess access) {
            return pick(container.getItem(0));
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return PlundererWeaponRegistry.CUTLASS_BLASTING.get();
        }
    }

    public static final class SmeltingSerializer implements RecipeSerializer<Smelting> {
        @Override
        public Smelting fromJson(ResourceLocation id, JsonObject json) {
            return new Smelting(RecipeSerializer.SMELTING_RECIPE.fromJson(id, json));
        }

        @Override
        public Smelting fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            return new Smelting(RecipeSerializer.SMELTING_RECIPE.fromNetwork(id, buf));
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, Smelting recipe) {
            RecipeSerializer.SMELTING_RECIPE.toNetwork(buf, recipe);
        }
    }

    public static final class BlastingSerializer implements RecipeSerializer<Blasting> {
        @Override
        public Blasting fromJson(ResourceLocation id, JsonObject json) {
            return new Blasting(RecipeSerializer.BLASTING_RECIPE.fromJson(id, json));
        }

        @Override
        public Blasting fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            return new Blasting(RecipeSerializer.BLASTING_RECIPE.fromNetwork(id, buf));
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, Blasting recipe) {
            RecipeSerializer.BLASTING_RECIPE.toNetwork(buf, recipe);
        }
    }
}
