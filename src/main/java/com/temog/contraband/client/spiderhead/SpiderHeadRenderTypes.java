package com.temog.contraband.client.spiderhead;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.Util;

import java.util.function.Function;

/**
 * Correction 6 — the worn-eyes depth fix. Vanilla renders every non-player worn skull with
 * entityCutoutNoCullZOffset (VIEW_OFFSET_Z_LAYERING, model-view scaled 0.99975586). Vanilla RenderType.eyes has
 * no layering + default LEQUAL depth test, so an eyes pass drawn over that z-offset base fails the depth test
 * and disappears. Fix: our own eyes render type = vanilla RenderType.eyes + VIEW_OFFSET_Z_LAYERING, used only by
 * the worn-head layer (the placed-block/item renderers use plain RenderType.eyes, which is correct there since
 * their base pass is plain entityCutoutNoCull, not z-offset).
 */
public abstract class SpiderHeadRenderTypes extends RenderType {
    private SpiderHeadRenderTypes(String n, VertexFormat f, VertexFormat.Mode m, int size, boolean crumbling, boolean sort,
                                  Runnable setup, Runnable clear) { super(n, f, m, size, crumbling, sort, setup, clear); }

    private static final Function<ResourceLocation, RenderType> EYES_Z_OFFSET = Util.memoize(tex ->
            create("contraband_spider_head_eyes", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true,
                    RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_EYES_SHADER)
                            .setTextureState(new RenderStateShard.TextureStateShard(tex, false, false))
                            .setTransparencyState(ADDITIVE_TRANSPARENCY)
                            .setWriteMaskState(COLOR_WRITE)
                            .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                            .createCompositeState(false)));

    public static RenderType eyesZOffset(ResourceLocation texture) { return EYES_Z_OFFSET.apply(texture); }
}
