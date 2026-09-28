// Ported from Supplementaries 3.1.43 net/mehvahdjukaar/supplementaries/common/items/crafting/WeatheredMapRecipe.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.soap;

import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * Soap + an antique filled map, any shape: a normal map of the same area with a new map id. Pixels already drawn in
 * sepia stay until the map is carried through that area again (upstream behaviour).
 */
public class AntiqueMapCleanRecipe extends CustomRecipe {
    public AntiqueMapCleanRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    public boolean matches(CraftingContainer inv, Level level) {
        ItemStack map = null;
        ItemStack soap = null;
        for (int i = 0; i < inv.getContainerSize(); ++i) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) continue;
            if (AntiqueInkCleaner.isCleanableMap(stack, level)) {
                if (map != null) return false;
                map = stack;
            } else if (stack.is(ModRegistry.SOAP.get())) {
                if (soap != null) return false;
                soap = stack;
            } else {
                return false;
            }
        }
        return map != null && soap != null;
    }

    @Override
    public ItemStack assemble(CraftingContainer inv, RegistryAccess access) {
        for (int i = 0; i < inv.getContainerSize(); ++i) {
            ItemStack stack = inv.getItem(i);
            if (!stack.is(Items.FILLED_MAP)) continue;   // matches() allowed exactly one map and one soap
            ItemStack out = stack.copyWithCount(1);
            // Only the logical server allocates map ids; map data lives in the overworld's storage in every dimension.
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server != null && server.isSameThread()) {
                CleanedMapIds.assignCleanCopy(server.overworld(), out);
            }
            AntiqueInkCleaner.removeInkKey(out);
            return out;
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SoapRegistry.ANTIQUE_MAP_CLEAN.get();
    }
}
