package com.hbm.portimport.source.reinhardt;

import com.hbm.tileentity.bomb.TileEntityLaunchPadBase;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The port's one missile entity ({@code launcher_missile}) carries its missile item; Continuum has one entity per
 * missile, built as a launch pad builds it. A flying missile is queued for the live phase with its converted item and
 * flight data; one whose item Continuum cannot launch is given back in a chest where it flew.
 */
final class Missiles {
    static final String KIND = "missiles";
    static final String PORT_ID = ReinhardtSource.NAMESPACE + ":launcher_missile";
    /** Continuum's missile keys the port writes under the same names. */
    private static final List<String> FLIGHT = List.of("tX", "tZ", "sX", "sZ", "veloc", "accel", "decel");
    /** The port's own flight keys: Continuum's missiles burn no fuel and take their contrail from the type. */
    private static final List<String> PORT_ONLY = List.of("fuel", "consumption", "Facing");
    /** How far above a missile a refund chest may go before the item is parked instead. */
    private static final int CHEST_REACH = 8;

    private Missiles() {}

    /** Queues the missile (its stacks already converted) and takes it out of the entity chunk. */
    static void queue(ReinhardtCtx ctx, CompoundTag entity, String where) {
        CompoundTag record = new CompoundTag();
        record.putString("dim", where.substring(0, where.indexOf(' ')));
        record.put("entity", entity.copy());
        ListTag pos = entity.getList("Pos", Tag.TAG_DOUBLE);
        record.putLong("pos", BlockPos.containing(pos.getDouble(0), pos.getDouble(1), pos.getDouble(2)).asLong());
        ctx.add(KIND, record);
        ctx.report.count("missiles queued");
    }

    static void live(ReinhardtCtx ctx, ServerLevel level, CompoundTag record) {
        CompoundTag port = record.getCompound("entity");
        String where = record.getString("dim") + " " + BlockPos.of(record.getLong("pos")).toShortString();
        ItemStack item = port.contains("Missile", Tag.TAG_COMPOUND) ? ctx.decode(port.getCompound("Missile")) : ItemStack.EMPTY;
        if (item.isEmpty()) {
            ctx.park("entity", where + " (no missile item Continuum has)", PORT_ID, port);
            return;
        }
        if (port.hasUUID("UUID") && level.getEntity(port.getUUID("UUID")) != null) return;
        ListTag pos = port.getList("Pos", Tag.TAG_DOUBLE);
        Entity missile = TileEntityLaunchPadBase.createMissileEntity(level, item.getItem(), (float) pos.getDouble(0),
                (float) pos.getDouble(1), (float) pos.getDouble(2), port.getInt("tX"), port.getInt("tZ"));
        if (missile == null) {
            refund(ctx, level, BlockPos.of(record.getLong("pos")), item, port, where);
            return;
        }
        CompoundTag data = missile.saveWithoutId(new CompoundTag());
        for (String key : FLIGHT) if (port.contains(key)) data.put(key, port.get(key).copy());
        ListTag motion = port.getList("Motion", Tag.TAG_DOUBLE);
        data.putDouble("moX", motion.getDouble(0));
        data.putDouble("moY", motion.getDouble(1));
        data.putDouble("moZ", motion.getDouble(2));
        data.putDouble("poX", pos.getDouble(0));
        data.putDouble("poY", pos.getDouble(1));
        data.putDouble("poZ", pos.getDouble(2));
        for (String key : List.of("Pos", "Motion", "Rotation", "UUID")) if (port.contains(key)) data.put(key, port.get(key).copy());
        missile.load(data);
        level.addFreshEntity(missile);
        CompoundTag rest = new CompoundTag();
        for (String key : PORT_ONLY) if (port.contains(key)) rest.put(key, port.get(key).copy());
        if (!rest.isEmpty()) ctx.park("entity_data", where, PORT_ID, rest);
        ctx.report.count("missiles converted");
    }

    /** The missile item in a chest at the first free block at or above where it flew; parked when there is none. */
    private static void refund(ReinhardtCtx ctx, ServerLevel level, BlockPos at, ItemStack item, CompoundTag port, String where) {
        String blocked = "";
        for (int dy = 0; dy <= CHEST_REACH; dy++) {
            BlockPos pos = at.above(dy);
            if (!level.isInWorldBounds(pos)) break;
            BlockState state = level.getBlockState(pos);
            if (state.is(Blocks.CHEST) && level.getBlockEntity(pos) instanceof ChestBlockEntity chest
                    && ItemStack.matches(chest.getItem(0), item)) return;
            blocked = state.toString();
            if (!state.isAir() && !state.canBeReplaced()) continue;
            level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
            blocked = "a chest without its block entity";
            if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)) break;
            chest.setItem(0, item.copy());
            ctx.report.count("missiles refunded");
            return;
        }
        ctx.park("entity", where + " (no free block for the refund chest: " + blocked + ")", PORT_ID, port);
    }
}
