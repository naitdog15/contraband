// F2.8 suspicious-block guard: mirrors Supplementaries 3.9.9 common/items/crafting/SusRecipe.java:50-52.
package com.temog.contraband.mixin.supplementaries;

import com.temog.contraband.content.soap.SusRecipeGuard;
import net.mehvahdjukaar.supplementaries.common.items.crafting.SusRecipe;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SusRecipe.class)
public abstract class SusRecipeMixin {

    @Shadow(remap = false) @Final private Ingredient ingredient;   // Supplementaries-only field

    /** A matching grid is refused when its one extra item may not go into a suspicious block (SusRecipeGuard). */
    // remap = false + both literal names: the Mixin AP cannot map SusRecipe.matches(CraftingContainer, Level) (F2.8 HEAD-PLAN s6).
    @Inject(method = {
            "matches(Lnet/minecraft/world/inventory/CraftingContainer;Lnet/minecraft/world/level/Level;)Z",
            "m_5818_(Lnet/minecraft/world/inventory/CraftingContainer;Lnet/minecraft/world/level/Level;)Z"},
            at = @At("RETURN"), cancellable = true, remap = false)
    private void contraband$refuseForbiddenContent(CraftingContainer inv, Level level, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() || !SusRecipeGuard.isEnabled()) return;
        boolean baseSeen = false;
        for (int i = 0; i < inv.getContainerSize(); ++i) {
            ItemStack stack = inv.getItem(i);
            // Same walk as SusRecipe.matches: the first stack that matches the ingredient is the base block.
            if (!baseSeen && this.ingredient.test(stack)) {
                baseSeen = true;
            } else if (!stack.isEmpty() && SusRecipeGuard.isForbiddenContent(stack, level)) {
                cir.setReturnValue(false);
                return;
            }
        }
    }
}
