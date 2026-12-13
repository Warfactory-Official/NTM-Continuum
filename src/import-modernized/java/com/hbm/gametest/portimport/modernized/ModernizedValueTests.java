package com.hbm.gametest.portimport.modernized;

import static com.hbm.gametest.portimport.modernized.ModernizedFixtures.compound;
import static com.hbm.gametest.portimport.modernized.ModernizedFixtures.stack;

import com.hbm.blocks.ModEnergyNetContent;
import com.hbm.portimport.toolkit.PortStacks;
import com.hbm.portimport.toolkit.TableCtx;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;

/** Exact values of single Modernized conversions: carried battery charge, armor modifiers, foundry and nuke data. */
final class ModernizedValueTests {
    private ModernizedValueTests() {}

    private static String parked(TableCtx ctx, String where) {
        StringBuilder out = new StringBuilder();
        for (Tag t : ctx.parking.records()) {
            CompoundTag r = (CompoundTag) t;
            if (r.getString("where").startsWith(where)) out.append(r).append("; ");
        }
        return out.toString();
    }

    static void items(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-modernizedimport");
            TableCtx ctx = ModernizedImportGameTests.source().context(world, helper.getLevel().getServer());
            CompoundTag battery = ctx.stack(stack("hbm_m:machine_battery_lithium", 1, compound("BlockEntityTag", compound("energy", 40_000_000L))), "battery");
            ItemStack placed = PortStacks.read(battery, helper.getLevel().registryAccess());
            helper.assertTrue(ModEnergyNetContent.BATTERY_POWER.getOr(placed, 0L) == 40_000_000L && !battery.toString().contains("power:"),
                    "a battery block item's charge is the component setPlacedBy reads: " + battery);

            ListTag modifiers = new ListTag();
            CompoundTag armor = compound("AttributeName", "minecraft:generic.armor", "Name", "Armor modifier", "Amount", 8.0D, "Operation", 0, "Slot", "chest");
            armor.putUUID("UUID", UUID.fromString("9F3D476D-C118-4544-8365-64846904B48E"));
            modifiers.add(armor);
            CompoundTag health = compound("AttributeName", "minecraft:generic.max_health", "Name", "HBM Armor Mod Health", "Amount", 4.0D,
                    "Operation", 0, "Slot", "chest", "hbm_mod_attribute", true);
            health.putUUID("UUID", UUID.fromString("00000000-0000-0000-0000-00000000beef"));
            modifiers.add(health);
            CompoundTag chest = ctx.stack(stack("hbm_m:t51_chestplate", 1, compound("AttributeModifiers", modifiers)), "armor");
            helper.assertTrue(chest != null && !chest.toString().contains("AttributeModifiers"),
                    "module and default modifiers leave the stack (Continuum applies its own): " + chest);
            helper.assertTrue(parked(ctx, "armor").isEmpty(), "neither modifier is parked: " + parked(ctx, "armor"));
            helper.assertTrue(ctx.stack(stack("hbm_m:battery_schrabidium_block", 64, null), "decorative") == null && !parked(ctx, "decorative").isEmpty(),
                    "the port's decorative battery block is no working battery");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            ModernizedFixtures.delete(world);
        }
        helper.succeed();
    }

    static void foundryAndNukes(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos alloy = at, iron = at.east(), outlet = at.east(2), nuke = at.east(3);
        Path world = null;
        try {
            ModernizedFixtures f = new ModernizedFixtures("0.2.1-alpha");
            f.machine(alloy, "hbm_m:foundry_basin", "hbm_m:foundry_basin_be", compound("mat_type", "alloy", "mat_amount", 500));
            f.machine(iron, "hbm_m:foundry_basin", "hbm_m:foundry_basin_be", compound("mat_type", "iron", "mat_amount", 1000,
                    "mold", stack("hbm_m:mold_ingot", 1, null), "output", stack("hbm_m:plate_cast_steel", 1, null)));
            f.machine(outlet, "hbm_m:foundry_outlet", "hbm_m:foundry_outlet_be", compound("filter", "iron", "invertFilter", false, "invertRedstone", false),
                    "facing", "north");
            f.machine(nuke, "hbm_m:nuke_fat_man", "hbm_m:nuke_fat_man_be", compound("CustomName", "{\"text\":\"Bob\"}", "Items", new ListTag()),
                    "facing", "north");
            world = ModernizedImportGameTests.convert(helper, f);
            Map<BlockPos, CompoundTag> bes = new HashMap<>();
            for (BlockPos pos : List.of(alloy, iron, outlet, nuke))
                bes.putAll(ModernizedFixtures.blockEntities(ModernizedFixtures.readChunk(world, "region", new ChunkPos(pos))));
            Map<String, List<CompoundTag>> parked = ModernizedFixtures.parked(world, ModernizedImportGameTests.names().leftovers());
            CompoundTag a = bes.get(alloy);
            helper.assertTrue(a != null && a.getString("id").equals("hbm:foundry_basin") && a.getInt("amount") == 0,
                    "an amount whose material Continuum lacks is not kept typeless: " + a);
            helper.assertTrue(parked.getOrDefault("block_entity_data", List.of()).stream()
                            .anyMatch(r -> r.toString().contains("mat_amount:500") && r.toString().contains("alloy")),
                    "the alloy is parked whole: " + parked);
            CompoundTag i = bes.get(iron);
            String inventory = i == null ? "" : i.getCompound("inventory").toString();
            helper.assertTrue(i != null && i.getInt("amount") == 72 && inventory.contains("hbm:mold_ingot") && inventory.contains("hbm:plate_cast_steel"),
                    "the basin keeps its iron, its mold in slot 0 and its cast in slot 1: " + i);
            helper.assertTrue(bes.get(outlet) != null && "iron".equalsIgnoreCase(bes.get(outlet).getString("filter")), "the outlet keeps its filter: " + bes.get(outlet));
            helper.assertTrue(bes.get(nuke) != null && "Bob".equals(bes.get(nuke).getString("customName")), "a renamed Fat Man keeps its name: " + bes.get(nuke));
            String rest = parked.getOrDefault("block_entity_data", List.of()).toString();
            helper.assertTrue(!rest.contains("CustomName") && !rest.contains("mold") && !rest.contains("filter"), "nothing else is parked: " + rest);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            ModernizedFixtures.delete(world);
        }
        helper.succeed();
    }
}
