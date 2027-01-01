package com.hbm.portimport.source.modernized;

import com.google.gson.JsonObject;
import com.hbm.api.energymk2.IBatteryItem;
import com.hbm.blocks.machine.BlockMachineBattery;
import com.hbm.blocks.ModEnergyNetContent;
import com.hbm.handler.ArmorModHandler;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModDataComponents;
import com.hbm.items.ModRadarUtilityItems;
import com.hbm.items.armor.ArmorFSBPowered;
import com.hbm.items.machine.FluidIdentifierData;
import com.hbm.items.machine.RBMKFuelData;
import com.hbm.items.tool.ItemMultiDetonator;
import com.hbm.portimport.target.Continuum;
import com.hbm.portimport.toolkit.ItemTable;
import com.hbm.portimport.toolkit.PortStack;
import com.hbm.portimport.toolkit.PortStacks;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.portimport.toolkit.Tables;
import dev.golem.core.Ids;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jetbrains.annotations.Nullable;

/**
 * The port's item data forms on Continuum's stacks: charge, fluids, RBMK and ZIRNOX rod wear, targets and frequencies,
 * armor modules and the stacks a crate carries. Data with no Continuum counterpart goes to the leftovers beside the
 * converted stack.
 */
final class ModernizedStacks implements Tables.StackHook {
    /** Vanilla ArmorItem's per-slot modifier ids (boots, leggings, chestplate, helmet): an armor's default values. */
    private static final Set<UUID> ARMOR_DEFAULTS = Set.of(UUID.fromString("845DB27C-C624-495F-8C9F-6020A9A58B6B"),
            UUID.fromString("D8499B04-0E66-4726-AB29-64469D734E0D"), UUID.fromString("9F3D476D-C118-4544-8365-64846904B48E"),
            UUID.fromString("2AD3F246-FEE1-4E67-B886-69FD380BB150"));

    static final ModernizedStacks INSTANCE = new ModernizedStacks();
    /** 1.20.1 keys vanilla reads itself; {@link TableCtx} carries them over. */
    private static final Set<String> VANILLA = Set.of("Damage", "Enchantments", "StoredEnchantments", "display", "RepairCost", "Unbreakable", "HideFlags", "Trim");

    private ModernizedStacks() {}

    @Override
    public void components(PortStack stack, ItemTable.Row row, JsonObject components, TableCtx ctx, String where) {}

    /**
     * The port reads a missing charge as 0, Continuum (as 1.7) as full; only the port's power armor with no tag at all is
     * full there too.
     */
    private static void emptyCharge(@Nullable CompoundTag tag, ItemStack out) {
        if (!(out.getItem() instanceof IBatteryItem battery) || tag != null && (tag.contains("energy") || tag.contains("charge"))) return;
        if (out.getItem() instanceof ArmorFSBPowered && (tag == null || tag.isEmpty())) return;
        battery.setCharge(out, 0);
    }

    @Override
    public boolean edit(PortStack stack, ItemStack out, TableCtx table, String where) {
        CompoundTag components = stack.components();
        CompoundTag tag = stack.tag() == null ? new CompoundTag() : stack.tag().copy();
        CompoundTag lost = new CompoundTag();
        if (components != null) {
            tag = components.getCompound("minecraft:custom_data").copy();
            if (components.contains("minecraft:block_entity_data", Tag.TAG_COMPOUND)) {
                if (tag.contains("BlockEntityTag")) lost.put("legacy BlockEntityTag", tag.get("BlockEntityTag"));
                tag.put("BlockEntityTag", components.getCompound("minecraft:block_entity_data"));
            }
            for (String key : components.getAllKeys()) {
                if (!key.startsWith("minecraft:") || List.of("minecraft:container", "minecraft:entity_data",
                        "minecraft:bucket_entity_data", "minecraft:charged_projectiles", "minecraft:bundle_contents",
                        "minecraft:custom_model_data").contains(key) || hasModuleAttributes(components, key))
                    lost.put(key, components.get(key).copy());
            }
        }
        emptyCharge(tag, out);
        ModernizedCtx ctx = (ModernizedCtx) table;
        Set<String> used = new HashSet<>(VANILLA);

        for (String key : List.of("energy", "charge")) {
            if (!tag.contains(key)) continue;
            used.add(key);
            if (out.getItem() instanceof IBatteryItem battery) {
                long he = tag.getLong(key);
                battery.setCharge(out, he);
                // the pack's capacity clamps the charge; what it could not hold is parked
                if (he > battery.getMaxCharge(out)) lost.putLong(key + " over capacity", he - battery.getMaxCharge(out));
            } else {
                lost.put(key, tag.get(key).copy());
            }
        }
        if (tag.contains("Fluid", Tag.TAG_COMPOUND)) {
            used.add("Fluid");
            FluidType fluid = ctx.fluid(tag.getCompound("Fluid").getString("id"));
            if (fluid == null) lost.put("Fluid", tag.get("Fluid").copy());
            else {
                ModDataComponents.fluid(out, fluid);
                ModDataComponents.fluidAmount(out, (int) Math.min(Integer.MAX_VALUE, tag.getCompound("Fluid").getLong("amount")));
            }
        }
        if (tag.contains("FluidType", Tag.TAG_STRING)) {
            used.add("FluidType");
            FluidType fluid = ctx.fluid(tag.getString("FluidType"));
            // the infinite water and barrel items hold no type in 1.7
            if (fluid == null || !takesFluid(out)) lost.put("FluidType", tag.get("FluidType").copy());
            else ModDataComponents.fluid(out, fluid);
        }
        if (tag.contains("fluid1") || tag.contains("fluid2")) {
            used.add("fluid1");
            used.add("fluid2");
            FluidType primary = identifier(ctx, tag.getString("fluid1"));
            FluidType secondary = identifier(ctx, tag.getString("fluid2"));
            if (primary == null || secondary == null) {
                lost.putString("fluid1", tag.getString("fluid1"));
                lost.putString("fluid2", tag.getString("fluid2"));
            } else {
                ModDataComponents.FLUID_IDENTIFIER.set(out, new FluidIdentifierData(primary, secondary));
            }
        }
        if (tag.contains("yield") && tag.contains("core")) {
            used.addAll(List.of("yield", "xenon", "core", "hull"));
            ModDataComponents.RBMK_FUEL.set(out, new RBMKFuelData(tag.getDouble("yield"), tag.getDouble("xenon"), tag.getDouble("core"), tag.getDouble("hull")));
        }
        if (tag.contains("life")) {
            used.add("life");
            ModDataComponents.zirnoxLife(out, tag.getInt("life"));
        }
        if (tag.contains("xCoord") && tag.contains("zCoord")) {
            used.addAll(List.of("xCoord", "yCoord", "zCoord"));
            if (tag.contains("yCoord")) ModRadarUtilityItems.COORDINATE_POSITION.set(out, new BlockPos(tag.getInt("xCoord"), tag.getInt("yCoord"), tag.getInt("zCoord")));
            else {
                ModDataComponents.DESIGNATOR_X.set(out, tag.getInt("xCoord"));
                ModDataComponents.DESIGNATOR_Z.set(out, tag.getInt("zCoord"));
            }
        }
        if (tag.contains("DetPosX")) {
            used.addAll(List.of("DetPosX", "DetPosY", "DetPosZ", "HasTarget"));
            if (tag.getBoolean("HasTarget")) ModDataComponents.DETONATOR_TARGET.set(out, new BlockPos(tag.getInt("DetPosX"), tag.getInt("DetPosY"), tag.getInt("DetPosZ")));
        }
        if (tag.contains("Points", Tag.TAG_LIST)) {
            used.add("Points");
            List<BlockPos> points = new ArrayList<>();
            ListTag named = new ListTag();
            for (Tag t : tag.getList("Points", Tag.TAG_COMPOUND)) {
                CompoundTag point = (CompoundTag) t;
                if (point.getBoolean("HasTarget")) points.add(new BlockPos(point.getInt("X"), point.getInt("Y"), point.getInt("Z")));
                if (!point.getString("Name").isEmpty()) named.add(point.copy());
            }
            ItemMultiDetonator.POSITIONS.set(out, points);
            // the port names its points and remembers the active one; 1.7's detonator has neither
            if (!named.isEmpty()) lost.put("Points", named);
        }
        if (tag.contains("freq")) {
            used.add("freq");
            ModDataComponents.SAT_FREQUENCY.set(out, tag.getInt("freq"));
        }
        if (tag.contains("blueprintPool", Tag.TAG_STRING)) {
            used.add("blueprintPool");
            ModDataComponents.BLUEPRINT_POOL.set(out, tag.getString("blueprintPool"));
        }
        if (tag.contains("hbm_armor_mods", Tag.TAG_COMPOUND)) {
            used.add("hbm_armor_mods");
            CompoundTag mods = tag.getCompound("hbm_armor_mods");
            for (String key : mods.getAllKeys()) {
                CompoundTag converted = ctx.stack(mods.getCompound(key), where + " armor mod " + key);
                if (converted == null) continue;
                ItemStack mod = PortStacks.read(converted, ctx.registries);
                if (ArmorModHandler.getModuleSlot(mod) >= 0) ArmorModHandler.applyMod(out, mod);
                else ctx.park("stack", where + " armor mod " + key + " (not a Continuum armor module)", converted.getString("id"), converted);
            }
        }
        if (tag.contains("AttributeModifiers", Tag.TAG_LIST)) {
            used.add("AttributeModifiers");
            ListTag kept = new ListTag();
            // the port's module bonuses, which Continuum works out from the modules themselves
            // and the armor's own defaults the port copied in beside them, which would replace Continuum's 1.7 values
            for (Tag t : tag.getList("AttributeModifiers", Tag.TAG_COMPOUND)) {
                CompoundTag modifier = (CompoundTag) t;
                if (modifier.getBoolean("hbm_mod_attribute")) continue;
                if (modifier.hasUUID("UUID") && ARMOR_DEFAULTS.contains(modifier.getUUID("UUID"))) continue;
                kept.add(modifier.copy());
            }
            if (!kept.isEmpty()) lost.put("AttributeModifiers", kept);
        }
        if (tag.contains("BlockEntityTag", Tag.TAG_COMPOUND)) {
            used.add("BlockEntityTag");
            blockEntity(ctx, tag.getCompound("BlockEntityTag"), out, lost, where);
        }
        if (tag.contains("BlockStateTag", Tag.TAG_COMPOUND)) {
            // the tier is part of the item id here; its row in items.tsv picked the right one
            used.add("BlockStateTag");
        }

        for (String key : tag.getAllKeys()) if (!used.contains(key)) lost.put(key, tag.get(key).copy());
        if (!lost.isEmpty()) {
            ctx.park("stack_data", where, stack.id(), lost);
            ctx.report.count("stack values parked", lost.size());
        }
        return true;
    }

    static boolean hasModuleAttributes(CompoundTag components, String key) {
        return key.equals("minecraft:attribute_modifiers")
                && components.getCompound("minecraft:custom_data").contains("hbm_armor_mods", Tag.TAG_COMPOUND);
    }

    /** The data a port block item carries: a crate's stacks, a battery's charge. */
    private static void blockEntity(ModernizedCtx ctx, CompoundTag data, ItemStack out, CompoundTag lost, String where) {
        CompoundTag kept = new CompoundTag();
        CompoundTag rest = data.copy();
        if (data.contains("inventory", Tag.TAG_COMPOUND)) {
            rest.remove("inventory");
            ListTag items = new ListTag();
            for (Tag t : data.getCompound("inventory").getList("Items", Tag.TAG_COMPOUND)) {
                CompoundTag converted = ctx.stack((CompoundTag) t, where + " carried");
                if (converted == null) continue;
                converted.putByte("Slot", (byte) ((CompoundTag) t).getInt("Slot"));
                items.add(converted);
            }
            CompoundTag inventory = new CompoundTag();
            inventory.put("Items", items);
            kept.put("inventory", inventory);
        }
        for (String key : List.of("energy", "Energy")) {
            if (!data.contains(key)) continue;
            rest.remove(key);
            long power = data.getLong(key);
            // Continuum's setPlacedBy sets a battery's power from this component after loading the tag
            if (out.getItem() instanceof BlockItem item && item.getBlock() instanceof BlockMachineBattery battery) {
                if (power > battery.maxPower()) lost.putLong(key, power - battery.maxPower());
                ModEnergyNetContent.BATTERY_POWER.set(out, Math.min(power, battery.maxPower()));
            } else {
                kept.putLong("power", power);
            }
        }
        rest.remove("id");
        if (!kept.isEmpty()) {
            String block = BuiltInRegistries.ITEM.getKey(out.getItem()).toString();
            String type = Continuum.blockEntityType(block, new CompoundTag());
            BlockEntityType<?> target = type == null ? null : BuiltInRegistries.BLOCK_ENTITY_TYPE.get(Ids.parse(type));
            if (target != null) BlockItem.setBlockEntityData(out, target, kept);
            else rest = data.copy();
        }
        if (!rest.isEmpty()) lost.put("BlockEntityTag", rest);
    }

    /** Continuum items that keep a fluid type: ducts and containers. */
    private static boolean takesFluid(ItemStack out) {
        String id = out.getItem().builtInRegistryHolder().key().location().getPath();
        return id.startsWith("fluid_duct") || id.startsWith("fluid_tank") || id.startsWith("fluid_barrel") && !id.endsWith("infinite");
    }

    /** The identifier's names are registry paths without a namespace: {@code water} is vanilla water, {@code none} empty. */
    private static @Nullable FluidType identifier(ModernizedCtx ctx, String name) {
        if (name.isEmpty() || name.equals("none")) return Fluids.NONE;
        if (name.equals("water") || name.equals("lava")) return ctx.fluid("minecraft:" + name);
        return ctx.fluid("hbm_m:" + name);
    }
}
