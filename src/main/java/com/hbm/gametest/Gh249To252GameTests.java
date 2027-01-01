package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.blocks.ModSecurityBlocks;
import com.hbm.blocks.machine.pile.BlockPileDevice;
import com.hbm.blocks.machine.pile.ModPileBlocks;
import com.hbm.blocks.network.RadioTorchBase;
import com.hbm.blocks.machine.ModMachineBlocks;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.tileentity.machine.TileEntityMachineMiningLaser;
import com.hbm.tileentity.machine.pile.TileEntityPileCore;
import com.hbm.util.LiquidBlocks;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * GitHub issue 249: kelp and seagrass are water to the mining laser, so it walls them in its pit like 1.7 walls water.
 * Issue 250: a pile meltdown scatters its debris sideways, and debris that lands sets fire but breaks no block.
 * Issue 252: an RoR controller stands on anything 1.7 calls {@code IRORInteractive}, the pile control rod included.
 */
public final class Gh249To252GameTests {

    private Gh249To252GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function WATER_PLANTS =
            TESTS.function("gh249_water_plants_are_liquid", 20, () -> Gh249To252GameTests::waterPlants);
    public static final GameTests.Function LASER_WALL =
            TESTS.function("gh249_laser_walls_water_plants", 200, 4, () -> Gh249To252GameTests::laserWall);
    public static final GameTests.Function SPRAY =
            TESTS.function("gh250_meltdown_sprays_sideways", 40, 24, () -> Gh249To252GameTests::spray);
    public static final GameTests.Function DEBRIS =
            TESTS.function("gh250_debris_burns_without_breaking", 20, 8, () -> Gh249To252GameTests::debris);
    public static final GameTests.Function CONTROLLER =
            TESTS.function("gh252_controller_stands_on_pile_control_rod", 20, () -> Gh249To252GameTests::controller);

    public static void init() {}

    private static void waterPlants(GameTestHelper helper) {
        List<BlockState> liquid = List.of(Blocks.WATER.defaultBlockState(), Blocks.LAVA.defaultBlockState(),
                Blocks.KELP.defaultBlockState(), Blocks.KELP_PLANT.defaultBlockState(), Blocks.SEAGRASS.defaultBlockState(),
                Blocks.TALL_SEAGRASS.defaultBlockState(), Blocks.BUBBLE_COLUMN.defaultBlockState());
        List<BlockState> solid = List.of(Blocks.STONE.defaultBlockState(), Blocks.AIR.defaultBlockState(),
                Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED, true),
                Blocks.TUBE_CORAL_FAN.defaultBlockState(), Blocks.LADDER.defaultBlockState());
        for (BlockState state : liquid) helper.assertTrue(LiquidBlocks.isLiquid(state), state + " must count as 1.7 liquid");
        for (BlockState state : solid) helper.assertTrue(!LiquidBlocks.isLiquid(state), state + " is no 1.7 liquid");
        helper.succeed();
    }

    /** A 3x3 dirt layer in a pond: mining it walls the water and the kelp and seagrass beside it with barricades. */
    private static void laserWall(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int layer = 4;
        for (int x = 0; x <= 8; x++) {
            for (int z = 0; z <= 8; z++) {
                for (int y = 1; y <= 5; y++) {
                    boolean rim = x == 0 || x == 8 || z == 0 || z == 8;
                    helper.setBlock(new BlockPos(x, y, z), y < layer || rim ? Blocks.STONE : Blocks.WATER);
                }
            }
        }
        for (int x = 3; x <= 5; x++) {
            for (int z = 3; z <= 5; z++) helper.setBlock(new BlockPos(x, layer, z), Blocks.DIRT);
        }
        helper.setBlock(new BlockPos(6, layer, 4), Blocks.KELP_PLANT);
        helper.setBlock(new BlockPos(6, layer + 1, 4), Blocks.KELP);
        helper.setBlock(new BlockPos(2, layer, 4), Blocks.SEAGRASS);
        helper.setBlock(new BlockPos(4, layer, 6), Blocks.TALL_SEAGRASS.defaultBlockState()
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
        helper.setBlock(new BlockPos(4, layer + 1, 6), Blocks.TALL_SEAGRASS.defaultBlockState()
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));

        BlockPos core = FoldedTestSupport.assemble(helper, ModMachineBlocks.machine_mining_laser.get(),
                new BlockPos(4, layer + 4, 4));
        if (!(level.getBlockEntity(core) instanceof TileEntityMachineMiningLaser laser)) {
            helper.fail("no mining laser at " + core);
            return;
        }
        BlockState state = level.getBlockState(core);
        // switched off it aims two below itself, as on placement
        TileEntityMachineMiningLaser.serverTick(level, core, state, laser);
        helper.assertTrue(laser.targetX == core.getX() && laser.targetZ == core.getZ(), "a laser that has locked onto"
                + " nothing yet aims at " + laser.targetX + ", " + laser.targetZ + " and would drain liquid there, not below " + core);
        laser.isOn = true;
        laser.power = TileEntityMachineMiningLaser.maxPower;
        for (int i = 0; i < 500; i++) TileEntityMachineMiningLaser.serverTick(level, core, state, laser);

        helper.assertTrue(!level.getBlockState(helper.absolutePos(new BlockPos(4, layer, 4))).is(Blocks.DIRT),
                "the laser did not mine the pit's top layer, aiming at " + laser.targetX + ", " + laser.targetY + ", "
                        + laser.targetZ + " from " + core + ", beam " + laser.beam + ", power " + laser.power);
        BlockPos[] walls = {new BlockPos(6, layer, 4), new BlockPos(2, layer, 4), new BlockPos(4, layer, 6),
                new BlockPos(4, layer, 2), new BlockPos(4, layer + 1, 2)};
        for (BlockPos wall : walls) {
            BlockState at = level.getBlockState(helper.absolutePos(wall));
            helper.assertTrue(at.is(ModSecurityBlocks.barricade.get()), "the pit wall at " + wall + " is " + at
                    + ", 1.7 walls every liquid beside a mined block with a barricade");
        }
        helper.succeed();
    }

    /** 1.7 normalises (0, 1..1.5, 0) and adds 0.35 gaussian scatter per axis: a chunk flies straight up 1 in 10^4. */
    private static void spray(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TileEntityPileCore core = PileGameTests.assemble(helper);
        PileGameTests.drill(helper, GameTestHelpers.mockPlayer(helper, GameType.SURVIVAL), PileGameTests.FUEL_MOUTH,
                Direction.NORTH);
        core.fuelChannels.get(0).heat = 2_000D;
        BlockPos corePos = helper.absolutePos(PileGameTests.CORE);
        TileEntityPileCore.serverTick(level, corePos, level.getBlockState(corePos), core);

        List<EntityBulletBaseMK4> debris = level.getEntitiesOfClass(EntityBulletBaseMK4.class, new AABB(corePos).inflate(12));
        helper.assertTrue(debris.size() == 15, "a meltdown throws 15 graphite chunks, threw " + debris.size());
        int sideways = 0;
        for (EntityBulletBaseMK4 chunk : debris) {
            Vec3 motion = chunk.getDeltaMovement();
            if (motion.horizontalDistance() > 0.01D) sideways++;
            chunk.discard();
        }
        helper.assertTrue(sideways >= 14, "only " + sideways + " of 15 chunks fly sideways");
        helper.succeed();
    }

    /** 1.7 {@code newExplosion(bullet, x, y, z, 5F, true, false)}: a stone floor keeps every block and catches fire. */
    private static void debris(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (int x = 0; x <= 10; x++) {
            for (int z = 0; z <= 10; z++) helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        }
        Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(5, 2, 5)));
        EntityBulletBaseMK4 chunk = new EntityBulletBaseMK4(level, null, TileEntityPileCore.pile_debris, 100F, 0F,
                at.x, at.y, at.z, 0D, -1D, 0D);
        TileEntityPileCore.pile_debris.onImpact.accept(chunk,
                new BlockHitResult(at, Direction.UP, helper.absolutePos(new BlockPos(5, 1, 5)), false));

        int fires = 0;
        for (int x = 0; x <= 10; x++) {
            for (int z = 0; z <= 10; z++) {
                helper.assertTrue(level.getBlockState(helper.absolutePos(new BlockPos(x, 1, z))).is(Blocks.STONE),
                        "the debris blast broke the floor at " + x + ", " + z);
                if (level.getBlockState(helper.absolutePos(new BlockPos(x, 2, z))).is(Blocks.FIRE)) fires++;
            }
        }
        helper.assertTrue(fires > 0, "the debris blast set no fire");
        helper.succeed();
    }

    private static void controller(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        helper.setBlock(new BlockPos(1, 1, 1), ModPileBlocks.pile_device.get().defaultBlockState()
                .setValue(BlockPileDevice.META, BlockPileDevice.BLOCK_META_CONTROL));
        helper.setBlock(new BlockPos(3, 1, 1), Blocks.STONE);
        BlockState controller = ModMachineBlocks.radio_torch_controller.get().defaultBlockState()
                .setValue(RadioTorchBase.FACING, Direction.UP);
        helper.assertTrue(controller.canSurvive(level, helper.absolutePos(new BlockPos(1, 2, 1))),
                "an RoR controller must stand on a pile control rod");
        helper.assertTrue(!controller.canSurvive(level, helper.absolutePos(new BlockPos(3, 2, 1))),
                "an RoR controller needs something it can command below it");
        helper.succeed();
    }
}
