// D2: client executor, replaces head's client half of PulleyBlockTile.resolveAndMoveRopeColumnOnBothSides
// (H common/block/tiles/PulleyBlockTile.java:188-226). Lands any of our own moving pulleys still animating near the
// group first (why: translation/D2.md s3a, "Why the settle is required"), then re-resolves with the packet's
// inputs and runs the same one-step mover the server just ran. translation/D2.md s3a.
package com.temog.contraband.client.pulley;

import com.temog.contraband.content.pulley.ContinuousPulleyMover;
import com.temog.contraband.content.pulley.MovingPulleyBlockEntity;
import com.temog.contraband.content.pulley.PulleyStepPacket;
import com.temog.contraband.content.pulley.PulleyStructureResolver;
import com.temog.contraband.content.pulley.PulleyWinding;
import net.mehvahdjukaar.supplementaries.common.block.blocks.PulleyBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.List;

public final class PulleyStepClient {
    private PulleyStepClient() {}

    public static void execute(PulleyStepPacket msg) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || level.dimension() != msg.dimension()) return;
        Block rope = BuiltInRegistries.BLOCK.get(msg.ropeBlock());
        if (rope == Blocks.AIR) return;
        List<PulleyStructureResolver.RopeColumn> columns = new ArrayList<>();
        for (BlockPos p : msg.pulleys()) {
            if (!level.isLoaded(p) || !(level.getBlockState(p).getBlock() instanceof PulleyBlock)) return; // partial view: server updates converge
            columns.add(new PulleyStructureResolver.RopeColumn(p, rope, PulleyWinding.HANG, msg.extending()));
        }
        settleMovingPulleys(level, msg.pulleys(), msg.totalPullLimit());
        PulleyStructureResolver resolver = new PulleyStructureResolver(level, columns, msg.totalPullLimit());
        if (!resolver.resolve() || resolver.hasNothingToMove()) return;           // divergence: server 82/67 updates converge
        ContinuousPulleyMover.moveOneStep(level, resolver, msg.animationTicks());
    }

    /** Lands any of our moving blocks still animating near the group before the next step runs (see the class doc).
     *  Box: x/z = pulley min..max +/- (totalLimit + 1) rounded out to whole chunks; y <= highest pulley y. */
    private static void settleMovingPulleys(ClientLevel level, List<BlockPos> pulleys, int totalLimit) {
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (BlockPos p : pulleys) {
            minX = Math.min(minX, p.getX());
            maxX = Math.max(maxX, p.getX());
            minZ = Math.min(minZ, p.getZ());
            maxZ = Math.max(maxZ, p.getZ());
            maxY = Math.max(maxY, p.getY());
        }
        int pad = totalLimit + 1;
        int minCx = SectionPos.blockToSectionCoord(minX - pad);
        int maxCx = SectionPos.blockToSectionCoord(maxX + pad);
        int minCz = SectionPos.blockToSectionCoord(minZ - pad);
        int maxCz = SectionPos.blockToSectionCoord(maxZ + pad);
        int landY = maxY;

        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                // copy: finalTick() removes the block entity from the chunk, which would otherwise ConcurrentModify this map.
                for (BlockEntity be : List.copyOf(chunk.getBlockEntities().values())) {
                    if (be instanceof MovingPulleyBlockEntity moving && be.getBlockPos().getY() <= landY) {
                        moving.finalTick();
                    }
                }
            }
        }
    }
}
