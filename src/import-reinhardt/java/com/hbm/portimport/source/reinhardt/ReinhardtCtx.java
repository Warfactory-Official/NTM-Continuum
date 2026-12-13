package com.hbm.portimport.source.reinhardt;

import com.hbm.portimport.Source;
import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.toolkit.PortStack;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.portimport.toolkit.Tables;
import com.mojang.serialization.DynamicOps;
import dev.golem.core.world.ItemStacks;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** The Reinhardt import's context: stacks take Continuum's components from the port's item data, entities their living data. */
public final class ReinhardtCtx extends TableCtx {
    private final DynamicOps<Tag> ops;
    /** Addons this import began without on purpose: their content was left in the port's shape. */
    Set<String> deferred = Set.of();

    ReinhardtCtx(Source<?> source, Path world, List<String> kinds, Tables tables, @Nullable MinecraftServer server) throws IOException {
        super(source, world, kinds, tables, server);
        this.ops = RegistryOps.create(NbtOps.INSTANCE, registries);
    }

    private @Nullable CompoundTag levelData;

    /** level.dat's {@code Data} as the port left it. */
    synchronized CompoundTag levelData() {
        if (levelData == null) {
            Path level = world.resolve("level.dat");
            try {
                levelData = Files.isRegularFile(level) ? AtomicNbt.readCompressed(level).getCompound("Data") : new CompoundTag();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return levelData;
    }

    /** Whether the import began without {@code modId} on purpose, so its content still waits in the port's shape. */
    public boolean deferred(String modId) {
        return deferred.contains(modId);
    }

    /** Where a run without NTM: Space set aside the satellites of its kinds. */
    public Path deferredSatellitesFile() {
        return SavedData.deferredFile(this);
    }

    /** The satellites a run without NTM: Space set aside, queued as live work now that it is here. */
    public void queueDeferredSatellites() {
        CompoundTag aside = SavedData.deferredSatellites(this);
        for (String key : aside.getAllKeys()) add(SavedData.SATELLITES, aside.getCompound(key));
    }

    /** {@code dim} under the addon's name when an addon takes that body over, else as it is. */
    public String dimension(String dim) {
        String to = tables.dimensions.rows().get(dim);
        return to == null ? dim : to;
    }

    /** A player's or entity's dimension ids (where it stands, its respawn point, its last death), renamed in place. */
    public boolean dimensions(CompoundTag tag) {
        boolean changed = false;
        for (String key : List.of("Dimension", "SpawnDimension", "respawn_dimension")) changed |= rename(tag, key);
        changed |= rename(tag.getCompound("LastDeathLocation"), "dimension");
        changed |= rename(tag.getCompound("respawn"), "dimension");
        return changed;
    }

    private boolean rename(CompoundTag tag, String key) {
        if (!tag.contains(key, Tag.TAG_STRING)) return false;
        String to = dimension(tag.getString(key));
        if (to.equals(tag.getString(key))) return false;
        tag.putString(key, to);
        return true;
    }

    @Override
    public @Nullable CompoundTag stack(CompoundTag saved, String where) {
        nested(saved, where);
        CompoundTag out = super.stack(saved, where);
        if (out == null || out == saved) return out;
        PortStack port = PortStack.read(saved);
        ItemStack stack = decode(out);
        if (port == null || stack.isEmpty()) return out;
        stack = ReinhardtStacks.canister(this, port, stack);
        ReinhardtStacks.apply(this, port, stack, where);
        CompoundTag written = encode(stack);
        if (written == null) return out;
        if (out.contains("Slot")) written.put("Slot", out.get("Slot").copy());
        return written;
    }

    /**
     * Stacks inside a stack's vanilla components (a shulker box's or bundle's contents, a crossbow's arrows), converted
     * in place before the stack itself; one parked leaves the list.
     */
    private void nested(CompoundTag saved, String where) {
        CompoundTag components = saved.getCompound("components");
        if (components.isEmpty()) return;
        // NTM: Space takes each body under the same name; a compass follows it whether or not this run converts the body
        CompoundTag target = components.getCompound("minecraft:lodestone_tracker").getCompound("target");
        String dim = target.getString("dimension");
        if (dim.startsWith(ReinhardtSource.NAMESPACE + ":")) target.putString("dimension", "ntmspace" + dim.substring(ReinhardtSource.NAMESPACE.length()));
        if (components.get("minecraft:container") instanceof ListTag container) {
            for (int i = container.size() - 1; i >= 0; i--) {
                CompoundTag slot = container.getCompound(i);
                CompoundTag out = stack(slot.getCompound("item"), where + " container");
                if (out == null) container.remove(i);
                else slot.put("item", out);
            }
        }
        for (String key : List.of("minecraft:bundle_contents", "minecraft:charged_projectiles"))
            if (components.get(key) instanceof ListTag list) stacks(list, where + " " + key);
    }

    /** A saved stack of the running node as an item stack; empty when it does not decode. */
    public ItemStack decode(CompoundTag saved) {
        return ItemStacks.optionalCodec().parse(ops, saved).result().orElse(ItemStack.EMPTY);
    }

    public @Nullable CompoundTag encode(ItemStack stack) {
        return ItemStacks.optionalCodec().encodeStart(ops, stack).result().orElse(null) instanceof CompoundTag tag ? tag : null;
    }

    /** A port stack converted all the way to Continuum's item stack; empty when it was parked or held nothing. */
    public ItemStack item(CompoundTag saved, String where) {
        if (saved.isEmpty()) return ItemStack.EMPTY;
        CompoundTag out = stack(saved, where);
        return out == null ? ItemStack.EMPTY : decode(out);
    }

    /**
     * Also port stacks anywhere inside another mod's block entity or entity (a vault's {@code Inventory.Items}), and the
     * port's attachments no mapper took, which are parked. Continuum's own block entities hold only converted stacks.
     */
    @Override
    public boolean held(CompoundTag holder, String where) {
        boolean changed = super.held(holder, where);
        String id = holder.getString("id");
        if (!id.isEmpty() && !id.startsWith("hbm:") && !id.startsWith("ntmspace:")) {
            CompoundTag before = holder.copy();
            deep(holder, where);
            changed |= !before.equals(holder);
        }
        CompoundTag attachments = holder.getCompound("neoforge:attachments");
        for (String key : List.copyOf(attachments.getAllKeys())) {
            if (!tables.isSource(key)) continue;
            park("attachment", where, key, attachments.get(key));
            attachments.remove(key);
            changed = true;
        }
        if (holder.contains("neoforge:attachments") && attachments.isEmpty()) holder.remove("neoforge:attachments");
        return changed;
    }

    /** Converts, in place, every port stack anywhere inside {@code tag}: a compound with an id and a count. */
    private void deep(Tag tag, String where) {
        if (tag instanceof CompoundTag compound) {
            for (String key : List.copyOf(compound.getAllKeys())) {
                Tag child = compound.get(key);
                if (child instanceof CompoundTag c && isStack(c)) {
                    CompoundTag converted = stack(c, where + " " + key);
                    if (converted == null) compound.remove(key);
                    else if (converted != c) compound.put(key, converted);
                } else {
                    deep(child, where + " " + key);
                }
            }
        } else if (tag instanceof ListTag list) {
            for (int i = list.size() - 1; i >= 0; i--) {
                if (list.get(i) instanceof CompoundTag c && isStack(c)) {
                    CompoundTag converted = stack(c, where + " " + i);
                    if (converted == null) list.remove(i);
                    else if (converted != c) list.set(i, converted);
                } else {
                    deep(list.get(i), where + " " + i);
                }
            }
        }
    }

    private boolean isStack(CompoundTag tag) {
        return tag.contains("id", Tag.TAG_STRING) && tables.isSource(tag.getString("id"))
                && (tag.contains("count") || tag.contains("Count") || tag.contains("components"));
    }

    @Override
    public boolean entity(CompoundTag entity, String where) {
        String id = entity.getString("id");
        Entities.convert(this, entity, where + " " + id);
        if (id.equals(Missiles.PORT_ID)) {
            Missiles.queue(this, entity, where);
            return false;
        }
        boolean kept = super.entity(entity, where);
        if (kept && tables.isSource(id)) Entities.trim(this, id, entity, where + " " + id);
        return kept;
    }
}
