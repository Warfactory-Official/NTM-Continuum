package com.hbm.gametest.portimport.rebirth;

import com.hbm.api.energymk2.IBatteryItem;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.AmmoPressRecipes;
import com.hbm.items.machine.ItemFluidIDMulti;
import com.hbm.items.machine.ItemRTGPellet;
import com.hbm.items.tool.ItemAcetyleneTorch;
import com.hbm.items.tool.ItemBlowtorch;
import com.hbm.portimport.toolkit.TableCtx;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import static com.hbm.gametest.portimport.rebirth.RebirthSampleTests.context;
import static com.hbm.gametest.portimport.rebirth.RebirthSampleTests.convertOne;
import static com.hbm.gametest.portimport.rebirth.RebirthSampleTests.parse;
import static com.hbm.gametest.portimport.rebirth.RebirthSampleTests.parked;

/** Rebirth state that must keep its value, not only its place: pellet life, entity enums, molten metal, carried stock, charge. */
final class RebirthStateTests {
    private RebirthStateTests() {}

    /** Both keep an RTG pellet's ticks left. */
    static void rtgLife(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            ItemStack fresh = ItemStack.of(ctx.stack(parse("{id:\"hbm_ntm_rebirth:pellet_rtg\",Count:1b}"), "test pellet"));
            long max = ((ItemRTGPellet) fresh.getItem()).getMaxLifespan();
            ItemStack used = ItemStack.of(ctx.stack(parse("{id:\"hbm_ntm_rebirth:pellet_rtg\",Count:1b,tag:{PELLET_DEPLETION:" + (max - 1) + "L}}"), "test pellet"));
            ItemStack spent = ItemStack.of(ctx.stack(parse("{id:\"hbm_ntm_rebirth:pellet_rtg\",Count:1b,tag:{PELLET_DEPLETION:100L}}"), "test pellet"));
            ItemRTGPellet pellet = (ItemRTGPellet) used.getItem();
            helper.assertTrue(pellet.getLifespan(used) == max - 1, "a pellet one tick in keeps all but a tick: " + pellet.getLifespan(used) + " of " + max);
            helper.assertTrue(pellet.getLifespan(spent) == 100L, "a nearly spent pellet stays nearly spent: " + pellet.getLifespan(spent));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    /** Debris types, a shell's type and a cart's base are 1.7 ordinals in Rebirth and names in Continuum. */
    static void entityEnumNames(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            CompoundTag rbmk = parse("{id:\"hbm_ntm_rebirth:entity_rbmk_debris\",debtype:2}");
            CompoundTag zirnox = parse("{id:\"hbm_ntm_rebirth:entity_zirnox_debris\",debtype:2}");
            CompoundTag shell = parse("{id:\"hbm_ntm_rebirth:entity_artillery_shell\",type:4}");
            CompoundTag cart = parse("{id:\"hbm_ntm_rebirth:entity_ntm_cart_crate\",base:2}");
            CompoundTag far = parse("{id:\"hbm_ntm_rebirth:entity_rbmk_debris\",debtype:17}");
            for (CompoundTag entity : new CompoundTag[]{rbmk, zirnox, shell, cart, far}) ctx.entity(entity, "test entity");
            helper.assertTrue("FUEL".equals(rbmk.getString("debtype")), "RBMK debris 2 is fuel: " + rbmk);
            helper.assertTrue("SHRAPNEL".equals(zirnox.getString("type")) && !zirnox.contains("debtype"), "ZIRNOX debris 2 is shrapnel, under Continuum's key: " + zirnox);
            helper.assertTrue("NUKE".equals(shell.getString("type")), "shell 4 is the nuclear shell: " + shell);
            helper.assertTrue("STEEL".equals(cart.getString("base")), "cart base 2 is steel: " + cart);
            helper.assertTrue(!far.contains("debtype") && parked(ctx, "entity_field", "test entity debtype") == 1, "a number past the enum is parked: " + far);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    /** The crucible's and arc furnace's molten metal, saved by 1.7 material number, by Continuum's material name. */
    static void moltenMetalLists(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            BlockPos pos = new BlockPos(1, 64, 1);
            CompoundTag crucible = parse("{id:\"hbm_ntm_rebirth:crucible\",heat:0,recipe:\"null\",tilted:0b,muffled:0b,progress:0,"
                    + "rec:[{mat:2600,name:\"Iron\",amount:720}],was:[{mat:41,name:\"Slag\",amount:144},{mat:999999,name:\"Nothing\",amount:8}]}");
            CompoundTag c = RebirthWorldTests.blockEntities(convertOne(ctx, parse("{Name:\"hbm_ntm_rebirth:machine_crucible\",Properties:{facing:\"north\"}}"),
                    crucible, pos)).get(pos);
            ListTag rec = c.getList("rec", Tag.TAG_COMPOUND), was = c.getList("was", Tag.TAG_COMPOUND);
            helper.assertTrue(rec.size() == 1 && "iron".equals(rec.getCompound(0).getString("mat")) && rec.getCompound(0).getInt("amount") == 720,
                    "the crucible keeps 720 of iron: " + c);
            helper.assertTrue(was.size() == 1 && "slag".equals(was.getCompound(0).getString("mat")) && parked(ctx, "material", "") == 1,
                    "the slag stays, a number without a material is parked: " + c + " " + ctx.parking.records());

            CompoundTag furnace = parse("{id:\"hbm_ntm_rebirth:arc_furnace\",liquidMode:1b,lid:1.0f,tilted:0b,delay:0,muffled:0b,progress:0,"
                    + "liquids:[{mat:30,name:\"Steel\",amount:1296}]}");
            CompoundTag f = RebirthWorldTests.blockEntities(convertOne(ctx, parse("{Name:\"hbm_ntm_rebirth:machine_arc_furnace\",Properties:{facing:\"north\"}}"),
                    furnace, pos)).get(pos);
            helper.assertTrue(f.getInt("count") == 1 && "steel".equals(f.getString("m0")) && f.getInt("a0") == 1296, "the arc furnace keeps 1296 of steel: " + f);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    /** A carried mass storage keeps its stockpile and output mode; HE past an item's capacity is parked. */
    static void carriedStockAndCharge(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            CompoundTag storage = ctx.stack(parse("{id:\"hbm_ntm_rebirth:mass_storage\",Count:1b,tag:{hbmLegacyVariant:2,"
                    + "slot1:{id:\"minecraft:iron_ingot\",Count:1b},stack:30000,output:1b,capacity:100000}}"), "test storage");
            CompoundTag be = storage.getCompound("tag").getCompound("BlockEntityTag");
            helper.assertTrue("hbm:mass_storage_desh".equals(storage.getString("id")) && be.getInt("stack") == 30000 && be.getBoolean("output"),
                    "the desh unit carries 30000 and its output mode: " + storage);
            helper.assertTrue(parked(ctx, "stack_data", "test storage") == 0, "nothing of the unit is parked: " + ctx.parking.records());

            ItemStack pack = ItemStack.of(ctx.stack(parse("{id:\"hbm_ntm_rebirth:battery_lithium\",Count:1b,tag:{charge:9000000000000L}}"), "test overcharged"));
            long max = ((IBatteryItem) pack.getItem()).getMaxCharge(pack);
            helper.assertTrue(((IBatteryItem) pack.getItem()).getCharge(pack) == max
                    && ctx.parking.records().toString().contains(String.valueOf(9_000_000_000_000L - max)), "HE past capacity is parked: " + ctx.parking.records());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }
    /** Rebirth's ammo press rows lack 1.7's anthrax shell and micro rocket: rows 50, 71 and 88 are g10, diesel and the mortar. */
    static void ammoPressRows(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            BlockPos pos = new BlockPos(1, 64, 1);
            Map<Integer, String> expected = Map.of(49, "g12_phosphorus", 50, "g10", 71, "flame_diesel", 88, "ct_mortar");
            for (Map.Entry<Integer, String> row : expected.entrySet()) {
                CompoundTag press = parse("{id:\"hbm_ntm_rebirth:ammo_press\",recipe:" + row.getKey() + ",muffled:0b}");
                CompoundTag out = RebirthWorldTests.blockEntities(convertOne(ctx,
                        parse("{Name:\"hbm_ntm_rebirth:machine_ammo_press\",Properties:{facing:\"north\"}}"), press, pos)).get(pos);
                AmmoPressRecipes.AmmoPressRecipe recipe = AmmoPressRecipes.byId(out.getString("recipe"));
                String made = recipe == null ? "none" : BuiltInRegistries.ITEM.getKey(recipe.output.getItem()).getPath();
                helper.assertTrue(made.endsWith(row.getValue()), "Rebirth's row " + row.getKey() + " makes " + row.getValue() + ", not " + made + ": " + out);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    /** A drone's Forge fluid and express flag, mist and canister fluid numbers, the C130 payload and Soyuz skins, by name. */
    static void entityFluidsAndSkins(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            CompoundTag drone = parse("{id:\"hbm_ntm_rebirth:entity_delivery_drone\",fluid:{FluidName:\"hbm_ntm_rebirth:oil\",Amount:4000},load:1b}");
            CompoundTag mist = parse("{id:\"hbm_ntm_rebirth:entity_mist\",type:10}");
            CompoundTag canister = parse("{id:\"hbm_ntm_rebirth:entity_disperser_canister\",fluid:10}");
            CompoundTag c130 = parse("{id:\"hbm_ntm_rebirth:entity_c130\",payload:1b}");
            CompoundTag soyuz = parse("{id:\"hbm_ntm_rebirth:entity_soyuz\",skin:1}");
            CompoundTag capsule = parse("{id:\"hbm_ntm_rebirth:entity_soyuz_capsule\",soyuz:2}");
            for (CompoundTag entity : new CompoundTag[]{drone, mist, canister, c130, soyuz, capsule}) ctx.entity(entity, "test entity");
            CompoundTag fluid = drone.getCompound("fluid");
            helper.assertTrue("hbm:oil".equals(fluid.getString("type")) && fluid.getInt("amount") == 4000 && drone.getBoolean("express"),
                    "the drone delivers its oil, express: " + drone);
            helper.assertTrue("hbm:oil".equals(mist.getString("type")) && "hbm:oil".equals(canister.getString("fluid")), "mist and canister keep their fluid: " + mist + " " + canister);
            helper.assertTrue("WEAPONS".equals(c130.getString("payload")), "C130 payload 1 is weapons: " + c130);
            helper.assertTrue("LUNAR".equals(soyuz.getString("skin")) && "POST_WAR".equals(capsule.getString("soyuz")), "Soyuz skins by name: " + soyuz + " " + capsule);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    /** A multi identifier set to oil and diesel keeps both. */
    static void multiIdentifier(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            ItemStack id = ItemStack.of(ctx.stack(parse("{id:\"hbm_ntm_rebirth:fluid_identifier_multi\",Count:1b,"
                    + "tag:{fluid1:10,fluid1_name:\"OIL\",fluid2:20,fluid2_name:\"DIESEL\"}}"), "test identifier"));
            helper.assertTrue(ItemFluidIDMulti.getType(id, true) == Fluids.OIL && ItemFluidIDMulti.getType(id, false) == Fluids.DIESEL,
                    "the identifier keeps oil and diesel: " + id.getTag());
            helper.assertTrue(parked(ctx, "stack_data", "test identifier") == 0, "nothing of it is parked: " + ctx.parking.records());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    /** A blast door leaf names its door as Continuum's dummy reads it, so the door stands after the import. */
    static void blastDoorLeafTarget(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            BlockPos pos = new BlockPos(100, 65, 200);
            CompoundTag be = parse("{id:\"hbm_ntm_rebirth:dummy_block_blast\",targetX:100,targetY:64,targetZ:200}");
            CompoundTag out = RebirthWorldTests.blockEntities(convertOne(ctx, parse("{Name:\"hbm_ntm_rebirth:dummy_block_blast\"}"), be, pos)).get(pos);
            helper.assertTrue(out != null && "hbm:blast_door_dummy".equals(out.getString("id")) && out.getInt("tx") == 100 && out.getInt("ty") == 64
                    && out.getInt("tz") == 200 && !out.contains("targetX"), "the leaf points at its door: " + out);
            helper.assertTrue(parked(ctx, "block_entity_field", "") == 0, "nothing of the leaf is parked: " + ctx.parking.records());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    /** Rebirth's torches wear durability instead of holding gas: the share left fills Continuum's tanks. */
    static void wornTorches(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = context(helper, world);
            ItemStack blowtorch = ItemStack.of(ctx.stack(parse("{id:\"hbm_ntm_rebirth:blowtorch\",Count:1b,tag:{Damage:3900}}"), "test torch"));
            helper.assertTrue(blowtorch.getItem() instanceof ItemBlowtorch torch && torch.getFill(blowtorch) == ItemBlowtorch.MAX_FILL / 40
                    && !blowtorch.getOrCreateTag().contains("Damage"), "a blowtorch with 100 of 4,000 uses left holds a fortieth: " + blowtorch);
            ItemStack acetylene = ItemStack.of(ctx.stack(parse("{id:\"hbm_ntm_rebirth:acetylene_torch\",Count:1b,tag:{Damage:3000}}"), "test torch"));
            helper.assertTrue(acetylene.getItem() instanceof ItemAcetyleneTorch torch
                    && torch.getFill(acetylene, Fluids.UNSATURATEDS) == ItemAcetyleneTorch.getMaxFill(Fluids.UNSATURATEDS) / 4
                    && torch.getFill(acetylene, Fluids.OXYGEN) == ItemAcetyleneTorch.getMaxFill(Fluids.OXYGEN) / 4,
                    "an acetylene torch a quarter left holds a quarter of each gas: " + acetylene);
            ItemStack fresh = ItemStack.of(ctx.stack(parse("{id:\"hbm_ntm_rebirth:blowtorch\",Count:1b}"), "test torch"));
            helper.assertTrue(((ItemBlowtorch) fresh.getItem()).getFill(fresh) == ItemBlowtorch.MAX_FILL, "an unused torch is full");
            helper.assertTrue(parked(ctx, "stack_data", "test torch") == 0, "nothing of the torches is parked: " + ctx.parking.records());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }
}
