// E9: 16 wall + 16 ceiling bunting blocks (mirrors H/reg/RegUtils.java:157-181; no items: 1.20.1 keeps supplementaries:bunting + NBT)
package com.temog.contraband.content.bunting;

import com.temog.contraband.registry.ContrabandRegistries;
import net.mehvahdjukaar.moonlight.api.set.BlocksColorAPI;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.registries.RegistryObject;

import java.util.EnumMap;
import java.util.Map;

/**
 * Shared registration surface for E9 (wall + ceiling Bunting). {@link BuntingWallBlock} and
 * {@link BuntingCeilingBlock} are ported classes with a {@code (DyeColor, Properties)} constructor and a
 * {@code getColor()} accessor; {@link #descriptionId} and the two maps below are what {@code BuntingPlacement} and
 * {@code BuntingFeature} depend on.
 */
public final class BuntingRegistry {
    private BuntingRegistry() {}

    public static final Map<DyeColor, RegistryObject<BuntingCeilingBlock>> CEILING = new EnumMap<>(DyeColor.class);
    public static final Map<DyeColor, RegistryObject<BuntingWallBlock>> WALL = new EnumMap<>(DyeColor.class);

    static {
        for (DyeColor color : BlocksColorAPI.SORTED_COLORS) {                 // the 16 vanilla colours
            WALL.put(color, ContrabandRegistries.BLOCKS.register("bunting_wall_" + color.getName(),
                    () -> new BuntingWallBlock(color, props(color))));
            CEILING.put(color, ContrabandRegistries.BLOCKS.register("bunting_" + color.getName(),
                    () -> new BuntingCeilingBlock(color, props(color))));
        }
    }

    /** Fresh Properties per block (upstream shares one object between wall and ceiling; not safe to copy). */
    private static BlockBehaviour.Properties props(DyeColor color) {
        return BlockBehaviour.Properties.of()
                .ignitedByLava()
                .mapColor(color.getMapColor())
                .instabreak()
                .noOcclusion()
                .sound(SoundType.WOOL);
    }

    /** Supplementaries 1.20.1 key, present in en_us and 15 other locales (RA/.../lang/en_us.json:391-406). */
    public static String descriptionId(DyeColor color) {
        return "item.supplementaries.bunting_" + color.getName();
    }

    /** Forces class-loading (creates the RegistryObjects before RegisterEvent), same pattern as other Registry classes. */
    static void load() {}
}
