package com.hbm.gametest.portimport.rebirth;

import com.hbm.handler.pollution.PollutionSavedData;
import com.hbm.handler.pollution.PollutionType;
import com.hbm.items.ModDataComponents;
import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.Step;
import com.hbm.portimport.steps.SavedDataStep;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.saveddata.AnnihilatorSavedData;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;

import static com.hbm.gametest.portimport.rebirth.RebirthSampleTests.SOURCE;
import static com.hbm.gametest.portimport.rebirth.RebirthSampleTests.context;
import static com.hbm.gametest.portimport.rebirth.RebirthSampleTests.convertOne;
import static com.hbm.gametest.portimport.rebirth.RebirthSampleTests.parse;
import static com.hbm.gametest.portimport.rebirth.RebirthSampleTests.parked;

/** Rebirth values the second review found converted wrongly: counts, numbered enums, charges, carried tanks, old files. */
final class RebirthRoundTwoTests {
    private RebirthRoundTwoTests() {}

    /** Rebirth counts every stack under its item and again under item and metadata; Continuum counts it once. */
    static void annihilatorOnce(GameTestHelper helper) {
        Path world = null;
        ServerLevel level = helper.getLevel();
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            ctx.add("annihilator", parse("{dim:\"minecraft:overworld\",pools:[{poolname:\"rebirthimport_once\",pool:["
                    + "{key:0b,item:\"hbm_ntm_rebirth:ingot_steel\",amount:[B;64b]},"
                    + "{key:1b,item:\"hbm_ntm_rebirth:ingot_steel\",meta:0s,amount:[B;64b]}]}]}"));
            SOURCE.live().slice(ctx, level.getServer(), Long.MAX_VALUE);
            BigInteger steel = AnnihilatorSavedData.getData(level).grabPool("rebirthimport_once").items
                    .get(BuiltInRegistries.ITEM.get(new ResourceLocation("hbm", "ingot_steel")));
            helper.assertTrue(BigInteger.valueOf(64).equals(steel), "64 annihilated ingots count 64: " + steel);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            SOURCE.live().reset();
            AnnihilatorSavedData.getData(level).pools.remove("rebirthimport_once");
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    /** HIMARS rockets by 1.7's numbers, on the turret and in flight, and an RBMK console's screen by name. */
    static void numberedNames(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            BlockPos pos = new BlockPos(1, 64, 1);
            CompoundTag turretState = parse("{Name:\"hbm_ntm_rebirth:turret_himars\",Properties:{facing:\"north\"}}");
            String[][] cases = {{"1", "LARGE"}, {"5", "LARGE_TB"}, {"7", "SMALL_LAVA"}};
            for (String[] c : cases) {
                CompoundTag out = RebirthWorldTests.blockEntities(convertOne(ctx, turretState,
                        parse("{id:\"hbm_ntm_rebirth:turret_himars\",type:" + c[0] + "s,ammo:1}"), pos)).get(pos);
                helper.assertTrue(out != null && c[1].equalsIgnoreCase(out.getString("type")), "HIMARS type " + c[0] + " is " + c[1] + ": " + out);
            }
            CompoundTag rocket = parse("{id:\"hbm_ntm_rebirth:entity_himars\",type:6,Pos:[1.0d,80.0d,1.0d]}");
            helper.assertTrue(ctx.entity(rocket, "test rocket") && "SMALL_MINI_NUKE".equalsIgnoreCase(rocket.getString("type")),
                    "a rocket in flight keeps its type: " + rocket);
            CompoundTag console = RebirthWorldTests.blockEntities(convertOne(ctx, parse("{Name:\"hbm_ntm_rebirth:rbmk_console\",Properties:{facing:\"north\"}}"),
                    parse("{id:\"hbm_ntm_rebirth:rbmk_console\",t0:2b,t1:0b}"), pos)).get(pos);
            helper.assertTrue(console != null && "ROD_EXTRACTION".equalsIgnoreCase(console.getString("t0")) && parked(ctx, "block_entity_field", "minecraft:overworld 1,64,1 t0") == 0,
                    "console screen 0 shows rod extraction: " + console);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    /** A tagged battery or powered tool without a charge key is empty in Rebirth; a refinery item carries its five tanks. */
    static void carried(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            ItemStack cube = ItemStack.of(ctx.stack(parse("{id:\"hbm_ntm_rebirth:cube_power\",Count:1b,tag:{display:{Name:'\"Spare\"'}}}"), "test cube"));
            helper.assertTrue(ModDataComponents.BATTERY_CHARGE.getOr(cube, -1L) == 0L, "a renamed empty cube stays empty: " + cube.getTag());
            ItemStack pick = ItemStack.of(ctx.stack(parse("{id:\"hbm_ntm_rebirth:elec_pickaxe\",Count:1b,tag:{Damage:0}}"), "test pick"));
            helper.assertTrue(ModDataComponents.BATTERY_CHARGE.getOr(pick, -1L) == 0L, "a tagged uncharged tool stays empty: " + pick.getTag());
            ItemStack fresh = ItemStack.of(ctx.stack(parse("{id:\"hbm_ntm_rebirth:cube_power\",Count:1b}"), "test fresh"));
            helper.assertTrue(ModDataComponents.BATTERY_CHARGE.getOr(fresh, -1L) == -1L, "an untagged cube keeps Continuum's default: " + fresh.getTag());

            CompoundTag refinery = ctx.stack(parse("{id:\"hbm_ntm_rebirth:machine_refinery\",Count:1b,tag:{persistent:{"
                    + "0:32000,0_max:64000,0_type:11,1:12000,1_max:24000,1_type:12,2:6000,2_max:24000,2_type:19,"
                    + "3:5000,3_max:24000,3_type:21,4:4000,4_max:24000,4_type:24,hasExploded:0b,onFire:0b}}}"), "test refinery");
            CompoundTag tag = refinery == null ? new CompoundTag() : refinery.getCompound("tag").getCompound("BlockEntityTag");
            helper.assertTrue(tag.getInt("input") == 32000 && "hbm:hotoil".equals(tag.getString("input_type")) && tag.getInt("heavy") == 12000
                    && tag.getInt("naphtha") == 6000 && tag.getInt("light") == 5000 && tag.getInt("petroleum") == 4000,
                    "the refinery item keeps its five tanks: " + refinery);
            helper.assertTrue(parked(ctx, "block_entity_field", "test refinery") == 0, "no tank is parked");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    /** An older build's {@code hbm_pollution} converts; Continuum's own file of that name is not the port's. */
    static void oldPollution(GameTestHelper helper) {
        Path world = null, own = null;
        ServerLevel level = helper.getLevel();
        ChunkPos chunk = new ChunkPos(helper.absolutePos(new BlockPos(1, 1, 1)));
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            Files.createDirectories(world.resolve("data"));
            AtomicNbt.writeCompressed(parse("{data:{entries:[{chunkX:" + chunk.x + ",chunkZ:" + chunk.z + ",soot:40.0f,poison:0.0f,heavymetal:0.0f,fallout:0.0f}]}}"),
                    world.resolve("data/hbm_pollution.dat"));
            TableCtx ctx = context(helper, world);
            savedData().run(ctx, level.getServer());
            SOURCE.live().slice(ctx, level.getServer(), Long.MAX_VALUE);
            PollutionSavedData.PollutionData data = PollutionSavedData.get(level).pollution.get(chunk);
            helper.assertTrue(data != null && data.pollution[PollutionType.SOOT.ordinal()] == 40F, "the old file's soot is set");
            SOURCE.live().reset();

            own = Files.createTempDirectory("hbm-rebirthimport");
            Files.createDirectories(own.resolve("data"));
            AtomicNbt.writeCompressed(parse("{data:{entries:[{chunkX:5,chunkZ:5,pollution:{soot:3.0f}}]}}"), own.resolve("data/hbm_pollution.dat"));
            TableCtx second = context(helper, own);
            savedData().run(second, level.getServer());
            helper.assertTrue(parked(second, "saved_data", "minecraft:overworld hbm_pollution") == 0 && !second.journal.done("saveddata@1", own, own.resolve("data/hbm_pollution.dat")),
                    "Continuum's own pollution file is left alone");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            SOURCE.live().reset();
            PollutionSavedData.get(level).pollution.remove(chunk);
            RebirthWorldTests.delete(world);
            RebirthWorldTests.delete(own);
        }
        helper.succeed();
    }

    @SuppressWarnings("unchecked")
    private static SavedDataStep<TableCtx> savedData() {
        for (Step<? super TableCtx> step : SOURCE.steps()) if (step instanceof SavedDataStep<?> data) return (SavedDataStep<TableCtx>) data;
        throw new IllegalStateException("no saved-data step");
    }
}
