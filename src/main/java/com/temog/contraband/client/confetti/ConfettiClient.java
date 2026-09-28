// E3, s3.12. Client bootstrap: registers the two dyed sprite-set particle providers on the mod bus, and the
// popper tooltip (colours) on the Forge event bus.
package com.temog.contraband.client.confetti;

import com.temog.contraband.content.confetti.ConfettiColors;
import com.temog.contraband.content.confetti.ConfettiFeature;
import com.temog.contraband.content.confetti.ConfettiRegistry;
import net.mehvahdjukaar.supplementaries.client.particles.ConfettiParticle;
import net.mehvahdjukaar.supplementaries.client.particles.StreamerParticle;
import net.mehvahdjukaar.supplementaries.reg.ModParticles;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.IEventBus;

import java.util.ArrayList;
import java.util.List;

/** HEAD-PLAN sonnet_lane, s3.12. */
public final class ConfettiClient {
    private ConfettiClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(ConfettiClient::onRegisterParticles);
        MinecraftForge.EVENT_BUS.addListener(ConfettiClient::onTooltip);
    }

    // H/reg/ClientRegistry.java:353,355
    private static void onRegisterParticles(RegisterParticleProvidersEvent e) {
        e.registerSpriteSet(ConfettiRegistry.CONFETTI_DYED.get(),
                sprites -> new DyedParticleProvider(new ConfettiParticle.Factory(sprites), ModParticles.CONFETTI_PARTICLE));
        e.registerSpriteSet(ConfettiRegistry.STREAMER_DYED.get(),
                sprites -> new DyedParticleProvider(new StreamerParticle.Factory(sprites), ModParticles.STREAMER_PARTICLE));
    }

    // H/.../ConfettiPopperItem.java:109-116
    private static void onTooltip(ItemTooltipEvent e) {
        ItemStack stack = e.getItemStack();
        if (!stack.is(ConfettiRegistry.popper()) || !ConfettiFeature.isActive()) return;

        int[] colors = ConfettiColors.get(stack);
        if (colors.length == 0) return;

        // ItemStack.getHideFlags() is private (ItemStack.java:771), hence the direct tag read.
        CompoundTag tag = stack.getTag();
        if (tag != null && (tag.getInt("HideFlags") & ItemStack.TooltipPart.ADDITIONAL.getMask()) != 0) return;

        List<Component> lines = new ArrayList<>();
        ConfettiColors.appendTooltip(colors, lines, e.getFlags());
        e.getToolTip().addAll(Math.min(1, e.getToolTip().size()), lines);
    }
}
