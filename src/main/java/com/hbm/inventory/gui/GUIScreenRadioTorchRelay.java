package com.hbm.inventory.gui;

import com.hbm.inventory.container.RadioRelayMenu;
import com.hbm.packet.ControlEventPayload;
import com.hbm.tileentity.network.RTTYSystem;
import com.hbm.tileentity.network.TileEntityRadioTorchRelay;
import dev.golem.core.Ids;
import dev.golem.core.gui.CompatContainerScreen;
import dev.golem.core.gui.GuiDraw;
import dev.golem.core.gui.MouseInput;
import dev.golem.core.net.GolemNetwork;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;
import java.util.Optional;

/** 1.7 {@code GUIScreenRadioTorchRelay}: the relay's channel, its expression, concatenate, polling and save. */
public final class GUIScreenRadioTorchRelay extends CompatContainerScreen<RadioRelayMenu> {

    private static final Identifier TEXTURE = Ids.of("hbm", "textures/gui/machine/gui_rtty_relay.png");

    private EditBox frequency;
    private EditBox expression;

    public GUIScreenRadioTorchRelay(RadioRelayMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 256, 78);
    }

    @Override
    protected void init() {
        super.init();
        TileEntityRadioTorchRelay relay = menu.relay();
        frequency = field(29, 21, 82, relay == null ? "" : relay.channel, RTTYSystem.MAX_CHAN_LENGTH);
        expression = field(11, 57, 212, relay == null ? "" : relay.expression, 100);
    }

    private EditBox field(int x, int y, int width, String value, int max) {
        EditBox box = new EditBox(font, leftPos + x, topPos + y, width, 14, Component.empty());
        box.setBordered(false);
        box.setTextColor(0xFF00FF00);
        box.setTextColorUneditable(0xFF00FF00);
        box.setMaxLength(max);
        box.setValue(value == null ? "" : value);
        addRenderableWidget(box);
        return box;
    }

    private boolean polling() {
        return menu.relay() != null && menu.relay().polling;
    }

    private boolean concat() {
        return menu.relay() != null && menu.relay().concat;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int x, int y, float tick) {
        GuiDraw.blit(graphics, TEXTURE, leftPos, topPos, 0, 0, 256, 78, 256, 256);
        if (polling()) GuiDraw.blit(graphics, TEXTURE, leftPos + 173, topPos + 17, 0, 78, 18, 18, 256, 256);
        if (concat()) GuiDraw.blit(graphics, TEXTURE, leftPos + 137, topPos + 17, 18, 78, 18, 18, 256, 256);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int x, int y) {
        GuiDraw.text(graphics, font, title, (256 - font.width(title)) / 2, 6, 0xFF404040, false);
    }

    @Override
    protected void extractOwnTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (over(mouseX, mouseY, 137)) tooltip(graphics, concat() ? "Concatenate" : "Calculate", mouseX, mouseY);
        else if (over(mouseX, mouseY, 173)) tooltip(graphics, polling() ? "Polling" : "State Change", mouseX, mouseY);
        else if (over(mouseX, mouseY, 209)) tooltip(graphics, "Save Settings", mouseX, mouseY);
    }

    private void tooltip(GuiGraphicsExtractor graphics, String text, int x, int y) {
        GuiDraw.tooltip(graphics, font, List.of(Component.literal(text)), Optional.empty(), x, y);
    }

    @Override
    protected boolean mouseClicked(MouseInput event, boolean doubleClick) {
        if (over(event.x(), event.y(), 137)) {
            RadioScreenUtil.click();
            CompoundTag data = new CompoundTag();
            data.putBoolean("m", !concat());
            send(data);
            return true;
        }
        if (over(event.x(), event.y(), 173)) {
            RadioScreenUtil.click();
            CompoundTag data = new CompoundTag();
            data.putBoolean("p", !polling());
            send(data);
            return true;
        }
        if (over(event.x(), event.y(), 209)) {
            RadioScreenUtil.click();
            CompoundTag data = new CompoundTag();
            data.putString("c", frequency.getValue());
            data.putString("e", expression.getValue());
            send(data);
            return true;
        }
        return false;
    }

    /** 1.7's 18x18 buttons in the top row: x from {@code left + x} exclusive of the right edge, y from 17 exclusive. */
    private boolean over(double mx, double my, int x) {
        return leftPos + x <= mx && leftPos + x + 18 > mx && topPos + 17 < my && topPos + 17 + 18 >= my;
    }

    private void send(CompoundTag tag) {
        if (menu.relay() != null) {
            GolemNetwork.sendToServer(ControlEventPayload.CODEC, new ControlEventPayload(menu.relay().getBlockPos(), tag));
        }
    }
}
