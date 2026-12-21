package com.hbm.inventory.gui;

import com.hbm.inventory.container.ContainerTrackingRadar;
import com.hbm.packet.ControlEventPayload;
import com.hbm.saveddata.satellites.SatelliteType;
import com.hbm.saveddata.satellites.XSatelliteRegistry;
import com.hbm.tileentity.machine.TileEntityMachineTrackingRadar;
import dev.golem.core.Ids;
import dev.golem.core.gui.CompatContainerScreen;
import dev.golem.core.gui.GuiDraw;
import dev.golem.core.gui.MouseInput;
import dev.golem.core.net.GolemNetwork;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;

/** 1.7 {@code GUITrackingRadar}: three mode buttons, seven rows of detected satellites with a scroll bar, power. */
public class GUITrackingRadar extends CompatContainerScreen<ContainerTrackingRadar> {

    protected static final Identifier TEXTURE = Ids.of("hbm", "textures/gui/machine/gui_tracking_radar.png");

    protected int scrollIndex = 0;
    protected int scrollBounds = 1;
    protected boolean draggingScroll = false;

    public GUITrackingRadar(ContainerTrackingRadar menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 256, 240);
    }

    protected void updateScroll(TileEntityMachineTrackingRadar tracking, int mouseY) {
        this.scrollBounds = tracking.knownSats.size() - 7; // supports 7 lines
        if (this.scrollBounds < 0) this.scrollBounds = 0;
        if (this.scrollIndex < 0) this.setScroll(0);
        if (this.scrollIndex > scrollBounds) this.setScroll(scrollBounds);

        // 1.7 polled the mouse button while drawing; the drag is tracked between press and release here
        if (draggingScroll) {
            int range = 74; // 106 scroll bar size, -7 pixels on top and bottom
            int sY = Mth.clamp(mouseY - topPos - 24, 0, 92);
            double scrollFrac = (double) sY / (double) range;
            int row = (int) Math.round(scrollBounds * scrollFrac);
            this.setScroll(row);
        }
    }

    @Override
    protected boolean mouseClicked(MouseInput event, boolean doubleClick) {
        double x = event.x(), y = event.y();

        if (leftPos + 200 <= x && leftPos + 200 + 34 + 14 > x && topPos + 18 < y && topPos + 18 + 88 >= y) {
            draggingScroll = true;
        }

        for (int j = 0; j < 3; j++) {
            if (checkClick(x, y, 7, 17 + 9 * j, 18, 9)) {
                CompoundTag data = new CompoundTag();
                data.putByte("b", (byte) j);
                GuiUtil.playClickSound();
                TileEntityMachineTrackingRadar tracking = menu.getTile();
                if (tracking != null) {
                    GolemNetwork.sendToServer(ControlEventPayload.CODEC, new ControlEventPayload(tracking.getBlockPos(), data));
                }
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean mouseReleased(MouseInput event) {
        draggingScroll = false;
        return false;
    }

    @Override
    protected boolean mouseScrolledCompat(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0 && checkClick(mouseX, mouseY, 0, 0, imageWidth, imageHeight)) {
            this.setScroll(this.getScroll() - (int) Math.signum(scrollY));
            return true;
        }
        return false;
    }

    protected boolean checkClick(double x, double y, int left, int top, int sizeX, int sizeY) {
        return leftPos + left <= x && leftPos + left + sizeX > x && topPos + top < y && topPos + top + sizeY >= y;
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int x, int y) {
        GuiDraw.text(graphics, font, title, 110 - font.width(title) / 2, 6, 0xFFFFFFFF, false);
        GuiDraw.text(graphics, font, playerInventoryTitle, 48, imageHeight - 96 + 2, 0xFF404040, false);

        TileEntityMachineTrackingRadar tracking = menu.getTile();
        if (tracking == null) return;

        // no mode
        if (tracking.mode < 0) {
            GuiDraw.text(graphics, font, Component.literal("No mode selected"), 48, 22, 0xFF00FF00, false);

        // primary
        } else if (tracking.mode == 0) {

            if (tracking.knownSats.isEmpty()) {
                GuiDraw.text(graphics, font, Component.literal("No known satellites"), 48, 22, 0xFF00FF00, false);

            } else for (int k = 0; k < 7; k++) {
                int index = k + scrollIndex;
                if (index >= tracking.knownSats.size()) break;
                int[] sat = tracking.knownSats.get(index);
                String label = sat[1] + "-" + sat[2] + "-" + sat[3];
                GuiDraw.text(graphics, font, Component.literal(label), 58, 22 + k * 12, 0xFF00FF00, false);

                ItemStack icon = icon(sat[0]);
                if (!icon.isEmpty()) {
                    GuiDraw.pushMatrix(graphics);
                    GuiDraw.scale(graphics, 0.5F, 0.5F);
                    GuiDraw.item(graphics, icon, 48 * 2, (22 + k * 12) * 2);
                    GuiDraw.popMatrix(graphics);
                }
            }
        // secondary
        } else if (tracking.mode == 1) {
            GuiDraw.text(graphics, font, Component.literal("Secondary tracking radar"), 48, 22, 0xFF00FF00, false);

        // tertiary
        } else if (tracking.mode == 2) {
            GuiDraw.text(graphics, font, Component.literal("Tertiary tracking radar"), 48, 22, 0xFF00FF00, false);
        }
    }

    /** The launching item of the satellite type at {@code typeIndex}, 1.7's {@code idToIcon}. */
    protected static ItemStack icon(int typeIndex) {
        List<SatelliteType> types = SatelliteType.values();
        if (typeIndex < 0 || typeIndex >= types.size()) return ItemStack.EMPTY;
        return XSatelliteRegistry.stackFor(types.get(typeIndex));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        TileEntityMachineTrackingRadar tracking = menu.getTile();
        if (tracking != null) updateScroll(tracking, mouseY);

        GuiDraw.blit(graphics, TEXTURE, leftPos, topPos, 0, 0, imageWidth, 132, 256, 256);
        GuiDraw.blit(graphics, TEXTURE, leftPos + 40, topPos + 140, 40, 140, 176, 100, 256, 256);
        if (tracking == null) return;

        if (tracking.mode == 0) {
            GuiDraw.blit(graphics, TEXTURE, leftPos + 7, topPos + 17, 232, 155, 18, 9, 256, 256);
            GuiDraw.blit(graphics, TEXTURE, leftPos + 19, topPos + 56, 9, 140, 9, 24, 256, 256);

            if (tracking.progress > 0) {
                int p = (int) Math.ceil(tracking.progress * 168);
                GuiDraw.blit(graphics, TEXTURE, leftPos + 44, topPos + 117, 0, 240, p, 9, 256, 256);
            }
            if (tracking.lastSecondaryTimer > 0) {
                GuiDraw.blit(graphics, TEXTURE, leftPos + 10, topPos + 81, 0, 165, 14, 35, 256, 256, 0xFFFFFF00);
            }
            if (tracking.lastTertiaryTimer > 0) {
                GuiDraw.blit(graphics, TEXTURE, leftPos + 26, topPos + 81, 16, 165, 11, 35, 256, 256, 0xFFFFFF00);
            }
        } else if (tracking.mode == 1) {
            GuiDraw.blit(graphics, TEXTURE, leftPos + 7, topPos + 26, 232, 164, 18, 9, 256, 256);
            GuiDraw.blit(graphics, TEXTURE, leftPos + 10, topPos + 81, 0, 165, 14, 35, 256, 256);
        } else if (tracking.mode == 2) {
            GuiDraw.blit(graphics, TEXTURE, leftPos + 7, topPos + 35, 232, 173, 18, 9, 256, 256);
            GuiDraw.blit(graphics, TEXTURE, leftPos + 26, topPos + 81, 16, 165, 11, 35, 256, 256);
        }

        // scroll
        GuiDraw.blit(graphics, TEXTURE, leftPos + getScrollBarXPos(), topPos + getScrollBarYPos(), draggingScroll ? 244 : 232, 140, 12, 15, 256, 256);

        // power
        int j = (int) (tracking.power * 88 / TileEntityMachineTrackingRadar.maxPower);
        GuiDraw.blit(graphics, TEXTURE, leftPos + 232, topPos + 106 - j, 216, 228 - j, 16, j, 256, 256);
    }

    @Override
    protected void extractOwnTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        TileEntityMachineTrackingRadar tracking = menu.getTile();
        if (tracking == null) return;
        if (isHovering(232, 18, 16, 88, mouseX, mouseY)) {
            GuiDraw.tooltip(graphics, font, GuiUtil.energyTooltip(tracking.power, TileEntityMachineTrackingRadar.maxPower),
                    Optional.empty(), mouseX, mouseY);
        }
    }

    public int getScroll() {
        return Mth.clamp(scrollIndex, 0, scrollBounds);
    }

    public void setScroll(int scroll) {
        this.scrollIndex = Mth.clamp(scroll, 0, scrollBounds);
    }

    public int getScrollBarXPos() {
        return 200;
    }

    public int getScrollBarYPos() {
        int scrollArea = 88 - 15; // bar height minus the scroll knob's height
        double scrollProgress = (double) scrollIndex / (double) (scrollBounds < 1 ? 1 : scrollBounds);
        if (scrollProgress > 1) {
            scrollProgress = 1;
            this.setScroll(scrollBounds);
        }
        return 18 + (int) (scrollProgress * scrollArea);
    }
}
