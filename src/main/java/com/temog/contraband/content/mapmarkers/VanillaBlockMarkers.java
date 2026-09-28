// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/misc/map_markers/ModMapMarkers.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.mapmarkers;

import net.mehvahdjukaar.moonlight.api.map.CustomMapDecoration;
import net.mehvahdjukaar.moonlight.api.map.markers.SimpleMapBlockMarker;
import net.mehvahdjukaar.moonlight.api.map.type.CustomDecorationType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

/**
 * World lookups behind the four marker types (3.9.9 sign, hangingSign and getSignMarker; the spawner and trial spawner
 * lookups replace 3.9.9's block-match JSON types). Moonlight calls them on both sides: when a map is used on a block (the
 * client only predicts whether anything toggles) and when a map redraws a column (null removes the marker, a changed
 * label replaces it). Common code: no client classes.
 */
final class VanillaBlockMarkers {
    private VanillaBlockMarkers() {}

    @SuppressWarnings("removal") // Forge 47 marks the ResourceLocation constructor for removal; CONVENTIONS s13 keeps it
    private static final ResourceLocation NTRIALS_TRIAL_SPAWNER = new ResourceLocation("ntrials", "trial_spawner");

    @Nullable
    static SimpleMapBlockMarker sign(BlockGetter level, BlockPos pos) {
        if (!MapMarkersFeature.markersActive()) return null;
        if (level.getBlockEntity(pos) instanceof SignBlockEntity tile) {
            BlockState state = tile.getBlockState();
            // all_signs also holds every hanging sign; those get the hanging_sign type only
            if (state.is(BlockTags.ALL_SIGNS) && !state.is(BlockTags.ALL_HANGING_SIGNS)) {
                return marker(MapMarkersRegistry.SIGN, pos, firstNonEmptyLine(tile));
            }
        }
        return null;
    }

    @Nullable
    static SimpleMapBlockMarker hangingSign(BlockGetter level, BlockPos pos) {
        if (!MapMarkersFeature.markersActive()) return null;
        if (level.getBlockEntity(pos) instanceof SignBlockEntity tile && tile.getBlockState().is(BlockTags.ALL_HANGING_SIGNS)) {
            return marker(MapMarkersRegistry.HANGING_SIGN, pos, firstNonEmptyLine(tile));
        }
        return null;
    }

    @Nullable
    static SimpleMapBlockMarker spawner(BlockGetter level, BlockPos pos) {
        if (!MapMarkersFeature.markersActive()) return null;
        return level.getBlockState(pos).is(Blocks.SPAWNER) ? marker(MapMarkersRegistry.SPAWNER, pos, null) : null;
    }

    /** ntrials is optional: its block is looked up by id at call time (CONVENTIONS s16); no marker without it. */
    @Nullable
    static SimpleMapBlockMarker trialSpawner(BlockGetter level, BlockPos pos) {
        if (!MapMarkersFeature.markersActive() || !ModList.get().isLoaded("ntrials")) return null;
        Block trialSpawner = ForgeRegistries.BLOCKS.getValue(NTRIALS_TRIAL_SPAWNER);
        if (trialSpawner == null || trialSpawner == Blocks.AIR) return null;
        return level.getBlockState(pos).is(trialSpawner) ? marker(MapMarkersRegistry.TRIAL_SPAWNER, pos, null) : null;
    }

    private static SimpleMapBlockMarker marker(CustomDecorationType<CustomMapDecoration, SimpleMapBlockMarker> type,
                                               BlockPos pos, @Nullable Component name) {
        SimpleMapBlockMarker marker = type.createEmptyMarker();
        marker.setPos(pos.immutable());
        marker.setName(name);   // null = no label; saveToNBT skips a null name
        return marker;
    }

    /** 3.9.9 getSignMarker: line by line, the front text and then the back; the first line that is not empty wins. */
    @Nullable
    private static Component firstNonEmptyLine(SignBlockEntity tile) {
        SignText front = tile.getFrontText();
        SignText back = tile.getBackText();
        for (int i = 0; i < SignText.LINES; i++) {
            Component frontLine = front.getMessage(i, false);
            if (!frontLine.getString().isEmpty()) return frontLine;
            Component backLine = back.getMessage(i, false);
            if (!backLine.getString().isEmpty()) return backLine;
        }
        return null;
    }
}
