package com.hbm.compat.sable;

import com.hbm.Constants;
import com.hbm.blocks.bomb.ModBombBlocks;
import com.hbm.config.GeneralConfig;
import com.hbm.explosion.SubLevelBlasts;
import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.explosion.vanillant.standard.BlockAllocatorStandard;
import com.hbm.explosion.vanillant.standard.BlockProcessorStandard;
import dev.golem.core.gametest.GameTests;
import dev.golem.core.world.SubLevels;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.ticket.SubLevelLoadingTicketType;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Unit;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Bomb-focused Sable sub-level GameTests (cratering and mass rules).
 */
final class SableGameTests {

    private SableGameTests() {}

    static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);

    private static final double SABLE_DEFAULT_MASS = 1.0;

    static {
        TESTS.function("sable_block_masses_by_hardness", 40, () -> SableGameTests::blockMassesByHardness);
        TESTS.function("sable_blast_on_ship", 40, () -> SableGameTests::blastOnShip);
    }

    /** A blast in the world breaks a ship's planks; a crater takes its blocks inside the radius and none outside. */
    private static void blastOnShip(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos centre = fixture(helper, 16);
        Set<BlockPos> deck = deck(level, centre, 2, Blocks.OAK_PLANKS.defaultBlockState());
        ServerSubLevel sub = assemble(level, centre, deck);
        SubLevelAssemblyHelper.AssemblyTransform up = new SubLevelAssemblyHelper.AssemblyTransform(
                centre, sub.getPlot().getCenterBlock(), 0, Rotation.NONE, level);
        BlockPos ironCentre = fixture(helper, 17);
        Set<BlockPos> iron = deck(level, ironCentre, 3, Blocks.IRON_BLOCK.defaultBlockState());
        ServerSubLevel ironShip = assemble(level, ironCentre, iron);
        SubLevelAssemblyHelper.AssemblyTransform ironUp = new SubLevelAssemblyHelper.AssemblyTransform(
                ironCentre, ironShip.getPlot().getCenterBlock(), 0, Rotation.NONE, level);

        helper.runAfterDelay(2, () -> {
            Vec3 above = SubLevels.toWorld(level, up.apply(centre)).add(0D, 1D, 0D);
            new ExplosionVNT(level, above.x, above.y, above.z, 3F)
                    .setBlockAllocator(new BlockAllocatorStandard())
                    .setBlockProcessor(new BlockProcessorStandard().setNoDrop())
                    .explode();
            int left = 0;
            for (BlockPos pos : deck) if (!level.getBlockState(up.apply(pos)).isAir()) left++;
            helper.assertTrue(left < deck.size() - 4,
                    "the blast broke " + (deck.size() - left) + " of the ship's planks");

            Vec3 ground = SubLevels.toWorld(level, ironUp.apply(ironCentre.west(3)));
            List<BlockPos> inside = new ArrayList<>();
            for (BlockPos pos : iron) {
                BlockPos plot = ironUp.apply(pos);
                if (SubLevels.toWorld(level, plot).distanceToSqr(ground) <= 2.5D * 2.5D) inside.add(plot);
            }
            SubLevelBlasts.crater(level, ground, 2.5D);
            for (BlockPos pos : iron) {
                BlockPos plot = ironUp.apply(pos);
                boolean present = !level.getBlockState(plot).isAir();
                helper.assertTrue(inside.contains(plot) != present, (present ? "kept " : "lost ") + pos
                        + " (" + inside.size() + " of " + iron.size() + " inside the crater)");
            }
            helper.succeed();
        });
    }

    /** By hardness, Fat Man (hardness 5) weighs 1 iron block; off, Sable's default. */
    private static void blockMassesByHardness(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ironPos = fixture(helper, 8);
        level.setBlock(ironPos, Blocks.IRON_BLOCK.defaultBlockState(), 3);
        double iron = assemble(level, ironPos, Set.of(ironPos)).getMassTracker().getMass();
        helper.assertTrue(iron > 0, "the iron block weighs nothing: " + iron);

        BlockPos bombPos = fixture(helper, 9);
        BlockState bomb = ModBombBlocks.nuke_man.get().defaultBlockState();
        level.setBlock(bombPos, bomb, 3);
        double bombMass = assemble(level, bombPos, Set.of(bombPos)).getMassTracker().getMass();
        boolean byHardness = GeneralConfig.sableHardnessMass;
        assertMass(helper, "nuke_man", bombMass, byHardness ? iron : SABLE_DEFAULT_MASS);
        helper.succeed();
    }

    private static void assertMass(GameTestHelper helper, String what, double mass, double expected) {
        helper.assertTrue(Math.abs(mass - expected) < 1e-6 * expected, what + " weighs " + mass + " kpg, not " + expected);
    }

    private static Set<BlockPos> deck(ServerLevel level, BlockPos centre, int half, BlockState state) {
        Set<BlockPos> blocks = new LinkedHashSet<>();
        for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
                BlockPos pos = centre.offset(dx, 0, dz);
                level.setBlock(pos, state, 3);
                blocks.add(pos);
            }
        }
        return blocks;
    }

    private static BlockPos fixture(GameTestHelper helper, int index) {
        BlockPos pos = new BlockPos(index * 64, 120, 0);
        helper.getLevel().getChunk(pos);
        return pos;
    }

    private static ServerSubLevel assemble(ServerLevel level, BlockPos anchor, Set<BlockPos> blocks) {
        BoundingBox3i bounds = BoundingBox3i.from(blocks);
        ServerSubLevel sub = SubLevelAssemblyHelper.assembleBlocks(level, anchor, blocks, bounds.expand(1, 1, 1));
        SubLevelContainer.getContainer(level).addForceLoadTicket(sub, SubLevelLoadingTicketType.COMMAND_FORCED, Unit.INSTANCE);
        return sub;
    }
}
