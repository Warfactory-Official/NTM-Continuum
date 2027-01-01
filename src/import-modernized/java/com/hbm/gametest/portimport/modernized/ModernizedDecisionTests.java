package com.hbm.gametest.portimport.modernized;

import static com.hbm.gametest.portimport.modernized.ModernizedFixtures.compound;
import static com.hbm.gametest.portimport.modernized.ModernizedFixtures.stack;

import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModDataComponents;
import com.hbm.portimport.engine.PackedSection;
import com.hbm.portimport.toolkit.PortStack;
import com.hbm.portimport.toolkit.PortStacks;
import com.hbm.portimport.toolkit.TableChunks;
import com.hbm.portimport.toolkit.TableCtx;
import dev.golem.core.platform.Platform;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * The analogue decisions on Modernized data, one check per kind of rule: old cells as 1.7 battery packs with their
 * absolute charge, count rules (a slab is half a block, a block nine ingots), maps, a fluid cell, an NTM: Space target
 * parked without NTM: Space, and the two existing rows Opus flagged.
 */
final class ModernizedDecisionTests {
    private ModernizedDecisionTests() {}

    static void decisions(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-modernizedimport");
            TableCtx ctx = ModernizedImportGameTests.source().context(world, helper.getLevel().getServer());
            ItemStack red = convert(helper, ctx, stack("hbm_m:battery_red_cell_24", 1, compound("energy", 3_000_000L)));
            helper.assertTrue(BuiltInRegistries.ITEM.getKey(red.getItem()).getPath().equals("battery_redstone") && ModDataComponents.BATTERY_CHARGE.getOr(red, 0L) == 1_800_000L,
                    "an old cell is the 1.7 pack, its HE clamped to the pack: " + red);
            helper.assertTrue(ctx.parking.records().stream().anyMatch(t -> ((CompoundTag) t).getCompound("nbt").getLong("energy over capacity") == 1_200_000L),
                    "the HE the pack could not hold is parked: " + ctx.parking.records());
            ItemStack spark = convert(helper, ctx, stack("hbm_m:battery_spark_cell_power", 1, compound("energy", 5_000L)));
            helper.assertTrue(BuiltInRegistries.ITEM.getKey(spark.getItem()).getPath().equals("capacitor_spark") && ModDataComponents.BATTERY_CHARGE.getOr(spark, 0L) == 5_000L,
                    "a spark cell keeps its absolute HE: " + spark);
            CompoundTag slabs = ctx.stack(stack("hbm_m:basalt_brick_slab", 5, null), "slabs");
            helper.assertTrue(slabs != null && slabs.getString("id").equals("hbm:basalt_brick") && PortStack.read(slabs).count() == 2 && parked(ctx, "slabs") == 1,
                    "two slabs are a block, the odd one parked: " + slabs);
            CompoundTag ingots = ctx.stack(stack("hbm_m:block_pu241", 2, null), "block");
            helper.assertTrue(ingots != null && ingots.getString("id").equals("hbm:ingot_pu241") && PortStack.read(ingots).count() == 18,
                    "a block is nine ingots: " + ingots);
            ItemStack shell = convert(helper, ctx, stack("hbm_m:hull_big_steel", 3, null));
            helper.assertTrue(BuiltInRegistries.ITEM.getKey(shell.getItem()).getPath().equals("shell_steel") && shell.getCount() == 3, "a map: " + shell);
            ItemStack cell = convert(helper, ctx, stack("hbm_m:cell_sas3", 1, null));
            helper.assertTrue(ModDataComponents.fluid(cell) == Fluids.SAS3 && ModDataComponents.fluidAmount(cell) == 1000, "an SA-S3 cell is a full cell: " + cell);
            ItemStack deuterium = convert(helper, ctx, stack("hbm_m:cell_deuterium", 16, null));
            helper.assertTrue(ModDataComponents.fluid(deuterium) == Fluids.DEUTERIUM && ModDataComponents.fluidAmount(deuterium) == 1000
                    && deuterium.getCount() == 16, "deuterium cells stay full: " + deuterium);
            ItemStack antimatter = convert(helper, ctx, stack("hbm_m:cell_antimatter", 1, null));
            helper.assertTrue(ModDataComponents.fluid(antimatter) == Fluids.AMAT && ModDataComponents.fluidAmount(antimatter) == 1000,
                    "an antimatter cell stays full: " + antimatter);
            for (String placeholder : List.of("machine_fensu", "stirling_creative", "nuke_n2", "volcano_core"))
                helper.assertTrue(ctx.stack(stack("hbm_m:" + placeholder, 1, null), placeholder) == null, "the port's decorative " + placeholder + " is parked");
            CompoundTag strawberry = ctx.stack(stack("hbm_m:strawberry", 1, null), "strawberry");
            if (Platform.isModLoaded("ntmspace")) helper.assertTrue(strawberry != null && strawberry.getString("id").equals("ntmspace:strawberry"), "with NTM: Space: " + strawberry);
            else helper.assertTrue(strawberry == null && parked(ctx, "strawberry") == 1, "without NTM: Space an NTM: Space target is parked: " + strawberry);
            helper.assertTrue(ctx.stack(stack("hbm_m:plate_cast", 1, null), "plate") == null, "the material-less cast plate is parked");
            ItemStack marked = convert(helper, ctx, stack("hbm_m:concrete_marked", 1, null));
            helper.assertTrue(BuiltInRegistries.ITEM.getKey(marked.getItem()).getPath().equals("concrete_smooth"), "marked concrete is plain concrete: " + marked);
            blocks(helper, ctx);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            ModernizedFixtures.delete(world);
        }
        helper.succeed();
    }

    /** A double slab refunds one block, a single slab parks; a pu241 block refunds nine ingots; a lamp maps. */
    private static void blocks(GameTestHelper helper, TableCtx ctx) {
        BlockPos dbl = new BlockPos(1, 64, 1), single = new BlockPos(2, 64, 1), block = new BlockPos(3, 64, 1), lamp = new BlockPos(4, 64, 1);
        BlockPos fensu = new BlockPos(5, 64, 1), creative = new BlockPos(6, 64, 1);
        CompoundTag chunk = chunk(Map.of(dbl, state("hbm_m:basalt_brick_slab", "type", "double"), single, state("hbm_m:basalt_brick_slab", "type", "bottom"),
                block, state("hbm_m:block_pu241"), lamp, state("hbm_m:cage_lamp", "facing", "east"), fensu, state("hbm_m:machine_fensu"),
                creative, state("hbm_m:stirling_creative")));
        CompoundTag out = new TableChunks<>().convert(ctx, "minecraft:overworld", chunk);
        helper.assertTrue(out != null, "the chunk converts");
        Map<Long, CompoundTag> bes = new HashMap<>();
        for (Tag t : out.getList("block_entities", Tag.TAG_COMPOUND)) {
            CompoundTag be = (CompoundTag) t;
            bes.put(BlockPos.asLong(be.getInt("x"), be.getInt("y"), be.getInt("z")), be);
        }
        helper.assertTrue(chestHolds(bes.get(dbl.asLong()), "hbm:basalt_brick", 1), "a double slab is one block: " + bes.get(dbl.asLong()));
        helper.assertTrue(!bes.containsKey(single.asLong()) && name(out, single).equals("minecraft:air"), "a single slab is parked");
        helper.assertTrue(chestHolds(bes.get(block.asLong()), "hbm:ingot_pu241", 9), "a pu241 block is nine ingots: " + bes.get(block.asLong()));
        helper.assertTrue(name(out, fensu).equals("minecraft:air") && name(out, creative).equals("minecraft:air"),
                "the port's decorative FEnSU and creative Stirling become no working machine: " + name(out, fensu) + " " + name(out, creative));
        CompoundTag lit = entry(out, lamp);
        helper.assertTrue(lit.getString("Name").equals("hbm:spotlight_incandescent") && lit.getCompound("Properties").getString("facing").equals("east")
                && lit.getCompound("Properties").getString("broken").equals("false"), "the cage lamp is the incandescent spotlight: " + lit);
    }

    private static boolean chestHolds(CompoundTag chest, String item, int count) {
        if (chest == null) return false;
        int n = 0;
        for (Tag t : chest.getList("Items", Tag.TAG_COMPOUND))
            if (((CompoundTag) t).getString("id").equals(item)) n += PortStack.read((CompoundTag) t).count();
        return n == count;
    }

    private static ItemStack convert(GameTestHelper helper, TableCtx ctx, CompoundTag saved) {
        CompoundTag out = ctx.stack(saved, "decision");
        return out == null ? ItemStack.EMPTY : PortStacks.read(out, helper.getLevel().registryAccess());
    }

    private static int parked(TableCtx ctx, String where) {
        int n = 0;
        for (Tag t : ctx.parking.records()) if (((CompoundTag) t).getString("where").startsWith(where)) n++;
        return n;
    }

    private static CompoundTag state(String name, String... props) {
        CompoundTag state = new CompoundTag();
        state.putString("Name", name);
        CompoundTag p = new CompoundTag();
        for (int i = 0; i + 1 < props.length; i += 2) p.putString(props[i], props[i + 1]);
        if (!p.isEmpty()) state.put("Properties", p);
        return state;
    }

    /** One chunk at the origin holding the given blocks in the section of y 64. */
    private static CompoundTag chunk(Map<BlockPos, CompoundTag> blocks) {
        CompoundTag states = new CompoundTag();
        ListTag palette = new ListTag();
        palette.add(state("minecraft:air"));
        states.put("palette", palette);
        PackedSection packed = new PackedSection(states);
        blocks.forEach((pos, state) -> {
            packed.palette.add(state);
            packed.index[PackedSection.indexOf(pos.getX(), pos.getY(), pos.getZ())] = packed.palette.size() - 1;
        });
        packed.store(states);
        CompoundTag section = new CompoundTag();
        section.putByte("Y", (byte) 4);
        section.put("block_states", states);
        ListTag sections = new ListTag();
        sections.add(section);
        CompoundTag chunk = new CompoundTag();
        chunk.putInt("xPos", 0);
        chunk.putInt("zPos", 0);
        chunk.put("sections", sections);
        chunk.put("block_entities", new ListTag());
        return chunk;
    }

    private static CompoundTag entry(CompoundTag chunk, BlockPos pos) {
        CompoundTag section = chunk.getList("sections", Tag.TAG_COMPOUND).getCompound(0);
        PackedSection packed = new PackedSection(section.getCompound("block_states"));
        return packed.palette.getCompound(packed.index[PackedSection.indexOf(pos.getX(), pos.getY(), pos.getZ())]);
    }

    private static String name(CompoundTag chunk, BlockPos pos) {
        return entry(chunk, pos).getString("Name");
    }
}
