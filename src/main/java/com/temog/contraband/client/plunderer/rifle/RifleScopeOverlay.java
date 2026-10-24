package com.temog.contraband.client.plunderer.rifle;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.temog.contraband.Contraband;
import com.temog.contraband.content.cannonboat.CannonBoatEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.gui.overlay.ForgeGui;

/**
 * The scoped-rifle screen treatment: a frosted veil outside a centred 64x64 lens ring (outline, tube, brass
 * bezel, dark lip). The ring is drawn in framebuffer pixels with a whole number of screen pixels per texel, so
 * the border stays even all the way round at any GUI scale. 2D overlay only; it frosts and dims the outside
 * but does not truly blur it. The vanilla crosshair stays visible; a 3 px arm extension is added around it
 * with the crosshair's own inverting blend (emphasises the zoom). Untested in-game.
 * Draw order: world, outside rectangles, ring sprite, arm extension, then the vanilla crosshair (this overlay
 * is registered above SPYGLASS). Plunderer v3 rifle-art PLAN.md sections 3-5.
 */
public final class RifleScopeOverlay {

    private static final ResourceLocation TEXTURE = Contraband.id("textures/misc/rifle_scope.png");
    /** Crosshair arm extension, laid out in the vanilla 15x15 crosshair cell (icons.png 0,0). */
    private static final ResourceLocation RETICLE = Contraband.id("textures/misc/rifle_scope_reticle.png");
    /** Ring texture size in texels. */
    private static final int TEX = 64;
    /** Vanilla crosshair cell size (Gui.renderCrosshair). */
    private static final int RETICLE_SIZE = 15;
    /** Ring texture square as a fraction of the smaller screen dimension (clear opening = 26/32 of it). */
    private static final float SQUARE_FRACTION = 0.64F;
    /** Matches the sprite's outside-frost pixels exactly: RGB 38,50,56 at alpha 72. */
    private static final int FROST_RGB = 0x263238;
    private static final int FROST_ALPHA = 0x48;
    /** Entry fade length in ticks (time-based, so it does not depend on frame rate). */
    private static final float ENTRY_TICKS = 2.0F;

    /** Entry progress 0..1; reset the moment the player stops being scoped. */
    private static float entry;

    private RifleScopeOverlay() {
    }

    public static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (!RifleScope.isScoped(mc.player)) {
            entry = 0F;
            return;
        }
        entry = Math.min(1F, entry + mc.getDeltaFrameTime() / ENTRY_TICKS);
        float t = entry;
        float op = t * t * (3F - 2F * t);

        // Framebuffer pixels: the GUI ortho is window size / gui scale, so a 1/guiScale pose maps 1 unit to 1 px.
        Window win = mc.getWindow();
        float gs = (float) win.getGuiScale();
        int sw = win.getWidth();
        int sh = win.getHeight();
        int texel = Math.max(1, Math.round(Math.min(sw, sh) * SQUARE_FRACTION / TEX));
        int d = texel * TEX;
        int x = (sw - d) / 2;
        int y = (sh - d) / 2;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        g.pose().pushPose();
        g.pose().scale(1F / gs, 1F / gs, 1F);
        // Four non-overlapping rectangles around the sprite square (as Gui.renderSpyglassOverlay does);
        // the frost must not sit under the sprite or it would tint the clear opening.
        int argb = (Math.round(FROST_ALPHA * op) << 24) | FROST_RGB;
        g.fill(0, 0, sw, y, argb);
        g.fill(0, y + d, sw, sh, argb);
        g.fill(0, y, x, y + d, argb);
        g.fill(x + d, y, sw, y + d, argb);

        // g.fill flushes RenderType.gui(), whose clear state disables blending; the ring's alpha needs it back.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1F, 1F, 1F, op);
        g.blit(TEXTURE, x, y, d, d, 0F, 0F, TEX, TEX, TEX, TEX);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        g.pose().popPose();

        // Arm extension in GUI space, same cell position and inverting blend as the vanilla crosshair
        // (Gui.java:365-367). blit, not fill: RenderType.gui() would reset the blend func.
        if (showsVanillaCrosshair(mc)) {
            RenderSystem.enableBlend();   // as Gui.setupOverlayRenderState(true, false) does for CROSSHAIR
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            RenderSystem.setShaderColor(op, op, op, 1F);   // the invert fades in with the scope
            g.blit(RETICLE, (width - RETICLE_SIZE) / 2, (height - RETICLE_SIZE) / 2, 0F, 0F,
                    RETICLE_SIZE, RETICLE_SIZE, RETICLE_SIZE, RETICLE_SIZE);
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            RenderSystem.defaultBlendFunc();
        }
        RenderSystem.disableBlend();
    }

    /**
     * Mirrors when the vanilla 2D crosshair is drawn, so the extension never shows without it: not with F1,
     * not in the F3 axes view (Gui.renderCrosshair), not while CannonBoatHud cancels CROSSHAIR. First person
     * and non-spectator are already implied by RifleScope.isScoped.
     */
    private static boolean showsVanillaCrosshair(Minecraft mc) {
        if (mc.options.hideGui || mc.player == null) return false;
        if (mc.options.renderDebug && !mc.player.isReducedDebugInfo() && !mc.options.reducedDebugInfo().get()) {
            return false;
        }
        return !(mc.player.getVehicle() instanceof CannonBoatEntity b && b.getControllingPassenger() == mc.player);
    }
}
