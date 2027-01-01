package com.hbm.portimport.toolkit;

import com.google.gson.JsonObject;
import com.hbm.portimport.Source;
import com.hbm.portimport.engine.Ctx;
import com.hbm.portimport.engine.Journal;
import com.hbm.portimport.engine.Parking;
import com.hbm.portimport.engine.Report;
import com.hbm.portimport.target.Continuum;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** A table-driven port's context: its tables, the registries stacks are written with, and the conversions they drive. */
public class TableCtx extends Ctx {
    /** Lists of stacks a block entity or entity keeps, converted wherever they are found. */
    private static final List<String> STACK_LISTS = List.of("Items", "ArmorItems", "HandItems", "Inventory", "EnderItems");
    /** 1.20.1 item data vanilla itself reads, whatever the item. */
    private static final List<String> VANILLA_TAG_KEYS = List.of("Damage", "Enchantments", "StoredEnchantments", "display", "RepairCost", "Unbreakable", "HideFlags", "Trim");
    /** 1.21.1 components that hold the port's own data or stacks, which the hooks convert: never copied as they were. */
    private static final List<String> PORT_DATA_COMPONENTS = List.of("minecraft:custom_data", "minecraft:custom_model_data", "minecraft:container",
            "minecraft:bundle_contents", "minecraft:charged_projectiles", "minecraft:block_entity_data", "minecraft:entity_data", "minecraft:bucket_entity_data");
    public final Tables tables;
    public final HolderLookup.Provider registries;
    /** Null while a test converts without a running server. */
    public final @Nullable MinecraftServer server;
    /** The port's mod version the world was saved with, from the state file; {@code unknown} when not recorded. */
    public String portVersion = "unknown";

    public TableCtx(Source<?> source, Path world, List<String> kinds, Tables tables, @Nullable MinecraftServer server) throws IOException {
        super(source, world, kinds, new Parking(world, source.names()), new Report(), new Journal(world, source.names()));
        this.tables = tables;
        this.server = server;
        this.registries = server != null ? server.registryAccess() : RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    /** Whether any string in {@code tag} is an id in one of the port's namespaces. */
    public boolean mentions(Tag tag) {
        if (tag instanceof StringTag string) return tables.isSource(string.getAsString());
        if (tag instanceof CompoundTag compound) {
            for (String key : compound.getAllKeys()) if (tables.isSource(key) || mentions(compound.get(key))) return true;
        } else if (tag instanceof ListTag list) {
            for (Tag t : list) if (mentions(t)) return true;
        }
        return false;
    }

    /**
     * One saved stack: itself when it is not the port's, Continuum's stack (its {@code Slot} kept) when its row converts
     * it, else null and kept in the leftovers.
     */
    public @Nullable CompoundTag stack(CompoundTag saved, String where) {
        PortStack stack = PortStack.read(saved);
        if (stack == null) return saved;
        if (!tables.isSource(stack.id())) {
            nested(saved, where + " " + stack.id());
            return saved;
        }
        ItemTable.Row row = tables.items.find(stack);
        CompoundTag out = null;
        int used = stack.count();
        if (row != null && !row.parks() && Continuum.hasItem(row.target())) {
            // whole groups of a count rule, no more than one stack of the Continuum item; a plain row keeps the count
            boolean plain = row.gives() == 1 && row.takes() == 1;
            int groups = plain ? stack.count() : Math.min(stack.count() / row.takes(), Continuum.maxStackSize(row.target()) / row.gives());
            used = groups * row.takes();
            JsonObject components = row.components().deepCopy();
            if (tables.stackHook != null) tables.stackHook.components(stack, row, components, this, where);
            ItemStack built = groups == 0 && !plain ? null : PortStacks.build(row.target(), groups * row.gives(), components, registries);
            if (built != null && (tables.stackHook == null || tables.stackHook.edit(stack, built, this, where))) out = PortStacks.save(built, registries);
            if (out != null) carryVanilla(saved, out);
        }
        if (out == null) {
            park("stack", where, stack.id(), saved);
            report.count("stacks parked");
            return null;
        }
        if (used < stack.count()) {
            park("stack", where + " (" + (stack.count() - used) + " left over by the count rule)", stack.id(), withCount(saved, stack.count() - used));
            report.count("stack remainders parked");
        }
        if (saved.contains("Slot")) out.put("Slot", saved.get("Slot").copy());
        report.count("stacks converted");
        return out;
    }

    /** A copy of a saved stack holding {@code count} items, in its own era's shape. */
    private static CompoundTag withCount(CompoundTag saved, int count) {
        CompoundTag copy = saved.copy();
        if (copy.contains("Count")) copy.putByte("Count", (byte) count);
        else copy.putInt("count", count);
        return copy;
    }

    /**
     * The stacks another mod's container item carries (a shulker box): 1.20.1's {@code tag.BlockEntityTag.Items},
     * 1.21.1's {@code minecraft:container} entries, converted in place.
     */
    private void nested(CompoundTag saved, String where) {
        CompoundTag tag = saved.getCompound("tag");
        if (tag.getCompound("BlockEntityTag").contains("Items", Tag.TAG_LIST)) stacks(tag.getCompound("BlockEntityTag").getList("Items", Tag.TAG_COMPOUND), where);
        ListTag container = saved.getCompound("components").getList("minecraft:container", Tag.TAG_COMPOUND);
        for (int i = container.size() - 1; i >= 0; i--) {
            CompoundTag entry = container.getCompound(i);
            if (!entry.contains("item", Tag.TAG_COMPOUND)) continue;
            CompoundTag out = stack(entry.getCompound("item"), where);
            if (out == null) container.remove(i);
            else entry.put("item", out);
        }
    }

    /**
     * Vanilla's own item data (damage, enchantments, name and lore, repair cost) carried over when the port saved it in
     * the running node's shape: 1.20.1's {@code tag} keys, 1.21.1's {@code minecraft:} components the built stack lacks.
     */
    private void carryVanilla(CompoundTag saved, CompoundTag out) {
        if (saved.contains("tag", Tag.TAG_COMPOUND) && out.contains("Count")) {
            CompoundTag from = saved.getCompound("tag");
            CompoundTag to = out.getCompound("tag");
            for (String key : VANILLA_TAG_KEYS) if (from.contains(key)) to.put(key, from.get(key).copy());
            if (!to.isEmpty()) out.put("tag", to);
        } else if (saved.contains("components", Tag.TAG_COMPOUND) && !out.contains("Count")) {
            CompoundTag from = saved.getCompound("components");
            CompoundTag to = out.getCompound("components");
            for (String key : from.getAllKeys())
                if (key.startsWith("minecraft:") && !PORT_DATA_COMPONENTS.contains(key) && !to.contains(key)
                        && carryComponent(from, key)) to.put(key, from.get(key).copy());
            if (!to.isEmpty()) out.put("components", to);
        }
    }

    protected boolean carryComponent(CompoundTag components, String key) {
        return true;
    }

    /** Converts a list of stacks in place; a parked stack leaves the list. True when anything changed. */
    public boolean stacks(ListTag list, String where) {
        boolean changed = false;
        for (int i = list.size() - 1; i >= 0; i--) {
            if (!(list.get(i) instanceof CompoundTag saved)) continue;
            CompoundTag out = stack(saved, where);
            if (out == saved) continue;
            changed = true;
            if (out == null) list.remove(i);
            else list.set(i, out);
        }
        return changed;
    }

    /** The stack lists and single stacks any block entity or entity keeps. True when anything changed. */
    public boolean held(CompoundTag holder, String where) {
        boolean changed = false;
        for (String key : STACK_LISTS)
            if (holder.contains(key, Tag.TAG_LIST)) changed |= stacks(holder.getList(key, Tag.TAG_COMPOUND), where + " " + key);
        for (String key : List.of("Item", "item", "RecordItem", "Book")) {
            if (!holder.contains(key, Tag.TAG_COMPOUND)) continue;
            CompoundTag saved = holder.getCompound(key);
            CompoundTag out = stack(saved, where + " " + key);
            if (out == saved) continue;
            changed = true;
            if (out == null) holder.remove(key);
            else holder.put(key, out);
        }
        return changed;
    }

    /**
     * One saved entity in place, passengers included: a port entity takes its Continuum id, or is kept in the leftovers
     * and false returned for the caller to drop it.
     */
    public boolean entity(CompoundTag entity, String where) {
        String id = entity.getString("id");
        if (tables.isSource(id)) {
            String to = tables.entities.get(id);
            if (to == null || to.equals(IdTable.PARK) || !Continuum.hasEntity(to)) {
                park("entity", where, id, entity);
                report.count("entities parked");
                return false;
            }
            entity.putString("id", to);
            report.count("entities converted");
        }
        held(entity, where + " " + id);
        if (entity.contains("Passengers", Tag.TAG_LIST)) {
            ListTag passengers = entity.getList("Passengers", Tag.TAG_COMPOUND);
            for (int i = passengers.size() - 1; i >= 0; i--)
                if (!entity(passengers.getCompound(i), where + " passenger")) passengers.remove(i);
        }
        return true;
    }

    public void entities(ListTag list, String where) {
        for (int i = list.size() - 1; i >= 0; i--) if (!entity(list.getCompound(i), where)) list.remove(i);
    }
}
