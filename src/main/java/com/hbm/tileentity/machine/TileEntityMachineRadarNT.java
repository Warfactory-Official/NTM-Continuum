package com.hbm.tileentity.machine;

import com.hbm.api.block.IRadarCommandReceiver;
import com.hbm.api.energymk2.IEnergyReceiverMK2;
import com.hbm.api.entity.IRadarDetectableNT;
import com.hbm.api.entity.IRadarDetectableNT.RadarScanParams;
import com.hbm.api.entity.RadarEntry;
import com.hbm.capability.HbmLivingProps;
import com.hbm.interfaces.IControlReceiver;
import com.hbm.inventory.container.ContainerMachineRadarNT;
import com.hbm.items.ISatChip;
import com.hbm.items.ModRadarUtilityItems;
import com.hbm.items.ModSatelliteItems;
import com.hbm.items.tool.ItemCoordinateBase;
import com.hbm.lib.DirPos;
import com.hbm.lib.ForgeDirection;
import com.hbm.lib.Library;
import com.hbm.saveddata.SatelliteSavedData;
import com.hbm.saveddata.satellites.Satellite;
import com.hbm.saveddata.satellites.SatelliteDetector;
import com.hbm.saveddata.satellites.SatelliteRayScan;
import com.hbm.sound.ModSounds;
import com.hbm.tileentity.ModRadarUtilityBlockEntities;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.turret.TileEntityTurretRadarCommandBase;
import dev.golem.core.data.DataIn;
import dev.golem.core.data.DataOut;
import dev.golem.core.data.Tags;
import dev.golem.core.gui.Menus;
import dev.golem.core.world.Chunks;
import dev.golem.core.world.Regions;
import dev.golem.core.world.SubLevels;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.tileentity.TilePortShapes;
import com.google.gson.JsonObject;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;
import com.hbm.tileentity.IConfigurableMachine;

/**
 * 1.7 {@code TileEntityMachineRadarNT}: "Now with SmЯt™ lag-free entity detection! (patent pending)".
 *
 * <p>Every server tick one global sweep collects the few entities any radar could care about into
 * {@link #matchingEntities}; each radar then filters that short list by range and altitude, turns hits into
 * {@link RadarEntry} blips through {@link #converters}, and derives its redstone from them. Slots 0-7 hold
 * link items (a radar linker aims launch commands, typed 1-8 over the map), slot 8 a linker to a screen, slot 9
 * a battery. The height map is sampled a hundred cells a tick into a 200x200 byte image.
 *
 * <p>Deliberate differences, each forced: the dimension of an entry is its level; the sweep runs at the end of
 * the server tick rather than the start, which is the same moment for the next tick's radars; the map only
 * reads loaded chunks, and for the rest the height map saved in the region file (1.7 {@code provideChunk}: off disk,
 * never generated) through Core's asynchronous {@code Chunks.readSavedHeights}, started {@link #PREFETCH_TICKS} ticks
 * before the slot is visited so a saved cell appears on the first sweep as in 1.7 ({@link #generateChunks} still
 * generates as 1.7's did). There is no legacy {@code IRadarDetectable} converter
 * because no port entity implements the legacy interface.
 */
public class TileEntityMachineRadarNT extends TileEntityMachineBase implements IEnergyReceiverMK2, MenuProvider,
        IControlReceiver {

    public boolean scanMissiles = true;
    public boolean scanShells = true;
    public boolean scanPlayers = true;
    public boolean smartMode = true;
    public boolean redMode = true;
    public boolean showMap = false;

    public boolean jammed = false;

    public float prevRotation;
    public float rotation;

    public long power = 0;

    protected int pingTimer = 0;
    protected int lastPower;
    protected static final int maxTimer = 80;

    public static int maxPower = 100_000;
    public static int consumption = 500;
    public static int radarRange = 1_000;
    public static int radarBuffer = 30;
    public static int radarAltitude = 55;
    public static int chunkLoadCap = 10;
    public static boolean generateChunks = false;

    /** 1.7 reads {@code I:chunkLoadCap} but never writes it, so it stays out of a fresh file. */
    public static final IConfigurableMachine CONFIG = new IConfigurableMachine() {
        @Override public String getConfigName() { return "radar"; }

        @Override public void readIfPresent(JsonObject obj) {
            maxPower = IConfigurableMachine.grab(obj, "L:powerCap", maxPower);
            consumption = IConfigurableMachine.grab(obj, "L:consumption", consumption);
            radarRange = IConfigurableMachine.grab(obj, "I:radarRange", radarRange);
            radarBuffer = IConfigurableMachine.grab(obj, "I:radarBuffer", radarBuffer);
            radarAltitude = IConfigurableMachine.grab(obj, "I:radarAltitude", radarAltitude);
            chunkLoadCap = IConfigurableMachine.grab(obj, "I:chunkLoadCap", chunkLoadCap);
            generateChunks = IConfigurableMachine.grab(obj, "B:generateChunks", generateChunks);
        }

        @Override public void writeConfig(JsonWriter writer) throws IOException {
            writer.name("L:powerCap").value(maxPower);
            writer.name("L:consumption").value(consumption);
            writer.name("I:radarRange").value(radarRange);
            writer.name("I:radarBuffer").value(radarBuffer);
            writer.name("I:radarAltitude").value(radarAltitude);
            writer.name("B:generateChunks").value(generateChunks);
        }
    };

    public byte[] map = new byte[40_000];
    public boolean clearFlag = false;

    /** Replaced wholesale by the owner tick; a published list is never mutated, so main may read it. */
    public volatile List<RadarEntry> entries = new ArrayList<>();

    /**
     * Where the radar is in the world, which is where it scans, maps and measures from: its own block, unless that
     * block rides a moving sub-level (Create Aeronautics), whose blocks sit far from where the structure is. Taken
     * every server tick and synced, because the screen lays blips out relative to it.
     */
    public BlockPos origin;

    public TileEntityMachineRadarNT(BlockPos pos, BlockState state) {
        this(ModRadarUtilityBlockEntities.RADAR.get(), pos, state);
    }

    protected TileEntityMachineRadarNT(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, 10);
        this.origin = pos;
    }

    @Override
    public String getDefaultName() {
        return "container.radar";
    }

    public int getRange() {
        return radarRange;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, TileEntityMachineRadarNT radar) {
        radar.updateServer((ServerLevel) level);
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, TileEntityMachineRadarNT radar) {
        if (radar.map == null || radar.map.length != 40_000) radar.map = new byte[40_000];
        radar.prevRotation = radar.rotation;
        if (radar.power > 0) radar.rotation += 5F;

        if (radar.rotation >= 360) {
            radar.rotation -= 360F;
            radar.prevRotation -= 360F;
        }
    }

    protected void updateServer(ServerLevel level) {
        if (this.map == null || this.map.length != 40_000) this.map = new byte[40_000];
        this.origin = SubLevels.toWorldBlock(level, worldPosition);
        int x0 = origin.getX(), y0 = origin.getY(), z0 = origin.getZ();

        // 1.7 charges from slot 9 and then again from slot 0 - slot 0 is the first link slot; the odd second
        // charge is kept, a battery in it works
        this.power = Library.chargeTEFromItems(inventory, 9, power, maxPower);
        this.power = Library.chargeTEFromItems(inventory, 0, power, maxPower);

        this.setupPowerPorts(getPorts());
        this.updateAllPorts();
        this.receivePower();
        this.jammed = false;
        allocateTargets(level);

        if (this.lastPower != getRedPower()) {
            this.setChanged();
            updateRedstone(level);
        }
        lastPower = getRedPower();

        if (!this.muffled) {
            pingTimer++;
            if (power > 0 && pingTimer >= maxTimer) {
                level.playSound(null, x0, y0, z0, ModSounds.SONAR_PING.get(), SoundSource.BLOCKS, 5.0F, 1.0F);
                pingTimer = 0;
            }
        }

        if (this.showMap) {
            int slot = (int) (level.getGameTime() % 400);
            sampleSlot(level, slot);
            // the saved chunks of a slot a few ticks ahead are read off disk now, so they are ready when it is visited
            prefetchSlot(level, (slot + PREFETCH_TICKS) % 400);
        }

        ItemStack screenLink = inventory.getStackInSlot(8);
        if (!screenLink.isEmpty() && screenLink.getItem() == ModRadarUtilityItems.radar_linker.get()) {
            BlockPos pos = ItemCoordinateBase.getPosition(screenLink);
            if (pos != null && level.isLoaded(pos)) {
                List<RadarEntry> snapshot = this.entries;
                BlockPos radarPos = worldPosition;
                int range = this.getRange();
                Regions.onOwner(level, pos, () -> {
                    if (level.getBlockEntity(pos) instanceof TileEntityMachineRadarScreen screen) {
                        screen.entries.clear();
                        screen.entries.addAll(snapshot);
                        screen.refX = x0;
                        screen.refY = y0;
                        screen.refZ = z0;
                        screen.radarPos = radarPos;
                        screen.range = range;
                        screen.linked = true;
                        screen.networkPackNT();
                    }
                });
            }
        }

        commandLinkedTurrets(level);

        this.networkPackNT();
        if (this.clearFlag) {
            this.map = new byte[40_000];
            this.clearFlag = false;
        }
    }

    /**
     * One tick's hundred cells of the map (1.7's body of the {@code showMap} loop). A cell whose chunk is loaded is
     * read live; otherwise, while it is still blank and the tick's {@link #chunkLoadCap} is not spent, it is filled
     * from the region file: a saved chunk shows its height map and costs one load of the cap (once per chunk, as 1.7's
     * loaded chunk answered the rest of its cells through the loaded branch), a chunk that was never saved reads as
     * 1.7's {@code getHeightValue} did on an absent chunk - 0, clamped to 50, which the screen draws black - and costs
     * nothing. A read still in flight leaves the cell blank for the next sweep.
     */
    public void sampleSlot(ServerLevel level, int slot) {
        int x0 = origin.getX(), z0 = origin.getZ();
        int chunkLoads = 0;
        Set<Long> loaded = null;
        Map<Long, List<int[]>> mainLoads = null;
        if (slot == 0) queuedLoads.clear();
        for (int i = 0; i < 100; i++) {
            int index = slot * 100 + i;
            int iX = (index % 200) * getRange() * 2 / 200;
            int iZ = index / 200 * getRange() * 2 / 200;

            int x = x0 - getRange() + iX;
            int z = z0 - getRange() + iZ;

            if (level.hasChunk(x >> 4, z >> 4)) {
                this.map[index] = (byte) Mth.clamp(height(level, x, z), 50, 128);
            } else if (this.map[index] == 0) {
                if (generateChunks) {
                    if (Regions.onRegionThread()) {
                        long key = Chunks.key(x >> 4, z >> 4);
                        List<int[]> cells = mainLoads == null ? null : mainLoads.get(key);
                        if (cells == null) {
                            if (chunkLoads >= chunkLoadCap || !queuedLoads.add(key)) continue;
                            chunkLoads++;
                            if (mainLoads == null) mainLoads = new HashMap<>();
                            mainLoads.put(key, cells = new ArrayList<>());
                        }
                        cells.add(new int[] {index, x, z});
                        continue;
                    }
                    if (chunkLoads >= chunkLoadCap) continue;
                    level.getChunk(x >> 4, z >> 4);
                    this.map[index] = (byte) Mth.clamp(height(level, x, z), 50, 128);
                    chunkLoads++;
                    continue;
                }
                long key = Chunks.key(x >> 4, z >> 4);
                if (chunkLoads >= chunkLoadCap && (loaded == null || !loaded.contains(key))) continue;
                // 1.7 WorldUtil.provideChunk: the chunk off disk if it was ever saved, never generated
                int[] heights = savedHeights(level, x >> 4, z >> 4);
                if (heights == null) continue;
                if (heights == NEVER_SAVED) {
                    this.map[index] = 50;
                } else {
                    this.map[index] = (byte) Mth.clamp(heights[(x & 15) + (z & 15) * 16], 50, 128);
                    if (loaded == null) loaded = new HashSet<>();
                    if (loaded.add(key)) chunkLoads++;
                }
            }
        }
        if (mainLoads == null) return;
        // generation is main-only, and nothing holds the chunk after, so main samples the cells right after loading
        byte[] target = this.map;
        for (List<int[]> cells : mainLoads.values()) {
            Regions.onMain(level, null, () -> {
                level.getChunk(cells.get(0)[1] >> 4, cells.get(0)[2] >> 4);
                for (int[] cell : cells) target[cell[0]] = (byte) Mth.clamp(height(level, cell[1], cell[2]), 50, 128);
            });
        }
    }

    /**
     * Starts the region-file reads of a slot's blank, unloaded cells before the slot is visited. One slot is a hundred
     * cells in one row - at most about sixty-four chunks - so a tick starts at most that many, and no more than
     * {@link #MAX_READS_IN_FLIGHT} are ever pending. The IO worker does the work; this only queues it, never blocks, and
     * leaves applying the results (and {@link #chunkLoadCap}) to {@link #sampleSlot}.
     */
    public void prefetchSlot(ServerLevel level, int slot) {
        if (generateChunks) return;
        long previous = Long.MIN_VALUE;
        for (int i = 0; i < 100; i++) {
            int index = slot * 100 + i;
            if (this.map[index] != 0) continue;
            int x = origin.getX() - getRange() + (index % 200) * getRange() * 2 / 200;
            int z = origin.getZ() - getRange() + index / 200 * getRange() * 2 / 200;
            long key = Chunks.key(x >> 4, z >> 4);
            if (key == previous) continue;
            previous = key;
            if (level.hasChunk(x >> 4, z >> 4) || savedChunks.containsKey(key)) continue;
            if (readsInFlight.get() >= MAX_READS_IN_FLIGHT) return;
            startRead(level, x >> 4, z >> 4, key);
        }
    }

    /**
     * Saved height maps of unloaded chunks, read off the region files through Core {@code Chunks.readSavedHeights}
     * (no loading, no generation). The read is asynchronous and started once per chunk, ahead of the visit by
     * {@link #prefetchSlot} or at the visit when that was missed.
     */
    protected final Map<Long, CompletableFuture<int[]>> savedChunks = new HashMap<>();
    protected final AtomicInteger readsInFlight = new AtomicInteger();
    /** Chunks a region thread asked main to generate this sweep. */
    protected final Set<Long> queuedLoads = new HashSet<>();
    /** The answer for a chunk that was never saved, or is no finished chunk: no height map, 1.7's absent chunk. */
    protected static final int[] NEVER_SAVED = new int[0];
    protected static final int PREFETCH_TICKS = 8;
    protected static final int MAX_READS_IN_FLIGHT = 256;

    /** Region-file reads started and not yet answered (GameTests wait on this instead of a fixed tick count). */
    public int readsInFlight() {
        return readsInFlight.get();
    }

    protected void startRead(ServerLevel server, int cx, int cz, long key) {
        if (savedChunks.size() > 16384) savedChunks.clear(); // a full 1000-block range is 15,625 chunks
        readsInFlight.incrementAndGet();
        savedChunks.put(key, Chunks.readSavedHeights(server, cx, cz, Heightmap.Types.MOTION_BLOCKING)
                .thenApply(h -> h == null ? NEVER_SAVED : h)
                .whenComplete((h, error) -> readsInFlight.decrementAndGet()));
    }

    /** The saved heights of an unloaded chunk; {@link #NEVER_SAVED} for none; null while the read is still in flight. */
    protected int @Nullable [] savedHeights(ServerLevel server, int cx, int cz) {
        long key = Chunks.key(cx, cz);
        CompletableFuture<int[]> read = savedChunks.get(key);
        if (read == null) {
            startRead(server, cx, cz, key);
            return null;
        }
        if (!read.isDone()) return null;
        int[] heights = read.getNow(NEVER_SAVED);
        return heights.length == 256 ? heights : NEVER_SAVED;
    }

    /** 1.7 {@code getHeightValue}: the first light-blocking block from the top, water and leaves included. */
    protected static int height(Level level, int x, int z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
    }

    /** 1.7 {@code updateRedstoneConnection} for every connection point: the neighbours, then through them. */
    protected void updateRedstone(Level level) {
        level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        for (PortDef port : getPorts()) for (DirPos pos : port.portConnections) level.updateNeighborsAt(pos.getPos(), getBlockState().getBlock());
    }

    protected PortDef[] cachedPorts;
    public PortDef[] getPorts() { if (cachedPorts == null) cachedPorts = TilePortShapes.around(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ()); return cachedPorts; }

    /** 1.7 subscribed the four horizontal sides; a cable above or below does not connect. */
    @Override
    public boolean canConnect(ForgeDirection dir) {
        return dir == ForgeDirection.NORTH || dir == ForgeDirection.SOUTH || dir == ForgeDirection.EAST
                || dir == ForgeDirection.WEST;
    }

    @Override
    public void serialize(RegistryFriendlyByteBuf buf) {
        super.serialize(buf);
        buf.writeLong(this.power);
        buf.writeBoolean(this.scanMissiles);
        buf.writeBoolean(this.scanShells);
        buf.writeBoolean(this.scanPlayers);
        buf.writeBoolean(this.smartMode);
        buf.writeBoolean(this.redMode);
        buf.writeBoolean(this.showMap);
        buf.writeBoolean(this.jammed);
        buf.writeBlockPos(this.origin);
        List<RadarEntry> published = entries;
        buf.writeInt(published.size());
        for (RadarEntry entry : published) entry.toBytes(buf);
        if (this.clearFlag) {
            buf.writeBoolean(true);
        } else {
            buf.writeBoolean(false);
            if (this.showMap && level != null) {
                buf.writeBoolean(true);
                short index = (short) (level.getGameTime() % 400);
                buf.writeShort(index);
                for (int i = index * 100; i < (index + 1) * 100; i++) {
                    buf.writeByte(this.map[i]);
                }
            } else {
                buf.writeBoolean(false);
            }
        }
    }

    @Override
    public void deserialize(RegistryFriendlyByteBuf buf) {
        super.deserialize(buf);
        this.power = buf.readLong();
        this.scanMissiles = buf.readBoolean();
        this.scanShells = buf.readBoolean();
        this.scanPlayers = buf.readBoolean();
        this.smartMode = buf.readBoolean();
        this.redMode = buf.readBoolean();
        this.showMap = buf.readBoolean();
        this.jammed = buf.readBoolean();
        this.origin = buf.readBlockPos();
        int count = buf.readInt();
        this.entries.clear();
        for (int i = 0; i < count; i++) {
            RadarEntry entry = new RadarEntry();
            entry.fromBytes(buf);
            this.entries.add(entry);
        }
        if (buf.readBoolean()) { // clear flag
            this.map = new byte[40_000];
        } else if (buf.readBoolean()) { // map enabled
            int index = buf.readShort();
            for (int i = index * 100; i < (index + 1) * 100; i++) {
                this.map[i] = buf.readByte();
            }
        }
    }

    @Override
    protected void loadData(DataIn input) {
        super.loadData(input);
        this.power = input.getLongOr("power", 0L);
        this.scanMissiles = input.getBooleanOr("scanMissiles", false);
        this.scanShells = input.getBooleanOr("scanShells", false);
        this.scanPlayers = input.getBooleanOr("scanPlayers", false);
        this.smartMode = input.getBooleanOr("smartMode", false);
        this.redMode = input.getBooleanOr("redMode", false);
        this.showMap = input.getBooleanOr("showMap", false);
        input.getIntArray("map").ifPresent(packed -> this.map = unpack(packed));
    }

    @Override
    protected void saveData(DataOut output) {
        super.saveData(output);
        output.putLong("power", power);
        output.putBoolean("scanMissiles", scanMissiles);
        output.putBoolean("scanShells", scanShells);
        output.putBoolean("scanPlayers", scanPlayers);
        output.putBoolean("smartMode", smartMode);
        output.putBoolean("redMode", redMode);
        output.putBoolean("showMap", showMap);
        output.putIntArray("map", pack(map));
    }

    /** The data layer has no byte arrays, so the 1.7 {@code map} byte array travels four bytes per int. */
    static int[] pack(byte[] bytes) {
        int[] out = new int[(bytes.length + 3) / 4];
        for (int i = 0; i < bytes.length; i++) out[i >> 2] |= (bytes[i] & 0xFF) << ((i & 3) * 8);
        return out;
    }

    static byte[] unpack(int[] ints) {
        byte[] out = new byte[40_000];
        for (int i = 0; i < out.length && (i >> 2) < ints.length; i++) out[i] = (byte) (ints[i >> 2] >>> ((i & 3) * 8));
        return out;
    }

    protected void allocateTargets(ServerLevel level) {
        List<RadarEntry> found = new ArrayList<>();
        try {
            scanInto(level, found);
        } finally {
            this.entries = found;
        }
    }

    protected void scanInto(ServerLevel level, List<RadarEntry> found) {
        if (origin.getY() < radarAltitude) return;
        if (this.power < consumption) {
            this.power = 0;
            return;
        }
        this.power -= consumption;

        int scan = this.getRange();
        double cx = origin.getX() + 0.5, cz = origin.getZ() + 0.5;

        RadarScanParams params = new RadarScanParams(this.scanMissiles, this.scanShells, this.scanPlayers, this.smartMode);

        for (Entity e : matching()) {

            if (e.level() == level && Math.abs(e.getX() - cx) <= scan && Math.abs(e.getZ() - cz) <= scan
                    && e.getY() - origin.getY() > radarBuffer) {

                if (e instanceof LivingEntity living && HbmLivingProps.getDigamma(living) > 0.001) {
                    this.jammed = true;
                    found.clear();
                    return;
                }

                for (Function<Scan, RadarEntry> converter : converters) {
                    RadarEntry entry = converter.apply(new Scan(e, this, params));
                    if (entry != null) {
                        found.add(entry);
                        break;
                    }
                }
            }
        }

        if (level.getGameTime() % 20 == 0) {
            SatelliteDetector.reportEvent(level, SatelliteDetector.DURATION_MEDIUM,
                    SatelliteDetector.BurstIntensity.MEDIUM, origin.getX(), origin.getZ());
            SatelliteRayScan.reportEvent(level, origin.getX(), origin.getY(), origin.getZ(),
                    SatelliteRayScan.RayEvent.INFO_RADAR, 200);
        }
    }

    public int getRedPower() {

        if (!entries.isEmpty()) {

            /// PROXIMITY ///
            if (redMode) {

                double maxRange = this.getRange() * Math.sqrt(2D);
                int power = 0;

                for (RadarEntry e : entries) {
                    if (!e.redstone) continue;
                    double dist = Math.sqrt(Math.pow(e.posX - origin.getX(), 2) + Math.pow(e.posZ - origin.getZ(), 2));
                    int p = 15 - (int) Math.floor(dist / maxRange * 15);

                    if (p > power) power = p;
                }

                return power;

            /// TIER ///
            } else {

                int power = 0;

                for (RadarEntry e : entries) {
                    if (!e.redstone) continue;
                    if (e.blipLevel + 1 > power) {
                        power = e.blipLevel + 1;
                    }
                }

                return power;
            }
        }

        return 0;
    }

    @Override public void setPower(long i) { power = i; }
    @Override public long getPower() { return power; }
    @Override public long getMaxPower() { return maxPower; }

    /** 1.7 {@code isUseableByPlayer}: within reach of the radar, or of the screen the linker in slot 8 points at. */
    @Override
    public boolean stillValid(Player player) {
        if (level == null || player.level() != level) return false;
        if (super.stillValid(player)) return true;
        if (level.getBlockEntity(worldPosition) != this) return false;

        ItemStack link = inventory.getStackInSlot(8);
        if (link.isEmpty() || link.getItem() != ModRadarUtilityItems.radar_linker.get()) return false;

        BlockPos pos = ItemCoordinateBase.getPosition(link);
        return pos != null && player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D
                && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof TileEntityMachineRadarScreen;
    }

    @Override
    public boolean hasPermission(Player player) {
        return stillValid(player);
    }

    @Override public void receiveControl(CompoundTag data) { }

    @Override
    public void receiveControl(Player player, CompoundTag data) {

        if (Tags.contains(data, "missiles")) this.scanMissiles = !this.scanMissiles;
        if (Tags.contains(data, "shells")) this.scanShells = !this.scanShells;
        if (Tags.contains(data, "players")) this.scanPlayers = !this.scanPlayers;
        if (Tags.contains(data, "smart")) this.smartMode = !this.smartMode;
        if (Tags.contains(data, "red")) this.redMode = !this.redMode;
        if (Tags.contains(data, "map")) this.showMap = !this.showMap;
        if (Tags.contains(data, "clear")) this.clearFlag = true;

        if (Tags.contains(data, "gui1") && player instanceof ServerPlayer serverPlayer) {
            Menus.openWithPos(serverPlayer, this, worldPosition);
        }

        if (Tags.contains(data, "link")) {
            int id = Tags.getIntOr(data, "link", -1);
            if (id < 0 || id > 7) return;
            ItemStack link = inventory.getStackInSlot(id);

            // 1.7: a sat_relay in the link slot hands a map click to the satellite on its frequency
            if (!link.isEmpty() && link.getItem() == ModSatelliteItems.sat_relay.get()
                    && level instanceof ServerLevel server) {
                Satellite sat = SatelliteSavedData.get(server)
                        .getSatFromFreq(ISatChip.getFreqS(link));

                if (sat != null && Tags.contains(data, "launchPosX")) {
                    int x = Tags.getIntOr(data, "launchPosX", 0);
                    int z = Tags.getIntOr(data, "launchPosZ", 0);
                    int y = 60; // 1.7: "one day I will make radars transmit Y coordinate as well"
                    bleep(player);
                    sat.onCoordAction(server, player, x, y, z);
                    SatelliteSavedData.get(server).setDirty();
                }
            }
            if (!link.isEmpty() && link.getItem() == ModRadarUtilityItems.radar_linker.get()) {
                BlockPos pos = ItemCoordinateBase.getPosition(link);

                if (pos != null && level instanceof ServerLevel server) {
                    if (Tags.contains(data, "launchEntity")) {
                        int entityId = Tags.getIntOr(data, "launchEntity", -1);
                        Regions.onOwner(server, pos, () -> {
                            if (server.getBlockEntity(pos) instanceof IRadarCommandReceiver rec
                                    && !(rec instanceof TileEntityTurretRadarCommandBase)) {
                                Entity entity = server.getEntity(entityId);
                                if (entity != null && rec.sendCommandEntity(entity)) bleep(player);
                            }
                        });
                    } else if (Tags.contains(data, "launchPosX")) {
                        int x = Tags.getIntOr(data, "launchPosX", 0);
                        int z = Tags.getIntOr(data, "launchPosZ", 0);
                        int y = origin.getY();
                        Regions.onOwner(server, pos, () -> {
                            if (server.getBlockEntity(pos) instanceof IRadarCommandReceiver rec
                                    && !(rec instanceof TileEntityTurretRadarCommandBase)
                                    && rec.sendCommandPosition(x, y, z)) bleep(player);
                        });
                    }
                }
            }
        }
    }

    /** Hands the nearest blip to every turret a linker in slots 0-7 points at; runs every tick. */
    public void commandLinkedTurrets(ServerLevel level) {
        RadarEntry nearestEntry = getNearestEntry(level);
        if (nearestEntry == null) return;

        for (int i = 0; i < 8; i++) {
            ItemStack link = inventory.getStackInSlot(i);
            if (link.isEmpty() || link.getItem() != ModRadarUtilityItems.radar_linker.get()) continue;
            BlockPos pos = ItemCoordinateBase.getPosition(link);
            if (pos == null || !level.isLoaded(pos)) continue;
            Regions.onOwner(level, pos, () -> {
                if (level.getBlockEntity(pos) instanceof TileEntityTurretRadarCommandBase turret) {
                    Entity entity = level.getEntity(nearestEntry.entityID);
                    if (entity != null && entity.isAlive()) turret.sendCommandEntity(entity);
                }
            });
        }
    }

    /** The live entry closest to the radar, or null. */
    public @Nullable RadarEntry getNearestEntry(Level level) {
        RadarEntry nearestEntry = null;
        // 1.7 starts from the squared range but compares plain distances
        double nearestDist = this.getRange() * this.getRange();
        for (RadarEntry entry : this.entries) {
            double dist = Math.sqrt((origin != null ? origin : worldPosition).distToLowCornerSqr(entry.posX, entry.posY, entry.posZ));
            if (dist <= nearestDist) {
                Entity entity = level.getEntity(entry.entityID);
                if (entity == null || !entity.isAlive()) continue;
                nearestDist = dist;
                nearestEntry = entry;
            }
        }
        return nearestEntry;
    }

    protected void bleep(Player player) {
        if (level != null) level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.TECH_BLEEP.get(),
                SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    // --- MenuProvider: 1.7 GUI id 1, the link slots ---

    @Override
    public Component getDisplayName() {
        return Component.translatable(getName());
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ContainerMachineRadarNT(containerId, playerInventory, this);
    }

    // --- the detection system ---

    /** What a converter is handed: 1.7's {@code Triplet<Entity, Object, RadarScanParams>}. */
    public record Scan(Entity entity, Object radar, RadarScanParams params) {}

    /**
     * Turn a detected entity into a {@link RadarEntry}, or null when it does not apply. The first converter
     * to answer wins, so the ones registered first have the highest priority.
     */
    public static final List<Function<Scan, RadarEntry>> converters = new ArrayList<>();
    public static final List<Class<?>> classes = new ArrayList<>();
    /** Replaced wholesale each update; readers on region workers take one snapshot per iteration. */
    public static volatile List<Entity> matchingEntities = new CopyOnWriteArrayList<>();

    /** Server ticks a read keeps the hosted scan running. */
    protected static final int DEMAND_TICKS = 40;
    protected static volatile @Nullable MinecraftServer scanned;
    protected static volatile long readAt = -DEMAND_TICKS - 1;

    /** The list every reader takes: hosted, the scan runs only while somebody reads, so a reader MUST NOT cache the field. */
    public static List<Entity> matching() {
        MinecraftServer server = scanned;
        return server == null ? matchingEntities : matching(server);
    }

    /** Hosted, the first read after idle sees the dropped, empty list until the next window rescans it. */
    public static List<Entity> matching(MinecraftServer server) {
        long now = server.getTickCount();
        readAt = now;
        return matchingEntities;
    }

    /** Host-less the list is rebuilt every tick, as in 1.7. */
    public static boolean demanded(MinecraftServer server) {
        return !Regions.hosted() || server.getTickCount() - readAt <= DEMAND_TICKS;
    }

    /** Unrefreshed entries go stale (removed, unloaded), so an unread list is dropped. */
    public static void drop(MinecraftServer server) {
        scanned = server;
        if (!matchingEntities.isEmpty()) matchingEntities = new CopyOnWriteArrayList<>();
    }

    public static void onServerStopping() {
        matchingEntities = new CopyOnWriteArrayList<>();
        scanned = null;
        readAt = -DEMAND_TICKS - 1;
    }
    protected static boolean classesRegistered;
    protected static boolean convertersRegistered;

    /**
     * Collects every loaded entity whose class is registered in {@link #classes}. From this short list the
     * radars can cheaply pick their own, since the number of detectable entities is comparatively low.
     */
    public static void updateSystem(MinecraftServer server) {
        List<Entity> found = new ArrayList<>();

        for (ServerLevel world : server.getAllLevels()) {
            for (Entity entity : world.getAllEntities()) {
                for (Class<?> clazz : classes) {
                    if (clazz.isInstance(entity)) {
                        found.add(entity);
                        break;
                    }
                }
            }
        }
        matchingEntities = new CopyOnWriteArrayList<>(found);
        scanned = server;
    }

    /** Registers a class that, if an entity inherits it, is picked up by the system. */
    public static synchronized void registerEntityClasses() {
        // a flag, not isEmpty(): an addon class added first must not drop HBM's (an addon entity usually just
        // implements IRadarDetectableNT, or adds its class and a converter to these public lists)
        if (classesRegistered) return;
        classesRegistered = true;
        classes.add(IRadarDetectableNT.class);
        classes.add(Player.class);
    }

    /** Registers the converters: detectables first, then players. */
    public static synchronized void registerConverters() {
        if (convertersRegistered) return;
        convertersRegistered = true;
        // IRadarDetectableNT
        converters.add(x -> {
            if (x.entity() instanceof IRadarDetectableNT detectable) {
                if (detectable.canBeSeenBy(x.radar()) && detectable.paramsApplicable(x.params())) {
                    return new RadarEntry(detectable, x.entity(), detectable.suppliesRedstone(x.params()));
                }
            }
            return null;
        });
        // Players
        converters.add(x -> {
            if (x.entity() instanceof Player player && x.params().scanPlayers) return new RadarEntry(player);
            return null;
        });
    }
}
