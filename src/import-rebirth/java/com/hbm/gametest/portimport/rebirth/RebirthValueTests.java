package com.hbm.gametest.portimport.rebirth;

import com.hbm.blocks.ModEnergyNetContent;
import com.hbm.handler.radiation.RadiationSystemNT;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModDataComponents;
import com.hbm.items.tool.ItemPipette;
import com.hbm.portimport.source.rebirth.RebirthChunks;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.saveddata.AnnihilatorSavedData;
import com.hbm.tileentity.machine.TileEntityMachineBattery;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import static com.hbm.gametest.portimport.rebirth.RebirthSampleTests.SOURCE;
import static com.hbm.gametest.portimport.rebirth.RebirthSampleTests.context;
import static com.hbm.gametest.portimport.rebirth.RebirthSampleTests.convertOne;
import static com.hbm.gametest.portimport.rebirth.RebirthSampleTests.parse;
import static com.hbm.gametest.portimport.rebirth.RebirthSampleTests.parked;

/**
 * The values Rebirth data carries, checked after conversion rather than only for being kept: a dropped battery's
 * charge, a pipette's fluid, PRISM radiation's height, a formed pile, a custom fluid number, annihilator count rules and
 * Rebirth stacks inside another mod's block entity.
 */
final class RebirthValueTests {
    private RebirthValueTests() {}

    private static ItemStack read(CompoundTag saved) {
        return ItemStack.of(saved);
    }

    /** A dropped battery keeps its charge through Continuum's own placement. */
    static void persistentCharge(GameTestHelper helper) {
        Path world = null;
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            CompoundTag battery = ctx.stack(parse("{id:\"hbm_ntm_rebirth:machine_battery_potato\",Count:1b,tag:{persistent:{power:1000L,"
                    + "prevPowerState:0L,redLow:0s,redHigh:2s,priority:2}}}"), "test battery");
            ItemStack stack = read(battery);
            helper.assertTrue(ModEnergyNetContent.BATTERY_POWER.getOr(stack, 0L) == 1000L, "the battery item carries its charge: " + battery);
            ServerLevel level = helper.getLevel();
            BlockState state = ((BlockItem) stack.getItem()).getBlock().defaultBlockState();
            level.setBlockAndUpdate(at, state);
            BlockItem.updateCustomBlockEntityTag(level, null, at, stack);
            state.getBlock().setPlacedBy(level, at, state, null, stack);
            helper.assertTrue(level.getBlockEntity(at) instanceof TileEntityMachineBattery placed && placed.getPower() == 1000L,
                    "the placed battery holds the charge: " + level.getBlockEntity(at));
            CompoundTag redd = ctx.stack(parse("{id:\"hbm_ntm_rebirth:machine_battery_redd\",Count:1b,tag:{persistent:{power:[B;1b,0b,0b],muffled:1b}}}"), "test redd");
            ItemStack reddStack = read(redd);
            helper.assertTrue(BigInteger.valueOf(65536).equals(ModDataComponents.batteryReddPower(reddStack)) && ModDataComponents.batteryReddMuffled(reddStack),
                    "the REDD item carries its charge: " + redd);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            helper.getLevel().removeBlock(at, false);
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    /** A pipette keeps its fluid and fill; a Rebirth custom fluid number has no Continuum fluid and is parked. */
    static void pipetteFluids(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            ItemStack pipette = read(ctx.stack(parse("{Count:1b,id:\"hbm_ntm_rebirth:pipette\",tag:{capacity:1000s,fill:400s,type:20s}}"), "test pipette"));
            ItemPipette item = (ItemPipette) pipette.getItem();
            helper.assertTrue(item.getType(pipette) == Fluids.DIESEL && item.getFill(pipette) == 400, "the pipette holds 400 mB of diesel: " + pipette.getTag());
            // a foreign fluid registered after 1.7's numbers, as a corium tank earlier in an import makes one
            Fluids.fromVanillaExact(BuiltInRegistries.FLUID.get(new ResourceLocation("hbm", "corium_fluid")));
            ItemStack custom = read(ctx.stack(parse("{Count:1b,id:\"hbm_ntm_rebirth:pipette\",tag:{capacity:1000s,fill:400s,type:157s}}"), "test custom"));
            helper.assertTrue(item.getFill(custom) == 0 && parked(ctx, "stack_data", "test custom") > 0,
                    "a Rebirth custom fluid number is parked, not read as another fluid: " + custom.getTag());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    /** {@code hfr_prism_radiation_<i>} counts sections from the world's floor: index 4 is y 0..15 in the overworld. */
    static void prismRadiation(GameTestHelper helper) {
        Path world = null;
        ServerLevel level = helper.getLevel();
        int cx = RebirthWorldTests.FAR + 1, cz = RebirthWorldTests.FAR + 1;
        BlockPos floorFour = new BlockPos(cx * 16 + 8, level.getMinBuildHeight() + 4 * 16 + 8, cz * 16 + 8);
        BlockPos sectionFour = new BlockPos(cx * 16 + 8, 4 * 16 + 8, cz * 16 + 8);
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            CompoundTag chunk = parse("{Status:\"minecraft:full\",sections:[],block_entities:[],hfr_prism_radiation_4:500.0f,hfr_prism_exists_4:1b}");
            chunk.putInt("xPos", cx);
            chunk.putInt("zPos", cz);
            new RebirthChunks().convert(ctx, "minecraft:overworld", chunk);
            SOURCE.live().slice(ctx, level.getServer(), Long.MAX_VALUE);
            helper.assertTrue(RadiationSystemNT.getRadForCoord(level, floorFour) >= 500 && RadiationSystemNT.getRadForCoord(level, sectionFour) < 500,
                    "PRISM's section 4 is the fifth from the floor: " + RadiationSystemNT.getRadForCoord(level, floorFour) + " at " + floorFour.getY()
                            + ", " + RadiationSystemNT.getRadForCoord(level, sectionFour) + " at " + sectionFour.getY());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            SOURCE.live().reset();
            RadiationSystemNT.setRadForCoord(level, floorFour, 0);
            RadiationSystemNT.setRadForCoord(level, sectionFour, 0);
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    /** A formed pile facing south with a rod in a fuel channel keeps its axis and the rod. */
    static void formedPile(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            BlockPos pos = new BlockPos(1, 64, 1);
            CompoundTag state = parse("{Name:\"hbm_ntm_rebirth:pile_block\",Properties:{role:\"core\"}}");
            CompoundTag be = parse("{id:\"hbm_ntm_rebirth:mk2_pile_core\",orientation:3,height:3,width:3,depth:3,left:1,up:1,keepPacked:0b,"
                    + "fuel:[{entry:" + pos.north().asLong() + "L,direction:3b,heat:50.0d,incoming:2.0d,control:1.0d,air:0,"
                    + "items:[{slot:0b,id:\"hbm_ntm_rebirth:pile_rod\",Count:1b,tag:{Damage:4}}]}],vent:[],control:[]}");
            CompoundTag out = RebirthWorldTests.blockEntities(convertOne(ctx, state, be, pos)).get(pos);
            helper.assertTrue(out != null && "NORTH_SOUTH".equalsIgnoreCase(out.getString("orientation")), "the south-facing pile runs north-south: " + out);
            ListTag fuel = out.getList("fuelChannels", Tag.TAG_COMPOUND);
            CompoundTag rod = fuel.isEmpty() ? new CompoundTag() : fuel.getCompound(0).getList("rods", Tag.TAG_COMPOUND).getCompound(0).getCompound("item");
            helper.assertTrue("hbm:pile_rod_mk2_pu239".equals(rod.getString("id")) && !rod.getCompound("tag").contains("Damage"),
                    "the fuel channel keeps its plutonium rod, without the Damage that picked it: " + fuel);
            helper.assertTrue(!ctx.parking.records().toString().contains("fuel"), "the channels are not parked: " + ctx.parking.records());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    /** Annihilator item entries follow the item table's count rule: 301 silicon byproducts are 100 nuggets, one parked. */
    static void annihilatorRatio(GameTestHelper helper) {
        Path world = null;
        ServerLevel level = helper.getLevel();
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            ctx.add("annihilator", parse("{dim:\"minecraft:overworld\",pools:[{poolname:\"rebirthimport_ratio\",pool:["
                    + "{key:0b,item:\"hbm_ntm_rebirth:ore_byproduct_b_silicon\",amount:[B;1b,45b]}]}]}"));
            SOURCE.live().slice(ctx, level.getServer(), Long.MAX_VALUE);
            BigInteger nuggets = AnnihilatorSavedData.getData(level).grabPool("rebirthimport_ratio").items
                    .get(BuiltInRegistries.ITEM.get(new ResourceLocation("hbm", "nugget_silicon")));
            helper.assertTrue(BigInteger.valueOf(100).equals(nuggets) && parked(ctx, "annihilator", "rebirthimport_ratio") == 1,
                    "three byproducts are one nugget, the rest parked: " + nuggets);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            SOURCE.live().reset();
            AnnihilatorSavedData.getData(level).pools.remove("rebirthimport_ratio");
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    /** Rebirth stacks anywhere in another mod's block entity convert, here a Forge item handler's {@code Inventory}. */
    static void foreignNested(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            BlockPos pos = new BlockPos(1, 64, 1);
            CompoundTag be = parse("{id:\"minecraft:barrel\",Inventory:{Size:27,Items:[{Slot:0,id:\"hbm_ntm_rebirth:pile_rod\",Count:16b,tag:{Damage:4}}]}}");
            CompoundTag out = RebirthWorldTests.blockEntities(convertOne(ctx, parse("{Name:\"minecraft:barrel\",Properties:{facing:\"up\",open:\"false\"}}"), be, pos)).get(pos);
            CompoundTag rod = out == null ? new CompoundTag() : out.getCompound("Inventory").getList("Items", Tag.TAG_COMPOUND).getCompound(0);
            helper.assertTrue("hbm:pile_rod_mk2_pu239".equals(rod.getString("id")) && rod.getByte("Count") == 16 && rod.getInt("Slot") == 0 && out.getCompound("Inventory").getInt("Size") == 27,
                    "the nested Rebirth stack converts and the handler keeps its shape: " + out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }
}
