package com.temog.contraband.data;

import com.google.gson.JsonObject;
import com.temog.contraband.Contraband;
import com.temog.contraband.config.ContrabandConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.common.crafting.conditions.IConditionSerializer;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

/**
 * {@code {"type":"contraband:flag","flag":"<category>"}}: true while that config category's feature toggle is on.
 * Recipes list it in {@code "conditions"}; loot tables wrap it in {@code moonlight:iconditions}.
 */
public record FlagCondition(String flag) implements ICondition {
    public static final ResourceLocation ID = Contraband.id("flag");

    public static final IConditionSerializer<FlagCondition> SERIALIZER = new IConditionSerializer<>() {
        @Override
        public void write(JsonObject json, FlagCondition value) {
            json.addProperty("flag", value.flag());
        }

        @Override
        public FlagCondition read(JsonObject json) {
            return new FlagCondition(GsonHelper.getAsString(json, "flag"));
        }

        @Override
        public ResourceLocation getID() {
            return ID;
        }
    };

    @Override
    public ResourceLocation getID() {
        return ID;
    }

    @Override
    public boolean test(IContext context) {
        return ContrabandConfig.isEnabled(this.flag);
    }

    /**
     * Mod-bus RegisterEvent listener. CraftingHelper's condition map is a plain HashMap, so never register from the
     * constructor (mods construct in parallel); RegisterEvent is dispatched sequentially.
     */
    public static void onRegister(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.RECIPE_SERIALIZERS, helper -> CraftingHelper.register(SERIALIZER));
    }
}
