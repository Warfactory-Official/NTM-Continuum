package com.hbm.gametest.portimport.modernized;

import static com.hbm.gametest.portimport.modernized.ModernizedFixtures.compound;
import static com.hbm.gametest.portimport.modernized.ModernizedFixtures.handler;
import static com.hbm.gametest.portimport.modernized.ModernizedFixtures.inSlot;
import static com.hbm.gametest.portimport.modernized.ModernizedFixtures.stack;

import com.hbm.api.energymk2.IEnergyHandlerMK2;
import com.hbm.inventory.fluid.FluidStack;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.GasCentrifugeRecipes.PseudoFluidType;
import com.hbm.portimport.source.modernized.ModernizedSource;
import com.hbm.portimport.target.Continuum;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.tileentity.BedrockOreBlockEntity;
import com.hbm.tileentity.machine.TileEntityMachineGasCent;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import dev.golem.core.registry.BlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Single Modernized block entities through their specs: slot maps, energy past capacity, pseudo tanks, deposit acid. */
final class ModernizedMachineTests {
    private static final List<String> MARKERS = List.of("stone", "dirt", "cobblestone", "oak_planks", "sand", "gravel", "flint", "coal",
            "iron_ingot", "gold_ingot", "diamond", "emerald", "redstone", "lapis_lazuli", "quartz", "bone", "string", "feather");

    private ModernizedMachineTests() {}

    private record Layout(String block, String portType, String continuumBlock, int[] to, String... props) {}

    private static int[] turret() {
        int[] to = new int[10];
        for (int i = 0; i < 10; i++) to[i] = i + 1;
        return to;
    }

    /** Each port slot's Continuum slot (-1: parked), from the port's slot constants and 1.7's container layouts. */
    private static List<Layout> layouts() {
        List<Layout> out = new ArrayList<>();
        for (String t : List.of("arty", "chekhov", "friendly", "fritz", "himars", "howard", "jeremy", "maxwell", "richard", "sentry", "tauon"))
            out.add(new Layout("turret_" + t, "turret_" + t + "_be", "hbm:turret_" + t, turret()));
        out.add(new Layout("mining_drill", "mining_drill_be", "hbm:machine_excavator", new int[]{4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 0}, "facing", "north"));
        out.add(new Layout("ore_slopper", "ore_slopper_be", "hbm:machine_ore_slopper", new int[]{2, 3, 4, 5, 6, 7, 8, 0}));
        out.add(new Layout("wood_burner", "wood_burner_be", "hbm:machine_wood_burner", new int[]{0, 1, 5}, "facing", "north"));
        out.add(new Layout("breeder", "breeder", "hbm:machine_reactor", new int[]{0, -1, 1, -1, -1, -1, -1, -1}, "facing", "north"));
        out.add(new Layout("derrick", "derrick_be", "hbm:machine_well", new int[]{0, -1, -1, -1, -1, -1, -1, -1}, "facing", "north"));
        out.add(new Layout("machine_assembler", "machine_assembler_be", "hbm:machine_assembly_machine",
                new int[]{0, 2, 3, -1, -1, 16, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15}, "facing", "north"));
        out.add(new Layout("launch_pad_rusted", "launch_pad_rusted_be", "hbm:launch_pad_rusted", new int[]{0, 1, 2, 3, -1, -1, -1}, "facing", "north"));
        return out;
    }

    private static CompoundTag state(String block, String... props) {
        CompoundTag properties = new CompoundTag();
        for (int i = 0; i + 1 < props.length; i += 2) properties.putString(props[i], props[i + 1]);
        CompoundTag state = compound("Name", block);
        state.put("Properties", properties);
        return state;
    }

    private static CompoundTag portBe(String type, CompoundTag be) {
        be.putString("id", "hbm_m:" + type);
        be.putInt("x", 0);
        be.putInt("y", 0);
        be.putInt("z", 0);
        return be;
    }

    private static int parkedCount(TableCtx ctx, String where, String text) {
        int n = 0;
        for (Tag t : ctx.parking.records()) if (((CompoundTag) t).getString("where").startsWith(where) && t.toString().contains(text)) n++;
        return n;
    }

    /** A marker in every port slot lands in the slot 1.7 keeps that item in, or is parked. */
    static void slotMaps(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-modernizedimport");
            TableCtx ctx = ModernizedImportGameTests.source().context(world, helper.getLevel().getServer());
            List<String> wrong = new ArrayList<>();
            for (Layout layout : layouts()) {
                CompoundTag[] stacks = new CompoundTag[layout.to.length];
                for (int i = 0; i < stacks.length; i++) stacks[i] = inSlot(i, stack("minecraft:" + MARKERS.get(i), 1, null));
                CompoundTag port = portBe(layout.portType, compound());
                port.put("inventory", handler(layout.to.length, stacks));
                String where = "slots " + layout.block + "|";
                CompoundTag out = ModernizedSource.blockEntity(ctx, port, state(layout.continuumBlock, layout.props), where);
                if (out == null) {
                    wrong.add(layout.block + " did not convert");
                    continue;
                }
                Map<Integer, String> kept = new HashMap<>();
                for (Tag t : out.getCompound("inventory").getList("Items", Tag.TAG_COMPOUND))
                    kept.put(((CompoundTag) t).getInt("Slot"), ((CompoundTag) t).getString("id"));
                for (int i = 0; i < layout.to.length; i++) {
                    String marker = "minecraft:" + MARKERS.get(i);
                    boolean ok = layout.to[i] < 0 ? !kept.containsValue(marker) && parkedCount(ctx, where, marker) == 1 : marker.equals(kept.get(layout.to[i]));
                    if (!ok) wrong.add(layout.block + " port slot " + i + " -> " + layout.to[i] + ": " + kept);
                }
            }
            helper.assertTrue(wrong.isEmpty(), "slot maps: " + wrong);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            ModernizedFixtures.delete(world);
        }
        helper.succeed();
    }

    /** A full port mixer holds ten times 1.7's buffer: the machine is full and the rest is parked. */
    static void energyOverCapacity(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-modernizedimport");
            TableCtx ctx = ModernizedImportGameTests.source().context(world, helper.getLevel().getServer());
            CompoundTag state = state("hbm:machine_mixer", "facing", "north");
            CompoundTag out = ModernizedSource.blockEntity(ctx, portBe("mixer_be", compound("energy", 100_000L)), state, "energy|");
            BlockEntity mixer = out == null ? null : BlockEntities.load(BlockPos.ZERO, Continuum.state(state), out, helper.getLevel().registryAccess());
            long max = mixer instanceof IEnergyHandlerMK2 e ? e.getMaxPower() : -1;
            helper.assertTrue(max > 0 && max < 100_000L && ((IEnergyHandlerMK2) mixer).getPower() == max, "the mixer is full, not over: " + out);
            helper.assertTrue(parkedCount(ctx, "energy|", String.valueOf(100_000L - max)) == 1, "the excess is parked");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            ModernizedFixtures.delete(world);
        }
        helper.succeed();
    }

    /** A centrifuge mid-cascade keeps its hexafluoride in both pseudo tanks. */
    static void gasCentrifugePseudoTanks(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-modernizedimport");
            TableCtx ctx = ModernizedImportGameTests.source().context(world, helper.getLevel().getServer());
            CompoundTag state = state("hbm:machine_gascent", "facing", "north");
            CompoundTag port = portBe("gas_centrifuge_be", compound("inputTank_amount", 6000, "inputTank_type", "nuf6",
                    "outputTank_amount", 9000, "outputTank_type", "leuf6"));
            CompoundTag out = ModernizedSource.blockEntity(ctx, port, state, "gascent|");
            BlockEntity loaded = out == null ? null : BlockEntities.load(BlockPos.ZERO, Continuum.state(state), out, helper.getLevel().registryAccess());
            helper.assertTrue(loaded instanceof TileEntityMachineGasCent, "the centrifuge converts: " + out);
            TileEntityMachineGasCent centrifuge = (TileEntityMachineGasCent) loaded;
            helper.assertTrue(centrifuge.inputTank.getTankType() == PseudoFluidType.NUF6 && centrifuge.inputTank.getFill() == 6000,
                    "the input tank keeps 6000 NUF6: " + out);
            int max = centrifuge.outputTank.getMaxFill();
            helper.assertTrue(centrifuge.outputTank.getTankType() == PseudoFluidType.LEUF6 && centrifuge.outputTank.getFill() == max,
                    "the output tank is full of LEUF6: " + out);
            helper.assertTrue(parkedCount(ctx, "gascent|", "outputTank over") == 1 && parkedCount(ctx, "gascent|", "inputTank_amount") == 0,
                    "only the output tank's excess is parked");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            ModernizedFixtures.delete(world);
        }
        helper.succeed();
    }

    /** A deposit that needs sulfuric acid still needs it; one that needs none parks nothing. */
    static void bedrockOreAcid(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-modernizedimport");
            TableCtx ctx = ModernizedImportGameTests.source().context(world, helper.getLevel().getServer());
            CompoundTag state = state("hbm:ore_bedrock_block");
            CompoundTag acid = portBe("ore_bedrock_mineral", compound("acid_type", "hbm_m:sulfuric_acid", "acid_amount", 500, "tier", 2));
            acid.put("resource", stack("minecraft:iron_ingot", 1, null));
            CompoundTag out = ModernizedSource.blockEntity(ctx, acid, state, "acid|");
            BlockEntity loaded = out == null ? null : BlockEntities.load(BlockPos.ZERO, Continuum.state(state), out, helper.getLevel().registryAccess());
            FluidStack need = loaded instanceof BedrockOreBlockEntity ore ? ore.getAcidRequirement() : null;
            helper.assertTrue(need != null && need.type == Fluids.SULFURIC_ACID && need.fill == 500, "the deposit needs 500 mB of sulfuric acid: " + out);
            CompoundTag none = portBe("ore_bedrock_mineral", compound("acid_type", "minecraft:empty", "acid_amount", 0, "tier", 1));
            none.put("resource", stack("minecraft:iron_ingot", 1, null));
            CompoundTag free = ModernizedSource.blockEntity(ctx, none, state, "free|");
            BlockEntity freeOre = free == null ? null : BlockEntities.load(BlockPos.ZERO, Continuum.state(state), free, helper.getLevel().registryAccess());
            helper.assertTrue(freeOre instanceof BedrockOreBlockEntity ore && ore.getAcidRequirement() == null, "a deposit without acid needs none: " + free);
            helper.assertTrue(parkedCount(ctx, "acid|", "acid") == 0 && parkedCount(ctx, "free|", "acid") == 0, "nothing of the acid is parked");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            ModernizedFixtures.delete(world);
        }
        helper.succeed();
    }
}
