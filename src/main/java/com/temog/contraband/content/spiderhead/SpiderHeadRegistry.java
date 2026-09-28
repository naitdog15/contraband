// Adapted from Supplementaries 3.9.9 reg/ModRegistry.java:1244-1260, reg/ModSounds.java:85, reg/ModConstants.java:156
// (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.spiderhead;

import com.temog.contraband.Contraband;
import com.temog.contraband.registry.ContrabandRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraftforge.registries.RegistryObject;

/** E2 registry entries (CONVENTIONS s4). Registration is unconditional; the config gates the creative-tab entry only. */
public final class SpiderHeadRegistry {
    private SpiderHeadRegistry() {}

    public static final RegistryObject<SpiderSkullBlock> SPIDER_HEAD = ContrabandRegistries.BLOCKS.register("spider_head",
            () -> new SpiderSkullBlock(BlockBehaviour.Properties.copy(Blocks.CREEPER_HEAD).instrument(NoteBlockInstrument.CUSTOM_HEAD)));
    public static final RegistryObject<SpiderSkullWallBlock> SPIDER_WALL_HEAD = ContrabandRegistries.BLOCKS.register("spider_wall_head",
            () -> new SpiderSkullWallBlock(BlockBehaviour.Properties.copy(Blocks.CREEPER_HEAD).instrument(NoteBlockInstrument.CUSTOM_HEAD)));
    public static final RegistryObject<SpiderHeadItem> SPIDER_HEAD_ITEM = ContrabandRegistries.ITEMS.register("spider_head",
            () -> new SpiderHeadItem(SPIDER_HEAD.get(), SPIDER_WALL_HEAD.get(), new Item.Properties().rarity(Rarity.UNCOMMON)));
    public static final RegistryObject<BlockEntityType<SpiderSkullBlockTile>> SPIDER_HEAD_TILE =
            ContrabandRegistries.BLOCK_ENTITY_TYPES.register("spider_head",
                    () -> BlockEntityType.Builder.of(SpiderSkullBlockTile::new, SPIDER_HEAD.get(), SPIDER_WALL_HEAD.get()).build(null));
    public static final RegistryObject<SoundEvent> IMITATE_SPIDER = ContrabandRegistries.SOUND_EVENTS.register(
            "block.note_block.imitate.spider",
            () -> SoundEvent.createVariableRangeEvent(Contraband.id("block.note_block.imitate.spider")));

    /** Forces class-loading before RegisterEvent (CONVENTIONS s4 step 3). */
    static void init() {}
}
