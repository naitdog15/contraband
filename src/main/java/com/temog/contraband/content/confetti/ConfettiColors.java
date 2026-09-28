// Ported from Supplementaries 3.9.9 common/items/components/ConfettiColors.java (Supplementaries Team License 1.5;
// redistribution permitted by the owner, see README credits). prettyfyColor/normalizeHSLSaturation copied from
// Supplementaries 3.1.43 client/renderers/color/ColorHelper.java:20-24,63-88 (identical in 3.9.9). Component ->
// stack NBT translation is CONVENTIONS s5/TRANSLATION-GUIDE s3c (no data component registry on 1.20.1).
package com.temog.contraband.content.confetti;

import net.mehvahdjukaar.moonlight.api.platform.ForgeHelper;
import net.mehvahdjukaar.moonlight.api.util.math.colors.HSLColor;
import net.mehvahdjukaar.moonlight.api.util.math.colors.RGBColor;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** HEAD-created shared type (both lanes read it). */
public final class ConfettiColors {
    private ConfettiColors() {}

    public static final String NBT_KEY = "ContrabandConfettiColors";   // CONVENTIONS s5

    // R3 (unverified NBT shape: no Amendments source in the workspace).
    private static final ResourceLocation DYE_BOTTLE = new ResourceLocation("amendments", "dye_bottle");

    private static final Map<DyeColor, Integer> COLOR_TO_DIFFUSE = new EnumMap<>(DyeColor.class);
    private static final Map<Integer, DyeColor> DIFFUSE_TO_COLOR = new HashMap<>();
    static {
        for (DyeColor dye : DyeColor.values()) {
            int rgb = dyeToRGB(dye);
            COLOR_TO_DIFFUSE.put(dye, rgb);
            DIFFUSE_TO_COLOR.putIfAbsent(rgb, dye);   // first dye wins on a collision (none occur: all 16 distinct)
        }
    }

    /** Stored colours (24-bit RGB); empty array when none. Never null. */
    public static int[] get(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(NBT_KEY, Tag.TAG_INT_ARRAY) ? tag.getIntArray(NBT_KEY) : new int[0];
    }

    /** Appends one colour. Mutates the given (result) stack. */
    public static void addColor(ItemStack stack, int rgb) {
        int[] old = get(stack);
        int[] next = Arrays.copyOf(old, old.length + 1);
        next[old.length] = rgb & 0xFFFFFF;
        stack.getOrCreateTag().putIntArray(NBT_KEY, next);
    }

    /** Null = not a dye source. */
    @Nullable
    public static Integer getRgbColor(ItemStack stack) {
        if (DYE_BOTTLE.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) {
            CompoundTag display = stack.getTagElement("display");
            if (display != null && display.contains("color", Tag.TAG_ANY_NUMERIC)) {
                return display.getInt("color") & 0xFFFFFF;
            }
        }
        DyeColor dye = ForgeHelper.getColor(stack);   // Moonlight 1.20 -> DyeColor.getColor(stack) (dye items + forge:dyes/<c>)
        return dye == null ? null : COLOR_TO_DIFFUSE.get(dye);
    }

    /** T3: upstream expression verbatim on Moonlight 1.20 colour classes. */
    static int dyeToRGB(DyeColor dye) {
        return prettyfyColor(new RGBColor(dye.getTextColor()).asHSL()).asRGB().toInt() & 0xFFFFFF;
    }

    // Verbatim body (Supplementaries ColorHelper.prettyfyColor).
    static HSLColor prettyfyColor(HSLColor hsl) {
        float h = hsl.hue();
        float s = hsl.saturation();
        float l = hsl.lightness();
        s = normalizeHSLSaturation(s, l);

        // remove darker colors
        float minLightness = 0.47f;
        l = Math.max(l, minLightness);

        // saturate dark colors
        float j = (1 - l);
        float ratio = 0.35f;
        if (s < j) s = (ratio * j + (1 - ratio) * s);

        // desaturate blue
        float scaling = 0.15f;
        float angle = 90;
        float n = (float) (scaling * Math.exp(-angle * Math.pow((h - 0.6666f), 2)));
        s -= n;

        return new HSLColor(h, s, l, 1);
    }

    // caps saturation when it's outside the colorspace that has a shape of 2 cones
    private static float normalizeHSLSaturation(float saturation, float lightness) {
        float c = 1 - Math.abs((2 * lightness) - 1);
        return Math.min(saturation, c);
    }

    /** T10: hex masks alpha (upstream leaks the alpha byte through %08X). */
    public static void appendTooltip(int[] colors, List<Component> out, TooltipFlag flag) {
        for (int c : colors) {
            DyeColor dye = DIFFUSE_TO_COLOR.get(c);
            if (dye != null) {
                out.add(Component.translatable("color.minecraft." + dye.getName()).withStyle(ChatFormatting.GRAY));
            } else if (flag.isAdvanced()) {
                out.add(Component.translatable("item.color", String.format(Locale.ROOT, "#%06X", c & 0xFFFFFF)).withStyle(ChatFormatting.GRAY));
            } else {
                out.add(Component.translatable("item.dyed").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            }
        }
    }
}
