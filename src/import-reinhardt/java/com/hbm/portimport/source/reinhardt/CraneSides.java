package com.hbm.portimport.source.reinhardt;

import com.hbm.portimport.engine.PackedSection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

/**
 * The port keeps a crane's input and output sides in its block entity ({@code CraneInput}/{@code CraneOutput}, 3D
 * values), Continuum in the block state. Each crane's palette entry gains {@code reinhardt_input}/{@code
 * reinhardt_output}, which the block table copies; a crane without a block entity keeps the sides its block shows.
 */
final class CraneSides {
    static final String INPUT = "reinhardt_input";
    static final String OUTPUT = "reinhardt_output";
    private static final String ENTITY = ReinhardtSource.NAMESPACE + ":crane_machine";
    private static final Set<String> CRANES = Set.of("crane_extractor", "crane_inserter", "crane_grabber", "crane_boxer", "crane_unboxer");

    private CraneSides() {}

    static boolean apply(CompoundTag chunk) {
        boolean changed = false;
        Map<Integer, CompoundTag> sections = new HashMap<>();
        for (Tag t : chunk.getList("sections", Tag.TAG_COMPOUND)) {
            CompoundTag section = (CompoundTag) t;
            sections.put((int) section.getByte("Y"), section);
            for (Tag e : section.getCompound("block_states").getList("palette", Tag.TAG_COMPOUND)) {
                CompoundTag state = (CompoundTag) e;
                if (!isCrane(state)) continue;
                CompoundTag props = state.getCompound("Properties");
                Direction input = Direction.byName(props.getString(props.contains("input_side") ? "input_side" : "facing"));
                Direction output = Direction.byName(props.getString("output_side"));
                if (input == null) input = Direction.NORTH;
                sides(state, input, output == null ? input.getOpposite() : output);
                changed = true;
            }
        }
        Map<Integer, PackedSection> packed = new HashMap<>();
        for (Tag t : chunk.getList("block_entities", Tag.TAG_COMPOUND)) {
            CompoundTag be = (CompoundTag) t;
            if (!be.getString("id").equals(ENTITY) || !be.contains("CraneInput")) continue;
            int x = be.getInt("x"), y = be.getInt("y"), z = be.getInt("z");
            CompoundTag section = sections.get(y >> 4);
            if (section == null) continue;
            PackedSection p = packed.computeIfAbsent(y >> 4, k -> new PackedSection(section.getCompound("block_states")));
            int at = PackedSection.indexOf(x, y, z);
            CompoundTag state = p.palette.getCompound(p.index[at]).copy();
            if (!isCrane(state)) continue;
            Direction input = side(be.getInt("CraneInput"));
            Direction output = be.contains("CraneOutput") ? side(be.getInt("CraneOutput")) : null;
            if (input == null) continue;
            sides(state, input, output == null ? input.getOpposite() : output);
            be.remove("CraneInput");
            be.remove("CraneOutput");
            int found = p.palette.indexOf(state);
            if (found < 0) {
                p.palette.add(state);
                found = p.palette.size() - 1;
            }
            p.index[at] = found;
            changed = true;
        }
        packed.forEach((y, p) -> p.store(sections.get(y).getCompound("block_states")));
        return changed;
    }

    private static @Nullable Direction side(int value) {
        return value >= 0 && value < 6 ? Direction.from3DDataValue(value) : null;
    }

    private static boolean isCrane(CompoundTag state) {
        String name = state.getString("Name");
        return name.startsWith(ReinhardtSource.NAMESPACE + ":") && CRANES.contains(name.substring(ReinhardtSource.NAMESPACE.length() + 1));
    }

    private static void sides(CompoundTag state, Direction input, Direction output) {
        CompoundTag props = state.getCompound("Properties");
        props.putString(INPUT, input.getName());
        props.putString(OUTPUT, output.getName());
        state.put("Properties", props);
    }
}
