// Ported from Supplementaries 3.9.9 common/worldgen/GalleonStructure.java (getGalleonFlag, lines 56 and 107-125) (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.flags;

import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatterns;

/**
 * Builds the Ominous Flag stack: the flag counterpart of the vanilla Ominous Banner, and the flag the Galleon (C1)
 * flies. Common code only; touches no client class.
 */
public final class OminousFlag {
    /** Upstream key (RH lang en_us.json:122). Supplied by Contraband's en_us.json; C0 writes the same key into converted flag CustomName. */
    public static final String NAME_KEY = "block.supplementaries.ominous_flag";

    private OminousFlag() {}

    /** Layers in upstream order: codes mr, ls, tts, bts, sc, vhr, bo. A new list on every call (callers may mutate it). */
    public static ListTag patterns() {
        return new BannerPattern.Builder()
                .addPattern(BannerPatterns.RHOMBUS_MIDDLE, DyeColor.GREEN)
                .addPattern(BannerPatterns.STRIPE_LEFT, DyeColor.GRAY)
                .addPattern(BannerPatterns.TRIANGLES_TOP, DyeColor.GRAY)
                .addPattern(BannerPatterns.TRIANGLES_BOTTOM, DyeColor.GRAY)
                .addPattern(BannerPatterns.STRAIGHT_CROSS, DyeColor.BLACK)
                .addPattern(BannerPatterns.HALF_VERTICAL_MIRROR, DyeColor.GRAY)
                .addPattern(BannerPatterns.BORDER, DyeColor.BLACK)
                .toListTag();
    }

    /** Gold and explicitly non-italic, matching 1.21 ITEM_NAME. 1.20.1 wraps custom names in an italic parent (ItemStack.java:616-619). */
    public static Component name() {
        return Component.translatable(NAME_KEY)
                .withStyle(s -> s.withColor(ChatFormatting.GOLD).withItalic(false));
    }

    /** A fresh count-1 stack on every call. The layout matches FlagBlockTile.getItem (A FlagBlockTile.java:61-66), with no BlockEntityTag.id. */
    public static ItemStack create() {
        ItemStack stack = new ItemStack(ModRegistry.FLAGS.get(DyeColor.WHITE).get());
        stack.getOrCreateTagElement("BlockEntityTag").put("Patterns", patterns());
        stack.hideTooltipPart(ItemStack.TooltipPart.ADDITIONAL);   // HideFlags |= 32
        stack.setHoverName(name());
        return stack;
    }
}
