package com.hbm.gametest.portimport.rebirth;

import com.hbm.api.energymk2.IBatteryItem;
import com.hbm.api.energymk2.IEnergyHandlerMK2;
import com.hbm.api.fluidmk2.IFluidUserMK2;
import com.hbm.blocks.multiblock.BlockMultiblockCore;
import com.hbm.blocks.multiblock.ImportedCells;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import com.hbm.items.ModDataComponents;
import com.hbm.items.machine.ItemRBMKRod;
import com.hbm.portimport.engine.PackedSection;
import com.hbm.portimport.source.rebirth.RebirthChunks;
import com.hbm.portimport.source.rebirth.RebirthSource;
import com.hbm.portimport.target.Continuum;
import com.hbm.portimport.toolkit.BlockTable;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.portimport.toolkit.Tsv;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.golem.core.world.ItemStacks;
import java.io.IOException;
import java.math.BigInteger;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Real Rebirth data cut from the fixture worlds Rebirth's own server saved ({@code port-tools/port_import/rebirth_samples.py}):
 * one block entity of every type, every item data form, and the cells of every multiblock Rebirth placed.
 */
final class RebirthSampleTests {
    static final String SAMPLES = "/hbm/gametest/portimport/rebirth/";
    static final RebirthSource SOURCE = new RebirthSource();

    private RebirthSampleTests() {}

    static CompoundTag parse(String snbt) {
        try {
            return TagParser.parseTag(snbt);
        } catch (CommandSyntaxException e) {
            throw new IllegalArgumentException(snbt, e);
        }
    }

    /** A converting context over a scratch world; parks stay in memory, in its parking records. */
    static TableCtx context(GameTestHelper helper, Path world) throws IOException {
        TableCtx ctx = SOURCE.context(world, helper.getLevel().getServer());
        ctx.portVersion = "0.5.6beta";
        return ctx;
    }

    static int parked(TableCtx ctx, String kind, String where) {
        int n = 0;
        for (Tag t : ctx.parking.records()) {
            CompoundTag r = (CompoundTag) t;
            if (r.getString("kind").equals(kind) && r.getString("where").startsWith(where)) n++;
        }
        return n;
    }

    /** One chunk at the origin holding {@code state} at {@code pos} with {@code be}, converted by Rebirth's chunks. */
    static CompoundTag convertOne(TableCtx ctx, CompoundTag state, CompoundTag be, BlockPos pos) {
        CompoundTag chunk = new CompoundTag();
        chunk.putInt("xPos", pos.getX() >> 4);
        chunk.putInt("zPos", pos.getZ() >> 4);
        CompoundTag states = new CompoundTag();
        ListTag palette = new ListTag();
        CompoundTag air = new CompoundTag();
        air.putString("Name", "minecraft:air");
        palette.add(air);
        palette.add(state.copy());
        states.put("palette", palette);
        PackedSection packed = new PackedSection(states);
        packed.index[PackedSection.indexOf(pos.getX(), pos.getY(), pos.getZ())] = 1;
        packed.store(states);
        CompoundTag section = new CompoundTag();
        section.putByte("Y", (byte) (pos.getY() >> 4));
        section.put("block_states", states);
        ListTag sections = new ListTag();
        sections.add(section);
        chunk.put("sections", sections);
        ListTag bes = new ListTag();
        CompoundTag copy = be.copy();
        copy.putInt("x", pos.getX());
        copy.putInt("y", pos.getY());
        copy.putInt("z", pos.getZ());
        bes.add(copy);
        chunk.put("block_entities", bes);
        CompoundTag out = new RebirthChunks().convert(ctx, "minecraft:overworld", chunk);
        return out == null ? chunk : out;
    }

    /**
     * Every Rebirth block entity type: it becomes the block entity Continuum's converted block makes, or it is parked;
     * never both and never neither. The fields Continuum did not keep go to {@code rebirth-be-audit.tsv}.
     */
    static void everyBlockEntity(GameTestHelper helper) {
        Path world = null;
        List<String> problems = new ArrayList<>();
        List<String> audit = new ArrayList<>();
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            BlockPos pos = new BlockPos(1, 64, 1);
            int converted = 0;
            for (String[] row : Tsv.read(SAMPLES + "blocks.tsv", 3)) {
                CompoundTag state = parse(row[1]);
                CompoundTag be = parse(row[2]);
                int before = ctx.parking.records().size();
                long unchecked = ctx.report.get("block entities not checked");
                long empty = ctx.report.get("block entities with nothing to keep dropped");
                CompoundTag out = convertOne(ctx, state, be, pos);
                boolean checked = ctx.report.get("block entities not checked") == unchecked;
                ListTag kept = out.getList("block_entities", Tag.TAG_COMPOUND);
                BlockTable.Result result = ctx.tables.blocks.convert(state);
                String expected = result.action() == BlockTable.Action.MAP || result.action() == BlockTable.Action.CORE
                        ? Continuum.blockEntityType(result.state().getString("Name"), result.state().getCompound("Properties")) : null;
                boolean parkedWhole = false;
                List<String> fields = new ArrayList<>();
                for (int i = before; i < ctx.parking.records().size(); i++) {
                    CompoundTag r = ctx.parking.records().getCompound(i);
                    if (r.getString("kind").equals("block_entity") || r.getString("kind").equals("block")) parkedWhole = true;
                    else fields.add(r.getString("kind") + ":" + r.getString("where").replace(" 1,64,1", ""));
                }
                boolean done = !kept.isEmpty();
                if (row[0].endsWith(":multiblock_dummy")) {
                    if (done || parkedWhole) problems.add("a filler cell's block entity is kept: " + kept);
                    continue;
                }
                // a block entity holding nothing but its place, on a block that makes none, has nothing to park
                if (ctx.report.get("block entities with nothing to keep dropped") > empty) parkedWhole = true;
                if (done == parkedWhole) problems.add(row[0] + (done ? " converted and parked" : " neither converted nor parked"));
                if (done && expected != null && !expected.equals(kept.getCompound(0).getString("id")))
                    problems.add(row[0] + " became " + kept.getCompound(0).getString("id") + ", not " + expected);
                if (done) {
                    converted++;
                    BlockEntity loaded = BlockEntity.loadStatic(pos, Continuum.state(result.state()), kept.getCompound(0).copy());
                    conserved(ctx, row[0], be, kept.getCompound(0), loaded, fields, problems);
                }
                audit.add(row[0] + "\t" + (done ? kept.getCompound(0).getString("id") : "parked") + "\t" + (checked ? "checked" : "unchecked")
                        + "\t" + String.join(" ", fields));
            }
            Files.write(Path.of("rebirth-be-audit.tsv"), audit);
            helper.assertTrue(problems.isEmpty(), problems.toString());
            helper.assertTrue(converted > 250, "most block entity types convert: " + converted);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    /**
     * What a converted block entity must still hold: each stack of the port's inventory is in Continuum's or parked;
     * each filled {@code hbm_fluids} tank is Continuum's tank of the same index with the same fluid and amount, or parked;
     * stored energy is the machine's own power or parked.
     */
    private static void conserved(TableCtx ctx, String id, CompoundTag port, CompoundTag out, BlockEntity loaded, List<String> parks, List<String> problems) {
        int stacks = port.get("rod") instanceof CompoundTag rod && rod.contains("id") ? 1 : 0;
        for (String key : List.of("items", "Items", "Inventory", "inventory", "heaterItems", "outgasserItems")) {
            Tag t = port.get(key);
            if (t instanceof CompoundTag c) t = c.contains("items") ? c.get("items") : c.get("Items");
            if (t instanceof ListTag l) stacks = Math.max(stacks, l.size() + (port.contains("rod") ? 1 : 0));
        }
        int kept = 0;
        for (String key : List.of("inventory", "Items", "items")) {
            Tag t = out.get(key);
            if (t instanceof CompoundTag c) t = c.get("Items");
            if (t instanceof ListTag l) kept += l.size();
        }
        long parkedStacks = parks.stream().filter(p -> p.startsWith("stack:")).count();
        if (stacks != kept + parkedStacks) problems.add(id + ": " + stacks + " stack(s) in, " + kept + " kept, " + parkedStacks + " parked");
        CompoundTag fluids = port.getCompound("hbm_fluids");
        FluidTankNTM[] tanks = loaded instanceof IFluidUserMK2 user ? user.getAllTanks() : new FluidTankNTM[0];
        // an RBMK column's hbm_fluids lists every column type's tanks; its own keys hold the ones it uses
        boolean checked = tanks.length > 0 && !id.endsWith(":rbmk_column");
        // tanks the port also saved under 1.7's own keys load by name: those need only some tank of theirs, the rest their index
        boolean ownKeys = port.getAllKeys().stream().anyMatch(k -> k.endsWith("_type") || k.endsWith("_max"));
        List<FluidTankNTM> unclaimed = new ArrayList<>(Arrays.asList(tanks));
        for (int i = 0; checked && fluids.contains("tank_" + i); i++) {
            String key = "tank_" + i;
            int fill = fluids.getInt(key);
            if (fill <= 0) continue;
            String fluid = expectedFluid(ctx, fluids.get(key + "_type"), fluids.get(key + "_type_id"));
            boolean parked = parks.stream().anyMatch(p -> p.startsWith("tank:") && p.contains("hbm_fluids." + key));
            FluidTankNTM tank = i < tanks.length ? tanks[i] : null;
            boolean same = tank != null && fluid != null && tank.getTankType().getRegistryName().equals(fluid)
                    && tank.getFill() == Math.min(fill, tank.getMaxFill());
            if (!same && ownKeys && fluid != null) {
                FluidTankNTM named = unclaimed.stream().filter(t -> t != null && t.getTankType().getRegistryName().equals(fluid)
                        && t.getFill() == Math.min(fill, t.getMaxFill())).findFirst().orElse(null);
                same = unclaimed.remove(named);
            } else if (same) {
                unclaimed.remove(tank);
            }
            if (!same && !parked)
                problems.add(id + ": hbm_fluids." + key + " " + fluid + " " + fill + " is in tank " + i + " as "
                        + (tank == null ? "nothing" : tank.getTankType().getRegistryName() + " " + tank.getFill()) + ", not parked");
        }
        long power = Math.max(port.getCompound("Energy").getLong("Power"), port.getLong("power"));
        boolean energyParked = parks.stream().anyMatch(p -> p.endsWith(" Energy") || p.endsWith(" power"));
        // the REDD saves its big-integer charge as decimal digits
        boolean energyKept = out.get("power") instanceof StringTag s && s.getAsString().matches("\\d+") && new BigInteger(s.getAsString()).longValue() >= power
                || loaded instanceof IEnergyHandlerMK2 energy && energy.getPower() == Math.min(power, energy.getMaxPower())
                && (power <= energy.getMaxPower() || energyParked);
        if (power > 0 && !energyKept && !energyParked) problems.add(id + ": " + power + " HE in, " + (loaded instanceof IEnergyHandlerMK2 e ? e.getPower() : "no power") + " kept, none parked");
    }

    /** The Continuum fluid a Rebirth tank type names: its table row, else 1.7's own number or name. */
    private static @Nullable String expectedFluid(TableCtx ctx, @Nullable Tag type, @Nullable Tag typeId) {
        String name = null;
        if (type instanceof NumericTag n) name = ctx.tables.fluids.byId(ctx.portVersion, n.getAsInt());
        else if (type instanceof StringTag s) name = ctx.tables.fluids.byName(s.getAsString());
        if (name == null && typeId instanceof NumericTag n) name = ctx.tables.fluids.byId(ctx.portVersion, n.getAsInt());
        if (name != null) return name.equals("park") ? null : name;
        Tag number = type instanceof NumericTag ? type : typeId;
        if (number instanceof NumericTag n) return n.getAsInt() < 0 || n.getAsInt() > 156 ? null : Fluids.byLegacyId(n.getAsInt()).getRegistryName();
        return type instanceof StringTag s ? Fluids.fromName(s.getAsString()).getRegistryName() : null;
    }

    /** Fields Rebirth saves as 1.7's numbers, and a crane's sides that move from its block entity into the state. */
    static void legacyFields(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            BlockPos pos = new BlockPos(1, 64, 1);
            CompoundTag crane = convertOne(ctx, parse("{Name:\"hbm_ntm_rebirth:crane_inserter\",Properties:{facing:\"north\"}}"),
                    parse("{id:\"hbm_ntm_rebirth:crane_logistics\",inputSide:5b,CraneOutputOverride:0b,destroyer:1b,items:[]}"), pos);
            CompoundTag craneState = RebirthWorldTests.states(crane).get(pos);
            helper.assertTrue("east".equals(craneState.getCompound("Properties").getString("input"))
                    && "down".equals(craneState.getCompound("Properties").getString("output")), "a crane keeps its input side and output override: " + craneState);
            helper.assertTrue(blockEntity(crane).getBoolean("destroyer"), "the inserter keeps its destroyer setting: " + blockEntity(crane));
            CompoundTag redd = blockEntity(convertOne(ctx, parse("{Name:\"hbm_ntm_rebirth:machine_battery_redd\",Properties:{facing:\"north\"}}"),
                    parse("{id:\"hbm_ntm_rebirth:battery_redd\",power:[B;1b,0b,0b,0b,0b,0b,0b,0b,0b],priority:3b,items:[]}"), pos));
            helper.assertTrue("18446744073709551616".equals(redd.getString("power")) && "HIGH".equalsIgnoreCase(redd.getString("priority")),
                    "the REDD keeps a charge past a long and its priority by name: " + redd);
            CompoundTag cent = blockEntity(convertOne(ctx, parse("{Name:\"hbm_ntm_rebirth:machine_gascent\",Properties:{facing:\"north\"}}"),
                    parse("{id:\"hbm_ntm_rebirth:gas_cent\",inputTank:4000,inputTank_max:8000,inputTank_type:\"NUF6\",outputTank:2000,outputTank_max:8000,"
                            + "outputTank_type:\"LEUF6\",tank:1000,tank_max:2000,tank_type:29,items:[]}"), pos));
            helper.assertTrue(cent.getInt("inputTank") == 4000 && "NUF6".equals(cent.getString("inputTank_type")) && cent.getInt("outputTank") == 2000,
                    "the gas centrifuge keeps its hexafluoride stages: " + cent);
            CompoundTag teleporter = blockEntity(convertOne(ctx, parse("{Name:\"hbm_ntm_rebirth:machine_teleporter\"}"),
                    parse("{id:\"hbm_ntm_rebirth:teleporter\",x1:10,y1:64,z1:-5,dim:-1,power:100L}"), pos));
            helper.assertTrue(teleporter.toString().contains("minecraft:the_nether") && teleporter.toString().contains("-5"),
                    "the teleporter keeps its target in the Nether: " + teleporter);
            CompoundTag pump = blockEntity(convertOne(ctx, parse("{Name:\"hbm_ntm_rebirth:fluid_pump\",Properties:{facing:\"north\"}}"),
                    parse("{id:\"hbm_ntm_rebirth:fluid_pump\",p:3b,buffer:100,t:0,t_max:100,t_type:0}"), pos));
            helper.assertTrue("HIGH".equalsIgnoreCase(pump.getString("p")), "the fluid pump keeps its priority by name: " + pump);
            helper.assertTrue(parked(ctx, "block_entity_field", "minecraft:overworld 1,64,1 power") == 0
                    && parked(ctx, "tank", "minecraft:overworld 1,64,1") == 0, "nothing of these is parked: " + ctx.parking.records());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    private static CompoundTag blockEntity(CompoundTag chunk) {
        return chunk.getList("block_entities", Tag.TAG_COMPOUND).getCompound(0);
    }

    /** Every item data form of the items fixture converts, or is parked with its data; nothing is lost silently. */
    static void everyItemForm(GameTestHelper helper) {
        Path world = null;
        List<String> problems = new ArrayList<>();
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, helper.getLevel().registryAccess());
            int n = 0;
            for (String[] row : Tsv.read(SAMPLES + "forms.tsv", 1)) {
                CompoundTag saved = parse(row[0]);
                int before = ctx.parking.records().size();
                CompoundTag out = ctx.stack(saved.copy(), "form " + n++);
                int parks = ctx.parking.records().size() - before;
                if (out == null && parks == 0) problems.add("lost: " + row[0]);
                if (out != null && ItemStacks.optionalCodec().parse(ops, out).result().map(ItemStack::isEmpty).orElse(true))
                    problems.add("unreadable: " + out);
            }
            helper.assertTrue(problems.isEmpty(), problems.size() + " form(s): " + problems);

            ItemStack battery = decode(ops, ctx.stack(parse("{Count:1b,id:\"hbm_ntm_rebirth:battery_lithium\",tag:{charge:60000000L}}"), "battery"));
            helper.assertTrue(battery.getItem() instanceof IBatteryItem item && item.getCharge(battery) == 60000000L, "a battery keeps its charge: " + battery);
            ItemStack canister = decode(ops, ctx.stack(parse("{Count:1b,id:\"hbm_ntm_rebirth:canister_full\",tag:{hbm_fluid:\"DIESEL\",hbm_fluid_amount:1000,hbm_fluid_pressure:0}}"), "canister"));
            helper.assertTrue(ModDataComponents.fluid(canister) == Fluids.DIESEL, "a canister keeps its fluid: " + canister);
            ItemStack legacy = decode(ops, ctx.stack(parse("{Count:1b,id:\"hbm_ntm_rebirth:canister_full\",tag:{fill:500,pressure:0,type:10}}"), "legacy canister"));
            helper.assertTrue(ModDataComponents.fluid(legacy) == Fluids.OIL, "an older canister's 1.7 fluid number reads: " + legacy);
            ItemStack rod = decode(ops, ctx.stack(parse("{Count:1b,id:\"hbm_ntm_rebirth:rbmk_fuel_ueu\",tag:{yield:1000.0d,xenon:12.5d,core:300.0d,hull:200.0d}}"), "rod"));
            helper.assertTrue(ItemRBMKRod.getYield(rod) == 1000.0 && ItemRBMKRod.getCoreHeat(rod) == 300.0, "an RBMK rod keeps its depletion and heat: " + rod);
            CompoundTag crate = ctx.stack(parse("{Count:1b,id:\"hbm_ntm_rebirth:crate_iron\",tag:{slot3:{id:\"hbm_ntm_rebirth:ingot_steel\",Count:7b},lock:0}}"), "crate");
            ListTag crateItems = crate.getCompound("tag").getCompound("BlockEntityTag").getCompound("inventory").getList("Items", Tag.TAG_COMPOUND);
            helper.assertTrue(crateItems.size() == 1 && crateItems.getCompound(0).getString("id").equals("hbm:ingot_steel") && crateItems.getCompound(0).getByte("Slot") == 3,
                    "a crate's contents ride its item in Continuum's block entity data: " + crate);
            ItemStack armor = decode(ops, ctx.stack(parse("{Count:1b,id:\"hbm_ntm_rebirth:ajr_plate\",tag:{ntm_armor_mods:{mod_slot_5:{Count:1b,id:\"hbm_ntm_rebirth:cladding_rubber\"}}}}"), "armor"));
            helper.assertTrue(ModDataComponents.ARMOR_MODS.get(armor).map(c -> c.copies().get(5).getItem().toString().contains("cladding_rubber")).orElse(false),
                    "armor mods keep their slot: " + armor);
            CompoundTag shulker = parse("{Count:1b,id:\"minecraft:shulker_box\",tag:{BlockEntityTag:{Items:[{Slot:0b,id:\"hbm_ntm_rebirth:ingot_steel\",Count:3b}]}}}");
            ctx.stack(shulker, "shulker");
            helper.assertTrue(shulker.toString().contains("hbm:ingot_steel") && !shulker.toString().contains("hbm_ntm_rebirth"),
                    "stacks inside a vanilla shulker box convert: " + shulker);
            CompoundTag ore = ctx.stack(parse("{Count:1b,id:\"hbm_ntm_rebirth:bedrock_ore\",tag:{grade:\"primary_sulfuric\",type:\"heavy\"}}"), "ore");
            helper.assertTrue("hbm:bedrock_ore_primary_sulfuric_heavy".equals(ore.getString("id")) && parked(ctx, "stack_data", "ore") == 0,
                    "a bedrock ore's grade and type pick Continuum's item: " + ore);
            ItemStack designator = decode(ops, ctx.stack(parse("{Count:1b,id:\"hbm_ntm_rebirth:designator\",tag:{xCoord:1948,zCoord:-2000}}"), "designator"));
            helper.assertTrue(ModDataComponents.DESIGNATOR_X.getOr(designator, 0) == 1948 && ModDataComponents.DESIGNATOR_Z.getOr(designator, 0) == -2000,
                    "a designator keeps its target: " + designator);
            CompoundTag named = ctx.stack(parse("{Count:1b,id:\"hbm_ntm_rebirth:ingot_steel\",tag:{display:{Name:'{\"text\":\"Bob\"}'},Enchantments:[{id:\"minecraft:mending\",lvl:1s}]}}"), "named");
            helper.assertTrue(named.getCompound("tag").contains("display") && named.getCompound("tag").contains("Enchantments"), "vanilla data stays: " + named);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    static ItemStack decode(RegistryOps<Tag> ops, CompoundTag saved) {
        return ItemStacks.optionalCodec().parse(ops, saved).result().orElse(ItemStack.EMPTY);
    }

    /**
     * Each multiblock Rebirth placed: Continuum's footprint of the converted core, facing as converted, covers every
     * filler cell Rebirth placed, so the rebuild puts back the machine the player built.
     */
    static void footprints(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        Map<String, Integer> checked = new TreeMap<>();
        for (String[] row : Tsv.read(SAMPLES + "footprints.tsv", 2)) {
            CompoundTag port = parse(row[0]);
            BlockTable.Result result = SOURCE.tables().blocks.convert(port);
            if (result.action() != BlockTable.Action.CORE) {
                problems.add(port.getString("Name") + " is not a converted core but " + result.action());
                continue;
            }
            BlockState state = Continuum.state(result.state());
            if (!(state.getBlock() instanceof BlockMultiblockCore machine)) continue;
            Set<Long> cells = new HashSet<>();
            for (BlockPos p : ImportedCells.footprint(machine, BlockPos.ZERO, state.getValue(BlockMultiblockCore.FACING), 4).keySet()) cells.add(p.asLong());
            List<String> outside = new ArrayList<>();
            for (String off : row[1].split(";")) {
                String[] xyz = off.split(",");
                BlockPos p = new BlockPos(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]));
                if (!cells.contains(p.asLong())) outside.add(off);
            }
            // Rebirth's crane console reaches one row deeper than 1.7's; the rebuilt console is 1.7's shape
            if (port.getString("Name").endsWith(":rbmk_crane_console") && outside.size() == 3) outside.clear();
            if (!outside.isEmpty()) {
                List<String> theirs = new ArrayList<>();
                for (long c : cells) theirs.add(BlockPos.of(c).toShortString());
                problems.add(port + " -> " + result.state() + ": Rebirth cells " + outside + " are outside Continuum's " + theirs);
            }
            checked.put(port.getString("Name"), cells.size());
        }
        helper.assertTrue(problems.isEmpty(), problems.size() + " multiblock(s): " + problems);
        helper.assertTrue(checked.size() > 50, "the multiblocks were checked: " + checked.keySet());
        helper.succeed();
    }
}
