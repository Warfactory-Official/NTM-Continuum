package com.hbm.portimport.source.rebirth;

import com.google.gson.JsonObject;
import com.hbm.api.energymk2.IBatteryItem;
import com.hbm.blocks.ModEnergyNetContent;
import com.hbm.blocks.machine.BlockMachineBattery;
import com.hbm.blocks.machine.storage.BlockMassStorage;
import com.hbm.blocks.machine.storage.MachineBatteryREDD;
import com.hbm.handler.ArmorModHandler;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.material.NTMMaterial;
import com.hbm.items.ModDataComponents;
import com.hbm.items.ModIcfItems;
import com.hbm.items.ModRadarUtilityItems;
import com.hbm.items.ModUtilityToolItems;
import com.hbm.items.armor.ArmorFSBFueled;
import com.hbm.items.machine.ItemArcElectrode;
import com.hbm.items.machine.ItemBattery;
import com.hbm.items.machine.ItemFluidIDMulti;
import com.hbm.items.machine.ItemFluidIcon;
import com.hbm.items.machine.ItemFluidTank;
import com.hbm.items.machine.ItemICFPellet.EnumICFFuel;
import com.hbm.items.machine.ItemICFPellet;
import com.hbm.items.machine.ItemPileRodMK2;
import com.hbm.items.machine.ItemRBMKRod;
import com.hbm.items.machine.ItemRTGPellet;
import com.hbm.items.machine.ItemScraps;
import com.hbm.items.machine.ItemWatzPellet;
import com.hbm.items.machine.ItemZirnoxRod;
import com.hbm.items.special.BedrockOreDensity;
import com.hbm.items.special.ItemBedrockOreBase;
import com.hbm.items.special.ItemCell;
import com.hbm.items.special.ItemHot;
import com.hbm.items.special.ItemTeleLink;
import com.hbm.items.tool.ItemAcetyleneTorch;
import com.hbm.items.tool.ItemBlowtorch;
import com.hbm.items.tool.ItemConveyorWand;
import com.hbm.items.tool.ItemCoordinateBase;
import com.hbm.items.tool.ItemDesignator;
import com.hbm.items.tool.ItemDesignatorManual;
import com.hbm.items.tool.ItemDesignatorRange;
import com.hbm.items.tool.ItemKeyPin;
import com.hbm.items.tool.ItemMirrorTool;
import com.hbm.items.tool.ItemMultiDetonator;
import com.hbm.items.tool.ItemPipette;
import com.hbm.items.tool.ItemRBMKTool;
import com.hbm.items.tool.ItemSwordAbilityPower;
import com.hbm.items.tool.ItemToolAbilityFueled;
import com.hbm.items.tool.ItemToolAbilityPower;
import com.hbm.items.weapon.grenade.GrenadeData;
import com.hbm.items.weapon.grenade.ItemGrenadeExtra.EnumGrenadeExtra;
import com.hbm.items.weapon.grenade.ItemGrenadeFilling.EnumGrenadeFilling;
import com.hbm.items.weapon.grenade.ItemGrenadeFuze.EnumGrenadeFuze;
import com.hbm.items.weapon.grenade.ItemGrenadeShell.EnumGrenadeShell;
import com.hbm.items.weapon.grenade.ItemGrenadeUniversal;
import com.hbm.items.weapon.sedna.mods.IWeaponMod;
import com.hbm.items.weapon.sedna.mods.XWeaponModManager;
import com.hbm.portimport.toolkit.ItemTable;
import com.hbm.portimport.toolkit.PortStack;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.tileentity.machine.storage.TileEntityMassStorage;
import com.hbm.util.SavedIds;
import dev.golem.core.data.ItemContents;
import dev.golem.core.data.ModelData;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Rebirth's item data (1.20.1 stack NBT with 1.7's keys) set on Continuum's stack through Continuum's own setters.
 * {@link #apply} returns the keys it used; the rest are vanilla's (kept) or parked by {@link RebirthCtx}.
 */
final class Stacks {
    /** Rebirth's blowtorch and acetylene torch durability. */
    private static final int TORCH_USES = 4_000;
    /** 1.20.1's own stack keys, which Continuum reads alike on this node. */
    static final Set<String> VANILLA = Set.of("Damage", "display", "Enchantments", "StoredEnchantments", "RepairCost",
            "Unbreakable", "HideFlags", "CustomModelData", "AttributeModifiers", "CanDestroy", "CanPlaceOn", "Trim",
            "BlockStateTag", "Potion", "CustomPotionEffects", "CustomPotionColor", "SkullOwner", "pages", "author",
            "title", "generation", "resolved", "Fireworks", "Explosion", "BlockEntityTag", "EntityTag", "Items");
    /** Keys the tables' rows already matched on to pick the Continuum item. */
    private static final Set<String> MATCHED = Set.of("hbmLegacyVariant", "droneType", "hbmPileDeviceKind", "trackId",
            "ScrapType", "mold", "grade");
    /** Keys a subtype row matched on, by Continuum item class: they chose the item and carry nothing more. */
    private static final Set<String> ORE_KEYS = Set.of("grade", "type", "mat", "name");

    /** 1.7's dimension numbers. */
    private static final Map<Integer, String> DIMENSIONS = Map.of(0, "minecraft:overworld", -1, "minecraft:the_nether", 1, "minecraft:the_end");

    private Stacks() {}

    /** The table hook: nothing beyond the rows' own components; the data is set after the stack exists. */
    static void components(PortStack stack, ItemTable.Row row, JsonObject components, TableCtx ctx, String where) {}

    /** Sets what Continuum keeps of {@code tag} on {@code stack}; returns the keys it took. */
    static Set<String> apply(ItemStack stack, CompoundTag tag, RebirthCtx ctx, String where) {
        Set<String> used = new HashSet<>(MATCHED);
        Item item = stack.getItem();
        if (tag.get("charge") instanceof NumericTag charge && item instanceof IBatteryItem battery) {
            battery.setCharge(stack, charge.getAsLong());
            used.add("charge");
            // the item's capacity clamps the charge; what it could not hold stays with the port's data
            if (charge.getAsLong() > battery.getMaxCharge(stack)) tag.putLong("charge over capacity", charge.getAsLong() - battery.getMaxCharge(stack));
        } else if (item instanceof IBatteryItem battery && (item instanceof ItemBattery || item instanceof ItemToolAbilityPower || item instanceof ItemSwordAbilityPower)) {
            // Rebirth reads a tagged stack without its charge key as empty, Continuum a missing charge as full
            battery.setCharge(stack, 0L);
        }
        fluid(stack, tag, used, ctx);
        if (item instanceof ItemRBMKRod) {
            if (tag.contains("yield")) ItemRBMKRod.setYield(stack, tag.getDouble("yield"));
            if (tag.contains("xenon")) ItemRBMKRod.setPoison(stack, tag.getDouble("xenon"));
            if (tag.contains("core")) ItemRBMKRod.setCoreHeat(stack, tag.getDouble("core"));
            if (tag.contains("hull")) ItemRBMKRod.setHullHeat(stack, tag.getDouble("hull"));
            used.addAll(List.of("yield", "xenon", "core", "hull"));
        }
        if (item instanceof ItemWatzPellet && tag.contains("yield")) {
            ItemWatzPellet.setYield(stack, tag.getDouble("yield"));
            used.add("yield");
        }
        if (item instanceof ItemZirnoxRod rod && tag.contains("life")) {
            rod.setLife(stack, tag.getInt("life"));
            used.add("life");
        }
        if (item instanceof ItemRTGPellet pellet && tag.contains("PELLET_DEPLETION")) {
            // both keep the ticks left
            pellet.setLifespan(stack, Math.max(0, Math.min(pellet.getMaxLifespan(), tag.getLong("PELLET_DEPLETION"))));
            used.add("PELLET_DEPLETION");
        }
        if (item instanceof ItemArcElectrode && tag.contains("durability")) {
            // both count the uses so far
            stack.setDamageValue(tag.getInt("durability"));
            used.add("durability");
        }
        if (item instanceof ItemBedrockOreBase && tag.contains("light")) {
            ItemBedrockOreBase.DENSITY.set(stack, new BedrockOreDensity(tag.getDouble("light"), tag.getDouble("heavy"), tag.getDouble("rare"),
                    tag.getDouble("actinide"), tag.getDouble("nonmetal"), tag.getDouble("crystal")));
            used.addAll(List.of("light", "heavy", "rare", "actinide", "nonmetal", "crystal"));
        }
        if (item instanceof ItemHot && tag.contains("heat")) {
            ItemHot.setHeat(stack, tag.getInt("heat"));
            used.add("heat");
        }
        if (tag.get("fuel") instanceof NumericTag fuel) {
            if (item instanceof ArmorFSBFueled armor) {
                armor.setFill(stack, fuel.getAsInt());
                used.add("fuel");
            } else if (item instanceof ItemToolAbilityFueled) {
                ItemToolAbilityFueled.FUEL.set(stack, fuel.getAsInt());
                used.add("fuel");
            }
        }
        if (item instanceof ItemKeyPin && tag.contains("pins")) {
            ItemKeyPin.setPins(stack, tag.getInt("pins"));
            used.add("pins");
        }
        if (item instanceof ItemScraps && tag.get("mat") instanceof NumericTag id) {
            NTMMaterial mat = RebirthSource.material(id.getAsInt());
            if (mat != null) {
                boolean liquid = tag.getBoolean("liquid");
                ModDataComponents.material(stack, mat.name);
                ModDataComponents.setMaterialAmount(stack, tag.getInt("amount"));
                ModelData.setColorAndFlag(stack, liquid ? mat.moltenColor : mat.solidColorLight, liquid);
                used.addAll(List.of("mat", "amount", "liquid"));
            }
        }
        if (tag.contains("itemID") && tag.contains("itemMeta")) {
            String broken = ctx.itemId(tag.getString("itemID"));
            if (broken != null) {
                ModDataComponents.brokenItem(stack, broken);
                used.addAll(List.of("itemID", "itemMeta"));
            }
        }
        if (BuiltInRegistries.ITEM.getKey(item).getPath().startsWith("bedrock_ore_") && !(item instanceof ItemBedrockOreBase)) used.addAll(ORE_KEYS);
        if ((item instanceof ItemBlowtorch || item instanceof ItemAcetyleneTorch) && tag.get("Damage") instanceof NumericTag damage) {
            // Rebirth's torches wear durability, one point a use, not gas; the share left fills Continuum's tanks
            double left = Math.max(0, TORCH_USES - damage.getAsInt()) / (double) TORCH_USES;
            if (item instanceof ItemBlowtorch torch) {
                torch.setFill(stack, (int) Math.round(ItemBlowtorch.MAX_FILL * left));
            } else {
                for (FluidType gas : List.of(Fluids.UNSATURATEDS, Fluids.OXYGEN))
                    ((ItemAcetyleneTorch) item).setFill(stack, gas, (int) Math.round(ItemAcetyleneTorch.getMaxFill(gas) * left));
            }
            stack.removeTagKey("Damage");
            used.add("Damage");
        }
        if (item instanceof ItemPileRodMK2) {
            used.add("Damage");
            if (tag.get("depletion") instanceof NumericTag depletion) {
                ItemPileRodMK2.setDepletion(stack, depletion.getAsDouble());
                used.add("depletion");
            }
        }
        if (item instanceof ItemConveyorWand) {
            used.add("Type");
            conveyorRun(stack, tag, used);
        }
        if (item instanceof ItemGrenadeUniversal) grenade(stack, tag, used);
        positions(stack, tag, used);
        if (item instanceof ItemICFPellet && tag.contains("type1")) {
            List<EnumICFFuel> fuels = List.copyOf(EnumICFFuel.values());
            int a = tag.getByte("type1"), b = tag.getByte("type2");
            if (a >= 0 && a < fuels.size() && b >= 0 && b < fuels.size()) {
                ModIcfItems.PELLET_TYPE1.set(stack, fuels.get(a).name());
                ModIcfItems.PELLET_TYPE2.set(stack, fuels.get(b).name());
                ModIcfItems.PELLET_MUON.set(stack, tag.getBoolean("muon"));
                ModIcfItems.PELLET_DEPLETION.set(stack, tag.getLong("depletion"));
                used.addAll(List.of("type1", "type2", "muon", "depletion"));
            }
        }
        if (item instanceof ItemPipette) pipette(stack, tag, used, ctx);
        if (item instanceof ItemFluidIDMulti) multiIdentifier(stack, tag, used, ctx);
        gun(stack, tag, used);
        armorMods(stack, tag, used, ctx, where);
        crate(stack, tag, used, ctx, where);
        persistent(stack, tag, used, ctx, where);
        return used;
    }

    /** A conveyor wand's first click ({@code Start} packed, {@code Side}, {@code Count}): Continuum's pending run. */
    private static void conveyorRun(ItemStack stack, CompoundTag tag, Set<String> used) {
        Direction side = Direction.byName(tag.getString("Side"));
        if (!tag.contains("Start") || side == null) return;
        BlockPos start = BlockPos.of(tag.getLong("Start"));
        CompoundTag data = ModDataComponents.PERSISTENT_DATA.get(stack).map(CompoundTag::copy).orElse(new CompoundTag());
        data.putInt("run_x", start.getX());
        data.putInt("run_y", start.getY());
        data.putInt("run_z", start.getZ());
        SavedIds.putEnum(data, "run_side", side);
        data.putInt("run_count", tag.getInt("Count"));
        ModDataComponents.PERSISTENT_DATA.set(stack, data);
        used.addAll(List.of("Start", "Side", "Count"));
    }

    /** The universal grenade's selectors, 1.7's ordinals in Rebirth as in 1.7; an extra is optional. */
    private static void grenade(ItemStack stack, CompoundTag tag, Set<String> used) {
        if (!tag.contains("shell") || !tag.contains("filling") || !tag.contains("fuze")) return;
        EnumGrenadeShell shell = ordinal(EnumGrenadeShell.values(), tag.getInt("shell"));
        EnumGrenadeFilling filling = ordinal(EnumGrenadeFilling.values(), tag.getInt("filling"));
        EnumGrenadeFuze fuze = ordinal(EnumGrenadeFuze.values(), tag.getInt("fuze"));
        EnumGrenadeExtra extra = tag.contains("extra") ? ordinal(EnumGrenadeExtra.values(), tag.getInt("extra")) : null;
        if (shell == null || filling == null || fuze == null || tag.contains("extra") && extra == null) return;
        ModDataComponents.GRENADE.set(stack, new GrenadeData(shell, filling, fuze, extra));
        used.addAll(List.of("shell", "filling", "fuze", "extra"));
    }

    private static <T> T ordinal(T[] values, int i) {
        return i >= 0 && i < values.length ? values[i] : null;
    }

    /** Positions saved under 1.7's keys by the designators, linkers, tools and the multi detonator. */
    private static void positions(ItemStack stack, CompoundTag tag, Set<String> used) {
        Item item = stack.getItem();
        if ((item instanceof ItemDesignator || item instanceof ItemDesignatorRange || item instanceof ItemDesignatorManual) && tag.contains("xCoord")) {
            ModDataComponents.DESIGNATOR_X.set(stack, tag.getInt("xCoord"));
            ModDataComponents.DESIGNATOR_Z.set(stack, tag.getInt("zCoord"));
            used.addAll(List.of("xCoord", "zCoord"));
        }
        if (!tag.contains("posX")) {
            // no tool position saved
        } else if (item instanceof ItemCoordinateBase) {
            ModRadarUtilityItems.COORDINATE_POSITION.set(stack, pos(tag));
            used.addAll(List.of("posX", "posY", "posZ"));
        } else if (item instanceof ItemMirrorTool) {
            ModDataComponents.MIRROR_TARGET.set(stack, pos(tag));
            used.addAll(List.of("posX", "posY", "posZ"));
        } else if (item instanceof ItemRBMKTool) {
            ModDataComponents.RBMK_TOOL_TARGET.set(stack, pos(tag).asLong());
            used.addAll(List.of("posX", "posY", "posZ"));
        }
        if (item instanceof ItemTeleLink && tag.contains("y")) {
            String dim = DIMENSIONS.get(tag.getInt("dim"));
            if (dim != null) {
                CompoundTag link = new CompoundTag();
                for (String key : List.of("x", "y", "z")) link.putInt(key, tag.getInt(key));
                link.putString("dim", dim);
                ModRadarUtilityItems.TELE_LINK.set(stack, link);
                used.addAll(List.of("x", "y", "z", "dim"));
            }
        }
        if (item instanceof ItemMultiDetonator && tag.contains("xValues")) {
            int[] xs = tag.getIntArray("xValues"), ys = tag.getIntArray("yValues"), zs = tag.getIntArray("zValues");
            List<BlockPos> list = new ArrayList<>();
            for (int i = 0; i < Math.min(xs.length, Math.min(ys.length, zs.length)); i++) list.add(new BlockPos(xs[i], ys[i], zs[i]));
            ItemMultiDetonator.POSITIONS.set(stack, List.copyOf(list));
            used.addAll(List.of("xValues", "yValues", "zValues"));
        }
    }

    private static BlockPos pos(CompoundTag tag) {
        return new BlockPos(tag.getInt("posX"), tag.getInt("posY"), tag.getInt("posZ"));
    }

    /** A pipette keeps its capacity, fluid and fill in its own compound, as 1.7's pipette tag. */
    private static void pipette(ItemStack stack, CompoundTag tag, Set<String> used, RebirthCtx ctx) {
        CompoundTag pipette = ModUtilityToolItems.PIPETTE.getOr(stack, new CompoundTag()).copy();
        if (tag.contains("capacity")) {
            pipette.putInt("capacity", tag.getShort("capacity"));
            used.add("capacity");
        }
        if (tag.contains("type")) {
            FluidType fluid = Machines.fluid(tag.get("type"), null, ctx);
            if (fluid != null) {
                Fluids.write(pipette, "type", fluid);
                pipette.putInt("fill", fluid == Fluids.NONE ? 0 : tag.getShort("fill"));
                used.addAll(List.of("type", "fill"));
            }
        }
        ModUtilityToolItems.PIPETTE.set(stack, pipette);
    }

    /**
     * The multi identifier's two fluids: Rebirth writes each as {@code fluid<i>} (1.7 number) and {@code fluid<i>_name}
     * (FluidType name), the name read first as Rebirth does. A side with no Continuum fluid stays for the leftovers.
     */
    private static void multiIdentifier(ItemStack stack, CompoundTag tag, Set<String> used, RebirthCtx ctx) {
        for (int i = 1; i <= 2; i++) {
            String key = "fluid" + i;
            FluidType type = tag.contains(key + "_name") ? Machines.fluid(tag.get(key + "_name"), null, ctx) : null;
            if (type == null && tag.contains(key)) type = Machines.fluid(tag.get(key), null, ctx);
            if (type == null) continue;
            ItemFluidIDMulti.setType(stack, type, i == 1);
            used.addAll(List.of(key, key + "_name"));
        }
    }

    /** {@code hbm_fluid} (name) or the older {@code type} (1.7 number), with amount and pressure. */
    private static void fluid(ItemStack stack, CompoundTag tag, Set<String> used, RebirthCtx ctx) {
        if (stack.getItem() instanceof ItemPipette) return;
        Tag type = tag.contains("hbm_fluid") ? tag.get("hbm_fluid") : tag.contains("hbm_fluid_type") ? tag.get("hbm_fluid_type")
                : tag.contains("fill") && tag.contains("type") ? tag.get("type") : null;
        if (type == null) return;
        FluidType fluid = Machines.fluid(type, tag.get("hbm_fluid_type_id"), ctx);
        if (fluid == null || fluid == Fluids.NONE) return;
        int amount = tag.contains("hbm_fluid_amount") ? tag.getInt("hbm_fluid_amount") : tag.getInt("fill");
        int pressure = tag.contains("hbm_fluid_pressure") ? tag.getInt("hbm_fluid_pressure") : tag.getInt("pressure");
        Item item = stack.getItem();
        ModDataComponents.fluid(stack, fluid);
        if (item instanceof ItemFluidTank || item instanceof ItemFluidIcon || item instanceof ItemCell) ModDataComponents.fluidAmount(stack, amount);
        if (pressure != 0) ModDataComponents.fluidPressure(stack, pressure);
        used.addAll(List.of("hbm_fluid", "hbm_fluid_amount", "hbm_fluid_pressure", "hbm_fluid_type", "hbm_fluid_type_id",
                "fill", "pressure", "type"));
    }

    /** Sedna guns keep 1.7's keys in Continuum's durable gun data; installed mods by name instead of 1.7's numbers. */
    private static void gun(ItemStack stack, CompoundTag tag, Set<String> used) {
        CompoundTag data = null;
        for (String key : tag.getAllKeys()) {
            boolean durable = key.startsWith("wear_") || key.startsWith("mode_") || key.startsWith("mag");
            boolean mods = key.startsWith(XWeaponModManager.KEY_MOD_LIST);
            if (!durable && !mods) continue;
            if (data == null) data = ModDataComponents.GUN_DATA.getOr(stack, new CompoundTag()).copy();
            if (mods) {
                List<String> names = new ArrayList<>();
                for (int id : tag.getIntArray(key)) {
                    IWeaponMod mod = XWeaponModManager.idToMod.get(id);
                    if (mod == null) {
                        names = null;
                        break;
                    }
                    names.add(XWeaponModManager.nameOf(mod));
                }
                if (names == null) continue;
                data.putString(XWeaponModManager.KEY_MOD_NAMES + key.substring(XWeaponModManager.KEY_MOD_LIST.length()), String.join(",", names));
            } else {
                data.put(key, tag.get(key).copy());
            }
            used.add(key);
        }
        if (data != null) ModDataComponents.GUN_DATA.set(stack, data);
    }

    /** {@code ntm_armor_mods.mod_slot_<i>}: each a stack in 1.7's slot numbering, which Continuum keeps. */
    private static void armorMods(ItemStack stack, CompoundTag tag, Set<String> used, RebirthCtx ctx, String where) {
        if (!tag.contains("ntm_armor_mods", Tag.TAG_COMPOUND)) return;
        CompoundTag mods = tag.getCompound("ntm_armor_mods");
        List<ItemStack> slots = new ArrayList<>(Collections.nCopies(ArmorModHandler.MOD_SLOTS, ItemStack.EMPTY));
        for (String key : mods.getAllKeys()) {
            int slot = key.startsWith("mod_slot_") ? Integer.parseInt(key.substring("mod_slot_".length())) : -1;
            CompoundTag converted = ctx.stack(mods.getCompound(key), where + " armor mod " + key);
            if (converted == null) continue;
            ItemStack mod = ctx.decode(converted);
            if (slot < 0 || slot >= slots.size() || mod == null) {
                ctx.park("stack", where + " armor mod " + key, converted.getString("id"), converted);
                continue;
            }
            slots.set(slot, mod);
        }
        ModDataComponents.ARMOR_MODS.set(stack, new ItemContents(slots));
        used.add("ntm_armor_mods");
    }

    /**
     * A storage crate's {@code slot<i>} stacks and lock: Continuum's crate takes them as the block entity data its item
     * carries, placed into the crate when it is set down.
     */
    private static void crate(ItemStack stack, CompoundTag tag, Set<String> used, RebirthCtx ctx, String where) {
        BlockMassStorage mass = stack.getItem() instanceof BlockItem block && block.getBlock() instanceof BlockMassStorage storage ? storage : null;
        boolean any = mass != null && tag.contains("stack");
        for (String key : tag.getAllKeys()) any |= key.startsWith("slot");
        if (!any && !tag.contains("lock")) return;
        if (!(stack.getItem() instanceof BlockItem)) return;
        CompoundTag be = stack.getOrCreateTagElement("BlockEntityTag");
        ListTag items = new ListTag();
        for (String key : List.copyOf(tag.getAllKeys())) {
            if (!key.startsWith("slot") || !tag.contains(key, Tag.TAG_COMPOUND)) continue;
            int slot;
            try {
                slot = Integer.parseInt(key.substring(4));
            } catch (NumberFormatException e) {
                // a key such as "slots" that only starts like a slot
                continue;
            }
            used.add(key);
            CompoundTag converted = ctx.stack(tag.getCompound(key), where + " " + key);
            if (converted == null) continue;
            converted.putByte("Slot", (byte) slot);
            items.add(converted);
        }
        if (!items.isEmpty()) {
            CompoundTag inventory = new CompoundTag();
            inventory.put("Items", items);
            be.put("inventory", inventory);
        }
        for (String key : List.of("lock", "lockMod", "isLocked", "spiders", "heatTimer")) {
            if (!tag.contains(key)) continue;
            be.put(key, tag.get(key).copy());
            used.add(key);
        }
        if (mass != null) massStorage(mass, be, tag, used);
        if (tag.contains("lock") && !tag.contains("isLocked")) be.putBoolean("isLocked", tag.getInt("lock") != 0);
    }

    /**
     * A carried mass storage's stockpile and output mode. Its capacity is the tier's own in both; a stockpile past
     * Continuum's capacity keeps the rest with the port's data.
     */
    private static void massStorage(BlockMassStorage block, CompoundTag be, CompoundTag tag, Set<String> used) {
        if (tag.get("stack") instanceof NumericTag stockpile) {
            BlockEntity probe = block.newBlockEntity(BlockPos.ZERO, block.defaultBlockState());
            int capacity = probe instanceof TileEntityMassStorage storage ? storage.getCapacity() : Integer.MAX_VALUE;
            be.putInt("stack", Math.min(stockpile.getAsInt(), capacity));
            if (stockpile.getAsInt() > capacity) tag.putInt("stack over capacity", stockpile.getAsInt() - capacity);
            used.add("stack");
        }
        if (tag.contains("output")) {
            be.putBoolean("output", tag.getBoolean("output"));
            used.add("output");
        }
        used.add("capacity");
    }

    /**
     * A dropped machine's {@code persistent} data (1.7's machine-to-item copy): converted as the machine's block entity
     * and carried on the item, which the machine loads when it is placed.
     */
    private static void persistent(ItemStack stack, CompoundTag tag, Set<String> used, RebirthCtx ctx, String where) {
        if (!tag.contains("persistent", Tag.TAG_COMPOUND) || !(stack.getItem() instanceof BlockItem block)
                || !(block.getBlock() instanceof EntityBlock)) return;
        CompoundTag port = indexedTanks(tag.getCompound("persistent").copy());
        port.putInt("x", 0);
        port.putInt("y", 0);
        port.putInt("z", 0);
        port.putString("id", RebirthSource.MOD + ":persistent");
        CompoundTag converted = Machines.convert(port, block.getBlock().defaultBlockState(), ctx, where + " persistent");
        if (converted == null) return;
        for (String key : List.of("id", "x", "y", "z")) converted.remove(key);
        carriedCharge(stack, block.getBlock(), converted, ctx, where);
        stack.getOrCreateTag().put("BlockEntityTag", converted);
        used.add("persistent");
    }

    /**
     * The refinery and the remote fluid machines carry their tanks by index ({@code 0}, {@code 0_type}, ...), as 1.7's
     * {@code writeNBT}; as {@code hbm_fluids} entries they fill Continuum's tanks in the same order. The refinery's
     * {@code hasExploded} is its block entity's {@code exploded}.
     */
    private static CompoundTag indexedTanks(CompoundTag persistent) {
        CompoundTag fluids = new CompoundTag();
        for (int i = 0; persistent.contains(Integer.toString(i)) && persistent.contains(i + "_type"); i++) {
            for (String suffix : List.of("", "_max", "_type", "_p")) {
                String key = i + suffix;
                if (!persistent.contains(key)) continue;
                fluids.put("tank_" + key, persistent.get(key));
                persistent.remove(key);
            }
        }
        if (!fluids.isEmpty()) persistent.put("hbm_fluids", fluids);
        if (persistent.contains("hasExploded")) {
            persistent.put("exploded", persistent.get("hasExploded"));
            persistent.remove("hasExploded");
        }
        return persistent;
    }

    /**
     * A battery's charge where Continuum's own drop puts it: its {@code setPlacedBy} sets the power from the item after
     * the block entity tag is loaded, so the charge leaves the tag.
     */
    private static void carriedCharge(ItemStack stack, Block block, CompoundTag converted, RebirthCtx ctx, String where) {
        if (block instanceof BlockMachineBattery battery) {
            long power = converted.getLong("power");
            converted.remove("power");
            if (power > battery.maxPower()) ctx.park("stack_data", where + " persistent", "charge over the battery's capacity", LongTag.valueOf(power - battery.maxPower()));
            if (power > 0) ModEnergyNetContent.BATTERY_POWER.set(stack, Math.min(power, battery.maxPower()));
        } else if (block instanceof MachineBatteryREDD) {
            String power = converted.getString("power");
            if (!power.isEmpty()) ModDataComponents.setBatteryReddPower(stack, new BigInteger(power));
            ModDataComponents.setBatteryReddMuffled(stack, converted.getBoolean("muffled"));
            converted.remove("power");
            converted.remove("muffled");
        }
    }
}
