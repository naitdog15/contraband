// Ported from Supplementaries 3.9.9 common/items/LunchBoxItem.java (maybeAddCooldowns, :212-229) (Supplementaries
// Team License 1.5; redistribution permitted by the owner, see README credits).
// F1.1: translation spec s3.3. ItemCooldowns.cooldowns is private on 1.20.1 (no AT, CONVENTIONS s9), so the
// remaining duration is derived from getCooldownPercent at partialTick 0 and 1 instead.
package com.temog.contraband.content.lunchbasket;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;

public final class LunchBasketCooldowns {
    private LunchBasketCooldowns() {}

    /** Copies the food's REMAINING cooldown onto the basket.
     *  p(t) = (end - (tick + t)) / (end - start)  ->  p0 - p1 = 1 / duration, remaining = p0 / (p0 - p1). */
    public static void copyFoodCooldown(Player player, Item food, Item basket) {
        ItemCooldowns cd = player.getCooldowns();
        float p0 = cd.getCooldownPercent(food, 0.0F);
        if (p0 <= 0.0F) return;
        float perTick = p0 - cd.getCooldownPercent(food, 1.0F);
        if (perTick <= 0.0F) return;
        int remaining = Math.round(p0 / perTick);   // round, not (int): 19.9999 -> 20 (review/lot4-tools.md:345-347)
        if (remaining > 0) cd.addCooldown(basket, remaining);
    }
}
