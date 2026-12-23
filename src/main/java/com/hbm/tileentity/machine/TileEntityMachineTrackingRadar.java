package com.hbm.tileentity.machine;

import com.hbm.api.energymk2.IEnergyReceiverMK2;
import com.hbm.api.redstoneoverradio.IRORInteractive;
import com.hbm.api.redstoneoverradio.IRORValueProvider;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.inventory.container.ContainerTrackingRadar;
import com.hbm.lib.Library;
import com.hbm.module.portmanager.ModulePortManPower;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.satellites.Satellite;
import com.hbm.saveddata.satellites.SatelliteDetector;
import com.hbm.saveddata.satellites.SatelliteDetector.BurstIntensity;
import com.hbm.saveddata.satellites.SatelliteRayScan;
import com.hbm.saveddata.satellites.SatelliteRayScan.RayEvent;
import com.hbm.saveddata.satellites.SatelliteType;
import com.hbm.sound.ModSounds;
import com.hbm.tileentity.ModBlockEntities;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.tileentity.TilePortShapes;
import com.hbm.tileentity.network.RTTYSystem;
import dev.golem.core.data.DataIn;
import dev.golem.core.data.DataOut;
import dev.golem.core.data.Tags;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 1.7 {@code TileEntityMachineTrackingRadar}. Mode 0 is the primary radar, which finds a random trackable satellite
 * each time its progress fills; modes 1 and 2 stream data a primary takes over RoR ({@code sec}/{@code tert}). The
 * speed grows with the smallest distance between the three radars, up to 1,000 blocks.
 */
public class TileEntityMachineTrackingRadar extends TileEntityMachineBase
        implements MenuProvider, IEnergyReceiverMK2, IControlReceiver, IRORValueProvider, IRORInteractive {

    public float rot = INACTIVE_ROT;
    public float prevRot = INACTIVE_ROT;
    public float lift = INACTIVE_LIFT;
    public float prevLift = INACTIVE_LIFT;

    public static final float SPEED = 0.25F;
    public static final float ACTIVE_ROT = -15F;
    public static final float ACTIVE_LIFT = -45F;
    public static final float INACTIVE_ROT = 0F;
    public static final float INACTIVE_LIFT = -85F;

    public boolean wasActive;

    public long power;
    public static final long maxPower = 100_000_000;
    public double progress;
    public static final long CONSUMPTION = 1_000_000;

    public int mode = -1;
    public int dataStream;
    public int lastSecondaryTimer;
    public int lastTertiaryTimer;
    public @Nullable BlockPos lastSecondary;
    public @Nullable BlockPos lastTertiary;

    /**
     * Four ints each, [frequency, x, y, z]. On the client the first is the satellite type's index in
     * {@code SatelliteType.values()}, for its icon.
     */
    public List<int[]> knownSats = new ArrayList<>();

    protected final ModulePortManPower portman = new ModulePortManPower(this).onlyInput();

    public TileEntityMachineTrackingRadar(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MACHINE_TRACKING_RADAR.get(), pos, state, 1);
    }

    @Override
    public String getDefaultName() {
        return "container.machineTrackingRadar";
    }

    protected PortDef[] cachedPorts;
    public PortDef[] getPorts() { if (cachedPorts == null) cachedPorts = TilePortShapes.refinery(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ()); return cachedPorts; }

    public static void serverTick(Level level, BlockPos pos, BlockState state, TileEntityMachineTrackingRadar te) {
        te.portman.update(te.getPorts());
        te.power = Library.chargeTEFromItems(te.inventory, 0, te.power, maxPower);
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();

        if (te.mode < 0) {
            te.wasActive = false;

        } else {

            // port: 1.7 reads the light-opacity height, which the radar's own blocks do not raise; 10 is its height
            if (te.power < CONSUMPTION || level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) > y + 10) {
                te.wasActive = false;
            } else {
                te.wasActive = true;
                te.power -= CONSUMPTION;

                if (level.getGameTime() % 20 == 0) {
                    SatelliteRayScan.reportEvent(level, x, y, z, RayEvent.INFO_RADIO, 300);
                    SatelliteDetector.reportEvent(level, 60, BurstIntensity.MEDIUM, x, z);
                }
            }

            if (te.mode == 0) {

                double speed = te.getProcessingSpeed();
                if (speed > 0) {
                    te.progress += speed;

                    if (te.progress >= 1D) {
                        te.progress -= 1D;
                        te.discoverNewSat();
                        te.setChanged();
                    }
                }

            } else {

                if (level.getGameTime() % 20 == 0) {
                    te.dataStream = level.getRandom().nextInt();
                }
            }
        }

        if (te.lastSecondaryTimer > 0) te.lastSecondaryTimer--;
        if (te.lastTertiaryTimer > 0) te.lastTertiaryTimer--;

        if (!te.muffled && te.wasActive && (level.getGameTime() + x + z) % 60 == 0) {
            level.playSound(null, x, y, z, ModSounds.SONAR_PING.get(), SoundSource.BLOCKS, 2.0F, 1.25F);
        }

        te.networkPackNT();
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, TileEntityMachineTrackingRadar te) {
        te.prevRot = te.rot;
        te.prevLift = te.lift;

        float targetR = te.wasActive ? ACTIVE_ROT : INACTIVE_ROT;
        float targetL = te.wasActive ? ACTIVE_LIFT : INACTIVE_LIFT;

        if (Math.abs(te.rot - targetR) <= SPEED) te.rot = targetR;
        else if (te.rot < targetR) te.rot += SPEED;
        else if (te.rot > targetR) te.rot -= SPEED;

        if (Math.abs(te.lift - targetL) <= SPEED) te.lift = targetL;
        else if (te.lift < targetL) te.lift += SPEED;
        else if (te.lift > targetL) te.lift -= SPEED;
    }

    public double getProcessingSpeed() {
        if (!this.wasActive) return 0D;
        if (lastSecondaryTimer <= 0 || lastTertiaryTimer <= 0) return 0D;
        if (lastSecondary == null || lastTertiary == null) return 0D;

        int x = worldPosition.getX(), z = worldPosition.getZ();
        double p2s = Math.sqrt((x - lastSecondary.getX()) * (x - lastSecondary.getX()) + (z - lastSecondary.getZ()) * (z - lastSecondary.getZ()));
        double p2t = Math.sqrt((x - lastTertiary.getX()) * (x - lastTertiary.getX()) + (z - lastTertiary.getZ()) * (z - lastTertiary.getZ()));
        double s2t = Math.sqrt((lastSecondary.getX() - lastTertiary.getX()) * (lastSecondary.getX() - lastTertiary.getX()) + (lastSecondary.getZ() - lastTertiary.getZ()) * (lastSecondary.getZ() - lastTertiary.getZ()));

        double min = Math.min(p2s, Math.min(p2t, s2t));
        double maxSpeed = 1D / 300D;

        // max speed once we reach 1,000m
        return Math.min(min * maxSpeed / 1_000D, maxSpeed);
    }

    public void discoverNewSat() {
        if (!(level instanceof ServerLevel server)) return;

        SatelliteSavedData dat = SatelliteSavedData.get(server, worldPosition);
        List<Map.Entry<Integer, Satellite>> sats = new ArrayList<>(dat.sats.entrySet());

        if (sats.isEmpty()) return;

        Map.Entry<Integer, Satellite> randEntry = sats.get(server.getRandom().nextInt(sats.size()));
        Satellite sat = randEntry.getValue();

        if (!sat.isTrackable()) return;

        for (int[] known : this.knownSats) {
            if (known[0] == randEntry.getKey()) return; // if we already have this satellite, skip
        }
        this.knownSats.add(new int[] {randEntry.getKey(), sat.posX, sat.posY, sat.posZ});
    }

    @Override
    public void serialize(RegistryFriendlyByteBuf buf) {
        super.serialize(buf);
        buf.writeLong(power);
        buf.writeByte((byte) mode);
        buf.writeByte((byte) lastSecondaryTimer);
        buf.writeByte((byte) lastTertiaryTimer);
        buf.writeFloat((float) progress); // client doesn't need as much precision
        buf.writeBoolean(wasActive);

        // port: 1.7 counts a satellite that has left orbit but skips its row, which misreads the packet
        List<int[]> rows = new ArrayList<>();
        if (level instanceof ServerLevel server) {
            SatelliteSavedData dat = SatelliteSavedData.get(server, worldPosition);
            for (int[] values : knownSats) {
                Satellite sat = dat.sats.get(values[0]);
                if (sat == null) continue;
                rows.add(new int[] {SatelliteType.values().indexOf(sat.type()), values[1], values[2], values[3]});
            }
        }
        buf.writeInt(rows.size());
        for (int[] row : rows) for (int value : row) buf.writeInt(value);
    }

    @Override
    public void deserialize(RegistryFriendlyByteBuf buf) {
        super.deserialize(buf);
        this.power = buf.readLong();
        this.mode = buf.readByte();
        this.lastSecondaryTimer = buf.readByte();
        this.lastTertiaryTimer = buf.readByte();
        this.progress = buf.readFloat();
        this.wasActive = buf.readBoolean();

        int sats = buf.readInt();
        knownSats.clear();
        for (int i = 0; i < sats; i++) {
            knownSats.add(new int[] {buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt()});
        }
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return Library.isBattery(stack);
    }

    @Override
    public void setRemoved() {
        if (level != null) portman.destroy();
        super.setRemoved();
    }

    @Override
    protected void loadData(DataIn input) {
        super.loadData(input);
        this.power = input.getLongOr("power", 0L);
        this.progress = input.getDoubleOr("progress", 0D);
        this.mode = input.getIntOr("mode", -1);
        this.dataStream = input.getIntOr("dataStream", 0);
        this.lastSecondaryTimer = input.getIntOr("lastSecondaryTimer", 0);
        this.lastTertiaryTimer = input.getIntOr("lastTertiaryTimer", 0);
        this.lastSecondary = fromArray(input.getIntArrayOr("lastSecondary", new int[0]));
        this.lastTertiary = fromArray(input.getIntArrayOr("lastTertiary", new int[0]));

        this.knownSats.clear();
        int satCount = input.getIntOr("satCount", 0);

        for (int i = 0; i < satCount; i++) {
            int[] sat = input.getIntArrayOr("s" + i, new int[0]);
            if (sat.length == 4) knownSats.add(sat);
        }
    }

    @Override
    protected void saveData(DataOut output) {
        super.saveData(output);
        output.putLong("power", power);
        output.putDouble("progress", progress);
        output.putInt("mode", mode);
        output.putInt("dataStream", dataStream);
        output.putInt("lastSecondaryTimer", lastSecondaryTimer);
        output.putInt("lastTertiaryTimer", lastTertiaryTimer);
        if (lastSecondary != null) output.putIntArray("lastSecondary", toArray(lastSecondary));
        if (lastTertiary != null) output.putIntArray("lastTertiary", toArray(lastTertiary));

        output.putInt("satCount", knownSats.size());
        for (int i = 0; i < knownSats.size(); i++) {
            output.putIntArray("s" + i, knownSats.get(i));
        }
    }

    /** 1.7 {@code BlockPos.fromArray}: three ints or null. */
    protected static @Nullable BlockPos fromArray(int[] coords) {
        if (coords == null || coords.length != 3) return null;
        return new BlockPos(coords[0], coords[1], coords[2]);
    }

    protected static int[] toArray(BlockPos pos) {
        return new int[] {pos.getX(), pos.getY(), pos.getZ()};
    }

    @Override public long getPower() { return power; }
    @Override public void setPower(long power) { this.power = power; }
    @Override public long getMaxPower() { return maxPower; }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ContainerTrackingRadar(containerId, playerInventory, this);
    }

    @Override
    public boolean hasPermission(Player player) {
        return stillValid(player);
    }

    @Override
    public void receiveControl(CompoundTag data) {

        if (data.contains("b")) {
            int mode = Mth.clamp(Tags.getByteOr(data, "b", (byte) 0), 0, 2);
            if (this.mode == mode) {
                this.mode = -1;
            } else {
                this.mode = mode;
            }
            this.setChanged();
        }
    }

    @Override
    public String[] getFunctionInfo() {
        return new String[] {
                this.mode > 0 ? PREFIX_VALUE + "datastream" : PREFIX_VALUE + "detectioncount",
                PREFIX_FUNCTION + "sec" + NAME_SEPARATOR + "x" + PARAM_SEPARATOR + "y" + PARAM_SEPARATOR + "z" + PARAM_SEPARATOR + "data",
                PREFIX_FUNCTION + "tert" + NAME_SEPARATOR + "x" + PARAM_SEPARATOR + "y" + PARAM_SEPARATOR + "z" + PARAM_SEPARATOR + "data",
                PREFIX_FUNCTION + "getdata" + NAME_SEPARATOR + "index" + PARAM_SEPARATOR + "returnfreq",
                PREFIX_FUNCTION + "clear",
        };
    }

    @Override
    public String provideRORValue(String name) {
        int x = worldPosition.getX(), y = worldPosition.getY(), z = worldPosition.getZ();
        if (this.mode > 0) {
            if ((PREFIX_VALUE + "datastream").equals(name)) return (mode == 1 ? "sec" : "tert") + NAME_SEPARATOR + x + PARAM_SEPARATOR + y + PARAM_SEPARATOR + z + PARAM_SEPARATOR + this.dataStream;
        }
        if (mode == 0) {
            if ((PREFIX_VALUE + "detectioncount").equals(name)) return "" + this.knownSats.size();
        }
        return null;
    }

    @Override
    public String runRORFunction(String name, String[] params) {

        if (name.equals(PREFIX_FUNCTION + "sec") && params.length == 4) {
            BlockPos pos = isDataValid(params, 1);
            if (pos != null) {
                this.lastSecondary = pos;
                this.lastSecondaryTimer = 20;
            }
        }

        if (name.equals(PREFIX_FUNCTION + "tert") && params.length == 4) {
            BlockPos pos = isDataValid(params, 2);
            if (pos != null) {
                this.lastTertiary = pos;
                this.lastTertiaryTimer = 20;
            }
        }

        if (name.equals(PREFIX_FUNCTION + "getdata") && params.length == 2) {
            int index = IRORInteractive.parseInt(params[0]) - 1;
            if (index < 0 || index >= this.knownSats.size()) return null;
            int[] sat = this.knownSats.get(index);
            if (level != null) RTTYSystem.broadcast(level, params[1], sat[1] + "-" + sat[2] + "-" + sat[3]);
        }

        if (name.equals(PREFIX_FUNCTION + "clear")) {
            this.knownSats.clear();
            this.setChanged();
        }

        return null;
    }

    protected @Nullable BlockPos isDataValid(String[] params, int requiredMode) {
        int x = IRORInteractive.parseInt(params[0]);
        int y = IRORInteractive.parseInt(params[1]);
        int z = IRORInteractive.parseInt(params[2]);
        int d = IRORInteractive.parseInt(params[3]);
        BlockPos pos = new BlockPos(x, y, z);
        if (level == null || !level.isLoaded(pos)) return null;
        BlockEntity tile = level.getBlockEntity(pos);
        if (!(tile instanceof TileEntityMachineTrackingRadar)) tile = MultiblockSurface.coreEntity(level, pos);
        if (tile instanceof TileEntityMachineTrackingRadar radar) {
            if (radar.dataStream == d && radar.mode == requiredMode && radar.wasActive) {
                return pos;
            }
        }
        return null;
    }
}
