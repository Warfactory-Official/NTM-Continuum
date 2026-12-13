package com.hbm.portimport.source.rebirth;

import com.hbm.portimport.engine.PackedSection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * Rebirth keeps a crane's input side and output override in its block entity, Continuum (as 1.7's metadata) in the
 * block state. Each crane's palette entry gains {@code rebirth_input}/{@code rebirth_output}, which the block table
 * copies into Continuum's {@code input}/{@code output}; a crane with no block entity faces where Rebirth's block faces.
 */
final class CraneSides {
    static final String INPUT = "rebirth_input";
    static final String OUTPUT = "rebirth_output";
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
                Direction facing = Direction.byName(state.getCompound("Properties").getString("facing"));
                sides(state, facing == null ? Direction.NORTH : facing, null);
                changed = true;
            }
        }
        Map<Integer, PackedSection> packed = new HashMap<>();
        for (Tag t : chunk.getList("block_entities", Tag.TAG_COMPOUND)) {
            CompoundTag be = (CompoundTag) t;
            if (!be.getString("id").equals(RebirthSource.MOD + ":crane_logistics") || !be.contains("inputSide")) continue;
            int x = be.getInt("x"), y = be.getInt("y"), z = be.getInt("z");
            CompoundTag section = sections.get(y >> 4);
            if (section == null) continue;
            PackedSection p = packed.computeIfAbsent(y >> 4, k -> new PackedSection(section.getCompound("block_states")));
            int at = PackedSection.indexOf(x, y, z);
            CompoundTag state = p.palette.getCompound(p.index[at]).copy();
            if (!isCrane(state)) continue;
            int override = be.getByte("CraneOutputOverride");
            sides(state, Direction.from3DDataValue(be.getByte("inputSide")), override >= 0 && override < 6 ? Direction.from3DDataValue(override) : null);
            int found = p.palette.indexOf(state);
            if (found < 0) {
                p.palette.add(state);
                found = p.palette.size() - 1;
            }
            p.index[at] = found;
        }
        packed.forEach((y, p) -> p.store(sections.get(y).getCompound("block_states")));
        return changed;
    }

    private static boolean isCrane(CompoundTag state) {
        String name = state.getString("Name");
        return name.startsWith(RebirthSource.MOD + ":") && CRANES.contains(name.substring(RebirthSource.MOD.length() + 1));
    }

    /** 1.7: an override equal to the input side is no override; the output is then opposite the input. */
    private static void sides(CompoundTag state, Direction input, Direction override) {
        Direction output = override == null || override == input ? input.getOpposite() : override;
        CompoundTag props = state.getCompound("Properties");
        props.putString(INPUT, input.getName());
        props.putString(OUTPUT, output.getName());
        state.put("Properties", props);
    }
}
