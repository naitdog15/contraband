// Ported from Supplementaries 3.1.43 client/cannon/CannonChargeHud.java (renderBar :69-115, renderCrossHair
// :117-136, slot render :146-151) (Supplementaries Team License 1.5; redistribution permitted by the owner, see
// README credits), reading CannonBoatEntity getters instead of CannonController.cannon. Mode is fixed to the low
// arc (ShootingMod.DOWN, CannonBoatClientControl), so upstream's ShootingMode.STRAIGHT crosshair branch (hitType
// 6) is dropped as dead code. Restores RenderSystem.enableDepthTest()/defaultBlendFunc()/setShaderColor(1,1,1,1)
// at the end (B2s finding: upstream's CannonChargeHud.java:141 disables depth test and never restores it).
// B1 translation spec s3.9 (Phase 2).
package com.temog.contraband.client.cannonboat;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.temog.contraband.content.cannonboat.CannonBoatEntity;
import net.mehvahdjukaar.supplementaries.reg.ModTextures;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import org.jetbrains.annotations.Nullable;

public final class CannonBoatHud {
    private CannonBoatHud() {}

    @Nullable
    static CannonBoatEntity drivenBoat(Minecraft mc) {
        return mc.player != null && mc.player.getVehicle() instanceof CannonBoatEntity b
                && b.getControllingPassenger() == mc.player ? b : null;
    }

    public static void onRenderOverlayPre(RenderGuiOverlayEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (drivenBoat(mc) == null) return;
        ResourceLocation id = e.getOverlay().id();
        if (id.equals(VanillaGuiOverlay.EXPERIENCE_BAR.id()) || id.equals(VanillaGuiOverlay.CROSSHAIR.id())) {
            e.setCanceled(true);
        }
    }

    public static void render(ForgeGui gui, GuiGraphics g, float pt, int w, int h) {
        Minecraft mc = gui.getMinecraft();
        CannonBoatEntity boat = drivenBoat(mc);
        if (boat == null || mc.options.hideGui) return;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1, 1, 1, 1);

        renderBar(g, w, h, boat, pt);
        if (mc.options.getCameraType().isFirstPerson()) renderCrossHair(g, w, h);
        renderSlot(g, w / 2 - 91 - 40, h - 19, boat.getSyncedAmmo());
        renderSlot(g, w / 2 - 91 - 22, h - 19, boat.getSyncedFuel());

        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
    }

    /** CannonChargeHud.java:69-115, CannonController.cannon -> boat. */
    private static void renderBar(GuiGraphics g, int w, int h, CannonBoatEntity boat, float pt) {
        ResourceLocation texture = ModTextures.CANNON_ICONS_TEXTURE;
        int xpBarLeft = w / 2 - 91;
        int xpBarTop = h - 32 + 3;

        float c = 1 - boat.getCooldownAnimation(pt);
        int k = (int) (c * 183.0F);
        g.blit(texture, xpBarLeft, xpBarTop, 0, 0, 182, 5);

        float f = boat.getFiringAnimation(pt);
        float min = 0.7F;
        if (f > 0) {
            f = 1 - f;
            float red = f * 0.4F + min;
            float green = min - f * 0.4f * min;
            float blue = min;
            RenderSystem.setShaderColor(red, green, min - f * blue, 1.0F);
        } else {
            RenderSystem.setShaderColor(min, min, min, 1.0F);
        }
        g.blit(texture, xpBarLeft, xpBarTop, 0, 5, k, 5);

        byte power = boat.getPowerLevel();
        int color = switch (power) {
            case 2 -> 0xffaa00;
            case 3 -> 0xff8800;
            case 4 -> 0xff6600;
            default -> 0xffcc00;
        };
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        Minecraft mc = Minecraft.getInstance();
        String s = String.valueOf(power);
        int i1 = (w - mc.font.width(s)) / 2;
        int j1 = h - 31 - 4;
        g.drawString(mc.font, s, i1 + 1, j1, 0, false);
        g.drawString(mc.font, s, i1 - 1, j1, 0, false);
        g.drawString(mc.font, s, i1, j1 + 1, 0, false);
        g.drawString(mc.font, s, i1, j1 - 1, 0, false);
        g.drawString(mc.font, s, i1, j1, color, false);
    }

    /** CannonChargeHud.java:117-136; hit/miss via CannonBoatClientControl.lastSolution (mode fixed to DOWN). */
    private static void renderCrossHair(GuiGraphics g, int w, int h) {
        ResourceLocation texture = ModTextures.CANNON_ICONS_TEXTURE;
        g.pose().pushPose();
        g.pose().translate(0, 0, -90);

        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR,
                GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);

        int wpx = 9;
        var solution = CannonBoatClientControl.lastSolution;
        int hitType = (solution == null || solution.trajectory().miss()) ? 2 : 0;
        g.blit(texture, (w - wpx) / 2, (h - wpx) / 2, hitType * wpx, 10, wpx, wpx);

        RenderSystem.defaultBlendFunc();
        g.pose().popPose();
    }

    /** CannonChargeHud.java:146-151. */
    private static void renderSlot(GuiGraphics g, int x, int y, ItemStack stack) {
        if (stack.isEmpty()) return;
        Player player = Minecraft.getInstance().player;
        g.renderItem(player, stack, x, y, 1);
        g.renderItemDecorations(Minecraft.getInstance().font, stack, x, y);
    }
}
