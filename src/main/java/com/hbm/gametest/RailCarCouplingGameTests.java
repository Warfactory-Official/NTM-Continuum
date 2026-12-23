package com.hbm.gametest;

import com.hbm.blocks.ModRailBlocks;
import com.hbm.blocks.multiblock.MultiblockHandlerXR;
import com.hbm.entity.ModNtmEntities;
import com.hbm.entity.train.EntityRailCarBase;
import com.hbm.entity.train.EntityRailCarBase.TrainCoupling;
import com.hbm.entity.train.TrainCargoTram;
import com.hbm.entity.train.TrainCargoTramTrailer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;

/** Coupled cars share one LTU: the powered tram drags the trailers, couplings survive, no car is discarded. */
public final class RailCarCouplingGameTests {

    private static final int RAILS = 7;
    private static final int RAIL_LENGTH = 5;
    private static final double SPACING = 5.5D;

    private RailCarCouplingGameTests() {}

    private static EntityRailCarBase[] consist(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
        for (int i = 0; i < RAILS; i++) {
            MultiblockHandlerXR.placeAssembled(level, origin.offset(0, 0, RAIL_LENGTH * i), ModRailBlocks.rail_large_straight.get(), Direction.NORTH);
        }

        double startZ = origin.getZ() + 4;
        TrainCargoTram tram = new TrainCargoTram(ModNtmEntities.CARGO_TRAM.get(), level);
        TrainCargoTramTrailer first = new TrainCargoTramTrailer(ModNtmEntities.CARGO_TRAM_TRAILER.get(), level);
        TrainCargoTramTrailer second = new TrainCargoTramTrailer(ModNtmEntities.CARGO_TRAM_TRAILER.get(), level);
        EntityRailCarBase[] cars = {first, tram, second};
        for (int i = 0; i < cars.length; i++) {
            EntityRailCarBase car = cars[i];
            car.snapTo(origin.getX() + 0.5D, origin.getY() + 0.1875D, startZ + SPACING * i, 0F, 0F);
            car.renderX = car.lastRenderX = car.getX();
            car.renderY = car.lastRenderY = car.getY();
            car.renderZ = car.lastRenderZ = car.getZ();
            level.addFreshEntity(car);
        }
        first.couple(TrainCoupling.FRONT, tram);
        tram.couple(TrainCoupling.BACK, first);
        tram.couple(TrainCoupling.FRONT, second);
        second.couple(TrainCoupling.BACK, tram);
        return cars;
    }

    public static void derailedCarDecouplesNeighbours(GameTestHelper helper) {
        EntityRailCarBase[] cars = consist(helper);
        EntityRailCarBase first = cars[0], middle = cars[1], second = cars[2];
        helper.runAfterDelay(5, middle::derail);
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(first.coupledFront == null && second.coupledBack == null
                    && middle.coupledFront == null && middle.coupledBack == null, "derail must decouple both neighbours");
            helper.assertTrue(middle.ltu == null, "derailed car must leave its LTU");
            helper.assertTrue(first.ltu != second.ltu, "survivors must not share the dissolved LTU");
            for (EntityRailCarBase car : cars) car.discard();
            helper.succeed();
        });
    }

    public static void coupledTrainMovesTogether(GameTestHelper helper) {
        EntityRailCarBase[] cars = consist(helper);
        EntityRailCarBase first = cars[0];
        TrainCargoTram tram = (TrainCargoTram) cars[1];
        EntityRailCarBase second = cars[2];
        double z0 = tram.getZ();
        helper.onEachTick(() -> tram.engineSpeed = 0.2D);

        helper.runAfterDelay(60, () -> {
            for (EntityRailCarBase car : cars) {
                helper.assertTrue(!car.isRemoved(), "car " + car + " was discarded");
                helper.assertTrue(car.isOnRail, "car " + car + " derailed");
            }
            helper.assertTrue(first.coupledFront == tram && tram.coupledBack == first
                    && tram.coupledFront == second && second.coupledBack == tram, "couplings must survive the run");
            helper.assertTrue(tram.ltu != null && tram.ltu == first.ltu && tram.ltu == second.ltu, "one LTU spans the consist");
            helper.assertTrue(Math.abs(tram.getZ() - z0) > 3D, "tram moved only " + Math.abs(tram.getZ() - z0));
            for (int i = 0; i + 1 < cars.length; i++) {
                double gap = cars[i].position().distanceTo(cars[i + 1].position());
                helper.assertTrue(Math.abs(gap - SPACING) < 1.5D, "gap between car " + i + " and " + (i + 1) + " is " + gap);
            }
            for (EntityRailCarBase car : cars) car.discard();
            helper.succeed();
        });
    }
}
