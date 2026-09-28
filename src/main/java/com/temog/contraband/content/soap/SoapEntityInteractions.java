// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/items/SoapItem.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.soap;

import net.mehvahdjukaar.supplementaries.common.network.ClientBoundParticlePacket;
import net.mehvahdjukaar.supplementaries.common.network.ModNetwork;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.mehvahdjukaar.supplementaries.reg.ModSounds;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

/** Soap on a wither skeleton turns it into a skeleton; soap on a slime or magma cube deals 2 damage. */
public final class SoapEntityInteractions {
    private SoapEntityInteractions() {}

    /**
     * EntityInteract at LOWEST (SoapFeature). Supplementaries' LOW listener has already cleaned a slimed mob and
     * cancelled the event. Runs on both sides with the same result; only the server converts or hurts.
     */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.isCanceled()) return;
        Player player = event.getEntity();
        if (player.isSpectator()) return;
        ItemStack stack = event.getItemStack();
        if (!stack.is(ModRegistry.SOAP.get())) return;
        if (!SoapFeature.isActive()) return;
        Entity target = event.getTarget();
        // A mob in its death animation can still be clicked; converting it would revive it.
        if (!target.isAlive()) return;
        Level level = event.getLevel();

        Entity washed;
        if (target instanceof WitherSkeleton witherSkeleton) {
            // The client only predicts; a PASS there would fall through to eating the soap.
            washed = level.isClientSide ? witherSkeleton : convertToSkeleton(witherSkeleton, player);
            if (washed == null) return;
        } else if (target instanceof Slime slime) {
            // MagmaCube extends Slime, so magma cubes are hurt too, as upstream.
            if (!level.isClientSide) slime.hurt(level.damageSources().playerAttack(player), 2);
            washed = slime;
        } else {
            return;
        }

        playEffectsAndConsume(stack, player, washed);
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    @Nullable
    private static Skeleton convertToSkeleton(WitherSkeleton witherSkeleton, Player player) {
        Skeleton skeleton = null;
        if (ForgeEventFactory.canLivingConvert(witherSkeleton, EntityType.SKELETON, timer -> {})) {
            float headYaw = witherSkeleton.getYHeadRot();
            float bodyYaw = witherSkeleton.yBodyRot;
            skeleton = witherSkeleton.convertTo(EntityType.SKELETON, true);
            if (skeleton != null) {
                skeleton.setYHeadRot(headYaw);
                skeleton.setYBodyRot(bodyYaw);
                ForgeEventFactory.onLivingConvert(witherSkeleton, skeleton);
            }
        }
        // Refused or failed: the client already shrank its soap, so resend the real inventory.
        if (skeleton == null && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.containerMenu.sendAllDataToRemote();
        }
        return skeleton;
    }

    private static void playEffectsAndConsume(ItemStack stack, Player player, Entity entity) {
        Level level = player.level();
        // Both sides: the server call skips the acting player, who hears the client call.
        level.playSound(player, entity, ModSounds.SOAP_WASH.get(), SoundSource.PLAYERS, 1.0F,
                0.9F + level.random.nextFloat() * 0.3F);
        if (!level.isClientSide) {
            ModNetwork.CHANNEL.sentToAllClientPlayersTrackingEntityAndSelf(entity,
                    new ClientBoundParticlePacket(entity, ClientBoundParticlePacket.Type.BUBBLE_CLEAN_ENTITY));
        }
        if (!player.getAbilities().instabuild) stack.shrink(1);
    }
}
