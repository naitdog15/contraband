// E3: mirrors Supplementaries 3.1.43 common/block/fire_behaviors/PopperBehavior.java:17-18 +
// common/network/ClientReceivers.java:244 for the power->scale formula (T7, verbatim 1.20.1 formula, not 3.9.9's
// power-scaled-direction formula). Called from PopperBehaviorMixin.
package com.temog.contraband.content.confetti;

import com.temog.contraband.network.ContrabandNetwork;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

public final class ConfettiBursts {
    private ConfettiBursts() {}

    static final double DEFAULT_RANGE = 64.0;

    /** Called from PopperBehaviorMixin. True = handled (the mixin cancels Supplementaries' plain burst). */
    public static boolean tryFireColoured(ItemStack stack, ServerLevel level, Vec3 firePos, Vec3 direction, float power, @Nullable Player owner) {
        int[] colors = ConfettiColors.get(stack);
        if (colors.length == 0 || !ConfettiFeature.isActive()) return false;
        float scale = ((int) power + 1) * 0.8f;   // T7: verbatim 1.20.1 formula
        ConfettiBurstPacket packet = ConfettiBurstPacket.of(firePos, direction, scale, colors);
        ContrabandNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                firePos.x, firePos.y, firePos.z, DEFAULT_RANGE, level.dimension())), packet);
        level.gameEvent(owner, GameEvent.EXPLODE, firePos);
        return true;
    }

    static void sendToTracking(Player player, ConfettiBurstPacket packet) {
        ContrabandNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> player), packet);
    }
}
