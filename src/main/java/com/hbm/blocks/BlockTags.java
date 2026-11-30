package com.hbm.blocks;

import com.hbm.blocks.machine.ModMachineBlocks;
import dev.golem.core.client.Tooltips;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/** 1.7 {@code BlockTags}: coloured "[Heat Source]"-style lines under the items of the machines that carry them. */
public final class BlockTags {

    private BlockTags() {}

    private static final Map<Block, EnumBlockTag[]> TAG_MAP = new HashMap<>();

    public enum EnumBlockTag {
        HEAT_SOURCE(ChatFormatting.RED),
        POLLUTING(ChatFormatting.GRAY),
        EXHAUST_COMPATIBLE(ChatFormatting.GRAY);

        public final ChatFormatting color;
        public final String unlocalizedName;

        EnumBlockTag(ChatFormatting color) {
            this.color = color;
            this.unlocalizedName = "blocktag." + name().toLowerCase(Locale.US);
        }
    }

    /** Client side: fills the table once the blocks exist and adds the tooltip lines. */
    public static void register() {
        Tooltips.onItemTooltip(BlockTags::drawTooltip);
    }

    private static void init() {
        registerTags(ModMachineBlocks.heater_firebox, EnumBlockTag.HEAT_SOURCE, EnumBlockTag.POLLUTING, EnumBlockTag.EXHAUST_COMPATIBLE);
        registerTags(ModMachineBlocks.heater_oilburner, EnumBlockTag.HEAT_SOURCE, EnumBlockTag.POLLUTING, EnumBlockTag.EXHAUST_COMPATIBLE);
        registerTags(ModMachineBlocks.heater_electric, EnumBlockTag.HEAT_SOURCE);
        registerTags(ModMachineBlocks.heater_heatex, EnumBlockTag.HEAT_SOURCE);
    }

    public static void registerTags(Supplier<? extends Block> machine, EnumBlockTag... tags) {
        TAG_MAP.put(machine.get(), tags);
    }

    private static void drawTooltip(ItemStack stack, List<Component> lines) {
        if (!(stack.getItem() instanceof BlockItem item)) return;
        if (TAG_MAP.isEmpty()) init();
        EnumBlockTag[] tags = TAG_MAP.get(item.getBlock());
        if (tags == null) return;
        for (EnumBlockTag tag : tags) lines.add(Component.translatable(tag.unlocalizedName).withStyle(tag.color));
    }
}
