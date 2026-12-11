package com.hbm.portimport.source.neo;

import com.hbm.portimport.Source;
import com.hbm.portimport.toolkit.IdTable;
import com.hbm.portimport.toolkit.PortStack;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.portimport.toolkit.Tables;
import com.hbm.portimport.toolkit.Tsv;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * A Neo import's context. Beyond the tables it knows which release saved the chunk on this thread, walks stacks nested
 * in other stacks (shulker boxes, bundles, spawn eggs, armor mods) and keeps a converted stack's vanilla components.
 */
public final class NeoCtx extends TableCtx {
    static final String META = "hbmsntm:meta";
    private final ThreadLocal<String> release = new ThreadLocal<>();
    /** Components a stack hook built as NBT (custom data, lists of stacks), merged once the stack is written. */
    private final ThreadLocal<CompoundTag> extra = new ThreadLocal<>();
    /** Items whose rows split by {@code hbmsntm:meta}: a stack without one is meta 0. */
    private final Set<String> metaFamilies = new HashSet<>();
    final Map<String, String> effects = new HashMap<>();
    NeoVersions versions;

    NeoCtx(Source<?> source, Path world, List<String> kinds, Tables tables, @Nullable MinecraftServer server) throws IOException {
        super(source, world, kinds, tables, server);
        tables.items.rows().forEach((id, rows) -> {
            if (rows.stream().anyMatch(r -> r.match().containsKey(META))) metaFamilies.add(id);
        });
        for (String[] row : Tsv.read("/hbm_portimport/neo/effects.tsv", 3)) effects.put(row[0], row[1].isEmpty() ? IdTable.PARK : row[1]);
    }

    /** The release whose FluidType numbers the data being converted on this thread uses. */
    public String release() {
        String own = release.get();
        return own != null ? own : versions == null ? NeoVersions.NEWEST : versions.world();
    }

    void release(@Nullable String value) {
        if (value == null) release.remove();
        else release.set(value);
    }

    /** A FluidType number of this thread's release as Continuum's fluid name, or null when it has none. */
    public @Nullable String fluid(int number) {
        String to = tables.fluids.byId(release(), number);
        return to == null || to.isEmpty() ? null : to;
    }

    @Override
    public @Nullable CompoundTag stack(CompoundTag saved, String where) {
        PortStack port = PortStack.read(saved);
        if (port == null) return saved;
        if (!tables.isSource(port.id())) {
            walkNested(saved, where + " " + port.id());
            NeoStacks.armorModsOn(this, saved.getCompound("components"), where);
            return saved;
        }
        if (NeoStacks.unknownFluid(this, port)) {
            park("stack", where, port.id() + " (" + release() + " fluid " + port.components().getInt(META) + " is no Continuum fluid)", saved);
            count("stacks parked", 1);
            return null;
        }
        CompoundTag input = saved.copy();
        if (metaFamilies.contains(port.id()) && !input.getCompound("components").contains(META)) {
            CompoundTag components = input.getCompound("components");
            components.put(META, IntTag.valueOf(0));
            input.put("components", components);
        }
        walkNested(input, where + " " + port.id());
        extra.remove();
        CompoundTag out = super.stack(input, where);
        CompoundTag built = extra.get();
        extra.remove();
        if (out == null) return null;
        if (built != null && !built.isEmpty()) merge(out, built, port.id(), where);
        keepVanilla(input, out, where);
        return out;
    }

    /** Components a stack hook built as NBT for the stack it is converting. */
    void extraComponents(CompoundTag components) {
        extra.set(components);
    }

    private void merge(CompoundTag out, CompoundTag built, String id, String where) {
        CompoundTag components = out.getCompound("components").copy();
        components.merge(built);
        CompoundTag trial = out.copy();
        trial.put("components", components);
        if (ItemStack.parse(registries, trial).isPresent()) {
            out.put("components", components);
            return;
        }
        park("stack_data", where, id + " (Continuum could not read it)", built);
    }

    /**
     * Carries the port stack's own vanilla components (damage, name, enchantments, lore, ...) onto Continuum's stack;
     * one the running game cannot decode is parked.
     */
    private void keepVanilla(CompoundTag saved, CompoundTag out, String where) {
        CompoundTag from = saved.getCompound("components");
        if (from.isEmpty()) return;
        CompoundTag to = out.getCompound("components");
        boolean any = false;
        for (String key : from.getAllKeys()) {
            if (!key.startsWith("minecraft:") || key.equals("minecraft:custom_data") || to.contains(key)) continue;
            to.put(key, from.get(key).copy());
            any = true;
        }
        if (!any) return;
        CompoundTag trial = out.copy();
        trial.put("components", to);
        if (ItemStack.parse(registries, trial).isPresent()) {
            out.put("components", to);
            return;
        }
        for (String key : from.getAllKeys())
            if (key.startsWith("minecraft:") && !key.equals("minecraft:custom_data") && !out.getCompound("components").contains(key))
                park("stack_component", where, key, from.get(key));
    }

    /** Stacks and ids nested inside a stack or entity: containers, bundles, block entity and entity data. */
    void walkNested(CompoundTag holder, String where) {
        CompoundTag components = holder.getCompound("components");
        if (components.contains("minecraft:container", Tag.TAG_LIST)) {
            ListTag slots = components.getList("minecraft:container", Tag.TAG_COMPOUND);
            for (int i = slots.size() - 1; i >= 0; i--) {
                CompoundTag slot = slots.getCompound(i);
                CompoundTag item = slot.getCompound("item");
                CompoundTag out = stack(item, where + " container");
                if (out == null) slots.remove(i);
                else if (out != item) slot.put("item", out);
            }
        }
        for (String key : List.of("minecraft:bundle_contents", "minecraft:charged_projectiles"))
            if (components.contains(key, Tag.TAG_LIST)) stacks(components.getList(key, Tag.TAG_COMPOUND), where + " " + key);
        if (components.contains("minecraft:block_entity_data", Tag.TAG_COMPOUND)) {
            CompoundTag be = components.getCompound("minecraft:block_entity_data");
            String id = be.getString("id");
            if (tables.isSource(id)) {
                String to = tables.blockEntities.get(id);
                park("block_entity_data", where, id, be.copy());
                if (to == null || to.equals(IdTable.PARK)) components.remove("minecraft:block_entity_data");
                else NeoBlockEntities.itemData(this, be, to, where);
            }
            held(be, where + " block entity data");
        }
        if (components.contains("minecraft:entity_data", Tag.TAG_COMPOUND)) {
            CompoundTag entity = components.getCompound("minecraft:entity_data");
            if (!entity(entity, where + " entity data")) components.remove("minecraft:entity_data");
        }
    }

    @Override
    public boolean entity(CompoundTag entity, String where) {
        String id = entity.getString("id");
        if (!NeoEntities.convert(this, entity, id, where)) return false;
        if (!super.entity(entity, where)) return false;
        NeoEntities.recordCheck(this, entity, id, where);
        return true;
    }

    /** A Continuum effect id for the port's, the same id when it is not the port's, or null when it has none. */
    @Nullable String effect(String id) {
        if (!tables.isSource(id)) return id;
        String to = effects.get(id);
        if (to == null || to.equals(IdTable.PARK)) return null;
        ResourceLocation rl = ResourceLocation.tryParse(to);
        return rl != null && BuiltInRegistries.MOB_EFFECT.containsKey(rl) ? to : null;
    }

    /** The saved form of a decoded stack, for data a mapper builds from scratch. */
    @Nullable CompoundTag save(ItemStack stack) {
        if (stack.isEmpty()) return null;
        Tag tag = ItemStack.CODEC.encodeStart(RegistryOps.create(NbtOps.INSTANCE, registries), stack).result().orElse(null);
        return tag instanceof CompoundTag compound ? compound : null;
    }
}
