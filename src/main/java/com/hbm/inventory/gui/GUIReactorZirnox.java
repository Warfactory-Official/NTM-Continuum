package com.hbm.inventory.gui;

import dev.golem.core.Ids;
import dev.golem.core.gui.CompatContainerScreen;
import dev.golem.core.gui.GuiDraw;
import com.hbm.inventory.container.ContainerReactorZirnox;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.tileentity.machine.TileEntityReactorZirnox;
import dev.golem.core.gui.MouseInput;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import com.hbm.sound.ModSounds;

/**
 * ZIRNOX reactor control panel, ported from 1.7 {@code GUIReactorZirnox} (230x251): steam and water as
 * horizontal tanks, needle gauges for CO2, heat and pressure, the lit rod grid while running, and the
 * info/warning panels hanging off the left edge.
 */
public class GUIReactorZirnox extends CompatContainerScreen<ContainerReactorZirnox> {

    protected static final Identifier TEXTURE =
            Ids.of("hbm", "textures/gui/reactors/gui_zirnox.png");

    public GUIReactorZirnox(ContainerReactorZirnox menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 230, 251);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int x = this.leftPos;
        int y = this.topPos;
        GuiDraw.blit(graphics, TEXTURE, x, y, 0.0F, 0.0F, this.imageWidth, this.imageHeight, 256, 256);

        TileEntityReactorZirnox reactor = this.menu.getReactor();
        if (reactor == null) return;

        GuiUtil.drawSmoothGauge(graphics, x + 162, y + 112, fraction(reactor.carbonDioxide), 5, 2, 1, 0x7F0000);
        GuiUtil.drawSmoothGauge(graphics, x + 198, y + 14, (double) reactor.heat / 100000, 5, 2, 1, 0x7F0000);
        GuiUtil.drawSmoothGauge(graphics, x + 198, y + 34, (double) reactor.pressure / 100000, 5, 2, 1, 0x7F0000);

        if (reactor.isOn) {
            for (int column = 0; column < 4; column++) {
                for (int row = 0; row < 4; row++) {
                    blit(graphics, 9 + 36 * column, 9 + 36 * row, 230, 16, 18, 18);
                }
            }
            for (int column = 0; column < 3; column++) {
                for (int row = 0; row < 3; row++) {
                    blit(graphics, 27 + 36 * column, 27 + 36 * row, 230, 16, 18, 18);
                }
            }
            blit(graphics, 156, 6, 230, 34, 18, 18);
            blit(graphics, 157, 26, 230, 0, 16, 16);
        }

        GuiUtil.drawInfoPanel(graphics, x - 16, y + 36, 2);
        GuiUtil.drawInfoPanel(graphics, x - 16, y + 36 + 16, 3);
        if (reactor.water.getFill() <= 0) GuiUtil.drawInfoPanel(graphics, x - 16, y + 36 + 32, 6);
        // 1.7 draws this panel at <= 4000 but only shows its tooltip at < 4000; both kept.
        if (reactor.carbonDioxide.getFill() <= 4000) GuiUtil.drawInfoPanel(graphics, x - 16, y + 36 + 32 + 16, 6);

        GuiUtil.tankHorizontal(graphics, reactor.steam, x + 154, y + 72, 52, 16);
        GuiUtil.tankHorizontal(graphics, reactor.water, x + 154, y + 90, 52, 16);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        // 1.7 draws no title here, and the inventory label at ySize - 94.
        GuiDraw.text(graphics, this.font, this.playerInventoryTitle, 35, this.imageHeight - 96 + 2, 4210752, false);
    }

    @Override
    protected void extractOwnTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        TileEntityReactorZirnox reactor = this.menu.getReactor();
        if (reactor == null) return;

        if (this.isHovering(154, 56, 52, 16, mouseX, mouseY)) {
            tooltip(graphics, GuiUtil.tankTooltip(reactor.steam), mouseX, mouseY);
        } else if (this.isHovering(154, 74, 52, 16, mouseX, mouseY)) {
            tooltip(graphics, GuiUtil.tankTooltip(reactor.water), mouseX, mouseY);
        } else if (this.isHovering(153, 103, 18, 18, mouseX, mouseY)) {
            tooltip(graphics, GuiUtil.tankTooltip(reactor.carbonDioxide), mouseX, mouseY);
        } else if (this.isHovering(189, 5, 18, 18, mouseX, mouseY)) {
            tooltip(graphics, List.of(Component.literal("Temperature:"),
                    Component.literal("   " + Math.round((reactor.heat) * 0.00001 * 780 + 20) + "°C")), mouseX, mouseY);
        } else if (this.isHovering(189, 25, 18, 18, mouseX, mouseY)) {
            tooltip(graphics, List.of(Component.literal("Pressure:"),
                    Component.literal("   " + Math.round((reactor.pressure) * 0.00001 * 30) + " bar")), mouseX, mouseY);
        } else if (this.isHovering(-16, 36, 16, 16, mouseX, mouseY)) {
            tooltip(graphics, lines("desc.gui.zirnox.coolant"), mouseX, mouseY);
        } else if (this.isHovering(-16, 36 + 16, 16, 16, mouseX, mouseY)) {
            tooltip(graphics, lines("desc.gui.zirnox.pressure"), mouseX, mouseY);
        } else if (reactor.water.getFill() <= 0 && this.isHovering(-16, 36 + 32, 16, 16, mouseX, mouseY)) {
            tooltip(graphics, lines("desc.gui.zirnox.warning1"), mouseX, mouseY);
        } else if (reactor.carbonDioxide.getFill() < 4000 && this.isHovering(-16, 36 + 48, 16, 16, mouseX, mouseY)) {
            tooltip(graphics, lines("desc.gui.zirnox.warning2"), mouseX, mouseY);
        }
    }

    @Override
    protected boolean mouseClicked(MouseInput event, boolean doubleClick) {
        int x = (int) event.x() - this.leftPos;
        int y = (int) event.y() - this.topPos;
        // 1.7 hit boxes: control x in [157, 173), y in (26, 42]; vent x in [189, 225), y in (103, 139].
        int button = x >= 157 && x < 173 && y > 26 && y <= 42 ? 0
                : x >= 189 && x < 225 && y > 103 && y <= 139 ? 1 : -1;
        TileEntityReactorZirnox reactor = this.menu.getReactor();
        if (button >= 0 && Minecraft.getInstance().gameMode != null) {
            Minecraft.getInstance().gameMode.handleInventoryButtonClick(this.menu.containerId, button);
            float pitch = button == 1 ? 0.5F : reactor != null && reactor.isOn ? 0.75F : 1F;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.RBMK_AZ5_COVER.get(), pitch));
            return true;
        }
        return false;
    }

    protected void blit(GuiGraphicsExtractor graphics, int x, int y, int u, int v, int width, int height) {
        GuiDraw.blit(graphics, TEXTURE, this.leftPos + x, this.topPos + y, (float) u, (float) v, width, height, 256, 256);
    }

    protected static double fraction(FluidTankNTM tank) {
        return tank.getMaxFill() <= 0 ? 0 : (double) tank.getFill() / tank.getMaxFill();
    }

    /** 1.7 {@code I18nUtil.resolveKeyArray}: one translation split on {@code $}. */
    protected static List<Component> lines(String key) {
        List<Component> lines = new ArrayList<>();
        for (String line : I18n.get(key).split("\\$")) lines.add(Component.literal(line));
        return lines;
    }

    protected void tooltip(GuiGraphicsExtractor graphics, List<Component> text, int mouseX, int mouseY) {
        GuiDraw.tooltip(graphics, this.font, text, Optional.empty(), mouseX, mouseY);
    }
}
