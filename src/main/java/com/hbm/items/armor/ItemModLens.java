package com.hbm.items.armor;

import com.hbm.handler.ArmorModHandler;
import com.hbm.items.ISatChip;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.satellites.SatelliteScanner;
import com.hbm.util.OverheadMarkers;
import dev.golem.core.Ids;
import dev.golem.core.world.CompatTooltipContext;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * 1.7 {@code ItemModLens} (Neutrino Lens): a satellite chip for a helmet's special slot. While a scanner satellite
 * answers on its frequency, every tick it scans one Y layer of the 7x7 chunks around the wearer (the layer cycles with
 * world time over {@code max(min(y + 10, 255), 64)} layers counted from the world floor, 1.7's y 0) and marks ores and
 * treasure for the wearer's client ({@code RenderOverhead} markers, 15 s, 300 blocks), each kind with its 1-in-N chance
 * and colour, stopping after 100 hits. Chunks that are not loaded are skipped rather than loaded.
 */
public class ItemModLens extends ItemArmorMod implements ISatChip {

    public ItemModLens(Item.Properties properties) {
        super(ArmorModHandler.extra, true, false, false, false, properties);
    }

    @Override
    protected void appendCompatHoverText(ItemStack stack, CompatTooltipContext context,
                                         List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("satchip.frequency").append(": " + getFreq(stack)).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.empty());
        super.appendCompatHoverText(stack, context, tooltip, flag);
    }

    @Override
    public void addArmorModDescription(List<Component> tooltip, ItemStack stack, ItemStack armor) {
        tooltip.add(Component.literal("  ").append(stack.getHoverName()).append(" (")
                .append(Component.translatable("item.neutrino_lens.description.frequency"))
                .append(": " + getFreq(stack) + ")").withStyle(ChatFormatting.AQUA));
    }

    /** 1.7 {@code modUpdate}'s table: block id, 1-in-N chance, label (null: unlabelled), colour. */
    protected static final Object[][] TARGETS = {
            {"hbm:ore_alexandrite", 1, "Alexandrite", 0x00ffff},
            {"hbm:ore_oil", 300, "Oil", 0xa0a0a0},
            {"hbm:ore_bedrock_oil", 300, "Bedrock Oil", 0xa0a0a0},
            {"hbm:ore_coltan", 5, "Coltan", 0xa0a000},
            {"hbm:ore_coltan_deepslate", 5, "Coltan", 0xa0a000}, // port: deepslate twin
            {"hbm:stone_gneiss", 5000, "Schist", 0x8080ff},
            {"hbm:ore_australium", 1000, "Australium", 0xffff00},
            {"minecraft:end_portal_frame", 1, "End Portal", 0x40b080},
            {"hbm:volcano_core", 1, "Volcano Core", 0xff4000},
            // port: 1.7's volcano_core metadata, one block each here
            {"hbm:volcano_core_static_extinguishing", 1, "Volcano Core", 0xff4000},
            {"hbm:volcano_core_growing_active", 1, "Volcano Core", 0xff4000},
            {"hbm:volcano_core_growing_extinguishing", 1, "Volcano Core", 0xff4000},
            {"hbm:volcano_core_smoldering", 1, "Volcano Core", 0xff4000},
            {"hbm:pink_log", 1, "Pink Log", 0xff00ff},
            {"hbm:bobblehead", 1, "A Treasure!", 0xff0000},
            {"hbm:deco_loot", 1, null, 0x800000},
            {"hbm:crate_ammo", 1, null, 0x800000},
            {"hbm:crate_can", 1, null, 0x800000},
            {"hbm:ore_bedrock_block", 1, "Bedrock Ore", 0xff0000},
    };

    /** The block ids the lens looks for, in 1.7's order. */
    public static List<String> targetIds() {
        List<String> ids = new ArrayList<>();
        for (Object[] target : TARGETS) ids.add((String) target[0]);
        return ids;
    }

    /** 1.7's scanned layer at {@code time}: heights count from the world floor, where 1.7's y 0 was. */
    public static int layer(Level level, int y, long time) {
        int floor = level.getMinY();
        int height = Math.max(Math.min(y - floor + 10, level.getHeight() - 1), 64);
        return floor + (int) (time % height);
    }

    @Override
    public void modUpdate(LivingEntity entity, ItemStack armor) {
        if (!(entity instanceof ServerPlayer player)) return;
        if (!(player.level() instanceof ServerLevel level)) return;
        ItemStack lens = ArmorModHandler.pryMods(armor)[ArmorModHandler.extra];
        if (lens == null || lens.isEmpty()) return;

        int freq = getFreq(lens);
        if (!(SatelliteSavedData.get(level).getSatFromFreq(freq)
                instanceof SatelliteScanner)) return;

        int x = Mth.floor(player.getX());
        int y = Mth.floor(player.getY());
        int z = Mth.floor(player.getZ());
        int range = 3;
        int cX = x >> 4;
        int cZ = z >> 4;
        int seg = layer(level, y, level.getGameTime());

        Block[] blocks = new Block[TARGETS.length];
        for (int i = 0; i < TARGETS.length; i++) {
            blocks[i] = BuiltInRegistries.BLOCK.getOptional(Ids.parse((String) TARGETS[i][0]))
                    .orElse(Blocks.AIR);
        }

        int hits = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int chunkX = cX - range; chunkX <= cX + range; chunkX++) {
            for (int chunkZ = cZ - range; chunkZ <= cZ + range; chunkZ++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk == null) continue;
                for (int ix = 0; ix < 16; ix++) {
                    for (int iz = 0; iz < 16; iz++) {
                        int aX = (chunkX << 4) + ix;
                        int aZ = (chunkZ << 4) + iz;
                        Block b = chunk.getBlockState(pos.set(aX, seg, aZ)).getBlock();
                        for (int i = 0; i < TARGETS.length; i++) {
                            if (blocks[i] == Blocks.AIR || blocks[i] != b) continue;
                            if (player.getRandom().nextInt((Integer) TARGETS[i][1]) == 0) {
                                OverheadMarkers.send(player, new BlockPos(aX, seg, aZ),
                                        (Integer) TARGETS[i][3], (String) TARGETS[i][2], 15_000, 300D);
                                hits++;
                            }
                        }
                        if (hits > 100) return;
                    }
                }
            }
        }
    }
}
