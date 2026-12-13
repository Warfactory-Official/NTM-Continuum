package com.hbm.gametest.portimport.rebirth;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.material.Mats;
import com.hbm.portimport.target.Continuum;
import com.hbm.portimport.toolkit.BlockTable;
import com.hbm.portimport.toolkit.IdTable;
import com.hbm.portimport.toolkit.ItemTable;
import com.hbm.portimport.toolkit.Tables;
import com.hbm.portimport.toolkit.Tsv;
import dev.golem.core.Ids;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;

/** Every table target is in the running game; and a registry dump the table generator reads. */
final class RebirthTableTests {
    static final String FOLDER = "/hbm_portimport/rebirth";

    private RebirthTableTests() {}

    static void tablesResolve(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        dump(server);
        Tables tables = new Tables(List.of("hbm_ntm_rebirth"), FOLDER);
        List<String> missing = new ArrayList<>();
        tables.blocks.rows().forEach((id, rows) -> {
            for (BlockTable.Row row : rows) {
                boolean mapped = row.action() == BlockTable.Action.MAP || row.action() == BlockTable.Action.CORE;
                if (mapped && !Continuum.hasBlock(row.target())) missing.add("block " + id + " -> " + row.target());
                if (row.action() == BlockTable.Action.REFUND && !Continuum.hasItem(row.target())) missing.add("refund " + id + " -> " + row.target());
                if (row.action() == BlockTable.Action.CORE && Continuum.hasBlock(row.target()) && !Continuum.isMultiblockCore(row.target()))
                    missing.add("core " + id + " -> " + row.target() + " is no multiblock");
                if (row.action() == BlockTable.Action.MAP && Continuum.hasBlock(row.target()) && Continuum.isMultiblockCore(row.target()))
                    missing.add("map " + id + " -> " + row.target() + " is a multiblock core, its cells would be missing");
            }
        });
        tables.items.rows().forEach((id, rows) -> {
            for (ItemTable.Row row : rows) if (!row.parks() && !Continuum.hasItem(row.target())) missing.add("item " + id + " -> " + row.target());
        });
        check(missing, "block_entity", tables.blockEntities, id -> BuiltInRegistries.BLOCK_ENTITY_TYPE.containsKey(Ids.parse(id)));
        check(missing, "entity", tables.entities, Continuum::hasEntity);
        Registry<Biome> biomes = server.registryAccess().registryOrThrow(Registries.BIOME);
        check(missing, "biome", tables.biomes, id -> biomes.containsKey(Ids.parse(id)));
        check(missing, "advancement", tables.advancements, id -> server.getAdvancements().getAdvancement(Ids.parse(id)) != null);
        check(missing, "effect", IdTable.load(FOLDER + "/effects.tsv"), id -> BuiltInRegistries.MOB_EFFECT.containsKey(Ids.parse(id)));
        check(missing, "material", IdTable.load(FOLDER + "/materials.tsv"), name -> Mats.byName(name) != null);
        for (String[] row : Tsv.read(FOLDER + "/fluids.tsv", 4)) {
            if (row[3].equals(IdTable.PARK)) continue;
            FluidType fluid = Fluids.byRegistryNameExact(row[3]);
            if (fluid == null || fluid == Fluids.NONE && !row[3].equals("hbm:none")) missing.add("fluid " + row[2] + " -> " + row[3]);
        }
        helper.assertTrue(missing.isEmpty(), missing.size() + " table target(s) not in Continuum: " + missing);
        helper.succeed();
    }

    private interface Exists {
        boolean test(String id);
    }

    private static void check(List<String> missing, String kind, IdTable table, Exists exists) {
        table.rows().forEach((from, to) -> {
            if (!to.equals(IdTable.PARK) && !to.equals(IdTable.DERIVED) && !exists.test(to)) missing.add(kind + " " + from + " -> " + to);
        });
    }

    /** {@code rebirth-registry.tsv} in the game folder: what gen_rebirth_tables.py checks its targets against. */
    private static void dump(MinecraftServer server) {
        List<String> lines = new ArrayList<>();
        for (Map.Entry<ResourceKey<Block>, Block> e : BuiltInRegistries.BLOCK.entrySet()) {
            String id = e.getKey().location().toString();
            String props = Continuum.properties(id).entrySet().stream()
                    .map(p -> p.getKey() + "=" + String.join("|", p.getValue())).collect(Collectors.joining(";"));
            String core = Continuum.isMultiblockCore(id) ? "core" : "";
            String be;
            try {
                be = Continuum.blockEntityType(id, new CompoundTag());
            } catch (RuntimeException ex) {
                // a block entity whose constructor needs a level
                be = null;
            }
            lines.add(String.join("\t", "block", id, props, core, be == null ? "" : be));
        }
        BuiltInRegistries.ITEM.keySet().forEach(id -> lines.add("item\t" + id));
        BuiltInRegistries.ENTITY_TYPE.keySet().forEach(id -> lines.add("entity\t" + id));
        BuiltInRegistries.MOB_EFFECT.keySet().forEach(id -> lines.add("effect\t" + id));
        BuiltInRegistries.BLOCK_ENTITY_TYPE.keySet().forEach(id -> lines.add("block_entity\t" + id));
        server.registryAccess().registryOrThrow(Registries.BIOME).keySet().forEach(id -> lines.add("biome\t" + id));
        for (Advancement a : server.getAdvancements().getAllAdvancements()) lines.add("advancement\t" + a.getId());
        for (FluidType f : Fluids.getAll()) lines.add("fluid\t" + f.getRegistryName());
        try {
            Files.write(Path.of("rebirth-registry.tsv"), lines);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
