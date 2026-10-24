package com.temog.contraband.client.plunderer.rifle;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.temog.contraband.content.plunderer.weapon.FlintlockRifleItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/**
 * Rifle hand poses and first-person motion. The vanilla crossbow motion is gated on {@code instanceof CrossbowItem}
 * (ItemInHandRenderer.java:374), which is why it is ported here: loading ports the crossbow charge
 * (ItemInHandRenderer.java:374-397) with LOAD_TICKS as the charge length; loaded idle ports :400-410, and the aim pose
 * borrows the spyglass arm (HumanoidModel.java:266-268, :312-314) plus the crossbow support arm
 * (AnimationUtils.java:14-21).
 */
public class RifleClientExtensions implements IClientItemExtensions {
    public static final RifleClientExtensions INSTANCE = new RifleClientExtensions();

    public static final HumanoidModel.ArmPose RIFLE_AIM =
            HumanoidModel.ArmPose.create("CONTRABAND_RIFLE_AIM", true, RifleClientExtensions::poseAim);

    // Only the used arm is posed while using (HumanoidModel.java:141-147), so setting both arms is safe.
    private static void poseAim(HumanoidModel<?> model, LivingEntity entity, HumanoidArm arm) {
        ModelPart main = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        ModelPart off = arm == HumanoidArm.RIGHT ? model.leftArm : model.rightArm;
        float s = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        main.xRot = Mth.clamp(model.head.xRot - 1.9198622F - (entity.isCrouching() ? 0.2617994F : 0.0F), -2.4F, 3.3F);
        main.yRot = model.head.yRot - s * 0.2617994F;
        off.xRot = -1.5F + model.head.xRot;
        off.yRot = s * 0.6F + model.head.yRot;
    }

    @Override
    public HumanoidModel.ArmPose getArmPose(LivingEntity e, InteractionHand hand, ItemStack stack) {
        boolean loaded = FlintlockRifleItem.isLoaded(stack);
        // CUSTOM anim reaches here; CROSSBOW anim never does (PlayerRenderer.java:108-141)
        if (e.getUsedItemHand() == hand && e.getUseItemRemainingTicks() > 0) return loaded ? RIFLE_AIM : null;
        if (!e.swinging && loaded) return HumanoidModel.ArmPose.CROSSBOW_HOLD;
        return null;
    }

    @Override
    public boolean applyForgeHandTransform(PoseStack ps, LocalPlayer player, HumanoidArm arm, ItemStack stack,
            float partialTick, float equip, float swing) {
        int i = arm == HumanoidArm.RIGHT ? 1 : -1;
        InteractionHand hand = arm == player.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        boolean using = player.isUsingItem() && player.getUseItemRemainingTicks() > 0 && player.getUsedItemHand() == hand;
        boolean loaded = FlintlockRifleItem.isLoaded(stack);

        if (using && loaded) {   // aiming: the hand is normally hidden by RifleScope
            armTransform(ps, i, equip);
            return true;
        }
        if (using) {   // loading: crossbow charge, ItemInHandRenderer.java:378-396, charge length LOAD_TICKS
            armTransform(ps, i, equip);
            ps.translate(i * -0.4785682F, -0.094387F, 0.05731531F);
            ps.mulPose(Axis.XP.rotationDegrees(-11.935F));
            ps.mulPose(Axis.YP.rotationDegrees(i * 65.3F));
            ps.mulPose(Axis.ZP.rotationDegrees(i * -9.785F));
            float f9 = stack.getUseDuration() - (player.getUseItemRemainingTicks() - partialTick + 1.0F);
            float f13 = Math.min(f9 / FlintlockRifleItem.LOAD_TICKS, 1.0F);
            if (f13 > 0.1F) {
                float f16 = Mth.sin((f9 - 0.1F) * 1.3F);
                float f4 = f16 * (f13 - 0.1F);
                ps.translate(0.0F, f4 * 0.004F, 0.0F);
            }
            ps.translate(0.0F, 0.0F, f13 * 0.04F);
            ps.scale(1.0F, 1.0F, 1.0F + f13 * 0.2F);
            ps.mulPose(Axis.YN.rotationDegrees(i * 45.0F));
            return true;
        }
        if (loaded) {   // loaded idle: ItemInHandRenderer.java:400-410
            float f = -0.4F * Mth.sin(Mth.sqrt(swing) * (float) Math.PI);
            float f1 = 0.2F * Mth.sin(Mth.sqrt(swing) * ((float) Math.PI * 2F));
            float f2 = -0.2F * Mth.sin(swing * (float) Math.PI);
            ps.translate(i * f, f1, f2);
            armTransform(ps, i, equip);
            attackTransform(ps, i, swing);
            if (swing < 0.001F && hand == InteractionHand.MAIN_HAND) {
                ps.translate(i * -0.641864F, 0.0F, 0.0F);
                ps.mulPose(Axis.YP.rotationDegrees(i * 10.0F));
            }
            return true;
        }
        return false;   // vanilla generic path
    }

    private static void armTransform(PoseStack ps, int i, float equip) {   // ItemInHandRenderer.java:299-302
        ps.translate(i * 0.56F, -0.52F + equip * -0.6F, -0.72F);
    }

    private static void attackTransform(PoseStack ps, int i, float swing) {   // ItemInHandRenderer.java:288-296
        float f = Mth.sin(swing * swing * (float) Math.PI);
        ps.mulPose(Axis.YP.rotationDegrees(i * (45.0F + f * -20.0F)));
        float f1 = Mth.sin(Mth.sqrt(swing) * (float) Math.PI);
        ps.mulPose(Axis.ZP.rotationDegrees(i * f1 * -20.0F));
        ps.mulPose(Axis.XP.rotationDegrees(f1 * -80.0F));
        ps.mulPose(Axis.YP.rotationDegrees(i * -45.0F));
    }
}
