package com.temog.contraband.registry;

import com.temog.contraband.Contraband;
import net.mehvahdjukaar.supplementaries.reg.ModCreativeTabs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraftforge.common.util.MutableHashedLinkedMap;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Creative-tab contributions. Features call the add methods from their init (mod construction; adding after
 * FMLLoadCompleteEvent throws); entries are placed when each tab is built, and {@code enabled} is read then. Vanilla
 * rebuilds tabs on the first creative-inventory open of each connection and on a feature-flag or op-tab change, so a
 * config value synced mid-session shows after reconnecting. Every entry is PARENT_AND_SEARCH_TABS, like Moonlight's
 * adder. API frozen after M0b.
 */
public final class ContrabandCreativeTabs {
    private ContrabandCreativeTabs() {}

    private record Entry(ResourceKey<CreativeModeTab> tab, @Nullable Supplier<? extends ItemLike> neighbour,
                         boolean before, Supplier<List<ItemStack>> stacks, Supplier<Boolean> enabled) {}

    private static final List<Entry> ENTRIES = new ArrayList<>();   // filled during construction only
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    private static volatile boolean frozen;

    /** LOW, like Moonlight's tab adder, so Supplementaries' items are already in the tab and can serve as anchors. */
    public static void init(IEventBus modBus) {
        modBus.addListener(EventPriority.LOW, ContrabandCreativeTabs::onBuildContents);
        modBus.addListener(ContrabandCreativeTabs::onLoadComplete);
    }

    /** Inserts the item after the last consecutive stack of {@code neighbour}; appends at the tab end if it is absent. */
    public static void addAfter(ResourceKey<CreativeModeTab> tab, Supplier<? extends ItemLike> neighbour,
                                Supplier<? extends ItemLike> item, Supplier<Boolean> enabled) {
        addEntry(new Entry(tab, neighbour, false, single(item), enabled));
    }

    /** Inserts the item before the first stack of {@code neighbour}; appends at the tab end if it is absent. */
    public static void addBefore(ResourceKey<CreativeModeTab> tab, Supplier<? extends ItemLike> neighbour,
                                 Supplier<? extends ItemLike> item, Supplier<Boolean> enabled) {
        addEntry(new Entry(tab, neighbour, true, single(item), enabled));
    }

    /** Appends the item at the tab end. */
    public static void add(ResourceKey<CreativeModeTab> tab, Supplier<? extends ItemLike> item, Supplier<Boolean> enabled) {
        addEntry(new Entry(tab, null, false, single(item), enabled));
    }

    /** For NBT-carrying stacks (E10 ominous flag, variants). Stacks are built at event time; counts are forced to 1. */
    public static void addStacksAfter(ResourceKey<CreativeModeTab> tab, Supplier<? extends ItemLike> neighbour,
                                      Supplier<List<ItemStack>> stacks, Supplier<Boolean> enabled) {
        addEntry(new Entry(tab, neighbour, false, stacks, enabled));
    }

    private static void addEntry(Entry e) {
        if (frozen) throw new IllegalStateException("ContrabandCreativeTabs entry added after load complete (" + e.tab().location() + ")");
        ENTRIES.add(e);
    }

    private static Supplier<List<ItemStack>> single(Supplier<? extends ItemLike> item) {
        return () -> List.of(new ItemStack(item.get()));
    }

    private static void onLoadComplete(FMLLoadCompleteEvent event) {
        frozen = true;
    }

    private static void onBuildContents(BuildCreativeModeTabContentsEvent event) {
        ResourceKey<CreativeModeTab> suppTab = supplementariesSingleTab();
        FeatureFlagSet flags = event.getFlags();
        for (Entry e : ENTRIES) {
            Item neighbour = resolve(e.neighbour());
            ResourceKey<CreativeModeTab> target = e.tab();
            if (suppTab != null && neighbour != null && isSupplementaries(neighbour)) target = suppTab;
            if (!target.equals(event.getTabKey()) || !e.enabled().get()) continue;
            List<ItemStack> stacks = new ArrayList<>();
            for (ItemStack s : e.stacks().get()) {
                if (s.isEmpty() || !s.isItemEnabled(flags)) continue;
                stacks.add(s.getCount() == 1 ? s : s.copyWithCount(1));   // the tab output rejects any other count
            }
            if (!stacks.isEmpty() && !insert(event.getEntries(), flags, neighbour, e.before(), stacks)) {
                warnMissingNeighbour(target, neighbour);
            }
        }
    }

    /**
     * Places stacks the way Moonlight's tab adder does: disabled stacks are skipped while scanning; "before" goes in
     * front of the first neighbour stack; "after" goes behind the neighbour's run only when an enabled stack follows
     * it, otherwise at the tab end. Stacks already in the tab are left where they are.
     * <p>Never putAfter the map's last entry or an existing key: Forge 47's MutableHashedLinkedMap.putAfter then
     * leaves {@code last} on the anchor, and the next put() unlinks the inserted entry from the tab.
     *
     * @return false when a neighbour was given but no enabled stack of it is in the tab (the stacks were appended)
     */
    private static boolean insert(MutableHashedLinkedMap<ItemStack, CreativeModeTab.TabVisibility> entries,
                                  FeatureFlagSet flags, @Nullable Item neighbour, boolean before, List<ItemStack> stacks) {
        CreativeModeTab.TabVisibility vis = CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS;
        ItemStack anchor = null;
        boolean found = neighbour == null;
        if (neighbour != null) {
            ItemStack lastOfRun = null;
            for (Map.Entry<ItemStack, CreativeModeTab.TabVisibility> en : entries) {
                ItemStack s = en.getKey();
                if (!s.isItemEnabled(flags)) continue;
                if (s.is(neighbour)) {
                    found = true;
                    if (before) {
                        anchor = s;
                        break;
                    }
                    lastOfRun = s;
                } else if (lastOfRun != null) {
                    anchor = lastOfRun;                      // an enabled stack follows the neighbour's run
                    break;
                }
            }
            // "after" with nothing enabled behind the run leaves anchor null: the stacks are appended below
        }
        if (anchor == null) {
            for (ItemStack s : stacks) {
                if (!entries.contains(s)) entries.put(s, vis);
            }
        } else if (before) {
            for (ItemStack s : stacks) {
                if (!entries.contains(s)) entries.putBefore(anchor, s, vis);
            }
        } else {
            for (int i = stacks.size() - 1; i >= 0; i--) {
                ItemStack s = stacks.get(i);
                if (!entries.contains(s)) entries.putAfter(anchor, s, vis);
            }
        }
        return found;
    }

    /** Dev only, once per tab and neighbour: an absent anchor is otherwise indistinguishable from a correct append. */
    private static void warnMissingNeighbour(ResourceKey<CreativeModeTab> tab, Item neighbour) {
        if (FMLEnvironment.production) return;
        String id = String.valueOf(BuiltInRegistries.ITEM.getKey(neighbour));
        if (WARNED.add(tab.location() + " " + id)) {
            Contraband.LOGGER.warn("[Contraband] Creative tab {}: neighbour {} is not in the tab, entry appended at the end "
                    + "(its mod or feature is off, or Contraband's tab listener ran before the neighbour's)", tab.location(), id);
        }
    }

    @Nullable
    private static Item resolve(@Nullable Supplier<? extends ItemLike> neighbour) {
        if (neighbour == null) return null;
        ItemLike like = neighbour.get();
        Item item = like == null ? null : like.asItem();
        return item == null || item == Items.AIR ? null : item;
    }

    /** Supplementaries' single creative tab: null unless its general.creative_tab config is on. */
    @Nullable
    private static ResourceKey<CreativeModeTab> supplementariesSingleTab() {
        var tab = ModCreativeTabs.MOD_TAB;
        return tab == null ? null : tab.getHolder().unwrapKey().orElse(null);   // same call Supplementaries makes
    }

    private static boolean isSupplementaries(Item item) {
        return "supplementaries".equals(BuiltInRegistries.ITEM.getKey(item).getNamespace());
    }
}
