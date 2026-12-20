package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.blocks.ModDecoContent;
import com.hbm.blocks.ModOilBlocks;
import com.hbm.blocks.ModOreBlocks;
import com.hbm.blocks.ModProduction2Blocks;
import com.hbm.blocks.machine.DemonLamp;
import com.hbm.blocks.machine.ModMachineBlocks;
import com.hbm.blocks.multiblock.BlockMultiblockCore;
import com.hbm.capability.HbmLivingProps;
import com.hbm.hazard.HazardSystem;
import com.hbm.items.ModStorageDrumItems;
import com.hbm.items.ModToolItems;
import com.hbm.packet.HbmPackets;
import com.hbm.tileentity.machine.TileEntityMachineExcavator;
import com.hbm.tileentity.machine.TileEntityStorageDrum;
import com.hbm.tileentity.machine.oil.TileEntityOilDrillBase;
import com.hbm.world.feature.BedrockOreFeature;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** GitHub issues 289 to 291: drills under y 0, the demon lamp's dose, menu controls next to a mod that uses blocks itself. */
public final class Gh289To291GameTests {

    private Gh289To291GameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    public static final GameTests.Function EXCAVATOR =
            TESTS.function("gh289_excavator_mines_bedrock_ore_at_the_floor", 40, 8, () -> Gh289To291GameTests::excavator);
    public static final GameTests.Function WELL =
            TESTS.function("gh289_oil_well_drills_under_y_5", 40, 8, () -> Gh289To291GameTests::oilWell);
    public static final GameTests.Function LAMP =
            TESTS.function("gh290_demon_lamp_dose", 40, 12, () -> Gh289To291GameTests::demonLamp);
    public static final GameTests.Function DRUM =
            TESTS.function("gh290_storage_drum_irradiates_beside_it", 40, 12, () -> Gh289To291GameTests::storageDrum);
    public static final GameTests.Function CONTROL =
            TESTS.function("gh291_control_packet_does_not_use_the_block", 40, 8, () -> Gh289To291GameTests::controlPacket);

    private static volatile BlockPos usedByOtherMod;
    private static volatile BlockPos protectedBlock;
    private static final AtomicInteger USES = new AtomicInteger();

    public static void init() {
        GameTestHelpers.onBlockUse(Gh289To291GameTests::clicked);
    }

    /** TerraFirmaCraft runs the block's use from the event for an empty main hand; a land claim refuses both hands. */
    private static InteractionResult clicked(Player player, InteractionHand hand, BlockPos pos) {
        if (pos.equals(protectedBlock)) return InteractionResult.FAIL;
        if (!pos.equals(usedByOtherMod) || hand != InteractionHand.MAIN_HAND || !player.getMainHandItem().isEmpty()) {
            return null;
        }
        USES.incrementAndGet();
        return InteractionResult.SUCCESS;
    }

    /** 1.7: depth rock turns the drill off two blocks above the ore; with it gone the drill mines the ore at the floor. */
    private static void excavator(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos core = helper.absolutePos(new BlockPos(2, 12, 2));
        BlockPos ore = new BlockPos(core.getX(), level.getMinY(), core.getZ());
        TileEntityMachineExcavator drill = placeExcavator(level, core);
        drill.inventory.setStackInSlot(4, new ItemStack(ModToolItems.drillbit_ferro.get()));
        for (BlockPos pos : BlockPos.betweenClosed(ore.offset(-1, 0, -1), ore.offset(1, 0, 1))) {
            level.setBlock(pos, Blocks.BEDROCK.defaultBlockState(), 2);
        }
        BedrockOreFeature.placeDeposit(level, RandomSource.create(1L), ore, new BedrockOreFeature.Deposit(
                () -> new ItemStack(ModOreBlocks.bedrock_ore_base.get()), null, 0xD78A16, 1, ModOreBlocks.stone_depth.get()));
        for (BlockPos pos : BlockPos.betweenClosed(ore.offset(-1, 1, -1), ore.offset(1, 2, 1))) {
            level.setBlock(pos, ModOreBlocks.stone_depth.get().defaultBlockState(), 2);
        }

        int stopped = run(level, core, drill, 5_000);
        boolean mined = hasOre(drill);
        for (BlockPos pos : BlockPos.betweenClosed(ore.offset(-1, 1, -1), ore.offset(1, 2, 1))) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        int reached = run(level, core, drill, 8_000);
        boolean extracted = hasOre(drill);
        for (BlockPos pos : BlockPos.betweenClosed(ore.offset(-1, 0, -1), ore.offset(1, 0, 1))) {
            level.setBlock(pos, Blocks.BEDROCK.defaultBlockState(), 2);
        }
        helper.assertTrue(core.getY() < 0 && stopped == level.getMinY() + 2 && !mined,
                "from y " + core.getY() + " the drill stopped at y " + stopped + " on depth rock, mined " + mined);
        helper.assertTrue(reached == level.getMinY() && extracted, "the drill reached y " + reached + ", extracted " + extracted);
        helper.succeed();
    }

    private static TileEntityMachineExcavator placeExcavator(ServerLevel level, BlockPos core) {
        level.setBlock(core, ModProduction2Blocks.MACHINE_EXCAVATOR.get().defaultBlockState(), 2);
        return (TileEntityMachineExcavator) level.getBlockEntity(core);
    }

    /** Runs the switched-on drill until it turns off or holds ore; returns the lowest y its bit worked at. */
    private static int run(ServerLevel level, BlockPos core, TileEntityMachineExcavator drill, int ticks) {
        drill.enableDrill = true;
        int lowest = core.getY();
        for (int i = 0; i < ticks && drill.enableDrill && !hasOre(drill); i++) {
            drill.power = TileEntityMachineExcavator.maxPower;
            int y = core.getY() - 4 - drill.getTargetDepth();
            TileEntityMachineExcavator.serverTick(level, core, level.getBlockState(core), drill);
            lowest = Math.min(lowest, y);
        }
        return lowest;
    }

    private static boolean hasOre(TileEntityMachineExcavator drill) {
        for (int i = 5; i < 14; i++) if (drill.inventory.getStackInSlot(i).is(ModOreBlocks.bedrock_ore_base.get())) return true;
        return false;
    }

    /** 1.7's derrick drills to y 5 over a floor at 0: five blocks above the floor of this world. */
    private static void oilWell(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos core = helper.absolutePos(new BlockPos(2, 6, 2));
        BlockMultiblockCore.withoutTeardown(() -> level.setBlock(core, ModMachineBlocks.machine_well.get().defaultBlockState(), 2));
        TileEntityOilDrillBase well = (TileEntityOilDrillBase) level.getBlockEntity(core);
        int floor = level.getMinY() + 5;
        helper.assertTrue(core.getY() < 5 && well.getDrillDepth() == floor, "from y " + core.getY() + " the well drills to y "
                + well.getDrillDepth() + ", five above the floor is y " + floor);
        well.tryDrill(core.getY() - 1);
        helper.assertTrue(level.getBlockState(core.below()).is(ModOilBlocks.oil_pipe.get()), "the well laid no pipe under itself");
        helper.succeed();
    }

    /** 100000 / distance², over stone's resistance 6 behind one stone block, as 1.7's TileEntityDemonLamp. */
    private static void demonLamp(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos lamp = helper.absolutePos(new BlockPos(1, 3, 1));
        level.setBlock(lamp, ModDecoContent.lamp_demon.get().defaultBlockState(), 2);
        LivingEntity pig = pig(helper, Vec3.atCenterOf(lamp).add(6D, 0D, 0D));
        DemonLamp.TileEntityDemonLamp.radiate(level, lamp);
        double open = HbmLivingProps.getRadEnv(pig);
        level.setBlock(lamp.east(3), Blocks.STONE.defaultBlockState(), 2);
        HbmLivingProps.setRadEnv(pig, 0D);
        DemonLamp.TileEntityDemonLamp.radiate(level, lamp);
        double shielded = HbmLivingProps.getRadEnv(pig);
        level.setBlock(lamp, Blocks.AIR.defaultBlockState(), 2);
        pig.discard();
        helper.assertTrue(Math.abs(open - 2777.78D) < 1D && Math.abs(shielded - 462.96D) < 1D,
                "six blocks away the lamp gives " + open + " and " + shielded + " behind stone, 1.7 gives 2777.78 and 462.96");
        helper.succeed();
    }

    /** The contents' rads over distance², over stone's resistance 6 behind one stone block, as 1.7's TileEntityStorageDrum. */
    private static void storageDrum(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 3, 1));
        level.setBlock(pos, ModMachineBlocks.machine_storage_drum.get().defaultBlockState(), 2);
        TileEntityStorageDrum drum = (TileEntityStorageDrum) level.getBlockEntity(pos);
        for (int slot = 0; slot < 24; slot++) {
            drum.inventory.setStackInSlot(slot, new ItemStack(ModStorageDrumItems.nuclear_waste_long.get(0)));
        }
        float rads = 0F;
        for (int slot = 0; slot < 24; slot++) rads += (float) HazardSystem.getRawRadsFromStack(drum.inventory.getStackInSlot(slot));
        float expected = rads / 9F;
        level.setBlock(pos.south(2), Blocks.STONE.defaultBlockState(), 2);
        LivingEntity open = pig(helper, Vec3.atCenterOf(pos).add(3D, 0D, 0D));
        LivingEntity shielded = pig(helper, Vec3.atCenterOf(pos).add(0D, 0D, 3D));
        double[] most = {0D, 0D};
        helper.onEachTick(() -> {
            most[0] = Math.max(most[0], HbmLivingProps.getRadEnv(open));
            most[1] = Math.max(most[1], HbmLivingProps.getRadEnv(shielded));
        });
        // long enough for one pulse (every 20 ticks), short enough that the dose, cleared each second, is never two
        helper.runAfterDelay(30, () -> {
            open.discard();
            shielded.discard();
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            helper.assertTrue(expected > 0F && Math.abs(most[0] / expected - 1D) < 0.05D && Math.abs(most[1] * 6D / expected - 1D) < 0.05D,
                    "three blocks away the drum gives " + most[0] + " and " + most[1] + " behind stone, 1.7 gives " + expected
                            + " and " + expected / 6F);
            helper.succeed();
        });
    }

    private static LivingEntity pig(GameTestHelper helper, Vec3 eye) {
        LivingEntity pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(1, 2, 1));
        pig.setNoGravity(true);
        pig.setPos(eye.subtract(0D, pig.getEyeHeight(), 0D));
        return pig;
    }

    private static void controlPacket(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos core = helper.absolutePos(new BlockPos(2, 4, 2));
        TileEntityMachineExcavator drill = placeExcavator(level, core);
        ServerPlayer player = GameTestHelpers.detachedServerPlayer(helper);
        player.setPos(core.getX() + 0.5D, core.getY() + 2D, core.getZ() + 0.5D);
        CompoundTag toggle = new CompoundTag();
        toggle.putBoolean("drill", true);

        USES.set(0);
        usedByOtherMod = core;
        HbmPackets.handleControl(player, core, toggle);
        usedByOtherMod = null;
        boolean toggled = drill.enableDrill;

        protectedBlock = core;
        HbmPackets.handleControl(player, core, toggle);
        protectedBlock = null;
        helper.assertTrue(USES.get() == 0 && toggled,
                "the button ran the block's use " + USES.get() + " time(s) and the toggle is " + toggled);
        helper.assertTrue(drill.enableDrill, "a claim that refuses the click let the button through");
        helper.succeed();
    }
}
