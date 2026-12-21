package com.hbm.inventory.gui;

import com.hbm.inventory.container.ContainerMachinePlasmaForge;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.inventory.recipes.PlasmaForgeRecipe;
import com.hbm.inventory.recipes.PlasmaForgeRecipes;
import com.hbm.inventory.recipes.loader.GenericRecipe;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemBlueprints;
import com.hbm.lib.Library;
import com.hbm.tileentity.machine.fusion.TileEntityFusionPlasmaForge;
import dev.golem.core.Ids;
import dev.golem.core.gui.CompatContainerScreen;
import dev.golem.core.gui.GuiDraw;
import dev.golem.core.gui.MouseInput;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;

/** Plasma forge control panel, including recipe selection, energy, plasma ignition and fluid status. */
public class GUIMachinePlasmaForge extends CompatContainerScreen<ContainerMachinePlasmaForge> {

    protected static final Identifier TEXTURE = Ids.of("hbm", "textures/gui/reactors/gui_fusion_plasmaforge.png");
    protected static final int RECIPE_X = PlasmaForgeGuiLayout.RECIPE_X;
    protected static final int RECIPE_Y = PlasmaForgeGuiLayout.RECIPE_Y;
    protected static final int RECIPE_SIZE = PlasmaForgeGuiLayout.RECIPE_SIZE;

    public GUIMachinePlasmaForge(ContainerMachinePlasmaForge menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 244);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int x = leftPos, y = topPos;
        GuiDraw.blit(graphics, TEXTURE, x, y, 0F, 0F, imageWidth, imageHeight, 256, 256);
        TileEntityFusionPlasmaForge forge = menu.getForge();
        if (forge == null) return;

        int p = forge.maxPower <= 0 ? 0 : (int) Math.min(62L, forge.power * 62L / forge.maxPower);
        if (p > 0) GuiDraw.blit(graphics, TEXTURE, x + 152, y + 80 - p, 176F, 62F - p, 16, p, 256, 256);
        if (forge.plasmaModule.progress > 0) {
            int w = (int) Math.ceil(70 * forge.plasmaModule.progress);
            GuiDraw.blit(graphics, TEXTURE, x + 62, y + 81, 176F, 62F, w, 16, 256, 256);
        }

        GenericRecipe recipe = forge.plasmaModule.getRecipe();
        PlasmaForgeRecipe plasmaRecipe = recipe instanceof PlasmaForgeRecipe plasma ? plasma : null;
        if (forge.didProcess) {
            led(graphics, x + 51, y + 76, 195);
            led(graphics, x + 56, y + 76, 195);
        } else if (recipe != null) {
            led(graphics, x + 51, y + 76, 192);
            if (forge.power >= recipe.power) led(graphics, x + 56, y + 76, 192);
        }

        GuiDraw.item(graphics, recipe == null ? new ItemStack(ModItems.template_folder.get()) : recipe.getIcon(),
                x + PlasmaForgeGuiLayout.RECIPE_ICON_X, y + PlasmaForgeGuiLayout.RECIPE_ICON_Y);
        drawGauge(graphics, x + 34, y + 124, plasmaRecipe);
        drawGauge(graphics, x + 70, y + 124, forge.booster, forge.maxBooster);
        drawTank(graphics, forge.inputTank, x + 80, y + 18);
        if (recipe != null && recipe.inputItem != null) {
            for (int i = 0; i < Math.min(recipe.inputItem.length, 12); i++) {
                Slot slot = menu.slots.get(3 + i);
                if (slot.hasItem()) continue;
                int sx = slot.x;
                int sy = slot.y;
                GuiDraw.item(graphics, recipe.inputItem[i].getCyclingDisplayStack(), x + sx, y + sy);
                GuiDraw.blit(graphics, TEXTURE, x + sx, y + sy, sx, sy, 16, 16, 256, 256, 0x80FFFFFF);
            }
        }
    }

    protected void led(GuiGraphicsExtractor graphics, int x, int y, int u) {
        GuiDraw.blit(graphics, TEXTURE, x, y, u, 0F, 3, 6, 256, 256);
    }

    protected void drawGauge(GuiGraphicsExtractor graphics, int x, int y, PlasmaForgeRecipe recipe) {
        double progress = recipe == null || recipe.ignitionTemp <= 0 ? 0D
                : Math.min((double) forgeEnergy() / recipe.ignitionTemp, 1.5D) / 1.5D;
        drawNeedle(graphics, x, y, progress, 0xFFA00000);
    }

    protected void drawGauge(GuiGraphicsExtractor graphics, int x, int y, int value, int max) {
        drawNeedle(graphics, x, y, max <= 0 ? 0D : (double) value / max, 0xFFA00000);
    }

    protected long forgeEnergy() {
        TileEntityFusionPlasmaForge forge = menu.getForge();
        return forge == null ? 0L : forge.plasmaEnergySync;
    }

    protected static void drawNeedle(GuiGraphicsExtractor graphics, int x, int y, double progress, int color) {
        progress = Math.max(0D, Math.min(1D, progress));
        GuiDraw.pushMatrix(graphics);
        GuiDraw.translate(graphics, x, y);
        GuiDraw.rotate(graphics, (float) Math.toRadians(progress * 270D + 45D));
        GuiDraw.scale(graphics, 1F / 8F, 1F / 8F);
        fillNeedle(graphics, 1.5D, 0xFF000000);
        fillNeedle(graphics, 1D, color);
        GuiDraw.popMatrix(graphics);
    }

    protected static void fillNeedle(GuiGraphicsExtractor graphics, double multiplier, int color) {
        double tip = 5D * multiplier * 8D;
        double back = 2D * multiplier * 8D;
        double side = multiplier * 8D;
        double total = tip + back;
        for (int row = (int) Math.round(-back); row < (int) Math.round(tip); row++) {
            int halfWidth = (int) Math.round(side * (tip - row) / total);
            if (halfWidth > 0) graphics.fill(-halfWidth, row, halfWidth, row + 1, color);
        }
    }

    protected void drawTank(GuiGraphicsExtractor graphics, FluidTankNTM tank, int x, int y) {
        int max = tank.getMaxFill();
        int height = max <= 0 ? 0 : tank.getFill() * 52 / max;
        if (height <= 0) return;

        int bottom = y + 52;
        int top = bottom - height;
        int tint = 0xFF000000 | (tank.getTankType().clientMetadata().getTint() & 0xFFFFFF);
        Identifier fluidTexture = tank.getTankType().clientMetadata().getTexture();
        if (Minecraft.getInstance().getResourceManager().getResource(fluidTexture).isPresent()) {
            graphics.enableScissor(x, top, x + 16, bottom);
            for (int tileY = bottom - 16; tileY > top - 16; tileY -= 16) {
                GuiDraw.blit(graphics, fluidTexture, x, tileY, 0F, 0F, 16, 16, 16, 16, tint);
            }
            graphics.disableScissor();
        } else {
            GuiDraw.fill(graphics, x, top, x + 16, bottom, TankDisplay.color(tank));
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        GuiDraw.text(graphics, font, title, 70 - font.width(title) / 2, 6, 0xFF404040, false);
        GuiDraw.text(graphics, font, playerInventoryTitle, 8, imageHeight - 94, 0xFF404040, false);
    }

    @Override
    protected void extractOwnTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        TileEntityFusionPlasmaForge forge = menu.getForge();
        if (forge == null) return;
        GenericRecipe recipe = forge.plasmaModule.getRecipe();
        if (isHovering(152, 18, 16, 62, mouseX, mouseY)) {
            GuiDraw.tooltip(graphics, font, GuiUtil.energyTooltip(forge.power, forge.maxPower), Optional.empty(), mouseX, mouseY);
        } else if (isHovering(RECIPE_X, RECIPE_Y, RECIPE_SIZE, RECIPE_SIZE, mouseX, mouseY)) {
            GuiDraw.tooltip(graphics, font, recipe == null
                    ? List.of(Component.translatable("gui.recipe.setRecipe").withStyle(ChatFormatting.YELLOW))
                    : recipe.print(), Optional.empty(), mouseX, mouseY);
        } else if (isHovering(80, 18, 16, 52, mouseX, mouseY)) {
            GuiDraw.tooltip(graphics, font, GuiUtil.tankTooltip(forge.inputTank),
                    Optional.empty(), mouseX, mouseY);
        } else if (isHovering(25, 115, 18, 18, mouseX, mouseY)) {
            PlasmaForgeRecipe plasma = recipe instanceof PlasmaForgeRecipe p ? p : null;
            Component ignition = plasma == null
                    ? Component.literal("0TU / 0TU")
                    : Component.literal("-> ").withStyle(ChatFormatting.GREEN)
                    .append(Component.literal(Library.getShortNumber(forge.plasmaEnergySync) + "TU / "
                            + Library.getShortNumber(plasma.ignitionTemp) + "TU"));
            GuiDraw.tooltip(graphics, font, List.of(ignition),
                    Optional.empty(), mouseX, mouseY);
        } else if (isHovering(98, 116, 16, 16, mouseX, mouseY)
                && !menu.getSlot(TileEntityFusionPlasmaForge.SLOT_BOOSTER).hasItem()
                && menu.getCarried().isEmpty()) {
            drawBoosterTooltip(graphics, forge, mouseX, mouseY);
        }
    }

    protected void drawBoosterTooltip(GuiGraphicsExtractor graphics, TileEntityFusionPlasmaForge forge,
                                    int mouseX, int mouseY) {
        List<ItemStack> boosters = forge.getBoosterDisplayStacks();
        if (boosters.isEmpty()) return;
        GuiUtil.cycledStackText(graphics, font, width, height, "Booster Isotope:", boosters, mouseX, mouseY);
    }

    @Override
    protected boolean mouseClicked(MouseInput event, boolean doubleClick) {
        TileEntityFusionPlasmaForge forge = menu.getForge();
        if (forge != null && isHovering(RECIPE_X, RECIPE_Y, RECIPE_SIZE, RECIPE_SIZE, event.x(), event.y())) {
            GUIScreenRecipeSelector.openSelector(PlasmaForgeRecipes.INSTANCE, forge.getBlockPos(),
                    forge.plasmaModule.recipe, 0, ItemBlueprints.grabPool(forge.getItem(TileEntityFusionPlasmaForge.SLOT_BLUEPRINT)), this);
            return true;
        }
        return false;
    }
}
