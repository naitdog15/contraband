// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/items/AntiqueInkItem.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.soap;

import net.mehvahdjukaar.supplementaries.common.items.AntiqueInkItem;
import net.mehvahdjukaar.supplementaries.common.items.crafting.ItemLoreRecipe;
import net.mehvahdjukaar.supplementaries.common.misc.map_markers.WeatheredMap;
import net.mehvahdjukaar.supplementaries.reg.ModTextures;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.WrittenBookItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Removes Supplementaries' antique ink from a stack on 1.20.1 NBT (3.9.9 AntiqueInkItem#setAntiqueInk, clean branch).
 * Supplementaries 1.20.1's own clean branch is not used: it merges an empty style, which keeps the font, and leaves
 * generation 3.
 */
public final class AntiqueInkCleaner {
    private AntiqueInkCleaner() {}

    /** The flag Supplementaries 1.20.1 writes on inked books and maps. */
    private static final String ANTIQUE_INK_KEY = "AntiqueInk";

    /** A written book with antique ink and no lore (soap + an item with lore is Supplementaries' lore recipe). */
    public static boolean isCleanableBook(ItemStack stack) {
        return stack.is(Items.WRITTEN_BOOK) && AntiqueInkItem.hasAntiqueInk(stack) && !ItemLoreRecipe.hasLore(stack);
    }

    /**
     * A filled map with no lore and either the ink flag or antique map data. Supplementaries 1.20.1 sets both when it
     * inks a map; the data check covers a map that only has the data.
     */
    public static boolean isCleanableMap(ItemStack stack, @Nullable Level level) {
        if (!stack.is(Items.FILLED_MAP) || ItemLoreRecipe.hasLore(stack)) return false;
        if (AntiqueInkItem.hasAntiqueInk(stack)) return true;
        if (level == null) return false;
        MapItemSavedData data = MapItem.getSavedData(stack, level);
        return data != null && WeatheredMap.getAntiqueData(data).isAntique();
    }

    /** Removes the ink flag, strips the antique font from every raw and filtered page, and turns Tattered back to Original. */
    public static void cleanBook(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null) return;
        tag.remove(ANTIQUE_INK_KEY);
        ListTag pages = tag.getList(WrittenBookItem.TAG_PAGES, Tag.TAG_STRING);   // the stored list, or a detached empty one
        for (int i = 0; i < pages.size(); i++) {
            pages.set(i, StringTag.valueOf(stripAntiqueFont(pages.getString(i))));
        }
        CompoundTag filtered = tag.getCompound(WrittenBookItem.TAG_FILTERED_PAGES);   // the stored compound, or a detached empty one
        for (String key : List.copyOf(filtered.getAllKeys())) {
            if (filtered.contains(key, Tag.TAG_STRING)) {
                filtered.putString(key, stripAntiqueFont(filtered.getString(key)));
            }
        }
        // The ink recipe takes an Original and writes Tattered (3), so 3 goes back to 0. A book that got the ink flag
        // another way (signed from an inked book and quill, then copied) keeps its own generation.
        if (tag.getInt(WrittenBookItem.TAG_GENERATION) == 3) {
            tag.putInt(WrittenBookItem.TAG_GENERATION, 0);
        }
    }

    /** Removes the ink flag only; a map's data is replaced separately (CleanedMapIds). */
    public static void removeInkKey(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag != null) tag.remove(ANTIQUE_INK_KEY);
    }

    /** Clears a page's root font when it is Supplementaries' antique font; any other page is returned unchanged. */
    static String stripAntiqueFont(String json) {
        MutableComponent page;
        try {
            page = Component.Serializer.fromJson(json);
        } catch (RuntimeException e) {
            return json;
        }
        if (page == null) return json;
        Style style = page.getStyle();
        if (!ModTextures.ANTIQUABLE_FONT.equals(style.getFont())) return json;
        // setStyle, not a style merge: merging a style whose font is null keeps the old font (Style.applyTo).
        page.setStyle(style.withFont(null));
        return Component.Serializer.toJson(page);
    }
}
