// A2c gate 1 (generalised by restock, LEAD-PLAN.md decision 3): index supplementaries:cannon and
// supplementaries:cannonball blocks in sections saved with POI data before their POI type existed
// (docs/translation/A2c.md s1.2, s3.3.3). Vanilla's own consistency check (ChunkSerializer -> PoiManager
// .checkConsistencyWithBlocks) only rebuilds a section with NO stored POI data; a section that already held any
// other POI (bed, bell, job site, ...) loads Valid:1 and is never touched, so either block placed in that section
// before its POI type existed would otherwise stay invisible to its goal forever. This runs once per loaded
// chunk, on the server thread, for every {block, PoiType} pair below whose block may be in the chunk's palette.
package com.temog.contraband.content.plunderer;

import com.temog.contraband.Contraband;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraftforge.event.level.ChunkEvent;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

final class CannonPoiBackfill {
    private CannonPoiBackfill() {}

    /** One {block, expected PoiType} pair per backfilled POI. Both fields are RegistryObject/Supplier-shaped,
     *  read lazily inside onChunkLoad so this list can be built at class-load time (before RegisterEvent). */
    private record Entry(Supplier<Block> block, Supplier<PoiType> poiType) {}

    private static final List<Entry> ENTRIES = List.of(
            new Entry(ModRegistry.CANNON, PlundererCannonsRegistry.USABLE_CANNON),
            new Entry(ModRegistry.CANNONBALL, PlundererCannonsRegistry.CANNONBALL_PILE)
    );

    static void onChunkLoad(ChunkEvent.Load event) {
        if (event.isNewChunk()) return;                                 // worldgen indexes live (WorldGenRegion.java:264)
        if (!(event.getLevel() instanceof ServerLevel level)) return;   // clients post Load too (ClientChunkCache.java:119)
        if (!(event.getChunk() instanceof LevelChunk chunk)) return;

        LevelChunkSection[] sections = chunk.getSections();
        int added = 0;
        for (Entry entry : ENTRIES) {
            Block block = entry.block().get();
            PoiType expected = entry.poiType().get();
            for (int i = 0; i < sections.length; i++) {
                LevelChunkSection section = sections[i];
                if (section == null || section.hasOnlyAir() || !section.maybeHas(state -> state.is(block))) continue;
                added += indexSection(level.getPoiManager(), chunk, i, section, block, expected);
            }
        }

        if (added > 0) {
            Contraband.LOGGER.debug("[Contraband] indexed {} POI(s) in chunk {} of {}", added, chunk.getPos(),
                    level.dimension().location());
        }
    }

    private static int indexSection(PoiManager poi, LevelChunk chunk, int index, LevelChunkSection section,
                                     Block block, PoiType expected) {
        int bx = chunk.getPos().getMinBlockX();
        int by = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
        int bz = chunk.getPos().getMinBlockZ();
        int added = 0;
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    BlockState state = section.getBlockState(x, y, z);
                    if (!state.is(block)) continue;
                    BlockPos pos = new BlockPos(bx + x, by + y, bz + z);
                    if (poi.getType(pos).isPresent()) continue;          // already indexed (any type)
                    Optional<Holder<PoiType>> holder = PoiTypes.forState(state);
                    if (holder.isPresent() && holder.get().value() == expected) {
                        poi.add(pos, holder.get());
                        added++;
                    }
                }
            }
        }
        return added;
    }
}
