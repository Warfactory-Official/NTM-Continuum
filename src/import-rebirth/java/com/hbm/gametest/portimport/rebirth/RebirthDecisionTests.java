package com.hbm.gametest.portimport.rebirth;

import com.hbm.api.energymk2.IBatteryItem;
import com.hbm.items.ModDataComponents;
import com.hbm.items.tool.ItemConveyorWand;
import com.hbm.items.weapon.grenade.GrenadeData;
import com.hbm.items.weapon.grenade.ItemGrenadeExtra.EnumGrenadeExtra;
import com.hbm.items.weapon.grenade.ItemGrenadeFilling.EnumGrenadeFilling;
import com.hbm.items.weapon.grenade.ItemGrenadeFuze.EnumGrenadeFuze;
import com.hbm.items.weapon.grenade.ItemGrenadeShell.EnumGrenadeShell;
import com.hbm.portimport.engine.PackedSection;
import com.hbm.portimport.toolkit.TableCtx;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;

/**
 * The analogue decisions: ids Rebirth has and 1.7 removed or never had, and the table fixes, each by the class of rule it
 * follows (a map, a count rule, carried charge, a data subtype, a block entity on its new block, an entity rebuilt).
 */
final class RebirthDecisionTests {
    private RebirthDecisionTests() {}

    static void decisions(GameTestHelper helper) {
        Path world = null;
        try {
            world = Files.createTempDirectory("hbm-rebirthimport");
            TableCtx ctx = RebirthSampleTests.context(helper, world);
            RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, helper.getLevel().registryAccess());
            stacks(helper, ctx, ops);
            blocks(helper, ctx);
            CompoundTag stick = RebirthSampleTests.parse("{id:\"hbm_ntm_rebirth:entity_dynamite_stick\",Pos:[0.5d,70.0d,0.5d],"
                    + "Item:{id:\"hbm_ntm_rebirth:stick_dynamite\",Count:1b},timer:40,stuck:0b}");
            helper.assertTrue(ctx.entity(stick, "minecraft:overworld entities test") && stick.getString("id").equals("hbm:grenade_bouncy_generic")
                    && stick.getCompound("grenade").getString("id").equals("hbm:stick_dynamite") && stick.getInt("timer") == 40,
                    "a thrown stick of dynamite is Continuum's bouncy grenade holding it: " + stick);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            RebirthWorldTests.delete(world);
        }
        helper.succeed();
    }

    private static void stacks(GameTestHelper helper, TableCtx ctx, RegistryOps<Tag> ops) {
        ItemStack core = stack(ctx, ops, "{Count:1b,id:\"hbm_ntm_rebirth:energy_core\",tag:{charge:10000000L}}");
        helper.assertTrue(core.getItem() instanceof IBatteryItem battery && core.getItem().toString().equals("battery_lead")
                && battery.getCharge(core) == 10000000L, "the energy core is a lead battery pack with its stored HE: " + core);
        CompoundTag silicon = ctx.stack(RebirthSampleTests.parse("{Count:7b,id:\"hbm_ntm_rebirth:ore_byproduct_b_silicon\"}"), "silicon");
        helper.assertTrue(silicon != null && silicon.getString("id").equals("hbm:nugget_silicon") && silicon.getByte("Count") == 2
                && RebirthSampleTests.parked(ctx, "stack", "silicon") == 1, "three silicon byproducts are a nugget, the one left over parked: " + silicon);
        ItemStack iron = stack(ctx, ops, "{Count:5b,id:\"hbm_ntm_rebirth:ore_byproduct_b_iron\"}");
        helper.assertTrue(iron.getCount() == 5 && iron.getItem().toString().equals("bedrock_ore_fragment_iron"), "a byproduct is a fragment: " + iron);
        ItemStack grip = stack(ctx, ops, "{Count:1b,id:\"hbm_ntm_rebirth:grip_ivory\"}");
        helper.assertTrue(grip.getItem().toString().equals("part_grip_bone"), "the ivory grip is the bone grip: " + grip);
        ItemStack roasted = stack(ctx, ops, "{Count:1b,id:\"hbm_ntm_rebirth:marshmallow\",tag:{hbmLegacyDamage:1}}");
        ItemStack flakes = stack(ctx, ops, "{Count:1b,id:\"hbm_ntm_rebirth:tem_flakes\",tag:{hbmLegacyDamage:2}}");
        helper.assertTrue(roasted.getItem().toString().equals("marshmallow_roasted") && flakes.getItem().toString().equals("tem_flakes_expensive")
                && RebirthSampleTests.parked(ctx, "stack_data", "subtype") == 0, "damage subtypes pick the item: " + roasted + " " + flakes);
        ItemStack grenade = stack(ctx, ops, "{Count:1b,id:\"hbm_ntm_rebirth:grenade_universal\",tag:{extra:0,filling:2,fuze:1,shell:1}}");
        GrenadeData data = ModDataComponents.GRENADE.get(grenade).orElse(null);
        helper.assertTrue(data != null && data.shell() == EnumGrenadeShell.STICK && data.filling() == EnumGrenadeFilling.DEMO
                && data.fuze() == EnumGrenadeFuze.S7 && data.extra() == EnumGrenadeExtra.GLUE, "grenade selectors by 1.7 ordinal: " + data);
        ItemStack wand = stack(ctx, ops, "{Count:1b,id:\"hbm_ntm_rebirth:conveyor_wand\",tag:{Count:12,Side:\"north\",Start:2748779114436L,Type:\"CONVEYOR\"}}");
        ItemConveyorWand.Run run = ItemConveyorWand.pendingRun(wand);
        helper.assertTrue(run != null && run.anchor().equals(BlockPos.of(2748779114436L)) && run.side() == Direction.NORTH && run.budget() == 12,
                "a conveyor wand keeps its pending run: " + wand);
    }

    private static ItemStack stack(TableCtx ctx, RegistryOps<Tag> ops, String snbt) {
        String where = snbt.contains("hbmLegacyDamage") ? "subtype" : "decision";
        CompoundTag out = ctx.stack(RebirthSampleTests.parse(snbt), where);
        return out == null ? ItemStack.EMPTY : RebirthSampleTests.decode(ops, out);
    }

    private static void blocks(GameTestHelper helper, TableCtx ctx) {
        BlockPos pos = new BlockPos(1, 64, 1);
        CompoundTag rail = RebirthSampleTests.convertOne(ctx, RebirthSampleTests.parse("{Name:\"hbm_ntm_rebirth:rail_large_switch\",Properties:{facing:\"west\"}}"),
                RebirthSampleTests.parse("{id:\"hbm_ntm_rebirth:rail_switch\",isSwitched:1b}"), pos);
        CompoundTag railBe = only(rail);
        helper.assertTrue(railBe != null && railBe.getString("id").equals("hbm:rail") && railBe.getBoolean("isSwitched"), "a rail switch keeps its state: " + railBe);
        CompoundTag furnace = RebirthSampleTests.convertOne(ctx, RebirthSampleTests.parse("{Name:\"hbm_ntm_rebirth:furnace_steel\",Properties:{facing:\"north\"}}"),
                RebirthSampleTests.parse("{id:\"hbm_ntm_rebirth:legacy_furnace\",kind:\"STEEL\",steelProgress:[I;10,20,30],bonus:[I;0,0,0],progress:0}"), pos);
        CompoundTag furnaceBe = only(furnace);
        helper.assertTrue(furnaceBe != null && Arrays.equals(furnaceBe.getIntArray("progress"), new int[] {10, 20, 30}),
                "the steel furnace keeps its three slots' progress: " + furnaceBe);
        CompoundTag fan = RebirthSampleTests.convertOne(ctx, RebirthSampleTests.parse("{Name:\"hbm_ntm_rebirth:fan\",Properties:{facing:\"up\"}}"),
                RebirthSampleTests.parse("{id:\"hbm_ntm_rebirth:fan\",falloff:1b,suck:1b}"), pos);
        CompoundTag fanBe = only(fan);
        helper.assertTrue(fanBe != null && fanBe.getString("id").equals("hbm:fan") && fanBe.getBoolean("falloff") && fanBe.getBoolean("suck"),
                "the 0.5.0 fan is Continuum's fan: " + fanBe);
        CompoundTag beam = RebirthSampleTests.convertOne(ctx, RebirthSampleTests.parse("{Name:\"hbm_ntm_rebirth:spotlight_beam\"}"),
                RebirthSampleTests.parse("{id:\"hbm_ntm_rebirth:spotlight_beam\",mask:2}"), pos);
        CompoundTag beamState = state(beam, pos);
        helper.assertTrue(beamState.getString("Name").equals("hbm:spotlight_beam") && beamState.getCompound("Properties").getString("up").equals("true")
                && beamState.getCompound("Properties").getString("down").equals("false") && only(beam) == null,
                "a beam's mask is its side states: " + beamState);
        CompoundTag coil = RebirthSampleTests.convertOne(ctx, RebirthSampleTests.parse("{Name:\"hbm_ntm_rebirth:hadron_coil_alloy\"}"),
                RebirthSampleTests.parse("{id:\"hbm_ntm_rebirth:hadron_coil\"}"), pos);
        helper.assertTrue(state(coil, pos).getString("Name").equals("hbm:hadron_coil_alloy"), "a hadron coil maps: " + state(coil, pos));
    }

    private static CompoundTag only(CompoundTag chunk) {
        ListTag bes = chunk.getList("block_entities", Tag.TAG_COMPOUND);
        return bes.isEmpty() ? null : bes.getCompound(0);
    }

    private static CompoundTag state(CompoundTag chunk, BlockPos pos) {
        for (Tag t : chunk.getList("sections", Tag.TAG_COMPOUND)) {
            CompoundTag section = (CompoundTag) t;
            if (section.getByte("Y") != pos.getY() >> 4) continue;
            PackedSection packed = new PackedSection(section.getCompound("block_states"));
            return packed.palette.getCompound(packed.index[PackedSection.indexOf(pos.getX(), pos.getY(), pos.getZ())]);
        }
        return new CompoundTag();
    }
}
