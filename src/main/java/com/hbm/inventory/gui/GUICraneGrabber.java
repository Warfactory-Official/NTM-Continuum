package com.hbm.inventory.gui;

import com.hbm.packet.ControlEventPayload;
import dev.golem.core.Ids;
import dev.golem.core.gui.CompatContainerScreen;
import dev.golem.core.gui.GuiDraw;
import dev.golem.core.gui.MouseInput;
import dev.golem.core.net.GolemNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.Optional;
import com.hbm.inventory.container.ContainerCraneGrabber;
import com.hbm.tileentity.network.TileEntityCraneGrabber;
import com.hbm.module.ModulePatternMatcher;

/** 1.7 {@code GUICraneGrabber}. */
public class GUICraneGrabber extends CompatContainerScreen<ContainerCraneGrabber> {

    protected static final Identifier TEXTURE = Ids.of("hbm", "textures/gui/storage/gui_crane_grabber.png");

    public GUICraneGrabber(ContainerCraneGrabber menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 185);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        GuiDraw.blit(graphics, TEXTURE, leftPos, topPos, 0F, 0F, imageWidth, imageHeight, 256, 256);

        TileEntityCraneGrabber grabber = menu.getTile();
        if (grabber == null) return;

        if (grabber.isWhitelist) {
            GuiDraw.blit(graphics, TEXTURE, leftPos + 108, topPos + 33, 176F, 0F, 3, 6, 256, 256);
        } else {
            GuiDraw.blit(graphics, TEXTURE, leftPos + 108, topPos + 47, 176F, 0F, 3, 6, 256, 256);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        GuiDraw.text(graphics, font, title, imageWidth / 2 - font.width(title) / 2, 6, 0xFF404040, false);
        GuiDraw.text(graphics, font, playerInventoryTitle, 8, imageHeight - 96 + 2, 0xFF404040, false);
    }

    @Override
    protected void extractOwnTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        TileEntityCraneGrabber grabber = menu.getTile();
        if (grabber == null) return;

        if (menu.getCarried().isEmpty()) {
            for (int i = 0; i < 9; i++) {
                Slot slot = menu.slots.get(i);
                if (overSlot(slot, mouseX, mouseY) && grabber.matcher.modes[i] != null) {
                    tooltip(graphics, List.of(Component.literal("Right click to change").withStyle(ChatFormatting.RED),
                            Component.literal(ModulePatternMatcher.getLabel(grabber.matcher.modes[i]))), mouseX, mouseY - 30);
                    return;
                }
            }
        }
    }

    @Override
    protected boolean mouseClicked(MouseInput event, boolean doubleClick) {
        TileEntityCraneGrabber grabber = menu.getTile();
        if (grabber == null) return false;
        if (legacyHover(97, 30, 14, 26, event.x(), event.y())) {
            CompoundTag data = new CompoundTag();
            data.putBoolean("whitelist", true);
            click(grabber.getBlockPos(), data);
            return true;
        }
        return false;
    }

    /** The old GUI used a closed lower bound and an open upper bound on x, the reverse on y. */
    protected boolean legacyHover(int x, int y, int width, int height, double mouseX, double mouseY) {
        return mouseX >= leftPos + x && mouseX < leftPos + x + width
                && mouseY > topPos + y && mouseY <= topPos + y + height;
    }

    protected void click(BlockPos pos, CompoundTag data) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        GolemNetwork.sendToServer(ControlEventPayload.CODEC, new ControlEventPayload(pos, data));
    }

    protected void tooltip(GuiGraphicsExtractor graphics, List<Component> lines, int mouseX, int mouseY) {
        GuiDraw.tooltip(graphics, font, lines, Optional.empty(), mouseX, mouseY);
    }

    protected static Component onOff(boolean on) {
        return on ? Component.literal("ON").withStyle(ChatFormatting.GREEN) : Component.literal("OFF").withStyle(ChatFormatting.RED);
    }

    /** 1.7 {@code isMouseOverSlot}. */
    protected boolean overSlot(Slot slot, double mouseX, double mouseY) {
        return isHovering(slot.x, slot.y, 16, 16, mouseX, mouseY);
    }
}
