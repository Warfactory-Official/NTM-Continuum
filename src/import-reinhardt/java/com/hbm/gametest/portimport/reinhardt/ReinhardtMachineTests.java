package com.hbm.gametest.portimport.reinhardt;

import com.hbm.api.energymk2.IBatteryItem;
import com.hbm.api.fluidmk2.IFluidStandardReceiverMK2;
import com.hbm.api.fluidmk2.IFluidStandardSenderMK2;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.blocks.generic.BlockDynamicSlag;
import com.hbm.inventory.material.Mats;
import com.hbm.items.ModRtgContent;
import com.hbm.items.machine.ItemICFPellet;
import com.hbm.portimport.engine.ImportState;
import com.hbm.portimport.source.reinhardt.ReinhardtCtx;
import com.hbm.portimport.target.Continuum;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.tileentity.machine.TileEntityCrucible;
import com.hbm.tileentity.machine.TileEntityFoundryBase;
import com.hbm.tileentity.machine.TileEntityFoundryOutlet;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import static com.hbm.gametest.portimport.reinhardt.ReinhardtImportGameTests.data;
import static com.hbm.gametest.portimport.reinhardt.ReinhardtImportGameTests.source;

/** Single block entities and stacks through the Reinhardt mappers: tank roles, stacks under names, molten metal, charges. */
final class ReinhardtMachineTests {
    private static final String NS = PortWorld.NS;
    private static final BlockPos AT = BlockPos.ZERO;

    private ReinhardtMachineTests() {}

    private static ReinhardtCtx context(GameTestHelper helper, Path world) throws IOException {
        TableCtx ctx = source().context(world, helper.getLevel().getServer());
        source().prepare(ImportState.create(world, source().names(), "1.0.0-R26120201", 0, "test"), ctx);
        return (ReinhardtCtx) ctx;
    }

    /** The port's block entity through its mapper, loaded back by Continuum. */
    private static BlockEntity convert(GameTestHelper helper, ReinhardtCtx ctx, String portType, String block, CompoundTag port) {
        port.putString("id", NS + portType);
        port.putInt("x", AT.getX());
        port.putInt("y", AT.getY());
        port.putInt("z", AT.getZ());
        CompoundTag state = data("Name", block);
        CompoundTag out = ctx.tables.mappers.get(NS + portType).map(port, block, state, ctx, "test " + portType + "|");
        helper.assertTrue(out != null, portType + " converts");
        return BlockEntity.loadStatic(AT, Continuum.state(state), out, helper.getLevel().registryAccess());
    }

    private static List<String> parked(TableCtx ctx, String where) {
        List<String> out = new ArrayList<>();
        for (Tag t : ctx.parking.records()) {
            CompoundTag r = (CompoundTag) t;
            if (r.getString("where").startsWith(where)) out.add(r.getString("kind") + " " + r.getString("where") + " " + r.get("nbt"));
        }
        return out;
    }

    private static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    /** InputTank and OutputTank keep their role and index, an empty port tank keeping its place too. */
    static void tankRoles(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-reinhardtimport");
            ReinhardtCtx ctx = context(helper, world);
            CompoundTag plant = new CompoundTag();
            plant.put("InputTank0", PortWorld.tank("oxygen", 10800, 24000));
            plant.put("InputTank1", PortWorld.tank("water", 2000, 24000));
            plant.put("InputTank2", PortWorld.tank("none", 0, 24000));
            plant.put("OutputTank0", PortWorld.tank("steam", 17600, 24000));
            BlockEntity be = convert(helper, ctx, "machine_chemical_plant", "hbm:machine_chemical_plant", plant);
            FluidTankNTM[] in = ((IFluidStandardReceiverMK2) be).getReceivingTanks(), out = ((IFluidStandardSenderMK2) be).getSendingTanks();
            helper.assertTrue(in[0].getTankType() == Fluids.OXYGEN && in[0].getFill() == 10800 && in[1].getTankType() == Fluids.WATER
                    && in[1].getFill() == 2000 && in[2].getTankType() == Fluids.NONE, "the inputs keep their places: " + in[0].getTankType() + " "
                    + in[1].getTankType() + " " + in[2].getTankType());
            helper.assertTrue(out[0].getTankType() == Fluids.STEAM && out[0].getFill() == 17600, "the product stays in the first output: "
                    + out[0].getTankType() + " " + out[0].getFill() + " " + parked(ctx, ""));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
        }
        helper.succeed();
    }

    /** Machines that keep single stacks under names, each in 1.7's slot. */
    static void namedStacks(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-reinhardtimport");
            ReinhardtCtx ctx = context(helper, world);
            CompoundTag furnace = new CompoundTag();
            furnace.put("FuelStack", PortWorld.stack("minecraft:coal", 8, null));
            furnace.put("UpperInput", PortWorld.stack("minecraft:iron_ingot", 3, null));
            furnace.put("LowerInput", new CompoundTag());
            furnace.put("Output", PortWorld.stack("minecraft:gold_ingot", 4, null));
            furnace.put("Byproduct", PortWorld.stack("minecraft:flint", 2, null));
            Container f = (Container) convert(helper, ctx, "machine_blast_furnace", "hbm:machine_blast_furnace", furnace);
            helper.assertTrue(id(f.getItem(0)).equals("minecraft:coal") && f.getItem(0).getCount() == 8 && id(f.getItem(1)).equals("minecraft:iron_ingot")
                    && f.getItem(2).isEmpty() && id(f.getItem(3)).equals("minecraft:gold_ingot") && id(f.getItem(4)).equals("minecraft:flint"),
                    "the blast furnace keeps fuel, inputs, output and byproduct: " + parked(ctx, ""));

            CompoundTag casting = new CompoundTag();
            casting.put("Mold", PortWorld.stack("minecraft:stick", 1, null));
            casting.put("Output", PortWorld.stack("minecraft:iron_ingot", 1, null));
            Container c = (Container) convert(helper, ctx, "foundry_casting", "hbm:foundry_basin", casting);
            helper.assertTrue(id(c.getItem(0)).equals("minecraft:stick") && id(c.getItem(1)).equals("minecraft:iron_ingot"), "the basin keeps its mold and cast");

            CompoundTag firebox = new CompoundTag();
            firebox.putString("Kind", "firebox");
            firebox.put("FuelA", PortWorld.stack("minecraft:coal", 5, null));
            firebox.put("FuelB", PortWorld.stack("minecraft:charcoal", 6, null));
            Container fb = (Container) convert(helper, ctx, "heater", "hbm:heater_firebox", firebox);
            helper.assertTrue(fb.getItem(0).getCount() == 5 && fb.getItem(1).getCount() == 6, "the firebox keeps both fuels");

            CompoundTag heatex = new CompoundTag();
            heatex.putString("Kind", "heatex");
            heatex.put("FluidIdentifier", PortWorld.stack("minecraft:paper", 1, null));
            Container hx = (Container) convert(helper, ctx, "heater", "hbm:heater_heatex", heatex);
            helper.assertTrue(id(hx.getItem(0)).equals("minecraft:paper"), "the heat exchanger keeps its identifier");

            CompoundTag press = new CompoundTag();
            press.put("Stamp", PortWorld.stack("minecraft:iron_ingot", 1, null));
            Container p = (Container) convert(helper, ctx, "machine_conveyor_press", "hbm:machine_conveyor_press", press);
            helper.assertTrue(id(p.getItem(0)).equals("minecraft:iron_ingot"), "the conveyor press keeps its stamp");
            List<String> stacks = parked(ctx, "").stream().filter(r -> r.contains("Stack") || r.contains("Input") || r.contains("Fuel")
                    || r.contains("Mold") || r.contains("Stamp") || r.contains("Identifier") || r.contains("Byproduct")).toList();
            helper.assertTrue(stacks.isEmpty(), "no named stack is parked: " + stacks);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
        }
        helper.succeed();
    }

    /** A foundry block's molten metal keeps its material; an amount whose material Continuum lacks is never taken alone. */
    static void foundryMetal(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-reinhardtimport");
            ReinhardtCtx ctx = context(helper, world);
            CompoundTag tank = new CompoundTag();
            tank.putString("Type", "steel");
            tank.putInt("Amount", 648);
            TileEntityFoundryBase t = (TileEntityFoundryBase) convert(helper, ctx, "foundry_tank", "hbm:foundry_tank", tank);
            helper.assertTrue(t.type == Mats.byName("steel") && t.amount == 648, "the tank keeps 648 of steel: " + t.type + " " + t.amount);
            CompoundTag basin = new CompoundTag();
            basin.putString("Type", "steel");
            basin.putInt("Amount", 144);
            TileEntityFoundryBase b = (TileEntityFoundryBase) convert(helper, ctx, "foundry_casting", "hbm:foundry_basin", basin);
            helper.assertTrue(b.type == Mats.byName("steel") && b.amount == 144, "the basin keeps 144 of steel: " + b.type + " " + b.amount);
            CompoundTag unknown = new CompoundTag();
            unknown.putString("Type", "no_such_metal");
            unknown.putInt("Amount", 72);
            TileEntityFoundryBase u = (TileEntityFoundryBase) convert(helper, ctx, "foundry_tank", "hbm:foundry_tank", unknown);
            helper.assertTrue(u.type == null && u.amount == 0 && parked(ctx, "test foundry_tank|").stream().anyMatch(r -> r.contains("no_such_metal") && r.contains("72")),
                    "an unknown material and its amount stay in the leftovers together: " + u.amount + " " + parked(ctx, ""));

            // the port's names for Ra-226 and Gh-336
            CompoundTag channel = new CompoundTag();
            channel.putString("Type", "ghiorsium");
            channel.putInt("Amount", 144);
            channel.putString("Filter", "radium");
            TileEntityFoundryBase c = (TileEntityFoundryBase) convert(helper, ctx, "foundry_flow", "hbm:foundry_outlet", channel);
            helper.assertTrue(c.type == Mats.byName("gh336") && c.amount == 144 && ((TileEntityFoundryOutlet) c).filter == Mats.byName("ra226"),
                    "the outlet keeps 144 of Gh-336 and its Ra-226 filter: " + c.type + " " + c.amount);
            CompoundTag molten = new CompoundTag();
            molten.putString("material", "radium");
            molten.putInt("amount", 72);
            CompoundTag crucibleTag = new CompoundTag();
            crucibleTag.put("RecipeStack", new ListTag());
            crucibleTag.getList("RecipeStack", Tag.TAG_COMPOUND).add(molten);
            TileEntityCrucible crucible = (TileEntityCrucible) convert(helper, ctx, "machine_crucible", "hbm:machine_crucible", crucibleTag);
            helper.assertTrue(crucible.recipeStack.size() == 1 && crucible.recipeStack.get(0).material == Mats.byName("ra226")
                    && crucible.recipeStack.get(0).amount == 72, "the crucible keeps 72 of Ra-226: " + crucible.recipeStack);
            CompoundTag slag = new CompoundTag();
            slag.putString("material", "ghiorsium");
            slag.putInt("material_id", 12836);
            slag.putInt("amount", 216);
            BlockDynamicSlag.TileEntitySlag pile = (BlockDynamicSlag.TileEntitySlag) convert(helper, ctx, "foundry_slag", "hbm:slag", slag);
            helper.assertTrue(pile.mat == Mats.byName("gh336") && pile.amount == 216, "the slag keeps 216 of Gh-336: " + pile.mat + " " + pile.amount);
            helper.assertTrue(parked(ctx, "test foundry_flow|").isEmpty() && parked(ctx, "test machine_crucible|").isEmpty()
                    && parked(ctx, "test foundry_slag|").isEmpty(), "nothing of the isotopes is parked: " + parked(ctx, ""));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
        }
        helper.succeed();
    }

    /**
     * An energy core that never saved a charge is full in the port and stays full; HE past a pack's capacity is parked;
     * a compass pointing at a body follows it to NTM: Space whether or not this run converts the body.
     */
    static void chargesAndCompasses(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-reinhardtimport");
            ReinhardtCtx ctx = context(helper, world);
            ItemStack core = ctx.item(PortWorld.stack(NS + "energy_core", 1, null), "test core");
            helper.assertTrue(core.getItem() instanceof IBatteryItem b && b.getCharge(core) == 10_000_000L, "an energy core with no charge key is full: " + core);
            CompoundTag over = data("variant", "battery_lithium");
            over.putLong("charge", 1_000_000_000_000L);
            ItemStack pack = ctx.item(PortWorld.stack(NS + "battery_pack", 1, over, -1), "test overcharged");
            long max = ((IBatteryItem) pack.getItem()).getMaxCharge(pack);
            helper.assertTrue(((IBatteryItem) pack.getItem()).getCharge(pack) == max
                    && parked(ctx, "test overcharged").stream().anyMatch(r -> r.contains(String.valueOf(1_000_000_000_000L - max))),
                    "HE past the pack's capacity is parked: " + parked(ctx, "test overcharged"));

            CompoundTag target = data("dimension", NS + "mun");
            target.putIntArray("pos", new int[]{10, 64, -20});
            CompoundTag tracker = new CompoundTag();
            tracker.put("target", target);
            tracker.putBoolean("tracked", true);
            CompoundTag components = new CompoundTag();
            components.put("minecraft:lodestone_tracker", tracker);
            CompoundTag compass = ctx.stack(PortWorld.stack("minecraft:compass", 1, components), "test compass");
            String dim = compass.getCompound("components").getCompound("minecraft:lodestone_tracker").getCompound("target").getString("dimension");
            helper.assertTrue("ntmspace:mun".equals(dim), "the compass points at NTM: Space's Mun: " + compass);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
        }
        helper.succeed();
    }

    /** An ICF pellet's burn-up is the ICF pellet's own depletion, not the RTG pellet's. */
    static void icfPelletDepletion(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-reinhardtimport");
            ReinhardtCtx ctx = context(helper, world);
            CompoundTag data = new CompoundTag();
            data.putByte("type1", (byte) 1);
            data.putByte("type2", (byte) 2);
            data.putBoolean("muon", false);
            data.putLong("depletion", 40_000_000_000L);
            ItemStack pellet = ctx.item(PortWorld.stack(NS + "icf_pellet", 1, data, -1), "test icf");
            helper.assertTrue("hbm:icf_pellet".equals(id(pellet)) && ItemICFPellet.getDepletion(pellet) == 40_000_000_000L,
                    "the pellet keeps its depletion: " + pellet);
            helper.assertTrue(!ModRtgContent.PELLET_DEPLETION.has(pellet), "the RTG pellet's depletion is not set: " + pellet);
            helper.assertTrue(parked(ctx, "test icf").isEmpty(), "nothing of the pellet is parked: " + parked(ctx, "test icf"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(world);
        }
        helper.succeed();
    }

    private static void delete(Path folder) {
        if (folder == null || !Files.exists(folder)) return;
        try (Stream<Path> walk = Files.walk(folder)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
        } catch (IOException e) {
            // a temporary folder left behind is the operating system's to clear
        }
    }
}
