package com.hbm.gametest.portimport.modernized;

import static com.hbm.gametest.portimport.modernized.ModernizedFixtures.compound;
import static com.hbm.gametest.portimport.modernized.ModernizedFixtures.handler;
import static com.hbm.gametest.portimport.modernized.ModernizedFixtures.inSlot;
import static com.hbm.gametest.portimport.modernized.ModernizedFixtures.stack;

import com.hbm.items.ModDataComponents;
import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.toolkit.ChunkRadiation;
import com.hbm.portimport.toolkit.PortStacks;
import com.hbm.handler.radiation.RadiationSystemNT;
import dev.golem.core.platform.Platform;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;

final class ModernizedBetaTests {
    private static final String PLAYER = "11223344-5566-7788-9900-aabbccddeeff";

    private ModernizedBetaTests() {}

    static void world(GameTestHelper helper) {
        Path world = null;
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        ChunkPos chunkPos = new ChunkPos(pos);
        boolean neoForge = Platform.isModLoaded("neoforge");
        try {
            ModernizedFixtures fixture = new ModernizedFixtures("0.3.0-beta.4", neoForge);
            world = fixture.world;
            CompoundTag batteryData = compound("energy", 12345L);
            CompoundTag battery = neoForge
                    ? compound("id", "hbm_m:battery_advanced", "components", compound("minecraft:custom_data", batteryData))
                    : stack("hbm_m:battery_advanced", 1, batteryData);
            CompoundTag furnace = compound("energy", 5400L, "progress", 17, "inventory", handler(4, inSlot(0, battery)));
            fixture.machine(pos, "hbm_m:electric_furnace", "hbm_m:electric_furnace_be", furnace, "facing", "west", "lit", "true");
            BlockPos tankPos = pos.offset(0, 4, 0);
            CompoundTag fluid = neoForge ? compound("Fluid", compound("id", "hbm_m:diesel", "amount", 1250))
                    : ModernizedFixtures.fluidStack("hbm_m:diesel", 1250);
            fixture.machine(tankPos, "hbm_m:fluid_tank", "hbm_m:fluid_tank_be", compound("tank", fluid));
            fixture.radiation(chunkPos, 124.0f);
            ListTag effects = new ListTag();
            effects.add(neoForge ? compound("id", "hbm_m:radx", "duration", 200)
                    : compound("forge:id", "hbm_m:radx", "Duration", 200));
            String effectList = neoForge ? "active_effects" : "ActiveEffects";
            String effectId = neoForge ? "id" : "forge:id";
            fixture.player(PLAYER, compound(neoForge ? "NeoForgeData" : "ForgeData",
                    compound("hbm_m_player_radiation", compound("radiationLevel", 37.0f)), effectList, effects));

            ModernizedImportGameTests.convert(helper, fixture);
            CompoundTag chunk = ModernizedFixtures.readChunk(world, "region", chunkPos);
            CompoundTag state = ModernizedFixtures.stateAt(chunk, pos);
            helper.assertTrue(state.getString("Name").equals("hbm:machine_electric_furnace_off")
                    && state.getCompound("Properties").getString("facing").equals("west"), "beta furnace and its facing: " + state);
            CompoundTag machine = ModernizedFixtures.blockEntities(chunk).get(pos);
            helper.assertTrue(machine != null && machine.getInt("progress") == 17 && machine.getLong("power") == 5400,
                    "furnace power and progress: " + machine);
            ItemStack converted = PortStacks.read(machine.getCompound("inventory").getList("Items", Tag.TAG_COMPOUND).getCompound(0),
                    helper.getLevel().registryAccess());
            helper.assertTrue(ModDataComponents.BATTERY_CHARGE.getOr(converted, 0L) == 12345, "nested battery charge: " + converted);
            CompoundTag tank = ModernizedFixtures.blockEntities(chunk).get(tankPos);
            helper.assertTrue(tank != null && tank.getInt("tank") == 1250 && tank.getString("tank_type").equals("hbm:diesel"),
                    "beta tank fluid and fill: " + tank);
            CompoundTag player = AtomicNbt.readCompressed(world.resolve("playerdata").resolve(PLAYER + ".dat"));
            helper.assertTrue(player.getCompound("HbmLivingProps").getDouble("rads") == 37.0
                    && player.getList(effectList, Tag.TAG_COMPOUND).getCompound(0).getString(effectId).equals("hbm:radx"),
                    "player radiation and effect: " + player);
            double radiation = RadiationSystemNT.getRadForCoord(helper.getLevel(),
                    new BlockPos(chunkPos.getMiddleBlockX(), pos.getY(), chunkPos.getMiddleBlockZ()));
            helper.assertTrue(radiation > 0 && !chunk.getCompound(neoForge ? "neoforge:attachments" : "ForgeCaps").contains("hbm_m:chunk_radiation"),
                    "chunk radiation reached Continuum: " + radiation);
            helper.succeed();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            ChunkRadiation.chunk(helper.getLevel(), chunkPos.x, chunkPos.z, 0, false);
            ModernizedFixtures.delete(world);
        }
    }
}
