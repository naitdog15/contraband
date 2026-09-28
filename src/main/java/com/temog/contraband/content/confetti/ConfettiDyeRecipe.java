// Ported from Supplementaries 3.9.9 common/items/crafting/ConfettiDyeRecipe.java (Supplementaries Team License 1.5;
// redistribution permitted by the owner, see README credits). T10: assemble returns EMPTY when a slot is missing
// instead of upstream's fallback of adding colour 0.
package com.temog.contraband.content.confetti;

import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

public class ConfettiDyeRecipe extends CustomRecipe {
    public static final int MAX_COLORS_CAP = ConfettiBurstPacket.MAX_COLORS;   // 64

    private final Ingredient confetti;
    private final int maxColors;

    public ConfettiDyeRecipe(ResourceLocation id, CraftingBookCategory category, Ingredient confetti, int maxColors) {
        super(id, category);
        this.confetti = confetti;
        this.maxColors = maxColors;
    }

    @Override
    public boolean matches(CraftingContainer inv, Level level) {
        int poppers = 0;
        int dyes = 0;
        for (int k = 0; k < inv.getContainerSize(); ++k) {
            ItemStack s = inv.getItem(k);
            if (s.isEmpty()) continue;
            if (confetti.test(s)) {
                ++poppers;
                if (ConfettiColors.get(s).length >= maxColors) return false;
            } else {
                if (ConfettiColors.getRgbColor(s) == null) return false;
                ++dyes;
            }
            if (poppers > 1 || dyes > 1) return false;
        }
        return poppers == 1 && dyes == 1;
    }

    @Override
    public ItemStack assemble(CraftingContainer inv, RegistryAccess access) {
        ItemStack popper = ItemStack.EMPTY;
        Integer rgb = null;
        for (int k = 0; k < inv.getContainerSize(); ++k) {
            ItemStack s = inv.getItem(k);
            if (s.isEmpty()) continue;
            if (confetti.test(s)) {
                popper = s;
            } else {
                Integer c = ConfettiColors.getRgbColor(s);
                if (c != null) rgb = c;
            }
        }
        if (popper.isEmpty() || rgb == null) return ItemStack.EMPTY;   // T10 (upstream would add 0)
        ItemStack result = popper.copyWithCount(1);
        ConfettiColors.addColor(result, rgb);
        return result;
    }

    @Override
    public boolean canCraftInDimensions(int w, int h) {
        return w * h > 2;
    }

    @Override
    public String getGroup() {
        return "confetti_dye";
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ConfettiRegistry.CONFETTI_DYE.get();
    }

    public static final class Serializer implements RecipeSerializer<ConfettiDyeRecipe> {
        public Serializer() {}

        @Override
        public ConfettiDyeRecipe fromJson(ResourceLocation id, JsonObject json) {
            CraftingBookCategory cat = CraftingBookCategory.CODEC.byName(
                    GsonHelper.getAsString(json, "category", null), CraftingBookCategory.MISC);
            Ingredient ing = Ingredient.fromJson(GsonHelper.getNonNull(json, "ingredient"));
            int max = GsonHelper.getAsInt(json, "max_colors", 4);
            if (max < 1 || max > MAX_COLORS_CAP) {
                throw new JsonSyntaxException("max_colors must be 1.." + MAX_COLORS_CAP + ", got " + max);
            }
            return new ConfettiDyeRecipe(id, cat, ing, max);
        }

        @Override
        public ConfettiDyeRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            return new ConfettiDyeRecipe(id, buf.readEnum(CraftingBookCategory.class), Ingredient.fromNetwork(buf), buf.readVarInt());
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, ConfettiDyeRecipe r) {
            buf.writeEnum(r.category());
            r.confetti.toNetwork(buf);
            buf.writeVarInt(r.maxColors);
        }
    }
}
