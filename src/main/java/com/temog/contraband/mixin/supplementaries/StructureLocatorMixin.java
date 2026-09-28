// C4: config radius / structure cap for way signs, mirrors Supplementaries 1.21.1-3.9.9 BlockGeneratorBlockTile.java:49-53 (1.20.1 target StructureLocator.java:52-65).
package com.temog.contraband.mixin.supplementaries;

import com.temog.contraband.content.roadsign.RoadSignLocator;
import net.mehvahdjukaar.supplementaries.common.worldgen.StructureLocator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(value = StructureLocator.class, remap = false)
public abstract class StructureLocatorMixin {

    @Inject(method = "findNearestMapFeatures(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/tags/TagKey;Lnet/minecraft/core/BlockPos;IZII)Ljava/util/List;",
            at = @At("HEAD"), cancellable = true)
    private static void contraband$roadSignLimits(ServerLevel level, TagKey<Structure> tagKey, BlockPos pos,
            int maximumChunkDistance, boolean newlyGenerated, int requiredCount, int maxSearches,
            CallbackInfoReturnable<List<StructureLocator.LocatedStruct>> cir) {
        List<StructureLocator.LocatedStruct> result = RoadSignLocator.findWithLimits(level, tagKey, pos,
                maximumChunkDistance, newlyGenerated, requiredCount, maxSearches);
        if (result != null) cir.setReturnValue(result);
    }
}
