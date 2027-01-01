package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.blocks.ModHazardBlocks;
import com.hbm.blocks.machine.rbmk.ModRBMKBlocks;
import com.hbm.blocks.multiblock.BlockMultiblockCore;
import com.hbm.blocks.turret.ModTurretBlocks;
import com.hbm.config.BombConfig;
import com.hbm.entity.effect.EntityFalloutRain;
import com.hbm.entity.logic.EntityNukeExplosionMK5;
import com.hbm.handler.radiation.RadiationSystemNT;
import com.hbm.items.ModRBMKItems;
import com.hbm.tileentity.machine.rbmk.BlockEntityRBMKBase;
import com.hbm.tileentity.machine.rbmk.BlockEntityRBMKRod;
import com.hbm.tileentity.turret.TileEntityTurretBaseNT;
import com.hbm.world.chunk.ChunkLoaderTicket;
import com.hbm.world.chunk.ChunkLoadingManager;
import com.sun.management.ThreadMXBean;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import dev.golem.core.registry.Entities;
import dev.golem.core.world.Chunks;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import jdk.jfr.Recording;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

/**
 * Server tick cost of what a busy world has besides networks ({@link PortBenchGameTests}): every ticking block entity,
 * mobs and dropped items, a wide radiation field, and a Fat Man from detonation to settled fallout. Declared only when
 * the GameTest filter names {@code bench_}, {@code "-Pgametest.filter=hbm:bench_(rbmk|turrets)"}. With
 * {@code HBM_PORTBENCH_JFR} set, the measured ticks are recorded there. They assert nothing about speed.
 */
public final class ServerBenchGameTests {

    private ServerBenchGameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);
    private static final int FAR = 30_000;
    private static final int FLOOR = 100;

    static {
        if (System.getProperty("golem.gametest.filter", "").contains("bench_")) {
            bench("bench_block_entities", 20_000, () -> ServerBenchGameTests::blockEntities);
            bench("bench_entities", 4_000, () -> ServerBenchGameTests::entities);
            bench("bench_radiation", 4_000, () -> ServerBenchGameTests::radiation);
            bench("bench_nuke", 40_000, () -> ServerBenchGameTests::nuke);
            bench("bench_rbmk", 5_000, () -> ServerBenchGameTests::rbmk);
            bench("bench_turrets", 5_000, () -> ServerBenchGameTests::turrets);
        }
    }

    public static void init() {}

    /** Its own environment, so benches named by one filter run one after another, never side by side. */
    private static void bench(String name, int timeout, Supplier<Consumer<GameTestHelper>> body) {
        //? if >=1.21.11 {
        String structure = "minecraft:empty";
        boolean sky = false;
        //?} else {
        /*String structure = Constants.MOD_ID + ":empty_184";
        boolean sky = true;
        *///?}
        TESTS.function(name, timeout, 80, structure, sky, Constants.MOD_ID + ":" + name, body);
    }

    private static final List<ChunkLoaderTicket> TICKETS = new ArrayList<>();
    private static final List<int[]> HELD = new ArrayList<>();

    /** Lets go of the simulated chunks, so the next bench does not pay for this one's. */
    private static void finish(GameTestHelper helper) {
        for (ChunkLoaderTicket ticket : TICKETS) ticket.release();
        TICKETS.clear();
        for (int[] chunk : HELD) Chunks.releaseForLoading(helper.getLevel(), chunk[0], chunk[1]);
        HELD.clear();
        helper.succeed();
    }

    // Block entities

    private static final int GRID = 12;
    private static final int SPACING = 24;
    private static final int CENSUS_WARMUP = 200;
    private static final int CENSUS_TICKS = 600;

    private static final class Subject {
        final String name;
        final BlockPos pos;
        final BlockEntity entity;
        final BlockEntityTicker<BlockEntity> ticker;
        final long[] nanos = new long[CENSUS_TICKS];
        long bytes;
        int count;

        Subject(String name, BlockPos pos, BlockEntity entity, BlockEntityTicker<BlockEntity> ticker) {
            this.name = name;
            this.pos = pos;
            this.entity = entity;
            this.ticker = ticker;
        }

        double mean() {
            return Arrays.stream(nanos, 0, count).average().orElse(0);
        }
    }

    /** One of every HBM block whose block entity ticks, empty and unpowered, watched by a player, ticked and timed by hand. */
    private static void blockEntities(GameTestHelper helper) {
        List<Block> blocks = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof EntityBlock && BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Constants.MOD_ID)) blocks.add(block);
        }
        ServerPlayer player = GameTestHelpers.serverPlayerInLevel(helper, GameType.CREATIVE);
        Recording recording = PortBenchGameTests.record("block_entities");
        wave(helper, player, blocks, 0, new ArrayList<>(), recording);
    }

    private static void wave(GameTestHelper helper, ServerPlayer player, List<Block> blocks, int from, List<Subject> done,
                             Recording recording) {
        if (from >= blocks.size()) {
            if (recording != null) PortBenchGameTests.dump(recording);
            done.sort(Comparator.comparingDouble(Subject::mean).reversed());
            for (Subject s : done) {
                long[] sorted = Arrays.copyOf(s.nanos, s.count);
                Arrays.sort(sorted);
                if (s.count == 0) continue;
                Constants.LOG.info(String.format(Locale.ROOT, "[census] %-48s mean %8.0f ns  p50 %7d  p99 %8d  max %9d  %7d B/tick", s.name,
                        s.mean(), sorted[s.count / 2], sorted[(int) (s.count * 0.99)], sorted[s.count - 1], s.bytes / s.count));
            }
            finish(helper);
            return;
        }
        ServerLevel level = helper.getLevel();
        int side = GRID * SPACING;
        BlockPos base = new BlockPos(FAR + from / (GRID * GRID) * 1024, FLOOR, FAR);
        hold(level, base.offset(side / 2, 0, side / 2), side / 32 + 2);
        floor(level, base, side);
        player.setNoGravity(true);
        player.teleportTo(base.getX() + side / 2.0, FLOOR + 40, base.getZ() + side / 2.0);
        List<Subject> subjects = new ArrayList<>();
        int to = Math.min(blocks.size(), from + GRID * GRID);
        for (int i = from; i < to; i++) {
            int slot = i - from;
            BlockPos at = base.offset(slot % GRID * SPACING + SPACING / 2, 1, slot / GRID * SPACING + SPACING / 2);
            Subject subject = place(level, blocks.get(i), at);
            if (subject != null) subjects.add(subject);
        }
        ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        repeat(helper, CENSUS_WARMUP + CENSUS_TICKS, t -> {
            for (Subject s : subjects) {
                if (s.entity.isRemoved()) continue;
                long bytes = threads.getCurrentThreadAllocatedBytes();
                long start = System.nanoTime();
                try {
                    s.ticker.tick(level, s.pos, level.getBlockState(s.pos), s.entity);
                } catch (RuntimeException e) {
                    Constants.LOG.warn("[census] {} threw", s.name, e);
                    s.entity.setRemoved();
                    continue;
                }
                long spent = System.nanoTime() - start;
                if (t < CENSUS_WARMUP) continue;
                s.nanos[s.count++] = spent;
                s.bytes += threads.getCurrentThreadAllocatedBytes() - bytes;
            }
        }, () -> {
            done.addAll(subjects);
            for (Subject s : subjects) level.setBlock(s.pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            wave(helper, player, blocks, to, done, recording);
        });
    }

    @SuppressWarnings("unchecked")
    private static Subject place(ServerLevel level, Block block, BlockPos at) {
        String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
        try {
            BlockState state = block.defaultBlockState();
            if (block instanceof BlockMultiblockCore core) {
                state = state.setValue(BlockMultiblockCore.FACING, Direction.NORTH);
                level.setBlock(at, state, Block.UPDATE_ALL);
                core.fillSpace(level, at, Direction.NORTH);
            } else {
                level.setBlock(at, state, Block.UPDATE_ALL);
            }
            BlockEntity entity = level.getBlockEntity(at);
            if (entity == null) return null;
            var ticker = (BlockEntityTicker<BlockEntity>) level.getBlockState(at).getTicker(level, entity.getType());
            return ticker == null ? null : new Subject(name, at, entity, ticker);
        } catch (RuntimeException e) {
            Constants.LOG.warn("[census] {} could not be placed: {}", name, e.toString());
            return null;
        }
    }

    // Entities

    /** 300 motionless mobs, half of them armoured, and 600 dropped stacks across HBM's items. */
    private static void entities(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos base = new BlockPos(FAR, FLOOR, -FAR);
        simulate(level, base.offset(48, 0, 48), 4);
        floor(level, base, 96);
        List<Item> items = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(Constants.MOD_ID)) items.add(item);
        }
        // hazards such as hydroactive or explosive would end the run early, so only what survives the warmup is counted
        List<Entity> all = new ArrayList<>();
        helper.runAfterDelay(20, () -> {
            for (int i = 0; i < 300; i++) {
                Mob mob = Entities.createDetached(EntityType.ZOMBIE, level);
                mob.setNoAi(true);
                mob.setPersistenceRequired();
                mob.snapTo(base.getX() + 2.5 + i % 20 * 4, FLOOR + 1, base.getZ() + 2.5 + i / 20 * 4, 0F, 0F);
                if ((i & 1) == 0) {
                    mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                    mob.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                    mob.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                    mob.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
                    mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                }
                level.addFreshEntity(mob);
                all.add(mob);
            }
            for (int i = 0; i < 600; i++) {
                ItemEntity drop = new ItemEntity(level, base.getX() + 1.5 + i % 30 * 3, FLOOR + 1.1, base.getZ() + 1.5 + i / 30 * 3,
                        new ItemStack(items.get(i * items.size() / 600)), 0, 0, 0);
                drop.setNeverPickUp();
                level.addFreshEntity(drop);
                all.add(drop);
            }
            Phase warmup = new Phase("entities warmup", null);
            repeat(helper, 200, t -> warmup.tick(), () -> {
                Phase phase = new Phase("300 mobs and 600 stacks", PortBenchGameTests.record("entities"));
                repeat(helper, 2000, t -> phase.tick(), () -> {
                    phase.report();
                    Constants.LOG.info("[bench] {} of {} entities left", all.stream().filter(Entity::isAlive).count(), all.size());
                    helper.assertTrue(all.stream().filter(Entity::isAlive).anyMatch(e -> e.tickCount > 1000), "the entities did not tick");
                    finish(helper);
                });
            });
        });
    }

    // Radiation

    /** A crater-sized field: 25x25 chunks at 500 RAD/s, every fourth with a sealed lead room. */
    /** Order-independent digest of every live chunk's highest density: two builds that simulate alike print the same one. */
    private static String digest(ServerLevel level) {
        long[] sum = new long[2];
        RadiationSystemNT.forEachChunkMax(level, (cx, cz, max) -> {
            long mixed = Double.doubleToLongBits(max) * 0x9E3779B97F4A7C15L + cx * 31L + cz;
            sum[0] += (mixed ^ mixed >>> 32) * 0xD6E8FEB86659FD93L;
            sum[1]++;
        });
        return Long.toHexString(sum[0]) + " over " + sum[1] + " chunks";
    }

    /** Starts the field at a fixed point of the engine's 24-step sweep cycle, or two runs would not be comparable. */
    private static void radiation(GameTestHelper helper) {
        until(helper, () -> {}, () -> {
            try {
                var epoch = RadiationSystemNT.class.getDeclaredField("workEpoch");
                epoch.setAccessible(true);
                return epoch.getLong(null) % 24 == 0;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }, () -> radiationField(helper));
    }

    private static void radiationField(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos base = new BlockPos(-FAR, FLOOR, FAR);
        int chunks = 25;
        hold(level, base.offset(chunks * 8, 0, chunks * 8), chunks / 2 + 1);
        BlockState wall = ModHazardBlocks.block_lead.get().defaultBlockState();
        for (int cx = 0; cx < chunks; cx++) {
            for (int cz = 0; cz < chunks; cz++) {
                BlockPos corner = new BlockPos((base.getX() >> 4) + cx << 4, FLOOR, (base.getZ() >> 4) + cz << 4);
                if ((cx & 1) == 0 && (cz & 1) == 0) {
                    for (BlockPos p : BlockPos.betweenClosed(corner.offset(4, 4, 4), corner.offset(9, 8, 9))) {
                        int x = p.getX() - corner.getX(), y = p.getY() - corner.getY(), z = p.getZ() - corner.getZ();
                        if (x == 4 || x == 9 || y == 4 || y == 8 || z == 4 || z == 9) level.setBlock(p, wall, Block.UPDATE_CLIENTS);
                    }
                }
                RadiationSystemNT.setRadForCoord(level, corner.offset(1, 2, 1), 500D);
            }
        }
        Phase warmup = new Phase("radiation warmup", null);
        repeat(helper, 300, t -> warmup.tick(), () -> {
            warmup.report();
            Phase phase = new Phase("25x25 chunks irradiated", PortBenchGameTests.record("radiation"));
            repeat(helper, 2000, t -> phase.tick(), () -> {
                phase.report();
                Constants.LOG.info("[bench] radiation field digest {}", digest(level));
                RadiationSystemNT.clearWorld(level);
                finish(helper);
            });
        });
    }

    // Reactor

    /** A running 15x15 RBMK, fuel and moderator in a checkerboard, held cool and lit, with a player in sync range. */
    private static void rbmk(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos base = new BlockPos(0, FLOOR, FAR);
        simulate(level, base.offset(7, 0, 7), 2);
        ServerPlayer player = GameTestHelpers.serverPlayerInLevel(helper, GameType.CREATIVE);
        player.setNoGravity(true);
        player.teleportTo(base.getX() + 7, FLOOR + 6, base.getZ() + 7);
        List<BlockEntityRBMKRod> rods = new ArrayList<>();
        List<BlockEntityRBMKBase> columns = new ArrayList<>();
        for (int x = 0; x < 15; x++) {
            for (int z = 0; z < 15; z++) {
                BlockPos at = base.offset(x, 0, z);
                boolean fuel = (x + z & 1) == 0;
                level.setBlock(at, (fuel ? ModRBMKBlocks.rbmk_fuel_rod : ModRBMKBlocks.rbmk_moderator).get().defaultBlockState(), Block.UPDATE_ALL);
                if (level.getBlockEntity(at) instanceof BlockEntityRBMKBase column) columns.add(column);
                if (level.getBlockEntity(at) instanceof BlockEntityRBMKRod rod) {
                    rod.inventory.setStackInSlot(0, new ItemStack(ModRBMKItems.rbmk_fuel_ueu.get()));
                    rods.add(rod);
                }
            }
        }
        Runnable tend = () -> {
            for (BlockEntityRBMKBase column : columns) column.heat = 100D;
            for (BlockEntityRBMKRod rod : rods) if (rod.fluxQuantity < 50D) rod.fluxQuantity = 50D;
        };
        repeat(helper, 300, t -> tend.run(), () -> {
            Phase phase = new Phase(columns.size() + " RBMK columns, " + rods.size() + " burning", PortBenchGameTests.record("rbmk"));
            repeat(helper, 3000, t -> {
                phase.tick();
                tend.run();
            }, () -> {
                phase.report();
                Constants.LOG.info("[bench] flux in the middle rod {}", rods.get(rods.size() / 2).lastFluxQuantity);
                helper.assertTrue(rods.stream().allMatch(rod -> rod.lastFluxQuantity > 0D), "the reactor did not tick");
                for (BlockEntityRBMKBase column : columns) level.setBlock(column.getBlockPos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                RadiationSystemNT.clearWorld(level);
                finish(helper);
            });
        });
    }

    // Turrets

    /** 16 powered turrets with 150 hostile mobs in range behind a wall, so every search runs and none finds a target. */
    private static void turrets(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos base = new BlockPos(0, FLOOR, -FAR);
        simulate(level, base.offset(32, 0, 32), 3);
        floor(level, base, 64);
        List<TileEntityTurretBaseNT> turrets = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            BlockPos at = base.offset(4 + i % 8 * 7, 1, 4 + i / 8 * 6);
            Subject placed = place(level, ModTurretBlocks.turret_chekhov.get(), at);
            if (placed != null && placed.entity instanceof TileEntityTurretBaseNT turret) {
                turret.isOn = true;
                turrets.add(turret);
            }
        }
        for (BlockPos p : BlockPos.betweenClosed(base.offset(0, 1, 16), base.offset(63, 14, 16))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        helper.runAfterDelay(20, () -> {
            for (int i = 0; i < 150; i++) {
                Mob mob = Entities.createDetached(EntityType.ZOMBIE, level);
                mob.setNoAi(true);
                mob.setPersistenceRequired();
                mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                mob.snapTo(base.getX() + 2.5 + i % 30 * 2, FLOOR + 1, base.getZ() + 19.5 + i / 30 * 2, 0F, 0F);
                level.addFreshEntity(mob);
            }
            Runnable charge = () -> {
                for (TileEntityTurretBaseNT turret : turrets) turret.setPower(turret.getMaxPower());
            };
            repeat(helper, 200, t -> charge.run(), () -> {
                Phase phase = new Phase(turrets.size() + " turrets, 150 hidden mobs", PortBenchGameTests.record("turrets"));
                repeat(helper, 3000, t -> {
                    phase.tick();
                    charge.run();
                }, () -> {
                    phase.report();
                    Constants.LOG.info("[bench] {} turrets have a target", turrets.stream().filter(t -> t.target != null).count());
                    helper.assertTrue(turrets.size() == 16 && turrets.stream().allMatch(t -> t.searchTimer > 0), "the turrets did not search");
                    finish(helper);
                });
            });
        });
    }

    // Nuke

    private static final int HILL = 48;

    /** A Fat Man on 48 blocks of dirt under grass and scattered trees, with 100 mobs around, then a minute of aftermath. */
    private static void nuke(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos base = new BlockPos(-FAR, 0, -FAR);
        int radius = BombConfig.manRadius;
        int reach = (radius >> 4) + 2;
        hold(level, base, reach);
        for (int cx = -reach; cx <= reach; cx++) {
            for (int cz = -reach; cz <= reach; cz++) hill(level, (base.getX() >> 4) + cx, (base.getZ() >> 4) + cz);
        }
        // a player standing near keeps this much simulating
        ChunkLoaderTicket ticket = ChunkLoadingManager.requestTicket(level, "bench");
        TICKETS.add(ticket);
        for (int cx = -8; cx <= 8; cx++) {
            for (int cz = -8; cz <= 8; cz++) ticket.force((base.getX() >> 4) + cx, (base.getZ() >> 4) + cz);
        }
        AABB area = new AABB(base).inflate(1200);
        Phase before = new Phase("before", null);
        repeat(helper, 300, t -> before.tick(), () -> {
            before.report();
            for (int i = 0; i < 100; i++) {
                Mob mob = Entities.createDetached(EntityType.ZOMBIE, level);
                mob.setPersistenceRequired();
                mob.snapTo(base.getX() - 100 + i % 10 * 20, HILL + 1, base.getZ() - 100 + i / 10 * 20, 0F, 0F);
                level.addFreshEntity(mob);
            }
            Recording recording = PortBenchGameTests.record("nuke");
            EntityNukeExplosionMK5 blast = EntityNukeExplosionMK5.statFac(level, radius, base.getX() + 0.5, HILL + 1, base.getZ() + 0.5);
            level.addFreshEntity(blast);
            Phase crater = new Phase("crater", null);
            until(helper, crater::tick, () -> !blast.isAlive(), () -> {
                crater.report();
                Phase fallout = new Phase("fallout", null);
                until(helper, fallout::tick, () -> level.getEntitiesOfClass(EntityFalloutRain.class, area).isEmpty(), () -> {
                    fallout.report();
                    Phase after = new Phase("aftermath", recording);
                    repeat(helper, 1200, t -> after.tick(), () -> {
                        after.report();
                        finish(helper);
                    });
                });
            });
        });
    }

    private static void hill(ServerLevel level, int cx, int cz) {
        LevelChunk chunk = level.getChunk(cx, cz);
        BlockState dirt = Blocks.DIRT.defaultBlockState();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 0; y < HILL; y++) chunk.getSection(chunk.getSectionIndex(y)).setBlockState(x, y & 15, z, dirt, false);
            }
        }
        // through the level, so the heightmaps and light see a surface
        BlockPos corner = new BlockPos(cx << 4, HILL, cz << 4);
        for (BlockPos p : BlockPos.betweenClosed(corner, corner.offset(15, 0, 15))) {
            level.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        for (int i = 0; i < 2; i++) {
            BlockPos trunk = corner.offset(4 + i * 7, 1, 4 + i * 7);
            for (BlockPos p : BlockPos.betweenClosed(trunk.offset(-2, 3, -2), trunk.offset(2, 5, 2))) {
                level.setBlock(p, Blocks.OAK_LEAVES.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            for (int y = 0; y < 5; y++) {
                level.setBlock(trunk.above(y), Blocks.OAK_LOG.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
    }

    // Shared

    /** Wall time from one server tick to the next; the GameTest server does not wait between ticks. */
    private static final class Phase {
        private final String name;
        private final Recording recording;
        private long[] nanos = new long[4096];
        private int count;
        private long last;

        Phase(String name, Recording recording) {
            this.name = name;
            this.recording = recording;
        }

        void tick() {
            long now = System.nanoTime();
            if (last != 0) {
                if (count == nanos.length) nanos = Arrays.copyOf(nanos, count * 2);
                nanos[count++] = now - last;
            }
            last = now;
        }

        void report() {
            if (recording != null) PortBenchGameTests.dump(recording);
            long[] sorted = Arrays.copyOf(nanos, count);
            Arrays.sort(sorted);
            long over = Arrays.stream(sorted).filter(n -> n > 50_000_000L).count();
            Constants.LOG.info(String.format(Locale.ROOT,
                    "[bench] %s: %d ticks, mean %.3f ms, p50 %.3f, p95 %.3f, p99 %.3f, max %.3f, %d over 50 ms, %.1f s in all", name, count,
                    Arrays.stream(sorted).average().orElse(0) / 1e6, PortBenchGameTests.at(sorted, 0.50),
                    PortBenchGameTests.at(sorted, 0.95), PortBenchGameTests.at(sorted, 0.99), PortBenchGameTests.at(sorted, 1), over,
                    Arrays.stream(sorted).sum() / 1e9));
        }
    }

    private static void repeat(GameTestHelper helper, int times, IntConsumer body, Runnable then) {
        repeat(helper, 0, times, body, then);
    }

    private static void repeat(GameTestHelper helper, int t, int times, IntConsumer body, Runnable then) {
        helper.runAfterDelay(1, () -> {
            body.accept(t);
            if (t + 1 < times) repeat(helper, t + 1, times, body, then);
            else then.run();
        });
    }

    private static void until(GameTestHelper helper, Runnable body, BooleanSupplier done, Runnable then) {
        helper.runAfterDelay(1, () -> {
            body.run();
            if (done.getAsBoolean()) then.run();
            else until(helper, body, done, then);
        });
    }

    /** Keeps the chunks around {@code centre} simulating, as a player standing there does; {@link #hold} only loads them. */
    private static void simulate(ServerLevel level, BlockPos centre, int radius) {
        hold(level, centre, radius + 1);
        ChunkLoaderTicket ticket = ChunkLoadingManager.requestTicket(level, "bench");
        TICKETS.add(ticket);
        for (int cx = -radius; cx <= radius; cx++) {
            for (int cz = -radius; cz <= radius; cz++) ticket.force((centre.getX() >> 4) + cx, (centre.getZ() >> 4) + cz);
        }
    }

    private static void hold(ServerLevel level, BlockPos centre, int radius) {
        for (int cx = -radius; cx <= radius; cx++) {
            for (int cz = -radius; cz <= radius; cz++) {
                Chunks.claimForLoading(level, (centre.getX() >> 4) + cx, (centre.getZ() >> 4) + cz);
                HELD.add(new int[] {(centre.getX() >> 4) + cx, (centre.getZ() >> 4) + cz});
                level.getChunk((centre.getX() >> 4) + cx, (centre.getZ() >> 4) + cz);
            }
        }
    }

    private static void floor(ServerLevel level, BlockPos base, int side) {
        for (BlockPos p : BlockPos.betweenClosed(base, base.offset(side - 1, 0, side - 1))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }
}
