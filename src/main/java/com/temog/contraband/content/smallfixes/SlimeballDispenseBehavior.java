// Ported from Supplementaries 3.1.43 net/mehvahdjukaar/supplementaries/common/block/dispenser/ThrowableSlimeballBehavior.java
// and net/mehvahdjukaar/supplementaries/common/block/dispenser/ProjectileBehavior.java, merged into one class
// (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.smallfixes;

import net.mehvahdjukaar.moonlight.api.util.DispenserHelper;
import net.mehvahdjukaar.supplementaries.common.block.fire_behaviors.ProjectileStats;
import net.mehvahdjukaar.supplementaries.common.entities.SlimeBallEntity;
import net.mehvahdjukaar.supplementaries.reg.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockSource;
import net.minecraft.core.Direction;
import net.minecraft.core.Position;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DispenserBlock;

/**
 * F1.6(c): dispenses a slimeball as a thrown projectile, exactly as Supplementaries' player-side throw. Registered
 * only for items in {@code forge:slimeballs}, gated on {@code slimed_effect.enabled && throwable_slimeballs}
 * (SmallFixesFeature#registerSlimeballs), replacing the upstream registration this mod removes from
 * DispenserBehaviorsManager's axe||jar||key loop (mixin/supplementaries/DispenserBehaviorsManagerSlimeballMixin).
 */
public class SlimeballDispenseBehavior extends DispenserHelper.AdditionalDispenserBehavior {

    public SlimeballDispenseBehavior(Item item) {
        super(item);
    }

    @Override
    protected InteractionResultHolder<ItemStack> customBehavior(BlockSource source, ItemStack stack) {
        // body = Supplementaries ProjectileBehavior.customBehavior, with getProjectileEntity/velocity/inaccuracy inlined
        Level level = source.getLevel();
        Position dispensePosition = DispenserBlock.getDispensePosition(source);
        Direction direction = source.getBlockState().getValue(DispenserBlock.FACING);
        BlockPos frontPos = source.getPos().relative(direction);
        if (!level.getBlockState(frontPos).getCollisionShape(level, frontPos).isEmpty()) {
            return InteractionResultHolder.fail(stack);
        }
        SlimeBallEntity ball = new SlimeBallEntity(level, dispensePosition.x(), dispensePosition.y(), dispensePosition.z());
        ball.shoot(direction.getStepX(), direction.getStepY() + 0.1F, direction.getStepZ(),
                ProjectileStats.SLIMEBALL_DISPENSER_SPEED, ProjectileStats.SLIMEBALL_DISPENSER_INACCURACY);
        level.addFreshEntity(ball);
        stack.shrink(1);
        return InteractionResultHolder.success(stack);
    }

    @Override
    protected void playSound(BlockSource source, boolean success) {
        // Supplementaries ProjectileBehavior.playSound with ThrowableSlimeballBehavior.getSound()
        source.getLevel().playSound(null, source.x() + 0.5, source.y() + 0.5, source.z() + 0.5,
                ModSounds.SLIMEBALL_THROW.get(), SoundSource.NEUTRAL, 0.5F,
                0.4F / (source.getLevel().getRandom().nextFloat() * 0.4F + 0.8F));
    }
}
