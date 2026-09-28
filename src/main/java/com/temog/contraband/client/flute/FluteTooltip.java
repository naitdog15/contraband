// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/items/components/FluteTargets.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.client.flute;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.flute.FlutePetsNbt;
import net.mehvahdjukaar.supplementaries.common.items.FluteItem;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

import java.util.List;

/**
 * F1.7 s3.4: Supplementaries keeps its own {@code appendHoverText} for pet 1 (src120 FluteItem.java:150-157); this
 * only inserts pets 2-6 (grey, bind order) directly after the pet-1 name line, anchoring on that line's text rather
 * than a fixed index so another mod editing the tooltip (or {@code HideFlags} removing the line) is respected
 * instead of guessed at (R2).
 */
public final class FluteTooltip {
    private FluteTooltip() {}

    static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof FluteItem)) return;
        if (!ContrabandConfig.Flute.ENABLED.get()) return; // own flag only: no Supplementaries config read in tooltips

        CompoundTag first = FlutePetsNbt.legacyPet(stack);
        if (first == null) return; // no pet 1 bound: nothing of ours to show

        List<String> names = FlutePetsNbt.extraNames(stack);
        if (names.isEmpty()) return;

        List<Component> lines = event.getToolTip();
        String anchor = first.getString(FlutePetsNbt.NAME);
        int at = -1;
        for (int i = 1; i < lines.size(); i++) { // index 0 is the item name (ItemStack.java:621)
            if (lines.get(i).getString().equals(anchor)) {
                at = i;
                break;
            }
        }
        if (at < 0) return; // HideFlags ADDITIONAL (ItemStack.java:629-632) or the line was otherwise removed

        for (int k = 0; k < names.size(); k++) {
            lines.add(at + 1 + k, Component.literal(names.get(k)).withStyle(ChatFormatting.GRAY)); // FluteTargets.java:80
        }
    }
}
