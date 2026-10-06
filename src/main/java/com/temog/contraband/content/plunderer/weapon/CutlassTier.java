package com.temog.contraband.content.plunderer.weapon;

import net.minecraft.world.item.Items;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;

/** Slightly below diamond in damage and durability; the faster swing comes from the item's attack speed. */
public final class CutlassTier implements Tier {
    public static final CutlassTier INSTANCE = new CutlassTier();

    private CutlassTier() {}

    @Override public int getUses() { return 900; }
    @Override public float getSpeed() { return 6.0F; }
    @Override public float getAttackDamageBonus() { return 2.0F; }
    @Override public int getLevel() { return 2; }
    @Override public int getEnchantmentValue() { return 15; }
    @Override public Ingredient getRepairIngredient() { return Ingredient.of(Items.IRON_INGOT); }
}
