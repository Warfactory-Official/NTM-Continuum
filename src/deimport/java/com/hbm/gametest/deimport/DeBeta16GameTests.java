package com.hbm.gametest.deimport;

import com.hbm.Constants;
import com.hbm.deimport.engine.DeCtx;
import com.hbm.deimport.source.de7.BlockEntities;
import com.hbm.deimport.source.de7.BlockStates;
import com.hbm.deimport.source.de7.ChunkConverter;
import com.hbm.deimport.steps.SavedDataStep;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.items.machine.ItemFluidIDMulti;
import com.hbm.delegacy.de7.Entities;
import com.hbm.delegacy.de7.Walker;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.satellites.Satellite;
import dev.golem.core.gametest.GameTests;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

/** Save shapes DE 1.0.0-beta.16 added or changed, built as DE's source writes them. */
@EventBusSubscriber(modid = Constants.MOD_ID)
public final class DeBeta16GameTests {
    static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);

    static {
        TESTS.function("deimport_beta16_block_entities", 20, () -> DeBeta16GameTests::blockEntities);
        TESTS.function("deimport_beta16_stacks_and_states", 20, () -> DeBeta16GameTests::stacksAndStates);
        TESTS.function("deimport_beta16_props_and_satellites", 20, () -> DeBeta16GameTests::propsAndSatellites);
        TESTS.function("deimport_beta16_anchor_links", 20, () -> DeBeta16GameTests::anchorLinks);
        TESTS.function("deimport_beta16_pneumatic_graph_aside", 20, () -> DeBeta16GameTests::pneumaticGraphAside);
    }

    private DeBeta16GameTests() {}

    @SubscribeEvent
    public static void register(RegisterGameTestsEvent event) {
        GameTests.register(event, TESTS);
    }

    private static void blockEntities(GameTestHelper helper) {
        Path world = DeImportGameTests.tempWorld();
        try {
            DeCtx ctx = DeImportGameTests.ctx(world, null);
            Walker walker = new Walker(ctx);

            CompoundTag lambda = DeFixtures.blockEntity("hbm:launchpad_lambda", BlockPos.ZERO);
            lambda.putLong("power", 5000);
            lambda.put("fuel", DeFixtures.tank("hbm:kerosene", 1200, 64000));
            lambda.put("oxidizer", DeFixtures.tank("hbm:peroxide", 700, 64000));
            lambda.put("positions", floats(1F, 2F, 3F, 4F, 5F));
            lambda.putBoolean("erected", true);
            String saved = roundTrip(helper, lambda, "hbm:launchpad_lambda", ctx, walker);
            helper.assertTrue(saved.contains("tank0:1200") && saved.contains("tank1:700") && saved.contains("hbm:kerosene"),
                    "the Lambda pad keeps its fuel and oxidizer: " + saved);
            helper.assertTrue(saved.contains("p2:3.0f") && saved.contains("erected:1b"), "and its strut positions: " + saved);

            CompoundTag flow = DeFixtures.blockEntity("hbm:flow_control_pump", BlockPos.ZERO);
            flow.put("t", DeFixtures.tank("hbm:oil", 50, 400));
            flow.putByte("p", (byte) 3);
            flow.putInt("buffer", 400);
            saved = roundTrip(helper, flow, "hbm:flow_control_pump", ctx, walker);
            helper.assertTrue(saved.contains("p:\"high\"") && saved.contains("buffer:400") && saved.contains("t:50"),
                    "the flow pump's priority is a name: " + saved);

            CompoundTag separator = DeFixtures.blockEntity("hbm:network_separator", BlockPos.ZERO);
            separator.putLong("configuredLimit", 2500);
            separator.putByte("p", (byte) 0);
            saved = roundTrip(helper, separator, "hbm:network_separator", ctx, walker);
            helper.assertTrue(saved.contains("p:\"lowest\"") && saved.contains("configuredLimit:2500L"),
                    "the separator's priority is a name: " + saved);

            CompoundTag relay = DeFixtures.blockEntity("hbm:rtty_relay", BlockPos.ZERO);
            relay.putBoolean("p", true);
            relay.putString("c", "chan");
            relay.putString("e", "a + 1");
            relay.putString("l", "hello 42.5");
            relay.putBoolean("m", true);
            saved = roundTrip(helper, relay, "hbm:radio_torch_relay", ctx, walker);
            helper.assertTrue(saved.contains("l:\"hello 42.5\"") && saved.contains("m:1b") && saved.contains("c:\"chan\""),
                    "the relay keeps its text result and concatenate flag: " + saved);

            CompoundTag pedestal = DeFixtures.blockEntity("hbm:pedestal", BlockPos.ZERO);
            pedestal.putBoolean("bait", true);
            saved = roundTrip(helper, pedestal, "hbm:pedestal", ctx, walker);
            helper.assertTrue(saved.contains("trapped:1b"), "a baited pedestal is trapped: " + saved);

            CompoundTag pump = DeFixtures.blockEntity("hbm:pipe_pump", BlockPos.ZERO);
            pump.putString("type", "hbm:oil");
            saved = roundTrip(helper, pump, "hbm:fluid_pump", ctx, walker);
            helper.assertTrue(saved.contains("buffer:100") && saved.contains("hbm:oil"),
                    "a pump saved with its type only keeps the default buffer: " + saved);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            DeImportGameTests.delete(world);
        }
        helper.succeed();
    }

    private static void stacksAndStates(GameTestHelper helper) {
        Path world = DeImportGameTests.tempWorld();
        try {
            DeCtx ctx = DeImportGameTests.ctx(world, null);
            Walker walker = new Walker(ctx);
            Map<String, String> renamed = Map.of("hbm:nugget_titanium", "hbm:nugget_raw_titanium",
                    "hbm:nugget_strontium", "hbm:nugget_raw_strontium", "hbm:singularity", "hbm:singularity_standard",
                    "hbm:black_hole", "hbm:singularity_bhole");
            for (Map.Entry<String, String> e : renamed.entrySet()) {
                CompoundTag stack = DeFixtures.stack(e.getKey(), 3);
                helper.assertTrue(walker.stacks().convert(stack, "test") && stack.getString("id").equals(e.getValue()),
                        e.getKey() + " becomes " + e.getValue() + ": " + stack);
            }
            for (String id : List.of("hbm:plate_fuel_u235", "hbm:waste_plate_mox", "hbm:singularity_super_heated")) {
                helper.assertTrue(!walker.stacks().convert(DeFixtures.stack(id, 1), "test"), id + " is parked");
            }

            CompoundTag identifier = new CompoundTag();
            identifier.putString("primary", "hbm:oil");
            identifier.putString("secondary", "minecraft:water");
            ListTag bookmarks = new ListTag();
            for (String fluid : List.of("hbm:oil", "hbm:steam", "minecraft:lava")) bookmarks.add(StringTag.valueOf(fluid));
            identifier.put("bookmarks", bookmarks);
            CompoundTag multi = DeFixtures.withComponent(DeFixtures.stack("hbm:fluid_identifier_multi", 1), "hbm:fluid_identifier", identifier);
            helper.assertTrue(walker.stacks().convert(multi, "test"), "the multi identifier converts: " + multi);
            ItemStack converted = ItemStack.parse(helper.getLevel().registryAccess(), multi).orElse(ItemStack.EMPTY);
            String marks = Arrays.stream(ItemFluidIDMulti.getBookmarks(converted)).map(FluidType::getRegistryName).toList().toString();
            helper.assertTrue(marks.equals("[hbm:oil, hbm:steam, minecraft:lava]"), "its bookmarks carry over: " + marks + " " + multi);

            helper.assertTrue(brick(ctx, "3").equals("south false false"), "a DE brick facing south: " + brick(ctx, "3"));
            helper.assertTrue(brick(ctx, "6").equals("north true false"), "face 6 is the plain brick: " + brick(ctx, "6"));
            helper.assertTrue(brick(ctx, "15").equals("north true true"), "face 15 is the shaft brick: " + brick(ctx, "15"));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            DeImportGameTests.delete(world);
        }
        helper.succeed();
    }

    /** The converted brick as {@code facing plain shaft}, read through Continuum's block state codec. */
    private static String brick(DeCtx ctx, String face) {
        CompoundTag entry = BlockStates.convert(DeFixtures.block("hbm:brick_red", "face", face), ctx.target).entry();
        BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), entry);
        StringBuilder out = new StringBuilder();
        for (String name : List.of("facing", "plain", "shaft")) {
            state.getValues().forEach((property, value) -> {
                if (property.getName().equals(name)) out.append(out.isEmpty() ? "" : " ").append(value);
            });
        }
        return out.toString();
    }

    private static void propsAndSatellites(GameTestHelper helper) {
        Path world = DeImportGameTests.tempWorld();
        try {
            DeCtx ctx = DeImportGameTests.ctx(world, null);
            CompoundTag living = new CompoundTag();
            living.putInt("anthrax", 120);
            living.putFloat("anthraxLast", 8.5F);
            CompoundTag player = new CompoundTag();
            player.putInt("globsCollected", 7);
            CompoundTag attachments = new CompoundTag();
            attachments.put("hbm:living_props", living);
            attachments.put("hbm:player_props", player);
            CompoundTag entity = new CompoundTag();
            entity.putString("id", "minecraft:player");
            entity.put("neoforge:attachments", attachments);
            Entities.living(entity, ctx, "test player");
            CompoundTag out = entity.getCompound("neoforge:attachments").getCompound("hbm:living_props");
            helper.assertTrue(out.getInt("anthrax") == 120 && out.getFloat("anthraxLast") == 8.5F && out.getInt("globsCollected") == 7,
                    "anthrax and the glob count carry over: " + out);
            helper.assertTrue(!ctx.parking.counts().containsKey("living_props"), "nothing is parked: " + ctx.parking.counts());

            CompoundTag sat = new CompoundTag();
            sat.putString("type", "asat");
            sat.putInt("missilesLoaded", 2);
            CompoundTag state = new CompoundTag();
            state.putInt("targetX", 10);
            state.putInt("posX", 123);
            state.putInt("posY", 456);
            state.putInt("posZ", 789);
            CompoundTag outer = new CompoundTag();
            outer.put("sat", sat);
            outer.put("state", state);
            CompoundTag entry = new CompoundTag();
            entry.putInt("freq", 5);
            entry.put("sat", outer);
            ListTag sats = new ListTag();
            sats.add(entry);
            CompoundTag data = new CompoundTag();
            data.put("sats", sats);
            SavedDataStep.satellites(ctx, data, "test");
            SatelliteSavedData loaded = SatelliteSavedData.CODEC.parse(NbtOps.INSTANCE, data).getOrThrow();
            Satellite asat = loaded.getSatFromFreq(5);
            helper.assertTrue(asat != null && asat.posX == 123 && asat.posY == 456 && asat.posZ == 789 && asat.targetX == 10,
                    "the ASAT keeps its tracked position: " + data);
            helper.assertTrue(!ctx.parking.counts().containsKey("satellite_state"), "no satellite state is parked: " + ctx.parking.counts());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            DeImportGameTests.delete(world);
        }
        helper.succeed();
    }

    /** Pipe, exhaust and pneumatic anchors keep their links in DE's graphs, as pylons do in its power graph. */
    private static void anchorLinks(GameTestHelper helper) {
        Path world = DeImportGameTests.tempWorld();
        try {
            // one anchor per graph file, each linked to its own peer at x 40 + its own x
            Map<String, BlockPos> files = Map.of("hbm_fluid_pipe_graph", new BlockPos(1, 70, 1),
                    "hbm_fluid_pipe_graph_smoke", new BlockPos(3, 70, 1), "hbm_fluid_pipe_graph_smoke_leaded", new BlockPos(5, 70, 1),
                    "hbm_fluid_pipe_graph_smoke_poison", new BlockPos(7, 70, 1), "hbm_pneumatic_graph", new BlockPos(9, 70, 1));
            Map<BlockPos, String> anchors = new HashMap<>();
            for (Map.Entry<String, BlockPos> e : files.entrySet()) {
                BlockPos pos = e.getValue();
                graph(world, e.getKey(), pos, new BlockPos(40 + pos.getX(), 75, 9));
                anchors.put(pos, e.getKey().contains("smoke") ? "pipe_anchor_exhaust"
                        : e.getKey().contains("pneumatic") ? "pipe_anchor_pneumatic" : "pipe_anchor");
            }
            CompoundTag chunk = DeFixtures.emptyChunk(0, 0);
            for (Map.Entry<BlockPos, String> e : anchors.entrySet()) {
                DeFixtures.setBlock(chunk, e.getKey(), DeFixtures.block("hbm:" + e.getValue(), "facing", "up"));
                String deType = e.getValue().equals("pipe_anchor") ? "hbm:pioe_anchor" : "hbm:" + e.getValue();
                DeFixtures.addBlockEntity(chunk, DeFixtures.blockEntity(deType, e.getKey()));
            }
            DeCtx ctx = DeImportGameTests.ctx(world, helper.getLevel().getServer());
            CompoundTag out = new ChunkConverter(ctx, "minecraft:overworld").convert(chunk);
            for (Tag t : out.getList("block_entities", Tag.TAG_COMPOUND)) {
                CompoundTag be = (CompoundTag) t;
                int x = be.getInt("x");
                helper.assertTrue(be.getInt("conCount") == 1 && Arrays.equals(be.getIntArray("con0"), new int[]{40 + x, 75, 9}),
                        be.getString("id") + " at x " + x + " keeps its own link: " + be);
            }
            helper.assertTrue(out.getList("block_entities", Tag.TAG_COMPOUND).size() == 5, "five anchors: " + out.get("block_entities"));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            DeImportGameTests.delete(world);
        }
        helper.succeed();
    }

    /** DE's pneumatic graph moves out of Continuum's way, so a later start still finds an airship anchor's link. */
    private static void pneumaticGraphAside(GameTestHelper helper) {
        Path world = DeImportGameTests.tempWorld();
        try {
            BlockPos tube = new BlockPos(2, 70, 2), far = new BlockPos(30, 72, 5);
            graph(world, "hbm_pneumatic_graph", tube, far);
            new SavedDataStep().run(DeImportGameTests.ctx(world, null), null);
            helper.assertTrue(Files.isRegularFile(world.resolve(DeCtx.DE_PNEUMATIC_GRAPH)), "DE's graph is moved aside");
            // Continuum's first start saves its own graph, wrapped once, under DE's old name
            CompoundTag own = new CompoundTag();
            own.put("data", new CompoundTag());
            NbtIo.writeCompressed(own, world.resolve("data/hbm_pneumatic_graph.dat"));
            new SavedDataStep().run(DeImportGameTests.ctx(world, null), null);
            helper.assertTrue(Files.isRegularFile(world.resolve("data/hbm_pneumatic_graph.dat")), "Continuum's own graph stays");
            long[] link = DeImportGameTests.ctx(world, null).wires("minecraft:overworld").get(tube.asLong());
            helper.assertTrue(link != null && link.length == 1 && link[0] == far.asLong(), "a later start still reads the link");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            DeImportGameTests.delete(world);
        }
        helper.succeed();
    }

    /** A DE graph file, wrapped twice as DE saves it, with one node linked to {@code peer}. */
    private static void graph(Path world, String name, BlockPos node, BlockPos peer) throws IOException {
        CompoundTag entry = new CompoundTag();
        entry.putLong("p", node.asLong());
        entry.putLongArray("r", new long[]{peer.asLong()});
        ListTag nodes = new ListTag();
        nodes.add(entry);
        CompoundTag graph = new CompoundTag();
        graph.put("nodes", nodes);
        CompoundTag inner = new CompoundTag();
        inner.put("data", graph);
        CompoundTag root = new CompoundTag();
        root.put("data", inner);
        Files.createDirectories(world.resolve("data"));
        NbtIo.writeCompressed(root, world.resolve("data/" + name + ".dat"));
    }

    private static ListTag floats(float... values) {
        ListTag list = new ListTag();
        for (float v : values) list.add(FloatTag.valueOf(v));
        return list;
    }

    private static String roundTrip(GameTestHelper helper, CompoundTag de, String block, DeCtx ctx, Walker walker) {
        String type = ctx.target.blockEntityType(block, new CompoundTag());
        helper.assertTrue(type != null, block + " has a block entity");
        BlockEntities.convert(de, type, ctx, walker, "test");
        BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), DeFixtures.block(block));
        BlockEntity be = BlockEntity.loadStatic(BlockPos.ZERO, state, de, helper.getLevel().registryAccess());
        helper.assertTrue(be != null, "Continuum loads " + de.getString("id"));
        return be.saveWithoutMetadata(helper.getLevel().registryAccess()).toString();
    }
}
