// Ported from Supplementaries 1.20-3.1.43 common/worldgen/StructureLocator.java and 1.21.1-3.9.9 common/block/tiles/BlockGeneratorBlockTile.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.roadsign;

import com.temog.contraband.Contraband;
import com.temog.contraband.config.ContrabandConfig;
import net.mehvahdjukaar.supplementaries.common.worldgen.StructureLocator;
import net.mehvahdjukaar.supplementaries.reg.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraftforge.event.server.ServerStoppingEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** C4: single background thread for way-sign structure searches, plus the config radius/cap. */
public final class RoadSignLocator {
    private RoadSignLocator() {}

    public static final String THREAD_NAME = "contraband-way-sign-locator";

    // Created on first use (server thread only, from the BlockGeneratorBlockTile.tick mixin).
    private static volatile ThreadPoolExecutor executor;

    private static synchronized ThreadPoolExecutor getOrCreate() {
        if (executor == null) {
            executor = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(), r -> {
                Thread t = new Thread(r, THREAD_NAME);   // H:.../BlockGeneratorBlockTile.java:28-32
                t.setDaemon(true);
                return t;
            });
        }
        return executor;
    }

    public static boolean enabled() {
        return ContrabandConfig.RoadSigns.SHARED_SEARCH_THREAD.get();
    }

    /** Called by BlockGeneratorBlockTileMixin with Supplementaries' cached pool; returns ours when enabled. */
    public static Executor executor(Executor original) {
        return enabled() ? getOrCreate() : original;
    }

    /**
     * Replacement for the TagKey overload (A:common/worldgen/StructureLocator.java:52-65) with the config limits.
     * Returns null to let Supplementaries' own body run (feature off, other tag, or config equal to the passed values).
     * Runs on the locator thread.
     */
    @Nullable
    public static List<StructureLocator.LocatedStruct> findWithLimits(ServerLevel level, TagKey<Structure> tagKey,
            BlockPos pos, int passedRadius, boolean newlyGenerated, int requiredCount, int passedMaxSearches) {
        if (!enabled() || !ModTags.WAY_SIGN_DESTINATIONS.equals(tagKey)) return null;
        int radius = ContrabandConfig.RoadSigns.MAX_SEARCH_RADIUS.get();
        int maxSearches = ContrabandConfig.RoadSigns.MAX_STRUCTURES_SEARCHES.get();
        if (radius == passedRadius && maxSearches == passedMaxSearches) return null;

        // Same steps as A:...StructureLocator.java:56-64, with our radius and cap.
        HolderSet<Structure> targets = level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                .getTag(tagKey).orElse(null);
        if (targets == null) return List.of();
        if (targets.size() > maxSearches) {
            List<Holder<Structure>> list = new ArrayList<>(targets.stream().toList());
            Collections.shuffle(list);
            targets = HolderSet.direct(list.subList(0, maxSearches));
        }
        // 3rd-to-last arg: selectRandom (always false here, only used by the random-adventurer-map sub-feature).
        // Last arg: exitEarly, wired to config-diff LEAD-DECISIONS #3 (Supplementaries 1.21's
        // road_signs.exit_search_early); the 3.1.43 runtime dependency already implements it in this overload
        // (StructureLocator.java:68-71), it was just hardcoded false here before.
        return StructureLocator.findNearestMapFeatures(level, targets, pos, radius, newlyGenerated, requiredCount,
                false, ContrabandConfig.RoadSigns.EXIT_SEARCH_EARLY.get());
    }

    /** Drops queued searches of a stopping server; futures stay incomplete, their tiles are unloaded anyway. */
    public static void onServerStopping(ServerStoppingEvent event) {
        ThreadPoolExecutor ex = executor;
        if (ex == null) return;
        int dropped = ex.getQueue().size();
        ex.getQueue().clear();
        if (dropped > 0) Contraband.LOGGER.debug("[Contraband] Dropped {} queued way sign searches on server stop", dropped);
    }
}
