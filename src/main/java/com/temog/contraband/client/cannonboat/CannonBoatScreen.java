// Ported from Supplementaries 3.1.43 client/screens/CannonScreen.java (Supplementaries Team License 1.5;
// redistribution permitted by the owner, see README credits): PowerSelectorWidget copied verbatim (:187-238); no
// maneuver button, no editable angle boxes -- pitch/yaw are drawn read-only as integers where the upstream edit
// boxes sit (pitch at (144,35), yaw at (144,55), relative to the GUI; elevation is -pitch, entity convention).
// B1 translation spec s3.9.
package com.temog.contraband.client.cannonboat;

import com.temog.contraband.content.cannonboat.CannonBoatEntity;
import com.temog.contraband.content.cannonboat.CannonBoatMenu;
import net.mehvahdjukaar.supplementaries.reg.ModTextures;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class CannonBoatScreen extends AbstractContainerScreen<CannonBoatMenu> {
    private PowerSelectorWidget powerSelector;

    public CannonBoatScreen(CannonBoatMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = 8;
        int i = (this.width - this.imageWidth) / 2;
        int j = (this.height - this.imageHeight) / 2;
        this.powerSelector = this.addRenderableWidget(new PowerSelectorWidget(i + 18, j + 24, 4));
        CannonBoatEntity boat = this.menu.getBoat();
        this.powerSelector.power = boat != null ? boat.getPowerLevel() : 1;
    }

    /** Closes itself if the boat disappeared (removed, chunk unloaded) while the GUI was open. */
    @Override
    public void containerTick() {
        super.containerTick();
        if (this.menu.getBoat() == null) this.onClose();
    }

    @Override
    public void onClose() {
        CannonBoatEntity boat = this.menu.getBoat();
        if (boat != null && this.powerSelector != null && this.powerSelector.getPower() != boat.getPowerLevel()) {
            CannonBoatClientControl.sendPower(boat, this.powerSelector.getPower());
        }
        super.onClose();
    }

    /** CannonScreen.java:101-104: AbstractContainerScreen.render does not call renderTooltip on its own. */
    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        super.render(graphics, mouseX, mouseY, partialTicks);
        this.renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTicks, int mouseX, int mouseY) {
        this.renderBackground(graphics);
        int k = (this.width - this.imageWidth) / 2;
        int l = (this.height - this.imageHeight) / 2;
        graphics.blit(ModTextures.CANNON_GUI_TEXTURE, k, l, 0, 0, this.imageWidth, this.imageHeight);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int x, int y) {
        super.renderLabels(graphics, x, y);
        CannonBoatEntity boat = this.menu.getBoat();
        if (boat == null) return;

        int wantedPower = this.powerSelector.getPower();
        int actualPower = getActualPower(boat);
        int color = wantedPower > actualPower ? ChatFormatting.GRAY.getColor() : 4210752;
        graphics.drawString(this.font, wantedPower + "x", 37, 25, color, false);

        int pitch = Math.round(-boat.getAimPitch(1f));   // elevation: upstream sign convention (positive = up)
        int yaw = Math.round(boat.getAimYawLocal(1f));
        graphics.drawString(this.font, String.valueOf(pitch), 144, 35, 4210752, false);
        graphics.drawString(this.font, String.valueOf(yaw), 144, 55, 4210752, false);
    }

    private int getActualPower(CannonBoatEntity boat) {
        return Math.min(this.powerSelector.getPower(), boat.getSyncedFuel().getCount());
    }

    /** CannonScreen.java:187-238, verbatim aside from reading the boat instead of the tile. */
    private class PowerSelectorWidget extends AbstractWidget {
        private final byte levels;
        private byte power = 1;

        PowerSelectorWidget(int x, int y, int levels) {
            super(x, y, 12, 36, Component.empty());
            this.levels = (byte) levels;
        }

        @Override
        protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float f) {
            int hoveredLevel = 0;
            int levelH = this.height / levels;
            if (this.isHovered) {
                hoveredLevel = getSelectedHoveredLevel(mouseY);
            }
            CannonBoatEntity boat = CannonBoatScreen.this.menu.getBoat();
            int actualPower = boat != null ? CannonBoatScreen.this.getActualPower(boat) : 0;
            for (int p = 1; p <= levels; p++) {
                int selectedH = levelH * p;
                int y = this.height - selectedH;
                int x = 176 + (p == hoveredLevel ? this.width : 0);
                if (p > power) {
                    x += this.width * 2;
                } else if (p > actualPower) {
                    x += this.width * 4;
                }
                guiGraphics.blit(ModTextures.CANNON_GUI_TEXTURE, this.getX(), this.getY() + y, x, y, this.width, levelH);
            }
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            this.power = getSelectedHoveredLevel(mouseY);
        }

        private byte getSelectedHoveredLevel(double mouseY) {
            float levelH = (float) this.height / levels;
            return (byte) (levels - Math.floor((mouseY - this.getY()) / levelH));
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
        }

        public byte getPower() {
            return this.power;
        }
    }
}
