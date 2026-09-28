package com.temog.contraband.core.worldgen;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** single_pool_element that never waterlogs placed blocks from existing water (1.21 liquid_settings ignore_waterlogging). */
public class DrySinglePoolElement extends SinglePoolElement {

    public static final Codec<DrySinglePoolElement> CODEC = RecordCodecBuilder.create(i -> i.group(
            SinglePoolElement.<DrySinglePoolElement>templateCodec(), processorsCodec(), projectionCodec()
    ).apply(i, DrySinglePoolElement::new));

    protected DrySinglePoolElement(Either<ResourceLocation, StructureTemplate> template,
                                   Holder<StructureProcessorList> processors, StructureTemplatePool.Projection projection) {
        super(template, processors, projection);
    }

    @Override
    protected StructurePlaceSettings getSettings(Rotation rotation, BoundingBox box, boolean keepJigsaws) {
        return super.getSettings(rotation, box, keepJigsaws).setKeepLiquids(false);
    }

    @Override
    public StructurePoolElementType<?> getType() { return CoreWorldgenRegistry.DRY_SINGLE_POOL_ELEMENT.get(); }

    @Override
    public String toString() { return "DrySingle[" + this.template + "]"; }
}
