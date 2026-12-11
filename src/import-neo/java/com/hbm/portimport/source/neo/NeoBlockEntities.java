package com.hbm.portimport.source.neo;

import com.hbm.api.energymk2.IEnergyHandlerMK2.ConnectionPriority;
import com.hbm.blocks.generic.BlockBobble;
import com.hbm.blocks.generic.BlockPlushie;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.weapon.ItemMissileStandard;
import com.hbm.portimport.toolkit.MachineData;
import com.hbm.portimport.toolkit.Tables;
import java.math.BigInteger;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * The port's block entities in Continuum's shape. Every machine keeps 1.7's slot order, as the port did, so stacks keep
 * their slots; a slot past Continuum's inventory, and any key no mapper consumed, is parked.
 */
final class NeoBlockEntities {
    /** Keys every port block entity writes that carry nothing: position, NeoForge's packing flag. */
    static final Set<String> POSITION = Set.of("id", "x", "y", "z", "keepPacked");
    /** Port state that moves into a block entity: the block's own properties, put there by {@link NeoChunks}. */
    static final String STATE = "hbm_neo_state";
    private static final String[] PRIORITY = {"LOWEST", "LOW", "NORMAL", "HIGH", "HIGHEST"};
    /** The port's BobbleType and PlushieType constants, by ordinal; Continuum's enums add NONE in front. */
    private static final String[] BOBBLES = {"STRENGTH", "PERCEPTION", "ENDURANCE", "CHARISMA", "INTELLIGENCE", "AGILITY", "LUCK",
            "BOB", "FRIZZLE", "PU238", "VT", "DOC", "BLUEHAT", "PHEO", "ADAM29", "UFFR", "VAER", "NOS", "DRILLGON", "CIRNO",
            "MICROWAVE", "PEEP", "MELLOW", "ABEL"};
    private static final String[] PLUSHIES = {"YOMI", "NUMBERNINE", "HUNDUN", "DERG"};
    private static final String[] NUKES = {"nuke_gadget", "nuke_little_boy", "nuke_fat_man", "nuke_ivy_mike", "nuke_tsar_bomba",
            "nuke_prototype", "nuke_fleija", "nuke_solinium", "nuke_n2"};

    private NeoBlockEntities() {}

    static void register(Tables tables) {
        put(tables, "press", m -> {
            m.inventory();
            m.muffled();
            m.integer("press", "progress");
            m.integer("burnTime", "burnTime");
            m.integer("speed", "speed");
            m.bool("ret", "isRetracting");
        });
        put(tables, "fluid_tank", m -> {
            m.inventory();
            m.muffled();
            if (m.in.get("Mode") instanceof NumericTag mode) m.out.putShort("mode", mode.getAsShort());
            m.in.remove("Mode");
            m.tank("Tank", "tank");
            m.bool("Exploded", "exploded");
            m.bool("OnFire", "onFire");
        });
        put(tables, "assembly_machine", m -> {
            m.inventory();
            m.muffled();
            m.tank("i", "i");
            m.tank("o", "o");
            m.longValue("power", "power");
            m.longValue("maxPower", "maxPower");
            if (m.in.get("progress0") instanceof NumericTag progress) m.out.putDouble("progress0", progress.getAsDouble());
            m.in.remove("progress0");
            String recipe = m.in.getString("recipe0");
            if (recipe.isEmpty() || recipe.equals("null") || hasAssemblyRecipe(m.ctx, recipe)) {
                if (!recipe.isEmpty()) m.out.putString("recipe0", recipe);
                m.in.remove("recipe0");
            }
        });
        put(tables, "machine_oil_derrick", m -> {
            m.inventory();
            m.muffled();
            m.longValue("power", "power");
            m.tank("t0", "t0");
            m.tank("t1", "t1");
            // the status shown in the GUI, set again on the next tick
            m.in.remove("indicator");
        });
        put(tables, "machine_refinery", m -> {
            m.inventory();
            m.muffled();
            m.longValue("power", "power");
            m.integer("sulfur", "sulfur");
            for (String tank : List.of("input", "heavy", "naphtha", "light", "petroleum")) m.tank(tank, tank);
            m.bool("hasExploded", "exploded");
            m.bool("onFire", "onFire");
            // set again every tick, and a counter the port never reads
            m.in.remove("isOn");
            m.in.remove("itemOutputTimer");
        });
        put(tables, "machine_soldering_station", m -> {
            m.inventory();
            m.muffled();
            m.longValue("power", "power");
            m.longValue("maxPower", "maxPower");
            m.integer("progress", "progress");
            m.integer("processTime", "processTime");
            m.bool("collisionPrevention", "collisionPrevention");
            m.tank("t", "tank");
            // the recipe output shown on top of the station, set again from the recipe
            m.in.remove("display");
        });
        put(tables, "machine_satlinker", m -> {
            m.inventory();
            m.muffled();
        });
        put(tables, "battery_socket", m -> {
            m.inventory();
            m.muffled();
            m.battery();
        });
        put(tables, "battery_redd", m -> {
            m.inventory();
            m.muffled();
            m.battery();
            if (m.in.get("Power") instanceof ByteArrayTag power) {
                byte[] bytes = power.getAsByteArray();
                m.out.putString("power", bytes.length == 0 ? "0" : new BigInteger(bytes).max(BigInteger.ZERO).toString());
                m.in.remove("Power");
            }
        });
        put(tables, "launch_pad", m -> {
            m.launchPad();
            m.integer("Delay", "delay");
            m.integer("delay", "delay");
        });
        put(tables, "launch_pad_large", m -> {
            m.launchPad();
            m.bool("Erected", "erected");
            m.bool("ReadyToLoad", "readyToLoad");
            if (m.in.get("Lift") instanceof NumericTag lift) m.out.putFloat("lift", lift.getAsFloat());
            if (m.in.get("Erector") instanceof NumericTag erector) m.out.putFloat("erector", erector.getAsFloat());
            m.in.remove("Lift");
            m.in.remove("Erector");
            if (m.in.get("FormFactor") instanceof NumericTag form) {
                int i = form.getAsInt();
                ItemMissileStandard.MissileFormFactor[] values = ItemMissileStandard.MissileFormFactor.values();
                if (i >= 0 && i < values.length) {
                    m.out.putString("formFactor", values[i].name());
                    m.in.remove("FormFactor");
                } else if (i < 0) {
                    m.in.remove("FormFactor");
                }
            }
        });
        put(tables, "soyuz_launcher", m -> {
            m.inventory();
            m.muffled();
            m.longValue("power", "power");
            if (m.in.get("mode") instanceof NumericTag mode) m.out.putByte("mode", mode.getAsByte());
            m.in.remove("mode");
            m.tank("fuel", "fuel");
            m.tank("oxidizer", "oxidizer");
            // a constant of the launcher, the same in Continuum
            m.in.remove("maxPower");
        });
        put(tables, "machine_radar", m -> {
            m.inventory();
            m.muffled();
            m.longValue("power", "power");
            for (String key : List.of("scanMissiles", "scanShells", "scanPlayers", "smartMode", "redMode", "showMap")) m.bool(key, key);
            if (m.in.get("map") instanceof ByteArrayTag map) {
                m.out.putIntArray("map", pack(map.getAsByteArray()));
                m.in.remove("map");
            }
        });
        for (String nuke : NUKES) put(tables, nuke, m -> {
            m.inventory();
            m.name();
        });
        put(tables, "nuke_fstbmb", m -> {
            m.inventory();
            m.muffled();
            m.bool("Started", "started");
            m.integer("Timer", "timer");
        });
        put(tables, "landmine", m -> {
            m.bool("Primed", "primed");
            m.bool("Waiting", "waiting");
        });
        put(tables, "fluid_duct", m -> {
            m.muffled();
            if (m.in.get("Type") instanceof NumericTag type) {
                String fluid = m.ctx.fluid(type.getAsInt());
                if (fluid != null) {
                    m.out.putString("type", fluid);
                    m.in.remove("Type");
                }
            }
        });
        put(tables, "volcano_core", m -> m.integer("Timer", "timer"));
        put(tables, "bobblehead", m -> m.trinket("meta", BOBBLES, BlockBobble.BobbleType.class));
        put(tables, "plushie", m -> m.trinket("subtype", PLUSHIES, BlockPlushie.PlushieType.class));
        for (String plain : List.of("network_cable", "decontaminator", "geiger_counter", "crashed_bomb")) put(tables, plain, Machine::muffled);
    }

    private static void put(Tables tables, String type, Consumer<Machine> body) {
        tables.mappers.put("hbmsntm:" + type, (be, continuumType, ctx, where) -> {
            Machine m = new Machine((NeoCtx) ctx, be, continuumType, where);
            body.accept(m);
            return m.finish();
        });
    }

    /** One block entity being mapped: what is left of the port's tag, and Continuum's tag being built. */
    static final class Machine {
        final NeoCtx ctx;
        final CompoundTag in;
        final CompoundTag out = new CompoundTag();
        final String portId;
        final String where;

        Machine(NeoCtx ctx, CompoundTag be, String type, String where) {
            this.ctx = ctx;
            this.in = be.copy();
            this.portId = be.getString("id");
            this.where = where;
            for (String key : POSITION) in.remove(key);
            out.putString("id", type);
        }

        /** The port's inventory in the same slots under Continuum's {@code inventory}; stacks are converted. */
        void inventory() {
            name();
            // 128A kept some inventories as an item handler, {Size, Items}
            if (in.contains("Items", Tag.TAG_COMPOUND)) in.put("Items", in.getCompound("Items").getList("Items", Tag.TAG_COMPOUND));
            if (!in.contains("Items", Tag.TAG_LIST)) return;
            ListTag items = in.getList("Items", Tag.TAG_COMPOUND).copy();
            in.remove("Items");
            ctx.stacks(items, where + " Items");
            CompoundTag inventory = new CompoundTag();
            inventory.put("Items", items);
            out.put("inventory", inventory);
        }

        /**
         * A custom name as Continuum's plain {@code customName}; formatting the name had is not kept. 128A machines,
         * nukes and the satlinker saved it as {@code Name}.
         */
        void name() {
            String key = in.contains("CustomName") ? "CustomName" : "Name";
            String json = in.getString(key);
            if (json.isEmpty()) return;
            in.remove(key);
            Component name = Component.Serializer.fromJson(json, ctx.registries);
            if (name == null) {
                ctx.park("block_entity_field", where + " " + key, portId, StringTag.valueOf(json));
                return;
            }
            out.putString("customName", name.getString());
        }

        /** {@code muffled} (198A, 128A) or {@code Muffled} (188A); {@code tilted} has no counterpart and is parked when set. */
        void muffled() {
            boolean muffled = in.getBoolean("muffled") || in.getBoolean("Muffled");
            in.remove("muffled");
            in.remove("Muffled");
            out.putBoolean("muffled", muffled);
            consumeIfDefault("tilted", 0);
        }

        void bool(String from, String to) {
            if (in.get(from) instanceof NumericTag value) out.putBoolean(to, value.getAsByte() != 0);
            in.remove(from);
        }

        void integer(String from, String to) {
            if (!(in.get(from) instanceof NumericTag value)) return;
            out.putInt(to, value.getAsInt());
            in.remove(from);
        }

        void longValue(String from, String to) {
            if (!(in.get(from) instanceof NumericTag value)) return;
            out.putLong(to, value.getAsLong());
            in.remove(from);
        }

        /** Drops a key whose value is the default Continuum behaves as; any other value stays for the leftovers. */
        void consumeIfDefault(String key, long value) {
            if (!(in.get(key) instanceof NumericTag n) || n.getAsLong() == value) in.remove(key);
        }

        /** A 1.7-keyed tank whose type is this release's FluidType number; one with an unknown fluid stays in the leftovers. */
        void tank(String from, String to) {
            MachineData.Tank tank = MachineData.tank17(in, from, ctx.tables.fluids, ctx.release());
            if (tank == null || !MachineData.putTank(out, to, tank)) return;
            for (String suffix : List.of("", "_max", "_type", "_p")) in.remove(from + suffix);
        }

        void battery() {
            if (in.get("RedLow") instanceof NumericTag low) out.putShort("redLow", low.getAsShort());
            if (in.get("RedHigh") instanceof NumericTag high) out.putShort("redHigh", high.getAsShort());
            if (in.get("LastRedstone") instanceof NumericTag last) out.putByte("lastRedstone", last.getAsByte());
            in.remove("RedLow");
            in.remove("RedHigh");
            in.remove("LastRedstone");
            if (in.get("Priority") instanceof NumericTag priority) {
                int i = priority.getAsInt();
                if (i >= 0 && i < PRIORITY.length) {
                    out.putString("priority", ConnectionPriority.valueOf(PRIORITY[i]).name());
                    in.remove("Priority");
                }
            }
        }

        void launchPad() {
            inventory();
            muffled();
            longValue("Power", "power");
            tank("T0", "t0");
            tank("T1", "t1");
            integer("RedstonePower", "redstonePower");
            integer("PrevRedstonePower", "prevRedstonePower");
            if (in.contains("ActivatedBlocks", Tag.TAG_COMPOUND)) {
                CompoundTag blocks = in.getCompound("ActivatedBlocks");
                int n = blocks.getAllKeys().size() / 3;
                int[] packed = new int[n * 3];
                for (int i = 0; i < n; i++) {
                    packed[i * 3] = blocks.getInt("x" + i);
                    packed[i * 3 + 1] = blocks.getInt("y" + i);
                    packed[i * 3 + 2] = blocks.getInt("z" + i);
                }
                out.putIntArray("activatedBlocks", packed);
                in.remove("ActivatedBlocks");
            }
        }

        /** A bobblehead's or plushie's type, which the port kept in its block state, as Continuum's enum name. */
        <E extends Enum<E>> void trinket(String property, String[] names, Class<E> type) {
            CompoundTag state = in.getCompound(STATE);
            in.remove(STATE);
            int i = -1;
            if (state.contains(property)) {
                try {
                    i = Integer.parseInt(state.getString(property));
                } catch (NumberFormatException e) {
                    // an unreadable value is parked below
                    i = -1;
                }
            } else if (in.get("Type") instanceof NumericTag saved) {
                i = saved.getAsInt();
            } else {
                String block = state.getString("block");
                for (int n = 0; n < names.length; n++) if (block.endsWith("_" + names[n].toLowerCase(Locale.ROOT))) i = n;
            }
            in.remove("Type");
            // the port reads its trinket through grabEnumSafely: bobblehead meta 24 is shown as STRENGTH
            if (i >= names.length) i %= names.length;
            if (i >= 0 && i < names.length) out.putString("type", Enum.valueOf(type, names[i]).name());
            else ctx.park("block_entity_field", where + " type", portId, IntTag.valueOf(i));
        }

        @Nullable CompoundTag finish() {
            for (String key : in.getAllKeys()) ctx.park("block_entity_field", where + " " + key, portId, in.get(key));
            ctx.count("block entity fields parked", in.size());
            return out;
        }
    }

    /**
     * Whether Continuum has the assembly recipe named {@code name} ({@code ass.<id>}, the recipe file's id in lower case).
     * Machine tables load only once the server has started, so the recipe manager is asked; without a server, yes.
     */
    private static boolean hasAssemblyRecipe(NeoCtx ctx, String name) {
        if (ctx.server == null) return true;
        if (!name.startsWith("ass.")) return false;
        ResourceLocation id = ResourceLocation.tryParse("hbm:assembly_machine/" + name.substring(4).toLowerCase(Locale.ROOT));
        return id != null && ctx.server.getRecipeManager().byKey(id).isPresent();
    }

    /** 1.7's radar map bytes as Continuum saves them: four bytes per int. */
    static int[] pack(byte[] bytes) {
        int[] out = new int[(bytes.length + 3) / 4];
        for (int i = 0; i < bytes.length; i++) out[i >> 2] |= (bytes[i] & 0xFF) << ((i & 3) * 8);
        return out;
    }

    /**
     * A tank from an item's persistent data under Continuum's carried keys (the type by name); false when its fluid has
     * no Continuum name, which leaves it in the persistent data for the leftovers.
     */
    static boolean carriedTank(NeoCtx ctx, CompoundTag persistent, String from, CompoundTag carried, String to, String where) {
        MachineData.Tank tank = MachineData.tank17(persistent, from, ctx.tables.fluids, ctx.release());
        if (tank == null || Fluids.byRegistryName(tank.fluid()) == null) {
            CompoundTag kept = new CompoundTag();
            for (String suffix : List.of("", "_max", "_type", "_p")) if (persistent.contains(from + suffix)) kept.put(from + suffix, persistent.get(from + suffix).copy());
            ctx.park("stack_data", where, "tank " + from, kept);
            return false;
        }
        carried.putInt(to, tank.fill());
        carried.putInt(to + "_max", tank.max());
        carried.putString(to + "_type", tank.fluid());
        return true;
    }

    /** A port block entity inside an item's {@code minecraft:block_entity_data}: renamed; its data was parked. */
    static void itemData(NeoCtx ctx, CompoundTag be, String type, String where) {
        for (String key : List.copyOf(be.getAllKeys())) if (!key.equals("id")) be.remove(key);
        be.putString("id", type);
        ctx.count("item block entity data renamed", 1);
    }
}
