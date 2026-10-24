package com.temog.contraband.content.plunderer.weapon;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import com.temog.contraband.config.ContrabandConfig;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.Tags;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * What the nugget rammed into the Flintlock Rifle does to the shot. Lookup order: the plunderer.rifle.custom_nuggets
 * config list (first matching item id or #tag wins), then iron and gold, and every other nugget uses the copper
 * values. The built-in numbers live in the plunderer.rifle.{copper,iron,gold} config sections; the constants here
 * are their defaults. Speed is the ball's blocks per tick: the hit lands after distance / speed ticks along the ray
 * fixed at the trigger; 0 = instant.
 */
public enum RifleAmmo {
    COPPER("copper", 5.0, 4.0, 0.0),   // softer and slower: the hit lands after the ball's travel time (about 10 ticks at full range)
    IRON("iron", 7.0, 0.0, 0.0),       // the happy medium
    GOLD("gold", 8.0, 0.0, 2.5);       // hits harder than iron, but through a loose cone (about 1.7 blocks at 40)

    /** The numbers one shot is fired with. */
    public record Stats(float damage, double speed, float spreadDegrees) {}

    private record Entry(@Nullable Item item, @Nullable TagKey<Item> tag, Stats stats) {
        boolean matches(ItemStack stack) {
            return this.item != null ? stack.is(this.item) : stack.is(this.tag);
        }
    }

    public final String id;
    public final double defaultDamage;
    public final double defaultSpeed;
    public final double defaultSpread;

    RifleAmmo(String id, double damage, double speed, double spreadDegrees) {
        this.id = id;
        this.defaultDamage = damage;
        this.defaultSpeed = speed;
        this.defaultSpread = spreadDegrees;
    }

    public Stats stats() {
        int i = ordinal();
        return new Stats(ContrabandConfig.PlundererRifle.DAMAGE[i].get().floatValue(),
                ContrabandConfig.PlundererRifle.SPEED[i].get(),
                ContrabandConfig.PlundererRifle.SPREAD[i].get().floatValue());
    }

    /** Whether the rifle accepts this item as a ball (FlintlockRifleItem's hold-to-load search): any #forge:nuggets item, or anything named in custom_nuggets. */
    public static boolean isAmmo(ItemStack stack) {
        if (stack.is(Tags.Items.NUGGETS)) return true;
        for (Entry e : customEntries()) {
            if (e.matches(stack)) return true;
        }
        return false;
    }

    /** The shot a given nugget makes. */
    public static Stats statsFor(ItemStack nugget) {
        for (Entry e : customEntries()) {
            if (e.matches(nugget)) return e.stats();
        }
        if (nugget.is(Tags.Items.NUGGETS_IRON)) return IRON.stats();
        if (nugget.is(Tags.Items.NUGGETS_GOLD)) return GOLD.stats();
        return COPPER.stats();
    }

    /** The shot for a nugget stored by item id on a loaded rifle; an unknown id (mod removed) fires as copper. */
    public static Stats statsFor(String itemId) {
        ResourceLocation rl = ResourceLocation.tryParse(itemId);
        Item item = rl == null ? null : ForgeRegistries.ITEMS.getValue(rl);
        if (item == null || item == Items.AIR) return COPPER.stats();
        return statsFor(new ItemStack(item));
    }

    // ---- custom_nuggets: "item_id_or_#tag;damage;speed;spread" ----

    private static List<String> cachedSource;
    private static List<Entry> cachedEntries = List.of();

    private static List<Entry> customEntries() {
        List<String> source = ContrabandConfig.PlundererRifle.CUSTOM_NUGGETS.get();
        if (source != cachedSource) {   // re-parse only when the config list object changes (load or reload)
            List<Entry> parsed = new ArrayList<>();
            for (String line : source) {
                Entry e = parse(line);
                if (e != null) parsed.add(e);
            }
            cachedEntries = parsed;
            cachedSource = source;
        }
        return cachedEntries;
    }

    /** Config validator: well-formed entry with a valid id or tag and numbers in range. The item need not be installed. */
    public static boolean isValidEntry(Object value) {
        return value instanceof String s && parseParts(s) != null;
    }

    @Nullable
    private static Entry parse(String line) {
        Object[] p = parseParts(line);
        if (p == null) return null;
        ResourceLocation rl = (ResourceLocation) p[0];
        Stats stats = new Stats((float) p[2], (double) p[3], (float) p[4]);
        if ((boolean) p[1]) return new Entry(null, TagKey.create(Registries.ITEM, rl), stats);
        Item item = ForgeRegistries.ITEMS.getValue(rl);
        if (item == null || item == Items.AIR) return null;   // mod not installed: entry ignored
        return new Entry(item, null, stats);
    }

    /** {id, isTag, damage, speed, spread} or null when malformed. */
    @Nullable
    private static Object[] parseParts(String line) {
        String[] parts = line.split(";");
        if (parts.length != 4) return null;
        String id = parts[0].trim();
        boolean tag = id.startsWith("#");
        ResourceLocation rl = ResourceLocation.tryParse(tag ? id.substring(1) : id);
        if (rl == null) return null;
        try {
            float damage = Float.parseFloat(parts[1].trim());
            double speed = Double.parseDouble(parts[2].trim());
            float spread = Float.parseFloat(parts[3].trim());
            if (damage < 0 || damage > 1000 || speed < 0 || speed > 100 || spread < 0 || spread > 45) return null;
            return new Object[] {rl, tag, damage, speed, spread};
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
