package com.hbm.portimport.source.rebirth;

import com.hbm.portimport.Source;
import com.hbm.portimport.toolkit.IdTable;
import com.hbm.portimport.toolkit.ItemTable;
import com.hbm.portimport.toolkit.PortStack;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.portimport.toolkit.Tables;
import dev.golem.core.world.ItemStacks;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Rebirth's conversion context. A Rebirth stack keeps 1.20.1's own tag keys (name, enchantments, damage) as they are,
 * which is right on the 1.20.1 node this source is built for; its HBM data goes through {@link Stacks}, and what neither
 * keeps is parked. Stacks inside any stack's or entity's data are converted wherever they are.
 */
public final class RebirthCtx extends TableCtx {
    /** Each dimension's {@code hbm_chunk_radiation.dat} as Rebirth's chunk loading consults it, read once. */
    final Map<String, WorldData.RadiationStore> radiationStores = new ConcurrentHashMap<>();

    RebirthCtx(Source<?> source, Path world, List<String> kinds, Tables tables, @Nullable MinecraftServer server) throws IOException {
        super(source, world, kinds, tables, server);
    }

    @Override
    public @Nullable CompoundTag stack(CompoundTag saved, String where) {
        PortStack port = PortStack.read(saved);
        if (port == null) return saved;
        if (!tables.isSource(port.id())) {
            nested(saved, where);
            return saved;
        }
        CompoundTag out = super.stack(saved, where);
        if (out == null || port.tag() == null || port.tag().isEmpty()) return out;
        ItemStack stack = decode(out);
        if (stack == null) {
            park("stack_data", where, port.id(), port.tag().copy());
            return out;
        }
        CompoundTag tag = port.tag().copy();
        Set<String> used = Stacks.apply(stack, tag, this, where);
        // the keys the stack's row matched on named the Continuum item
        ItemTable.Row row = tables.items.find(port);
        if (row != null) used.addAll(row.match().keySet());
        // a Damage that only picked the item stays off an item that takes no damage
        if (row != null && row.match().containsKey("Damage") && !stack.isDamageableItem()) stack.removeTagKey("Damage");
        CompoundTag rest = new CompoundTag();
        for (String key : tag.getAllKeys()) {
            if (used.contains(key)) continue;
            Tag value = tag.get(key).copy();
            if (Stacks.VANILLA.contains(key)) {
                nested(value, where + " " + key);
                if (!stack.getOrCreateTag().contains(key)) stack.getOrCreateTag().put(key, value);
            } else {
                rest.put(key, value);
            }
        }
        if (!rest.isEmpty()) {
            park("stack_data", where, port.id(), rest);
            report.count("stack data parked");
        }
        CompoundTag encoded = encode(stack);
        if (encoded == null) return out;
        if (saved.contains("Slot")) encoded.put("Slot", saved.get("Slot").copy());
        return encoded;
    }

    /** Another mod's block entity or an entity: its own data is kept, port stacks anywhere in it are converted. */
    @Override
    public boolean held(CompoundTag holder, String where) {
        CompoundTag before = holder.copy();
        nested(holder, where);
        return !before.equals(holder);
    }

    /** Converts, in place, every port stack anywhere inside {@code tag}: a compound with an id and a count. */
    void nested(Tag tag, String where) {
        if (tag instanceof CompoundTag compound) {
            for (String key : List.copyOf(compound.getAllKeys())) {
                Tag child = compound.get(key);
                if (child instanceof CompoundTag c && isStack(c)) {
                    CompoundTag converted = stack(c, where + " " + key);
                    if (converted == null) compound.remove(key);
                    else if (converted != c) compound.put(key, converted);
                } else {
                    nested(child, where + " " + key);
                }
            }
        } else if (tag instanceof ListTag list) {
            for (int i = list.size() - 1; i >= 0; i--) {
                if (list.get(i) instanceof CompoundTag c && isStack(c)) {
                    CompoundTag converted = stack(c, where + " " + i);
                    if (converted == null) list.remove(i);
                    else if (converted != c) list.set(i, converted);
                } else {
                    nested(list.get(i), where + " " + i);
                }
            }
        }
    }

    private static boolean isStack(CompoundTag tag) {
        return tag.contains("id", Tag.TAG_STRING) && (tag.contains("Count") || tag.contains("count"));
    }

    @Override
    public boolean entity(CompoundTag entity, String where) {
        Living.convert(this, entity, where, false);
        boolean thrown = entity.getString("id").equals(RebirthSource.MOD + ":entity_dynamite_stick");
        if (!super.entity(entity, where)) return false;
        Entities.convert(this, entity, where);
        if (thrown && !Entities.thrown(this, entity, where)) return false;
        for (String key : List.of("ActiveEffects", "active_effects")) {
            if (!entity.contains(key, Tag.TAG_LIST)) continue;
            ListTag effects = entity.getList(key, Tag.TAG_COMPOUND);
            for (int i = effects.size() - 1; i >= 0; i--) {
                String id = effects.getCompound(i).getString("forge:id");
                if (!tables.isSource(id)) continue;
                park("effect", where, id, effects.getCompound(i));
                effects.remove(i);
            }
        }
        return true;
    }

    /** The Continuum item a port item id stands for, or the id itself when it is not the port's; null when parked. */
    @Nullable String itemId(String id) {
        if (!tables.isSource(id)) return id;
        String to = tables.items.targetOf(id);
        return to == null || to.equals(IdTable.PARK) ? null : to;
    }

    @Nullable ItemStack decode(CompoundTag saved) {
        return ItemStacks.optionalCodec().parse(RegistryOps.create(NbtOps.INSTANCE, registries), saved).result()
                .filter(stack -> !stack.isEmpty()).orElse(null);
    }

    @Nullable CompoundTag encode(ItemStack stack) {
        return ItemStacks.optionalCodec().encodeStart(RegistryOps.create(NbtOps.INSTANCE, registries), stack).result()
                .filter(CompoundTag.class::isInstance).map(CompoundTag.class::cast).orElse(null);
    }
}
