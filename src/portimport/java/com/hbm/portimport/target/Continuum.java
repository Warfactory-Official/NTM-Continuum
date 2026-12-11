package com.hbm.portimport.target;

import com.hbm.blocks.multiblock.BlockMultiblockCore;
import com.hbm.blocks.multiblock.ImportedCells;
import com.hbm.blocks.multiblock.MultiblockSurface;
import com.hbm.tileentity.machine.rbmk.RBMKDials;
import dev.golem.core.Ids;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

/** The running Continuum's blocks and items, read through its registries by id and saved-state compound. */
public final class Continuum {
    private static final Map<String, Optional<String>> BE_TYPES = new ConcurrentHashMap<>();
    private static final Map<String, Map<String, List<String>>> PROPS = new ConcurrentHashMap<>();

    private Continuum() {}

    public static boolean hasBlock(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl != null && BuiltInRegistries.BLOCK.containsKey(rl);
    }

    public static boolean hasItem(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl != null && BuiltInRegistries.ITEM.containsKey(rl);
    }

    public static boolean hasEntity(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl != null && BuiltInRegistries.ENTITY_TYPE.containsKey(rl);
    }

    public static Block block(String id) {
        return BuiltInRegistries.BLOCK.get(Ids.parse(id));
    }

    /** A saved block state ({@code {Name, Properties}}) as the running game reads it. */
    public static BlockState state(CompoundTag entry) {
        return NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), entry);
    }

    public static CompoundTag entry(String id, CompoundTag properties) {
        CompoundTag entry = new CompoundTag();
        entry.putString("Name", id);
        if (!properties.isEmpty()) entry.put("Properties", properties);
        return entry;
    }

    /** Valid values per property of a block; an absent property is not on the block. */
    public static Map<String, List<String>> properties(String id) {
        return PROPS.computeIfAbsent(id, k -> {
            Map<String, List<String>> out = new LinkedHashMap<>();
            for (Property<?> p : block(k).getStateDefinition().getProperties()) out.put(p.getName(), values(p));
            return out;
        });
    }

    private static <T extends Comparable<T>> List<String> values(Property<T> property) {
        return property.getPossibleValues().stream().map(property::getName).toList();
    }

    /** The block-entity type id the block creates in this state, or null if it has none. */
    public static @Nullable String blockEntityType(String id, CompoundTag properties) {
        CompoundTag entry = entry(id, properties);
        return BE_TYPES.computeIfAbsent(entry.toString(), k -> {
            BlockState state = state(entry);
            if (!(state.getBlock() instanceof EntityBlock entityBlock)) return Optional.empty();
            BlockEntity be = entityBlock.newBlockEntity(BlockPos.ZERO, state);
            return be == null ? Optional.empty()
                    : Optional.of(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()).toString());
        }).orElse(null);
    }

    public static boolean isMultiblockCore(String id) {
        return block(id) instanceof BlockMultiblockCore;
    }

    /** A multiblock core's own state, never one of its cells, which can be the core's block in another state. */
    public static boolean isCoreState(String id, CompoundTag properties) {
        return MultiblockSurface.foldedCore(state(entry(id, properties))) != null;
    }

    /**
     * Cell positions and states a multiblock core places, worked out without a level; an RBMK column is
     * {@code columnHeight} blocks high, core included, or the default height when null.
     */
    public static Map<Long, CompoundTag> footprint(String block, CompoundTag properties, long core, @Nullable Integer columnHeight) {
        BlockState state = state(entry(block, properties));
        Map<Long, CompoundTag> out = new LinkedHashMap<>();
        if (!(state.getBlock() instanceof BlockMultiblockCore machine)) return out;
        // the rule's own bounds; without a value the default, never the height of the world loaded last
        int height = columnHeight == null ? RBMKDials.COLUMN_HEIGHT.defaultValue() : Math.max(2, Math.min(16, columnHeight));
        ImportedCells.footprint(machine, BlockPos.of(core), state.getValue(BlockMultiblockCore.FACING), height)
                .forEach((pos, cell) -> out.put(pos.asLong(), NbtUtils.writeBlockState(cell)));
        return out;
    }

    public static @Nullable String itemFor(String blockId) {
        Item item = block(blockId).asItem();
        return item == Items.AIR ? null : BuiltInRegistries.ITEM.getKey(item).toString();
    }

    /** The stack size an item of this id keeps here, or 0 when it is no item here. */
    public static int maxStackSize(String item) {
        ResourceLocation id = ResourceLocation.tryParse(item);
        return id == null || !BuiltInRegistries.ITEM.containsKey(id) ? 0 : new ItemStack(BuiltInRegistries.ITEM.get(id)).getMaxStackSize();
    }

    /** A block a refund chest may be written over: air or a replaceable block of a mod that is here. */
    public static boolean canHoldRefund(CompoundTag state) {
        ResourceLocation id = ResourceLocation.tryParse(state.getString("Name"));
        // a block of a missing mod reads as air, and must not be written over
        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) return false;
        BlockState block = state(state);
        return block.isAir() || block.canBeReplaced();
    }

    public static CompoundTag refundChest() {
        return NbtUtils.writeBlockState(Blocks.CHEST.defaultBlockState());
    }
}
