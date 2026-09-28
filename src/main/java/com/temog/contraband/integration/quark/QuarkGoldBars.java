package com.temog.contraband.integration.quark;

import com.temog.contraband.Contraband;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

import org.jetbrains.annotations.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/** quark:gold_bars when Quark is loaded, the block is registered and GoldBarsModule is enabled. No Quark imports (CONVENTIONS s2, s16). */
public final class QuarkGoldBars {
    private static final ResourceLocation ID = new ResourceLocation("quark", "gold_bars");
    private static final String MODULE = "org.violetmoon.quark.content.building.module.GoldBarsModule";
    private static volatile Resolved resolved;
    private record Resolved(@Nullable Block block, @Nullable Field enabled) {}

    private QuarkGoldBars() {}

    @Nullable
    public static Block blockIfEnabled() {
        Resolved r = resolved;
        if (r == null) resolved = r = resolve();          // idempotent; a benign race resolves twice
        if (r.block() == null || r.enabled() == null) return null;
        try { return r.enabled().getBoolean(null) ? r.block() : null; }
        catch (IllegalAccessException e) { return null; }
    }

    private static Resolved resolve() {
        if (!ModList.get().isLoaded("quark") || !ForgeRegistries.BLOCKS.containsKey(ID)) return new Resolved(null, null);
        Block block = ForgeRegistries.BLOCKS.getValue(ID);
        try {
            Field f = Class.forName(MODULE, false, QuarkGoldBars.class.getClassLoader()).getField("staticEnabled");
            if (!Modifier.isStatic(f.getModifiers()) || f.getType() != boolean.class) throw new NoSuchFieldException("staticEnabled");
            return new Resolved(block, f);
        } catch (ReflectiveOperationException | LinkageError e) {
            Contraband.LOGGER.warn("[Contraband] Quark GoldBarsModule flag not found ({}); galleon bars stay iron", e.toString());
            return new Resolved(block, null);             // fail closed: never place a block the pack may have disabled
        }
    }
}
