// Ported from Supplementaries 3.9.9 reg/ModRegistry.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.pulley;

import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.registries.RegistryObject;

/** Holder of D5's registry objects; D2 adds its own entries here later. */
public final class PulleyRegistry {
    private PulleyRegistry() {}

    public static final RegistryObject<MovingPulleyBlock> MOVING_PULLEY_BLOCK =
            ContrabandRegistries.BLOCKS.register("moving_pulley_block",
                    () -> new MovingPulleyBlock(BlockBehaviour.Properties.copy(Blocks.MOVING_PISTON)));

    public static final RegistryObject<BlockEntityType<MovingPulleyBlockEntity>> MOVING_PULLEY_BLOCK_ENTITY =
            ContrabandRegistries.BLOCK_ENTITY_TYPES.register("moving_pulley_block",
                    () -> BlockEntityType.Builder.of(MovingPulleyBlockEntity::new, MOVING_PULLEY_BLOCK.get()).build(null));

    /** Touch to class-load the fields before RegisterEvent (CONVENTIONS s4 item 3). */
    static void init() {}
}
