// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/block/dispenser/BubbleBlowerBehavior.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.bubbleblower;

import net.mehvahdjukaar.moonlight.api.util.DispenserHelper;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.mehvahdjukaar.supplementaries.reg.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockSource;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

class BubbleBlowerBehavior extends DispenserHelper.AdditionalDispenserBehavior {

    protected BubbleBlowerBehavior(Item item) {
        super(item);
    }

    @Override
    protected InteractionResultHolder<ItemStack> customBehavior(BlockSource source, ItemStack stack) {
        // Contraband's switch, read live: PASS hands the stack to the wrapped behaviour, which throws it out
        if (!BubbleBlowerFeature.isActive()) {
            return InteractionResultHolder.pass(stack);
        }
        // 1.20.1 charges are durability (charges = max - damage); the blower never breaks
        int maxCharges = stack.getMaxDamage();
        int damage = stack.getDamageValue();
        if (maxCharges - damage <= 0) {
            return InteractionResultHolder.fail(stack);
        }

        ServerLevel level = source.getLevel();
        Direction facing = source.getBlockState().getValue(DispenserBlock.FACING);

        // stasis: enchanted blowers deploy a bubble block instead of a puff
        if (stack.getEnchantmentLevel(ModRegistry.STASIS_ENCHANTMENT.get()) > 0) {
            BlockPos pos = source.getPos().relative(facing);
            BlockState existing = level.getBlockState(pos);
            if (!existing.canBeReplaced()) {
                return InteractionResultHolder.fail(stack);
            }
            BlockState bubble = ModRegistry.BUBBLE_BLOCK.get().defaultBlockState();
            // false above the build limit, where void air reads as replaceable
            if (!level.setBlockAndUpdate(pos, bubble)) {
                return InteractionResultHolder.fail(stack);
            }
            // the player path's place sound, which the upstream dispenser path lacks
            SoundType soundType = bubble.getSoundType();
            level.playSound(null, pos, soundType.getPlaceSound(), SoundSource.BLOCKS,
                    (soundType.getVolume() + 1.0F) / 2.0F, soundType.getPitch() * 0.8F);
            stack.setDamageValue(Math.min(maxCharges, damage + CommonConfigs.Tools.BUBBLE_BLOWER_COST.get()));
            return InteractionResultHolder.success(stack);
        }

        // otherwise blow a small burst of bubbles out of the front face
        Vec3 dir = new Vec3(facing.getStepX(), facing.getStepY(), facing.getStepZ());
        Vec3 p = Vec3.atCenterOf(source.getPos()).add(dir.scale(0.55));
        level.sendParticles(BubbleBlowerRegistry.SUDS_EMITTER.get(),
                p.x, p.y, p.z, 0, dir.x, dir.y, dir.z, 1.0);
        stack.setDamageValue(Math.min(maxCharges, damage + 1));
        return InteractionResultHolder.success(stack);
    }

    @Override
    protected void playSound(BlockSource source, boolean success) {
        if (success) {
            source.getLevel().playSound(null, source.getPos(), ModSounds.BUBBLE_BLOW.get(), SoundSource.BLOCKS, 1.0F, 0.95F);
        } else {
            super.playSound(source, success);
        }
    }
}
