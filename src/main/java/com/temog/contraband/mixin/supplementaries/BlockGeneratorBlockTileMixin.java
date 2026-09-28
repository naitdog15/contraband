// C4: single locator thread, mirrors Supplementaries 1.21.1-3.9.9 BlockGeneratorBlockTile.java:28-32 (1.20.1 target :42-45).
package com.temog.contraband.mixin.supplementaries;

import com.temog.contraband.content.roadsign.RoadSignLocator;
import net.mehvahdjukaar.supplementaries.common.block.tiles.BlockGeneratorBlockTile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.concurrent.Executor;

@Mixin(value = BlockGeneratorBlockTile.class, remap = false)
public abstract class BlockGeneratorBlockTileMixin {

    @ModifyArg(method = "tick",
            at = @At(value = "INVOKE",
                    target = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"),
            index = 1)
    private static Executor contraband$singleLocatorThread(Executor original) {
        return RoadSignLocator.executor(original);
    }
}
