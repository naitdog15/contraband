// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/items/crafting/SusRecipe.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.soap;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.registry.ContrabandTags;
import net.mehvahdjukaar.supplementaries.common.utils.MiscUtils;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BrushableBlock;
import org.jetbrains.annotations.Nullable;

/**
 * What Supplementaries' suspicious-block crafting (SusRecipe) must refuse, as 3.9.9 SusRecipe.matches does. Called from
 * mixin/supplementaries/SusRecipeMixin (classes in the mixin package cannot be referenced directly).
 */
public final class SusRecipeGuard {
    private SusRecipeGuard() {}

    /** Stands in for 3.9.9's common "suspicious" item tag; 1.20.1 suspicious gravel bricks are not a BrushableBlock. */
    public static final TagKey<Item> NOT_SUSPICIOUS = ContrabandTags.item("not_suspicious");

    /** Read at use time (CONVENTIONS s6): no /reload needed. */
    public static boolean isEnabled() {
        return ContrabandConfig.SuspiciousBlockGuard.ENABLED.get();
    }

    /** The tag, any brushable block, and anything a shulker box refuses (shulker boxes, sacks). */
    public static boolean isForbiddenContent(ItemStack stack, @Nullable Level level) {
        if (stack.is(NOT_SUSPICIOUS)) return true;
        if (stack.getItem() instanceof BlockItem blockItem && blockItem.getBlock() instanceof BrushableBlock) return true;
        return !MiscUtils.isAllowedInShulker(stack, level);
    }
}
