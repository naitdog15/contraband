// Ported from Supplementaries 3.9.9 client/renderers/entities/CannonBoatRenderer.java and 3.1.43
// client/renderers/tiles/CannonBlockTileRenderer.java:44-140 (Supplementaries Team License 1.5; redistribution
// permitted by the owner, see README credits). Reuses CannonBlockTileRenderer.createMesh()/triangle() (public
// static) rather than reimplementing the cannon mesh/squish maths, but bakes its own ModelLayerLocation copy
// (never Supplementaries' ClientRegistry.CANNON_MODEL directly): a shared baked ModelPart would have its fields
// (yRot/xRot/scale) mutated by both mods' renderers in the same frame. B1 translation spec s3.9, s2.1.
package com.temog.contraband.client.cannonboat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.temog.contraband.Contraband;
import com.temog.contraband.content.cannonboat.CannonBoatAim;
import com.temog.contraband.content.cannonboat.CannonBoatEntity;
import net.mehvahdjukaar.supplementaries.client.ModMaterials;
import net.mehvahdjukaar.supplementaries.client.renderers.tiles.CannonBlockTileRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.math.Axis;

public class CannonBoatRenderer extends BoatRenderer {
    /** Own copy: registered by CannonBoatClient.init via RegisterLayerDefinitions -> CannonBoatRenderer::createMesh. */
    public static final ModelLayerLocation CANNON_MODEL = new ModelLayerLocation(Contraband.id("cannon_boat"), "cannon");

    private final ModelPart model, legs, pivot, head;

    public CannonBoatRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, false);
        this.model = ctx.bakeLayer(CANNON_MODEL);
        this.legs = model.getChild("legs");
        this.pivot = legs.getChild("head_pivot");
        this.head = pivot.getChild("head");
    }

    public static LayerDefinition createMesh() {
        return CannonBlockTileRenderer.createMesh();
    }

    @Override
    public void render(Boat entity, float entityYaw, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        super.render(entity, entityYaw, pt, pose, buffers, light);
        CannonBoatEntity boat = (CannonBoatEntity) entity;

        pose.pushPose();
        pose.translate(0.0F, 0.375F, 0.0F);                                 // same pose as BoatRenderer.java:58-74
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - entityYaw));
        float hurt = entity.getHurtTime() - pt;
        float dmg = Math.max(0f, entity.getDamage() - pt);
        if (hurt > 0) pose.mulPose(Axis.XP.rotationDegrees(Mth.sin(hurt) * hurt * dmg / 10.0F * entity.getHurtDir()));
        float bubble = entity.getBubbleAngle(pt);                          // upstream omits this; keeps cannon on the tilted hull
        if (!Mth.equal(bubble, 0f)) pose.mulPose(new Quaternionf().setAngleAxis(bubble * Mth.DEG_TO_RAD, 1, 0, 1));
        pose.translate(0.0F, -0.375F, 0.0F);

        if (!boat.getBannerItem().isEmpty()) {                             // Phase 2, H CannonBoatRenderer.java:79-90
            pose.pushPose();
            pose.translate(0, 10 / 16f, 0);
            pose.scale(4, 4, 4);
            pose.mulPose(Axis.YP.rotationDegrees(180));
            Minecraft.getInstance().getItemRenderer().renderStatic(boat.getBannerItem(), ItemDisplayContext.GROUND, light,
                    OverlayTexture.NO_OVERLAY, pose, buffers, boat.level(), 0);
            pose.popPose();
        }

        Vec3 off = boat.getCannonOffset();
        pose.translate(off.x, off.y, off.z);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        renderCannon(boat, pt, pose, buffers, light);
        pose.popPose();

        if (this.entityRenderDispatcher.shouldRenderHitBoxes()) renderAimDebug(boat, pt, pose, buffers);
    }

    /** A/client/renderers/tiles/CannonBlockTileRenderer.java:49-93, FACING = UP (opposite = DOWN), this render frame. */
    private void renderCannon(CannonBoatEntity boat, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        Quaternionf base = Direction.DOWN.getRotation();
        pose.pushPose();
        pose.mulPose(base);

        float pitchRad = CannonBoatAim.tilePitch(boat.getAimPitch(pt)) * Mth.DEG_TO_RAD;
        float yawRad = CannonBoatAim.tileYaw(boat.getAimYawLocal(pt)) * Mth.DEG_TO_RAD;

        Vector3f fwd = new Vector3f(0f, 0f, 1f);
        fwd.rotateX(Mth.PI - pitchRad);
        fwd.rotateY(Mth.PI - yawRad);
        fwd.rotate(new Quaternionf(base).invert());

        legs.yRot = (float) Mth.atan2(fwd.x, fwd.z);
        pivot.xRot = (float) Mth.atan2(-fwd.y, Mth.sqrt(fwd.x * fwd.x + fwd.z * fwd.z));
        pivot.zRot = 0;

        float squish = CannonBlockTileRenderer.triangle(1 - boat.getCooldownAnimation(pt), 0.01f, 0.15f) * 0.2f;
        float wobble = Mth.sin(boat.getFiringAnimation(pt) * 20f * Mth.PI) * 0.005f;
        float scale = wobble + 1f + squish * 0.7f;
        head.xScale = scale;
        head.yScale = scale;
        head.zScale = 1 - squish;
        head.z = squish * 5.675f;

        model.render(pose, ModMaterials.CANNON_MATERIAL.buffer(buffers, RenderType::entityCutout), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    /** T6: F3+B debug line from the cannon centre along the aim, confirming barrel = shot. */
    private static void renderAimDebug(CannonBoatEntity boat, float pt, PoseStack pose, MultiBufferSource buffers) {
        VertexConsumer vc = buffers.getBuffer(RenderType.lines());
        Vec3 origin = boat.getPosition(pt);
        Vec3 start = boat.cannonPosition(pt).subtract(origin);
        Vec3 end = start.add(boat.facing(pt).scale(2.0));
        var mat = pose.last().pose();
        var nrm = pose.last().normal();
        vc.vertex(mat, (float) start.x, (float) start.y, (float) start.z).color(255, 0, 0, 255).normal(nrm, 0, 1, 0).endVertex();
        vc.vertex(mat, (float) end.x, (float) end.y, (float) end.z).color(255, 0, 0, 255).normal(nrm, 0, 1, 0).endVertex();
    }
}
