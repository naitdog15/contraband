package com.temog.contraband.content.soap;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.mehvahdjukaar.supplementaries.common.misc.map_markers.WeatheredMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;

import java.lang.ref.WeakReference;

/**
 * Short-lived cache from an antique map id to its cleaned copy, for AntiqueMapCleanRecipe. assemble runs on every
 * crafting-grid change, and each WeatheredMap.setAntique(..., replaceOld = false) saves a new map; the cache hands back
 * the same cleaned copy for one crafting session, so previews do not use up map ids and a shift-click batch stacks.
 * Server thread only.
 */
final class CleanedMapIds {
    private CleanedMapIds() {}

    /** One crafting session; a shift-click batch happens within one tick. 100 ticks = 5 seconds. */
    private static final long WINDOW_TICKS = 100;

    private record Entry(int cleanId, long gameTime) {}

    private static final Int2ObjectOpenHashMap<Entry> RECENT = new Int2ObjectOpenHashMap<>();
    /** Map ids belong to one world: another overworld instance (another world, or the same one reloaded) empties the cache. */
    private static WeakReference<ServerLevel> owner = new WeakReference<>(null);

    /** Points {@code out}, a copy of an antique map, at a cleaned copy of its map data, making one only when needed. */
    static void assignCleanCopy(ServerLevel overworld, ItemStack out) {
        if (owner.get() != overworld) {
            RECENT.clear();
            owner = new WeakReference<>(overworld);
        }
        Integer antiqueId = MapItem.getMapId(out);
        if (antiqueId == null) return;
        long now = overworld.getGameTime();
        RECENT.values().removeIf(e -> now < e.gameTime() || now - e.gameTime() > WINDOW_TICKS);
        Entry recent = RECENT.get(antiqueId.intValue());
        if (recent != null && overworld.getMapData(MapItem.makeKey(recent.cleanId())) != null) {
            out.getOrCreateTag().putInt("map", recent.cleanId());   // MapItem.storeMapData is private
            return;
        }
        WeatheredMap.setAntique(overworld, out, false, false);   // copy, antique off, new id; no-op without map data
        Integer cleanId = MapItem.getMapId(out);
        if (cleanId != null && !cleanId.equals(antiqueId)) {
            RECENT.put(antiqueId.intValue(), new Entry(cleanId, now));
        }
    }
}
