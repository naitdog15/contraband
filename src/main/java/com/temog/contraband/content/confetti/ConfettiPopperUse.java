// E3: mirrors Supplementaries 3.9.9 common/items/ConfettiPopperItem.java:41-90,109-116 (event-based; no item class
// of our own). Wired from ConfettiFeature.init via MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, ...).
package com.temog.contraband.content.confetti;

import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

final class ConfettiPopperUse {
    private ConfettiPopperUse() {}

    /** LOWEST, both sides; a cancelled event (Supp's LOW handler) never reaches us (receiveCanceled = false). */
    static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        if (player.isSpectator() || !stack.is(ConfettiRegistry.popper())) return;
        int[] colors = ConfettiColors.get(stack);
        if (colors.length == 0 || !ConfettiFeature.isActive()) return;   // plain: Supplementaries' own use()
        Level level = event.getLevel();

        // H/common/items/ConfettiPopperItem.java:72-78 (position, then the X-rot "hack" for the direction)
        Vec3 pos = player.getEyePosition().add(player.getLookAngle().scale(0.2)).add(0d, -0.25, 0d);
        float oldRot = player.getXRot();
        player.setXRot((float) (oldRot - 20 * Math.cos(oldRot * Mth.DEG_TO_RAD)));
        Vec3 dir = player.getLookAngle();
        player.setXRot(oldRot);
        ConfettiBurstPacket packet = ConfettiBurstPacket.of(pos, dir, 1f, colors);

        if (!level.isClientSide) {
            ConfettiBursts.sendToTracking(player, packet);   // others; :79-82
            level.gameEvent(player, GameEvent.EXPLODE, player.position());
        } else {
            // CONVENTIONS s14: common code may not import client.network.ClientPacketHandlers directly; reuse the
            // packet's own handle(), the sanctioned client-dispatch point (its ctx argument is unused). :83-86
            packet.handle(null);
        }
        if (!player.getAbilities().instabuild) stack.shrink(1);
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
    }
}
