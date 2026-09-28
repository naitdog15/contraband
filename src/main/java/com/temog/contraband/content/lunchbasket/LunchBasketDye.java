// Ported from Supplementaries 3.9.9 common/block/ModBlockProperties.java (DYED, :62) and reg/ClientRegistry.java
// (default cloth colour, :535-537) (Supplementaries Team License 1.5; redistribution permitted by the owner, see
// README credits).
// F1.1: 1.20.1 has no DataComponents.DYED_COLOR, so dyeing is expressed the same way vanilla leather armour is
// (DyeableLeatherItem, `display.color`); these helpers duplicate its NBT shape directly so callers do not need the
// interface mixin at compile time (translation spec s3.1).
package com.temog.contraband.content.lunchbasket;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

public final class LunchBasketDye {
    /** Added to supplementaries:lunch_basket by LunchBoxBlockMixin. Name must stay "dyed" (carried blockstate). */
    public static final BooleanProperty DYED = BooleanProperty.create("dyed");
    /** Sentinel for "no colour"; stored colours are masked to 24 bits so -1 is never a real value. */
    public static final int NO_COLOR = -1;
    /** Our key on Supplementaries' LunchBoxBlockTile NBT (CONVENTIONS s5 foreign-NBT prefix). */
    public static final String BE_COLOR_KEY = "ContrabandColor";
    /** Undyed cloth tint, same default upstream uses for the item colour. */
    public static final int DEFAULT_CLOTH_COLOR = DyeColor.RED.getMapColor().col;

    private LunchBasketDye() {}

    public static boolean isDyed(ItemStack stack) {
        CompoundTag display = stack.getTagElement(DyeableLeatherItem.TAG_DISPLAY);
        return display != null && display.contains(DyeableLeatherItem.TAG_COLOR, Tag.TAG_ANY_NUMERIC);
    }

    public static int colorOrNone(ItemStack stack) {
        return isDyed(stack) ? stack.getTagElement(DyeableLeatherItem.TAG_DISPLAY).getInt(DyeableLeatherItem.TAG_COLOR) & 0xFFFFFF : NO_COLOR;
    }

    public static int colorOr(ItemStack stack, int fallback) {
        int c = colorOrNone(stack);
        return c == NO_COLOR ? fallback : c;
    }

    public static void writeColor(ItemStack stack, int rgb) {
        if (rgb != NO_COLOR) stack.getOrCreateTagElement(DyeableLeatherItem.TAG_DISPLAY).putInt(DyeableLeatherItem.TAG_COLOR, rgb);
    }
}
