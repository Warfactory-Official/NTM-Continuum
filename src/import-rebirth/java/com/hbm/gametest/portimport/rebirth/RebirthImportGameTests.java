package com.hbm.gametest.portimport.rebirth;

import com.hbm.Constants;
import dev.golem.core.gametest.GameTests;

/**
 * The HBM-NTM: Rebirth importer on synthetic Rebirth saves written in the shapes Rebirth's own code writes them, one
 * test per save surface, plus the tables against the running registries.
 */
public final class RebirthImportGameTests {
    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);

    static {
        TESTS.function("rebirthimport_tables_resolve", 20, () -> RebirthTableTests::tablesResolve);
        TESTS.function("rebirthimport_every_block_entity", 20, () -> RebirthSampleTests::everyBlockEntity);
        TESTS.function("rebirthimport_legacy_fields", 20, () -> RebirthSampleTests::legacyFields);
        TESTS.function("rebirthimport_every_item_form", 20, () -> RebirthSampleTests::everyItemForm);
        TESTS.function("rebirthimport_footprints", 20, () -> RebirthSampleTests::footprints);
        TESTS.function("rebirthimport_decisions", 20, () -> RebirthDecisionTests::decisions);
        TESTS.function("rebirthimport_persistent_charge", 20, () -> RebirthValueTests::persistentCharge);
        TESTS.function("rebirthimport_pipette_fluids", 20, () -> RebirthValueTests::pipetteFluids);
        TESTS.function("rebirthimport_prism_radiation", 200, () -> RebirthValueTests::prismRadiation);
        TESTS.function("rebirthimport_formed_pile", 20, () -> RebirthValueTests::formedPile);
        TESTS.function("rebirthimport_annihilator_ratio", 20, () -> RebirthValueTests::annihilatorRatio);
        TESTS.function("rebirthimport_foreign_nested", 20, () -> RebirthValueTests::foreignNested);
        TESTS.function("rebirthimport_annihilator_once", 20, () -> RebirthRoundTwoTests::annihilatorOnce);
        TESTS.function("rebirthimport_numbered_names", 20, () -> RebirthRoundTwoTests::numberedNames);
        TESTS.function("rebirthimport_carried_charge_and_tanks", 20, () -> RebirthRoundTwoTests::carried);
        TESTS.function("rebirthimport_old_pollution", 20, () -> RebirthRoundTwoTests::oldPollution);
        TESTS.function("rebirthimport_rtg_life", 20, () -> RebirthStateTests::rtgLife);
        TESTS.function("rebirthimport_entity_enum_names", 20, () -> RebirthStateTests::entityEnumNames);
        TESTS.function("rebirthimport_molten_metal_lists", 20, () -> RebirthStateTests::moltenMetalLists);
        TESTS.function("rebirthimport_carried_stock_and_charge", 20, () -> RebirthStateTests::carriedStockAndCharge);
        TESTS.function("rebirthimport_ammo_press_rows", 20, () -> RebirthStateTests::ammoPressRows);
        TESTS.function("rebirthimport_entity_fluids_and_skins", 20, () -> RebirthStateTests::entityFluidsAndSkins);
        TESTS.function("rebirthimport_multi_identifier", 20, () -> RebirthStateTests::multiIdentifier);
        TESTS.function("rebirthimport_blast_door_leaf_target", 20, () -> RebirthStateTests::blastDoorLeafTarget);
        TESTS.function("rebirthimport_worn_torches", 20, () -> RebirthStateTests::wornTorches);
        TESTS.function("rebirthimport_radiation_active_store", 200, () -> RebirthRadiationTests::activeStore);
        TESTS.function("rebirthimport_radiation_suppressed_chunk_values", 20, () -> RebirthRadiationTests::suppressedChunkValues);
        TESTS.function("rebirthimport_world_end_to_end", 200, () -> RebirthWorldTests::endToEnd);
        TESTS.function("rebirthimport_older_version", 200, () -> RebirthWorldTests::olderVersion);
        TESTS.function("rebirthimport_real_worlds", 12000, () -> RebirthRealWorldTests::realWorlds);
    }

    private RebirthImportGameTests() {}
}
