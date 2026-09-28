// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/items/crafting/TatteredBookRecipe.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.soap;

import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** Soap + a written book with antique ink, any shape: the same book in the normal font, generation Original. */
public class AntiqueBookCleanRecipe extends CustomRecipe {
    public AntiqueBookCleanRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    public boolean matches(CraftingContainer inv, Level level) {
        ItemStack book = null;
        ItemStack soap = null;
        for (int i = 0; i < inv.getContainerSize(); ++i) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) continue;
            if (AntiqueInkCleaner.isCleanableBook(stack)) {
                if (book != null) return false;
                book = stack;
            } else if (stack.is(ModRegistry.SOAP.get())) {
                if (soap != null) return false;
                soap = stack;
            } else {
                return false;
            }
        }
        return book != null && soap != null;
    }

    @Override
    public ItemStack assemble(CraftingContainer inv, RegistryAccess access) {
        for (int i = 0; i < inv.getContainerSize(); ++i) {
            ItemStack stack = inv.getItem(i);
            if (AntiqueInkCleaner.isCleanableBook(stack)) {
                ItemStack out = stack.copyWithCount(1);
                AntiqueInkCleaner.cleanBook(out);
                return out;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SoapRegistry.ANTIQUE_BOOK_CLEAN.get();
    }
}
