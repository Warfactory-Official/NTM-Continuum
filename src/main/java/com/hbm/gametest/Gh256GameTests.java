package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.blocks.ModNuclearBlocks;
import com.hbm.blocks.ModOreBlocks;
import com.hbm.blocks.ModTerrainBlocks;
import dev.golem.core.gametest.GameTests;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** GitHub issue 256: gas cells schedule their own ticks as in 1.7, so coal dust is gone within seconds. */
public final class Gh256GameTests {

    private Gh256GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function COAL_DUST =
            TESTS.function("gh256_coal_dust_dissipates_in_seconds", 420, 8, () -> Gh256GameTests::coalDust);
    public static final GameTests.Function SCHEDULED =
            TESTS.function("gh256_gases_schedule_their_first_move", 20, 8, () -> Gh256GameTests::scheduled);
    public static final GameTests.Function RESTART =
            TESTS.function("gh256_gas_without_a_tick_restarts", 20, 8, () -> Gh256GameTests::restart);

    public static final GameTests.Function DORMANT =
            TESTS.function("gh256_generated_flammable_gas_waits_for_fire", 40, 8, () -> Gh256GameTests::dormant);
    public static final GameTests.Function CHAIN =
            TESTS.function("gh256_flammable_gas_burns_cell_by_cell", 60, 8, () -> Gh256GameTests::chain);
    public static final GameTests.Function EXPLOSIVE =
            TESTS.function("gh256_explosive_gas_blast_breaks_no_block", 40, 8, () -> Gh256GameTests::explosive);

    public static void init() {}

    /** A sealed cell rolls 1 in 20 every 2 ticks: it survives 400 ticks about once in 20,000 runs. */
    private static void coalDust(GameTestHelper helper) {
        BlockPos rel = new BlockPos(2, 2, 2);
        for (Direction dir : Direction.values()) helper.setBlock(rel.relative(dir), Blocks.GLASS);
        helper.setBlock(rel, ModTerrainBlocks.gas_coal.get());
        helper.runAfterDelay(400, () -> {
            helper.assertBlockNotPresent(ModTerrainBlocks.gas_coal.get(), rel);
            helper.succeed();
        });
    }

    private static void scheduled(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<Block> gases = List.of(ModTerrainBlocks.gas_coal.get(), ModTerrainBlocks.chlorine_gas.get(),
                ModNuclearBlocks.gas_asbestos.get(), ModNuclearBlocks.gas_monoxide.get(), ModNuclearBlocks.gas_radon.get(),
                ModNuclearBlocks.gas_radon_dense.get(), ModNuclearBlocks.gas_radon_tomb.get(), ModNuclearBlocks.gas_meltdown.get(),
                ModOreBlocks.gas_flammable.get(), ModOreBlocks.gas_explosive.get());
        for (int i = 0; i < gases.size(); i++) {
            BlockPos rel = new BlockPos(i % 4 * 2, 2, i / 4 * 2 + 1);
            helper.setBlock(rel, gases.get(i));
            helper.assertTrue(level.getBlockTicks().hasScheduledTick(helper.absolutePos(rel), gases.get(i)),
                    gases.get(i) + " scheduled no tick when placed");
        }
        helper.succeed();
    }

    /** Worldgen runs no onPlace, so a random tick starts the cycle of a cell that has none. */
    private static void restart(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos rel = new BlockPos(2, 2, 2);
        BlockPos pos = helper.absolutePos(rel);
        Block gas = ModTerrainBlocks.gas_coal.get();
        helper.setBlock(rel, gas);
        level.getBlockTicks().clearArea(new BoundingBox(pos));
        helper.assertFalse(level.getBlockTicks().hasScheduledTick(pos, gas), "the tick was cleared");
        BlockState state = level.getBlockState(pos);
        helper.assertTrue(state.isRandomlyTicking(), "gas ticks randomly");
        state.randomTick(level, pos, level.getRandom());
        helper.assertTrue(level.getBlockTicks().hasScheduledTick(pos, gas), "the random tick starts the cycle");
        helper.succeed();
    }

    /** Worldgen runs no onPlace: a generated pocket has no tick and no random tick until a torch appears beside it. */
    private static void dormant(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos rel = new BlockPos(2, 2, 2);
        BlockPos pos = helper.absolutePos(rel);
        Block gas = ModOreBlocks.gas_flammable.get();
        helper.setBlock(rel.below(), Blocks.STONE);
        helper.setBlock(rel.east().below(), Blocks.STONE);
        helper.setBlock(rel, gas);
        level.getBlockTicks().clearArea(new BoundingBox(pos));
        helper.assertFalse(level.getBlockState(pos).isRandomlyTicking(), "a generated pocket must stay put");
        helper.setBlock(rel.east(), Blocks.TORCH);
        helper.assertTrue(level.getBlockTicks().hasScheduledTick(pos, gas), "the torch woke the cell");
        helper.runAfterDelay(5, () -> {
            helper.assertBlockPresent(Blocks.FIRE, rel);
            helper.succeed();
        });
    }

    /** 1.7 combust only sets fire; the fire's neighbour update lights the next cell 2 ticks later. */
    private static void chain(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Block gas = ModOreBlocks.gas_flammable.get();
        for (int x = 1; x <= 5; x++) {
            helper.setBlock(new BlockPos(x, 1, 2), Blocks.STONE);
            helper.setBlock(new BlockPos(x, 2, 2), gas);
        }
        level.getBlockTicks().clearArea(BoundingBox.fromCorners(helper.absolutePos(new BlockPos(1, 2, 2)),
                helper.absolutePos(new BlockPos(5, 2, 2))));
        helper.setBlock(new BlockPos(0, 1, 2), Blocks.STONE);
        helper.setBlock(new BlockPos(0, 2, 2), Blocks.FIRE);
        helper.runAfterDelay(4, () -> helper.assertBlockNotPresent(gas, new BlockPos(1, 2, 2)));
        helper.runAfterDelay(40, () -> {
            for (int x = 1; x <= 5; x++) helper.assertBlockNotPresent(gas, new BlockPos(x, 2, 2));
            helper.succeed();
        });
    }

    /** 1.7 {@code newExplosion(..., 3F, true, false)}: the cell burns and the stone around it stays. */
    private static void explosive(GameTestHelper helper) {
        BlockPos rel = new BlockPos(3, 3, 3);
        for (Direction dir : Direction.values()) {
            if (dir != Direction.EAST) helper.setBlock(rel.relative(dir), Blocks.STONE);
        }
        helper.setBlock(rel.east().below(), Blocks.STONE);
        helper.setBlock(rel, ModOreBlocks.gas_explosive.get());
        helper.setBlock(rel.east(), Blocks.FIRE);
        helper.runAfterDelay(15, () -> {
            helper.assertBlockNotPresent(ModOreBlocks.gas_explosive.get(), rel);
            for (Direction dir : Direction.values()) {
                if (dir != Direction.EAST) helper.assertBlockPresent(Blocks.STONE, rel.relative(dir));
            }
            helper.succeed();
        });
    }
}
