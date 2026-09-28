// Ported from Supplementaries 3.1.43 net/mehvahdjukaar/supplementaries/common/block/tiles/BellowsBlockTile.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
// F1.6(a): pushEntities with per-entity velocity and one UP halving, as Supplementaries 3.9.9 BellowsBlockTile.java:171-173,187.
package com.temog.contraband.mixin.supplementaries;

import com.temog.contraband.content.smallfixes.SmallFixesFeature;
import net.mehvahdjukaar.supplementaries.common.block.tiles.BellowsBlockTile;
import net.mehvahdjukaar.supplementaries.common.utils.MiscUtils;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BellowsBlockTile.class)
public abstract class BellowsBlockTileMixin {

    @Inject(method = "pushEntities(Lnet/minecraft/core/Direction;FFLnet/minecraft/world/level/Level;)V",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void contraband$pushEntitiesPerEntity(Direction facing, float period, float range, Level level, CallbackInfo ci) {
        if (!SmallFixesFeature.enabled()) return;
        ci.cancel();
        BellowsBlockTile self = (BellowsBlockTile) (Object) this;
        BlockPos pos = self.getBlockPos();

        double baseVelocity = CommonConfigs.Redstone.BELLOWS_BASE_VEL_SCALING.get() / period;
        double maxVelocity = CommonConfigs.Redstone.BELLOWS_MAX_VEL.get();
        if (facing == Direction.UP) maxVelocity *= 0.5D;                      // once, not per entity

        AABB facingBox = MiscUtils.getDirectionBB(pos, facing, (int) range);
        for (Entity entity : level.getEntitiesOfClass(Entity.class, facingBox)) {
            if (!self.inLineOfSight(entity, facing, level)) continue;
            AABB bb = entity.getBoundingBox();
            double b;
            double dist;
            switch (facing) {                                                  // Supplementaries BellowsBlockTile.pushEntities verbatim
                case NORTH -> { b = pos.getZ();      if (bb.maxZ > b) continue; dist = b - entity.getZ(); }
                case EAST  -> { b = pos.getX() + 1d; if (bb.minX < b) continue; dist = entity.getX() - b; }
                case WEST  -> { b = pos.getX();      if (bb.maxX > b) continue; dist = b - entity.getX(); }
                case UP    -> { b = pos.getY() + 1d; if (bb.minY < b) continue; dist = entity.getY() - b; }
                case DOWN  -> { b = pos.getY();      if (bb.maxY > b) continue; dist = b - entity.getY(); }
                default    -> { b = pos.getZ() + 1d; if (bb.minZ < b) continue; dist = entity.getZ() - b; }
            }
            double velocity = baseVelocity * Math.max(0, (range - dist) / range);   // per entity (3.9.9 fix)
            if (Math.abs(entity.getDeltaMovement().get(facing.getAxis())) < maxVelocity) {
                entity.push(facing.getStepX() * velocity, facing.getStepY() * velocity, facing.getStepZ() * velocity);
                entity.hurtMarked = true;
            }
        }
    }
}
