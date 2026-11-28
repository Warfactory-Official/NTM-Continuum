package com.hbm.inventory.gui;

import com.hbm.tileentity.machine.rbmk.BlockEntityRBMKGauge;
import dev.golem.core.gui.MouseInput;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.nbt.CompoundTag;

/** 1.7 {@code GUIScreenRBMKGauge}: colour, label, channel and a min/max range per needle, opened with a screwdriver. */
public final class ScreenRBMKGauge extends RBMKPanelScreen {
    private static final int GAUGES = BlockEntityRBMKGauge.GAUGES;
    private final BlockEntityRBMKGauge gauge;
    private final EditBox[] color = new EditBox[GAUGES], label = new EditBox[GAUGES], rtty = new EditBox[GAUGES],
            min = new EditBox[GAUGES], max = new EditBox[GAUGES];
    private final boolean[] active = new boolean[GAUGES], polling = new boolean[GAUGES];

    public ScreenRBMKGauge(BlockEntityRBMKGauge gauge) { super("container.rbmkGauge", "gui_rbmk_gauge", 256, 204); this.gauge = gauge; }

    @Override protected void initFields() {
        for (int i = 0; i < GAUGES; i++) {
            var unit = gauge.gauges[i];
            color[i] = field(27, 55 + i * 36, 72, 6, hex(unit.color));
            label[i] = field(175, 55 + i * 36, 72, 15, unit.label);
            rtty[i] = field(27, 73 + i * 36, 72, MAX_CHAN_LENGTH, unit.rtty);
            min[i] = field(121, 73 + i * 36, 52, 32, unit.min + "");
            max[i] = field(195, 73 + i * 36, 52, 32, unit.max + "");
            active[i] = unit.active;
            polling[i] = unit.polling;
        }
    }

    @Override protected void extractBackgroundCompat(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        blit(g, 0, 0, 0, 0, xSize, ySize);
        for (int i = 0; i < GAUGES; i++) {
            if (active[i]) blit(g, 111, i * 36 + 54, 18, 204, 16, 16);
            if (polling[i]) blit(g, 128, i * 36 + 53, 0, 204, 18, 18);
        }
    }

    @Override protected boolean mouseClickedCompat(MouseInput e, boolean doubleClick) {
        for (int i = 0; i < GAUGES; i++) {
            if (over(e, 111, i * 36 + 54, 16, 16)) { active[i] = toggle(active[i]); return true; }
            if (over(e, 128, i * 36 + 53, 18, 18)) { polling[i] = toggle(polling[i]); return true; }
        }
        if (over(e, 209, 17, 18, 18)) {
            CompoundTag data = new CompoundTag();
            byte a = 0, p = 0;
            for (int i = 0; i < GAUGES; i++) { if (active[i]) a |= (byte) (1 << i); if (polling[i]) p |= (byte) (1 << i); }
            data.putByte("active", a);
            data.putByte("polling", p);
            // 1.7 leaves out a number that does not parse, so the gauge keeps its old value
            for (int i = 0; i < GAUGES; i++) {
                try { data.putInt("color" + i, Integer.parseInt(color[i].getValue(), 16)); } catch (NumberFormatException ignored) { }
                data.putString("label" + i, label[i].getValue());
                data.putString("rtty" + i, rtty[i].getValue());
                try { data.putInt("min" + i, Integer.parseInt(min[i].getValue())); } catch (NumberFormatException ignored) { }
                try { data.putInt("max" + i, Integer.parseInt(max[i].getValue())); } catch (NumberFormatException ignored) { }
            }
            send(gauge.getBlockPos(), data);
            return true;
        }
        return false;
    }
}
