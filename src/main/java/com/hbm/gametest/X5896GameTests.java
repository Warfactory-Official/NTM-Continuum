package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.blocks.ModSecurityBlocks;
import com.hbm.blocks.ModSteelBlocks;
import com.hbm.blocks.generic.BlockMetalFence;
import com.hbm.blocks.machine.ModMachineBlocks;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.inventory.recipes.anvil.AnvilRecipes;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.sedna.factory.XFactory44;
import com.hbm.tileentity.network.RTTYSystem;
import com.hbm.tileentity.network.RTTYSystem.RTTYChannel;
import com.hbm.tileentity.network.TileEntityRadioTorchRelay;
import com.hbm.util.HitscanUtil;
import dev.golem.core.gametest.GameTests;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** 1.7 X5896: bullets through fences and grates, the calculation relay's concatenate mode, one anvil row per plate. */
public final class X5896GameTests {

    private X5896GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function BULLET_HITSCAN =
            TESTS.function("x5896_bullets_pass_fences_and_grates", 20, () -> X5896GameTests::bulletHitscan);
    public static final GameTests.Function RELAY_CONCAT =
            TESTS.function("x5896_relay_concatenates", 40, () -> X5896GameTests::relayConcat);
    public static final GameTests.Function RELAY_INVALID =
            TESTS.function("x5896_relay_invalid_expression_sends_zero", 40, () -> X5896GameTests::relayInvalid);
    public static final GameTests.Function ANVIL_PLATES =
            TESTS.function("x5896_anvil_one_plate_row_per_ingot", 20, () -> X5896GameTests::anvilPlates);

    public static void init() {}

    private static void place(GameTestHelper helper, int x, int y, int z, BlockState state) {
        helper.getLevel().setBlock(helper.absolutePos(new BlockPos(x, y, z)), state, Block.UPDATE_CLIENTS);
    }

    /** A ray along +Z through column {@code x} at height {@code y}, from z 0.5 to 5.5 of the test plot. */
    private static BlockHitResult shoot(GameTestHelper helper, EntityBulletBaseMK4 round, double x, double y) {
        Vec3 from = helper.absoluteVec(new Vec3(x, y, 0.5));
        Vec3 to = helper.absoluteVec(new Vec3(x, y, 5.5));
        return HitscanUtil.hitscanBlocks(helper.getLevel(), from, to, 200, round);
    }

    private static boolean hits(GameTestHelper helper, BlockHitResult hit, int x, int y, int z) {
        return hit != null && hit.getBlockPos().equals(helper.absolutePos(new BlockPos(x, y, z)));
    }

    public static void bulletHitscan(GameTestHelper helper) {
        EntityBulletBaseMK4 round = new EntityBulletBaseMK4(helper.getLevel(), XFactory44.rebar, 10F, 0F, 0F, 0F);

        place(helper, 0, 2, 2, Blocks.IRON_BARS.defaultBlockState());
        helper.assertTrue(shoot(helper, round, 0.5, 2.5) == null, "bullets pass iron bars");
        place(helper, 0, 2, 4, Blocks.STONE.defaultBlockState());
        helper.assertTrue(hits(helper, shoot(helper, round, 0.5, 2.5), 0, 2, 4), "the stone behind the bars stops it");

        place(helper, 1, 2, 2, ModSteelBlocks.steel_grate.get().defaultBlockState());
        helper.assertTrue(shoot(helper, round, 1.5, 2.0625) == null, "bullets pass a grate");

        BlockState oak = Blocks.OAK_FENCE.defaultBlockState();
        place(helper, 2, 2, 2, oak.setValue(FenceBlock.EAST, true));
        place(helper, 3, 2, 2, oak.setValue(FenceBlock.WEST, true));
        helper.assertTrue(shoot(helper, round, 2.9, 2.5) == null, "bullets pass a fence's arm");
        helper.assertTrue(hits(helper, shoot(helper, round, 2.5, 2.5), 2, 2, 2), "the fence post stops it");

        BlockState metal = ModSecurityBlocks.fence_metal.get().defaultBlockState();
        place(helper, 4, 2, 2, metal.setValue(BlockMetalFence.EAST, true));
        place(helper, 5, 2, 2, metal.setValue(BlockMetalFence.WEST, true).setValue(BlockMetalFence.EAST, true));
        place(helper, 6, 2, 2, metal.setValue(BlockMetalFence.WEST, true));
        helper.assertTrue(shoot(helper, round, 5.5, 2.5) == null, "a straight metal fence has no post to hit");
        helper.assertTrue(hits(helper, shoot(helper, round, 4.5, 2.5), 4, 2, 2), "a metal fence end keeps its post");

        // 1.7 checks the start cell plus iterations + 1 more: the stone is the sixth cell along the ray
        place(helper, 5, 4, 1, Blocks.STONE.defaultBlockState());
        Vec3 from = helper.absoluteVec(new Vec3(0.5, 4.5, 1.5));
        Vec3 to = helper.absoluteVec(new Vec3(7.5, 4.5, 1.5));
        helper.assertTrue(HitscanUtil.hitscanBlocks(helper.getLevel(), from, to, 3, round) == null, "a cap of 3 checks five cells");
        helper.assertTrue(hits(helper, HitscanUtil.hitscanBlocks(helper.getLevel(), from, to, 4, round), 5, 4, 1), "a cap of 4 reaches the sixth");
        helper.succeed();
    }

    private static TileEntityRadioTorchRelay relay(GameTestHelper helper, String in, String out, String expression, boolean concat) {
        BlockPos pos = new BlockPos(1, 2, 1);
        helper.setBlock(pos, ModMachineBlocks.radio_torch_relay.get().defaultBlockState());
        TileEntityRadioTorchRelay relay = (TileEntityRadioTorchRelay) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        RTTYSystem.clearChannel(helper.getLevel(), in);
        RTTYSystem.clearChannel(helper.getLevel(), out);
        relay.setChannel(out);
        relay.setExpression(expression);
        relay.setConcat(concat);
        relay.polling = true;
        return relay;
    }

    private static String heard(GameTestHelper helper, String channel) {
        RTTYChannel chan = RTTYSystem.listen(helper.getLevel(), channel);
        return chan == null ? null : String.valueOf(chan.signal);
    }

    public static void relayConcat(GameTestHelper helper) {
        TileEntityRadioTorchRelay relay = relay(helper, "x96in", "x96out", "$x96in$ world", true);
        helper.onEachTick(() -> RTTYSystem.broadcast(helper.getLevel(), "x96in", "Hello"));
        helper.succeedWhen(() -> {
            helper.assertTrue("Hello world".equals(heard(helper, "x96out")), "concatenate sends the substituted text");
            helper.assertTrue("Hello world".equals(relay.lastState), "the relay shows what it sent");
        });
    }

    public static void relayInvalid(GameTestHelper helper) {
        relay(helper, "x96in2", "x96out2", "($x96in2$", false);
        helper.onEachTick(() -> RTTYSystem.broadcast(helper.getLevel(), "x96in2", "5"));
        helper.succeedWhen(() -> helper.assertTrue("0".equals(heard(helper, "x96out2")),
                "an unclosed parenthesis sends 0 instead of crashing"));
    }

    public static void anvilPlates(GameTestHelper helper) {
        for (Item plate : new Item[] {ModItems.plate_iron.get(), ModItems.plate_steel.get(), ModItems.plate_combine_steel.get()}) {
            long rows = AnvilRecipes.getConstruction().stream()
                    .filter(r -> r.input.size() == 1 && r.input.get(0).stacksize == 1 && r.output.size() == 1
                            && r.output.get(0).stack.is(plate) && r.output.get(0).stack.getCount() == 1 && r.tierLower == 3)
                    .count();
            helper.assertTrue(rows == 1, "one ingot-to-plate anvil row for " + plate + ", got " + rows);
        }
        helper.succeed();
    }
}
