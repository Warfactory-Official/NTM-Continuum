package com.hbm.gametest;

import com.hbm.api.redstoneoverradio.IRORInfo;
import com.hbm.api.redstoneoverradio.IRORInteractive;
import com.hbm.blocks.machine.ModMachineBlocks;
import com.hbm.items.machine.ItemSatellite;
import com.hbm.items.machine.ItemSatellite.EnumSatType;
import com.hbm.module.Calculator;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.satellites.Satellite;
import com.hbm.saveddata.satellites.SatelliteASAT;
import com.hbm.saveddata.satellites.SatelliteHorizons;
import com.hbm.saveddata.satellites.SatelliteMapper;
import com.hbm.saveddata.satellites.SatelliteMiner;
import com.hbm.saveddata.satellites.XSatelliteRegistry;
import com.hbm.tileentity.machine.TileEntityMachineTrackingRadar;
import com.hbm.tileentity.network.TileEntityRadioTorchRelay;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;

import java.util.List;

/** The anti-satellite platform, satellite positions, the tracking radar's RoR side and the calculation relay. */
public final class AntiSatelliteGameTests {

    private AntiSatelliteGameTests() {}

    private static final int ASAT_FREQ = 5894;
    private static final int TARGET_FREQ = 5895;

    /** Missiles load two per pack up to four, a self-aimed shot always hits, an unknown id always misses. */
    public static void asat(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        SatelliteSavedData data = SatelliteSavedData.get(level);
        data.descend(ASAT_FREQ);
        data.descend(TARGET_FREQ);

        Satellite.orbit(level, ItemSatellite.make(EnumSatType.ASAT), ASAT_FREQ, 0, 700, 0);
        helper.assertTrue(data.getSatFromFreq(ASAT_FREQ) instanceof SatelliteASAT, "the ASAT chip launches the platform");
        SatelliteASAT asat = (SatelliteASAT) data.getSatFromFreq(ASAT_FREQ);

        asat.onCommand(level, SatelliteASAT.CMD_FIRE, "1-2-3");
        helper.assertTrue("NO AMMO".equals(asat.tx), "an empty platform answers NO AMMO");

        for (int i = 0; i < 3; i++) Satellite.orbit(level, ItemSatellite.make(EnumSatType.ASAT_AMMO), ASAT_FREQ, 0, 700, 0);
        asat.onCommand(level, SatelliteASAT.CMD_GETMISSILECOUNT);
        helper.assertTrue("4".equals(asat.tx), "three packs load four missiles, got " + asat.tx);

        Satellite.orbit(level, ItemSatellite.make(EnumSatType.SPY), TARGET_FREQ, 0, 700, 0);
        Satellite target = data.getSatFromFreq(TARGET_FREQ);
        helper.assertTrue(target != null && target.posX >= 0 && target.posX < 100_000 && target.posZ < 100_000,
                "a new satellite gets a position in 0..99,999");
        target.onCommand(level, Satellite.CMD_GETPOSITIONDATA);
        helper.assertTrue(target.getPositionData().equals(target.tx), "getpositiondata answers x-y-z");
        helper.assertTrue(XSatelliteRegistry.getFreqFromTargetId(data, target.getPositionData()) == TARGET_FREQ,
                "a target id resolves to its frequency");

        asat.onCommand(level, SatelliteASAT.CMD_FIRE, "not-a-target");
        helper.assertTrue("TARGET MISSED".equals(asat.tx) && asat.missilesLoaded == 3, "an unknown id misses and spends a missile");

        asat.onCommand(level, SatelliteASAT.CMD_FIRE, asat.getPositionData());
        helper.assertTrue("TARGET DESTROYED".equals(asat.tx) && asat.missilesLoaded == 2 && !data.isFreqTaken(ASAT_FREQ),
                "a platform aimed at itself always destroys itself");
        helper.assertTrue(data.isFreqTaken(TARGET_FREQ), "only the platform was removed");
        data.descend(TARGET_FREQ);
        helper.succeed();
    }

    /** Positions and missiles save; Horizons saves no base data, so its position stays 0. */
    public static void positions(GameTestHelper helper) {
        SatelliteSavedData data = new SatelliteSavedData();
        SatelliteMapper mapper = new SatelliteMapper();
        mapper.posX = 11;
        mapper.posY = 22;
        mapper.posZ = 33;
        SatelliteASAT asat = new SatelliteASAT();
        asat.missilesLoaded = 3;
        SatelliteHorizons horizons = new SatelliteHorizons();
        horizons.posX = 44;
        data.sats.put(1, mapper);
        data.sats.put(2, asat);
        data.sats.put(3, horizons);

        Tag tag = SatelliteSavedData.CODEC.encodeStart(NbtOps.INSTANCE, data).result().orElseThrow();
        SatelliteSavedData back = SatelliteSavedData.CODEC.parse(NbtOps.INSTANCE, tag).result().orElseThrow();

        helper.assertTrue("11-22-33".equals(back.getSatFromFreq(1).getPositionData()), "the position round-trips");
        helper.assertTrue(back.getSatFromFreq(2) instanceof SatelliteASAT a && a.missilesLoaded == 3,
                "the platform keeps its missiles");
        helper.assertTrue(back.getSatFromFreq(3).posX == 0, "1.7 SatelliteHorizons.writeToNBT keeps only 'used'");
        helper.assertTrue(List.copyOf(back.sats.keySet()).equals(List.of(1, 2, 3)), "satellites keep launch order");
        helper.assertTrue(!new SatelliteMiner().isTrackable() && !horizons.isTrackable() && mapper.isTrackable(),
                "miners and Horizons cannot be tracked");
        helper.succeed();
    }

    /** Speed from the smallest radar spacing (full at 1,000 blocks) while active, the data stream value and {@code clear}. */
    public static void trackingRadar(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        TileEntityMachineTrackingRadar radar = new TileEntityMachineTrackingRadar(pos,
                ModMachineBlocks.machine_tracking_radar.get().defaultBlockState());
        radar.setLevel(helper.getLevel());

        radar.lastSecondary = pos.offset(1000, 0, 0);
        radar.lastTertiary = pos.offset(0, 0, 2000);
        helper.assertTrue(radar.getProcessingSpeed() == 0D, "no speed without fresh data from both");
        radar.lastSecondaryTimer = 20;
        radar.lastTertiaryTimer = 20;
        helper.assertTrue(radar.getProcessingSpeed() == 0D, "no speed while the radar itself is inactive");
        radar.wasActive = true;
        helper.assertTrue(Math.abs(radar.getProcessingSpeed() - 1D / 300D) < 1E-9, "1,000 blocks is full speed");
        radar.lastSecondary = pos.offset(500, 0, 0);
        helper.assertTrue(Math.abs(radar.getProcessingSpeed() - 0.5D / 300D) < 1E-9, "500 blocks is half speed");

        radar.mode = 1;
        radar.dataStream = 77;
        String stream = radar.provideRORValue(IRORInfo.PREFIX_VALUE + "datastream");
        helper.assertTrue(("sec!" + pos.getX() + ":" + pos.getY() + ":" + pos.getZ() + ":77").equals(stream),
                "a secondary streams sec!x:y:z:data, got " + stream);

        radar.mode = 0;
        radar.knownSats.add(new int[] {1, 2, 3, 4});
        helper.assertTrue("1".equals(radar.provideRORValue(IRORInfo.PREFIX_VALUE + "detectioncount")), "the count of known satellites");
        radar.runRORFunction(IRORInfo.PREFIX_FUNCTION + "clear", new String[0]);
        helper.assertTrue(radar.knownSats.isEmpty(), "clear forgets every known satellite");
        helper.succeed();
    }

    /** {@code $name$} reads the last signal on that channel, empty reads as 0, and rounded panels take 2.6 as 3. */
    public static void relay(GameTestHelper helper) {
        TileEntityRadioTorchRelay relay = new TileEntityRadioTorchRelay(helper.absolutePos(new BlockPos(1, 1, 1)),
                ModMachineBlocks.radio_torch_relay.get().defaultBlockState());
        relay.setExpression("$a$ + $b$ * 2");
        helper.assertTrue(List.copyOf(relay.variables.keySet()).equals(List.of("a", "b")), "the expression names two channels");
        relay.variables.put("a", "3");
        helper.assertTrue("3 + 0 * 2".equals(relay.generateExpression()), "a channel not heard yet reads 0");
        relay.variables.put("b", "4");
        helper.assertTrue(Calculator.evaluateExpression(relay.generateExpression()) == 11D, "3 + 4 * 2 is 11");
        helper.assertTrue(IRORInteractive.parseInt("2.6") == 3 && IRORInteractive.parseLong("-2.4") == -2L,
                "panels round a non-integer signal to the nearest integer");
        helper.succeed();
    }
}
