// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/items/RopeItem.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.rope;

import net.mehvahdjukaar.moonlight.api.util.Utils;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

public final class RopeWalkDown {
    private RopeWalkDown() {}

    /**
     * The block that was actually hit. The 1.20.1 UseOnContext hit-result getter is protected.
     * Plain context: hit = replaceClicked ? clickedPos : clickedPos - face.
     * DirectionalPlaceContext.getClickedPos() always returns the hit block.
     */
    static BlockPos hitBlockPos(BlockPlaceContext ctx) {
        if (ctx instanceof DirectionalPlaceContext || ctx.replacingClickedOnBlock()) {
            return ctx.getClickedPos();
        }
        return ctx.getClickedPos().relative(ctx.getClickedFace().getOpposite());
    }

    /** Returns the context RopeItem.place should use; the same instance when nothing changes. */
    public static BlockPlaceContext redirect(BlockPlaceContext ctx) {
        if (!RopeFeature.isActive()) return ctx;
        // Upstream walks down only inside RopeItem.place's permission gate on the clicked position.
        Player player = ctx.getPlayer();
        if (player != null && !Utils.mayPerformBlockAction(player, ctx.getClickedPos(), ctx.getItemInHand())) return ctx;
        Level level = ctx.getLevel();
        Block rope = ModRegistry.ROPE.get();
        BlockPos hitPos = hitBlockPos(ctx);
        if (!level.getBlockState(hitPos).is(rope)) return ctx;
        BlockPos.MutableBlockPos cursor = hitPos.mutable();
        while (level.getBlockState(cursor.below()).is(rope)) {
            cursor.move(Direction.DOWN);
        }
        BlockPlaceContext chainEnd = BlockPlaceContext.at(ctx, cursor.immutable(), Direction.DOWN);
        // RopeItem.place re-runs its gate at chainEnd's clicked position (below the column). Either result reaches
        // super.place(chainEnd) like upstream: the gate guards only the post-to-knot branch, which then reads the
        // bottom rope, and a rope is no post unless a datapack adds it to the posts/palisades/walls/beams tags.
        return chainEnd.canPlace() ? chainEnd : ctx;
    }
}
