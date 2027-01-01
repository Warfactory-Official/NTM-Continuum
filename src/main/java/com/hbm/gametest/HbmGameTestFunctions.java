package com.hbm.gametest;

import com.hbm.Constants;
import com.hbm.api.block.IToolable;
import com.hbm.api.energymk2.IBatteryItem;
import com.hbm.api.energymk2.IEnergyConnectorBlock;
import com.hbm.api.fluidmk2.IFluidConnectorBlockMK2;
import com.hbm.blocks.ModFluidNetBlocks;
import com.hbm.blocks.ModNuclearBlocks;
import com.hbm.blocks.machine.fusion.MachineFusionTorus;
import com.hbm.blocks.multiblock.BlockMultiblockCore;
import com.hbm.blocks.multiblock.MultiblockHandlerXR;
import com.hbm.creativetabs.ModTabs;
import com.hbm.entity.projectile.EntityZirnoxDebris;
import com.hbm.inventory.container.ContainerFurnaceCombination;
import com.hbm.inventory.container.ContainerMachinePUREX;
import com.hbm.inventory.container.ContainerMachinePlasmaForge;
import com.hbm.inventory.container.ContainerStorageDrum;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.material.MaterialShapes;
import com.hbm.inventory.material.Mats;
import com.hbm.inventory.recipes.CombinationRecipes;
import com.hbm.inventory.recipes.CoolingRecipes;
import com.hbm.blocks.ModPowerGenBlocks;
import com.hbm.blocks.machine.ModMachineBlocks;
import com.hbm.inventory.recipes.FusionRecipe;
import com.hbm.inventory.recipes.FusionRecipes;
import com.hbm.inventory.recipes.PUREXRecipes;
import com.hbm.inventory.recipes.PlasmaForgeRecipe;
import com.hbm.inventory.recipes.PlasmaForgeRecipes;
import com.hbm.inventory.recipes.StorageDrumRecipes;
import com.hbm.items.ItemEnumMulti;
import com.hbm.items.ItemEnums;
import com.hbm.items.ModAutogenItems;
import com.hbm.items.ModBatteryItems;
import com.hbm.items.ModDataComponents;
import com.hbm.items.ModItems;
import com.hbm.items.ModMachineItems;
import com.hbm.items.ModOilItems;
import com.hbm.items.ModStorageDrumItems;
import com.hbm.items.ModToolItems;
import com.hbm.items.ModUpgradeItems;
import com.hbm.items.ModZirnoxItems;
import com.hbm.items.machine.IItemFluidId;
import com.hbm.items.machine.ItemBatteryPack;
import com.hbm.items.machine.ItemFluidBucket;
import com.hbm.items.machine.ItemFluidId;
import com.hbm.items.machine.ItemZirnoxRod;
import com.hbm.items.machine.ZirnoxFuel;
import com.hbm.items.special.ItemWasteStorage;
import com.hbm.items.tool.ItemBlowtorch;
import com.hbm.lib.DirPos;
import com.hbm.lib.ForgeDirection;
import com.hbm.tileentity.machine.TileEntityCondenser;
import com.hbm.tileentity.machine.TileEntityCondenserPowered;
import com.hbm.tileentity.machine.TileEntityFurnaceCombination;
import com.hbm.tileentity.machine.TileEntityMachineFluidTank;
import com.hbm.tileentity.machine.TileEntityMachinePUREX;
import com.hbm.tileentity.machine.TileEntityReactorZirnox;
import com.hbm.tileentity.machine.TileEntityStorageDrum;
import com.hbm.tileentity.machine.TileEntityWatz;
import com.hbm.tileentity.machine.TileEntityZirnoxDestroyed;
import com.hbm.tileentity.machine.albion.TileEntityCooledBase;
import com.hbm.tileentity.machine.fusion.TileEntityFusionBoiler;
import com.hbm.tileentity.machine.fusion.TileEntityFusionBreeder;
import com.hbm.tileentity.machine.fusion.TileEntityFusionCollector;
import com.hbm.tileentity.machine.fusion.TileEntityFusionKlystron;
import com.hbm.tileentity.machine.fusion.TileEntityFusionMHDT;
import com.hbm.tileentity.machine.fusion.TileEntityFusionPlasmaForge;
import com.hbm.tileentity.machine.fusion.TileEntityFusionTorus;
import com.hbm.tileentity.machine.struct.TileEntityFusionTorusStruct;
import com.hbm.tileentity.machine.struct.TileEntityWatzStruct;
import com.hbm.tileentity.network.TileEntityFluidDuctNT;
import com.hbm.util.ContaminationUtil;
import com.hbm.world.biome.ModBiomes;
import dev.golem.core.gametest.GameTestHelpers;
import dev.golem.core.gametest.GameTests;
import dev.golem.core.world.Biomes;
import dev.golem.core.world.ItemStacks;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Shared, server-only GameTest functions and execution budgets. */
public final class HbmGameTestFunctions {

    private HbmGameTestFunctions() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);

    public static final GameTests.Function COOLING_RECIPES =
            TESTS.function("cooling_recipes", 20, () -> HbmGameTestFunctions::coolingRecipes);
    public static final GameTests.Function JETPACK_REGISTRATIONS =
            TESTS.function("jetpack_registrations", 20, () -> JetpackGameTests::registrationsAndFuelRates);
    public static final GameTests.Function JETPACK_GLIDER_STATE =
            TESTS.function("jetpack_glider_state", 20, () -> JetpackGameTests::gliderFuelAndDelayedState);
    public static final GameTests.Function JETPACK_WEARABILITY =
            TESTS.function("jetpack_wearability", 20, () -> JetpackGameTests::directAndModuleWearability);
    public static final GameTests.Function JETPACK_REFUEL =
            TESTS.function("jetpack_refuel", 20, () -> JetpackGameTests::reserveTankRefuelsRegularJetpack);
    public static final GameTests.Function JETPACK_DEPENDENCIES =
            TESTS.function("jetpack_dependencies", 40, () -> JetpackGameTests::dependencyItemsAndHotAnvil);
    public static final GameTests.Function JETPACK_INPUT_SANITIZE =
            TESTS.function("jetpack_input_sanitize", 20, () -> JetpackGameTests::inputPayloadIsBounded);
    public static final GameTests.Function JETPACK_CLIENT_SOURCE =
            TESTS.function("jetpack_client_source", 20, () -> JetpackGameTests::equivalentClientSnapshotKeepsSource);
    public static final GameTests.Function JETPACK_FUEL_CADENCE =
            TESTS.function("jetpack_fuel_cadence", 20, () -> JetpackGameTests::ordinaryFuelCadenceAndRelease);
    public static final GameTests.Function JETPACK_LOCKOUT =
            TESTS.function("jetpack_lockout", 20, () -> JetpackGameTests::gliderLockoutAndFlyTimeRestart);
    public static final GameTests.Function JETPACK_SOURCE_SWAP =
            TESTS.function("jetpack_source_swap", 20, () -> JetpackGameTests::sourceSwapLoadsNewGliderState);
    public static final GameTests.Function JETPACK_REPORTED_INPUT =
            TESTS.function("jetpack_reported_input", 20, () -> JetpackGameTests::gliderUsesReportedInputForMotion);
    public static final GameTests.Function JETPACK_BJ_GLIDER =
            TESTS.function("jetpack_bj_glider", 20, () -> JetpackGameTests::bjGliderMotionIncludesVerticalBrake);
    public static final GameTests.Function JETPACK_MURK_STRAFE =
            TESTS.function("jetpack_murk_strafe", 20, () -> JetpackGameTests::murkStrafeUsesLegacyPositiveRotation);
    public static final GameTests.Function SPECIAL_PLAYERS_CAPES =
            TESTS.function("special_players_capes", 20, () -> SpecialPlayerGameTests::capes);
    public static final GameTests.Function SPECIAL_PLAYERS_WING_FLOP =
            TESTS.function("special_players_wing_flop", 20, () -> SpecialPlayerGameTests::wingFlop);
    public static final GameTests.Function SPECIAL_PLAYERS_PU_RADIATION =
            TESTS.function("special_players_pu_radiation", 20, () -> SpecialPlayerGameTests::puRadiation);
    public static final GameTests.Function SPECIAL_PLAYERS_PEEP_SPRINT =
            TESTS.function("special_players_peep_sprint", 20, () -> SpecialPlayerGameTests::peepSprint);
    public static final GameTests.Function SPECIAL_PLAYERS_BOBBLEHEADS =
            TESTS.function("special_players_bobbleheads", 20, () -> SpecialPlayerGameTests::bobbleheads);
    public static final GameTests.Function SPECIAL_PLAYERS_CLAWD_ASSEMBLY =
            TESTS.function("special_players_clawd_assembly", 400, 8, () -> SpecialPlayerGameTests::clawdAssembly);
    public static final GameTests.Function JETPACK_STATE_SCOPE =
            TESTS.function("jetpack_state_scope", 20, () -> JetpackGameTests::stateScopeCleansOnLevelRemoval);
    public static final GameTests.Function JETPACK_SMOKE_CLEANUP =
            TESTS.function("jetpack_smoke_cleanup", 20, () -> JetpackGameTests::smokeSessionRestoresOwnedState);
    public static final GameTests.Function COMPONENT_COPY_EXACT_MULTISET =
            TESTS.function("component_copy_exact_multiset", 20, () -> ComponentCopyRecipeGameTests::exactMultiset);
    public static final GameTests.Function COMPONENT_COPY_SOURCE_STATE =
            TESTS.function("component_copy_source_state", 20, () -> ComponentCopyRecipeGameTests::sourceStateAndFreshOutput);
    public static final GameTests.Function COMPONENT_COPY_REJECTION =
            TESTS.function("component_copy_rejection", 20, () -> ComponentCopyRecipeGameTests::rejectsWrongExtraAndAmbiguousInput);
    public static final GameTests.Function CHEMICAL_DYE_FAMILIES =
            TESTS.function("chemical_dye_families", 40, () -> ChemicalDyeAndComponentRecipeGameTests::dyeFamilies);
    public static final GameTests.Function CHEMICAL_DYE_CRYSTALLIZER =
            TESTS.function("chemical_dye_crystallizer", 40, () -> ChemicalDyeAndComponentRecipeGameTests::dyeCrystallizerRecipes);
    public static final GameTests.Function COMPONENT_SHAPED_RECIPES =
            TESTS.function("component_shaped_recipes", 40, () -> ChemicalDyeAndComponentRecipeGameTests::componentShapedRecipes);
    public static final GameTests.Function HEATEX_COOLABLE_TABLE =
            TESTS.function("heatex_coolable_table", 20, () -> HeatexGameTests::coolableTable);
    public static final GameTests.Function HEATEX_LAYOUT_PORTS =
            TESTS.function("heatex_layout_ports", 100, 8, () -> HeatexGameTests::layoutAndPorts);
    public static final GameTests.Function HEATEX_CONVERSION =
            TESTS.function("heatex_conversion", 40, 8, () -> HeatexGameTests::conversionArithmetic);
    public static final GameTests.Function HEATEX_THROTTLE_CAPACITY =
            TESTS.function("heatex_throttle_capacity", 40, 8, () -> HeatexGameTests::throttleDelayCapacity);
    public static final GameTests.Function HEATEX_PERSISTENCE_MENU =
            TESTS.function("heatex_persistence_menu", 40, 8, () -> HeatexGameTests::persistenceAndMenu);
    public static final GameTests.Function ARC_WELDER_RECIPES =
            TESTS.function("arc_welder_recipes", 40, () -> ArcWelderGameTests::feasibleCatalogueAndMatching);
    public static final GameTests.Function ARC_WELDER_PROCESSING =
            TESTS.function("arc_welder_processing", 100, 8, () -> ArcWelderGameTests::processingAndFluidAtomicity);
    public static final GameTests.Function ARC_WELDER_UPGRADES =
            TESTS.function("arc_welder_upgrades", 100, 8, () -> ArcWelderGameTests::upgradesAndPowerCeiling);
    public static final GameTests.Function ARC_WELDER_LAYOUT =
            TESTS.function("arc_welder_layout", 100, 16, () -> ArcWelderGameTests::layoutPortsAndHopperSlots);
    public static final GameTests.Function ARC_WELDER_MENU =
            TESTS.function("arc_welder_menu", 40, 8, () -> ArcWelderGameTests::menuTransferAndDisplay);
    public static final GameTests.Function SMOKE_CHAIN_LAYOUTS =
            TESTS.function("smoke_chain_layouts", 200, 28, () -> SmokeChainGameTests::layouts);
    public static final GameTests.Function SMOKE_CHAIN_PORTS =
            TESTS.function("smoke_chain_ports", 100, 8, () -> SmokeChainGameTests::portsAndCapture);
    public static final GameTests.Function SMOKE_CHAIN_SOOT =
            TESTS.function("smoke_chain_soot", 40, 8, () -> SmokeChainGameTests::industrialSoot);
    public static final GameTests.Function ASHPIT_PROCESSING =
            TESTS.function("ashpit_processing", 100, 8, () -> SmokeChainGameTests::ashpitProcessingAndHoppers);
    public static final GameTests.Function ASHPIT_MENU =
            TESTS.function("ashpit_menu", 40, 8, () -> SmokeChainGameTests::menuAndSync);
    public static final GameTests.Function SMOKE_CHAIN_ITEM_MODELS =
            TESTS.function("smoke_chain_item_models", 20, () -> SmokeChainGameTests::itemModels);
    public static final GameTests.Function MASS_STORAGE_CAPACITIES =
            TESTS.function("mass_storage_capacities", 20, () -> MassStorageGameTests::capacities);
    public static final GameTests.Function MASS_STORAGE_PROCESSING =
            TESTS.function("mass_storage_processing", 40, () -> MassStorageGameTests::filteringAndProcessing);
    public static final GameTests.Function MASS_STORAGE_IDENTITY =
            TESTS.function("mass_storage_identity", 20, () -> MassStorageGameTests::componentIdentity);
    public static final GameTests.Function MASS_STORAGE_CARRIED =
            TESTS.function("mass_storage_carried", 20, () -> MassStorageGameTests::carriedState);
    public static final GameTests.Function MASS_STORAGE_OUTPUT_SYNC =
            TESTS.function("mass_storage_output_sync", 40, () -> MassStorageGameTests::manualOutputAndSync);
    public static final GameTests.Function MASS_STORAGE_MENU =
            TESTS.function("mass_storage_menu", 40, () -> MassStorageGameTests::menuAndControls);
    public static final GameTests.Function MASS_STORAGE_TYPE_SLOT =
            TESTS.function("mass_storage_type_slot_never_taken", 20, () -> MassStorageGameTests::typeSlotNeverTaken);
    public static final GameTests.Function MASS_STORAGE_ASSETS =
            TESTS.function("mass_storage_assets", 20, () -> MassStorageGameTests::assets);
    public static final GameTests.Function MASS_STORAGE_FACING =
            TESTS.function("mass_storage_facing", 20, () -> MassStorageGameTests::facing);
    public static final GameTests.Function TEMPLATE_CRATE_LAYOUT =
            TESTS.function("template_crate_layout", 20, () -> TemplateCrateGameTests::layoutAndInventory);
    public static final GameTests.Function TEMPLATE_CRATE_ASSETS =
            TESTS.function("template_crate_assets", 20, () -> TemplateCrateGameTests::assets);
    public static final GameTests.Function ADVANCED_OIL_PYRO_GATE =
            TESTS.function("advanced_oil_pyro_gate", 40, 8, () -> AdvancedOilParityGameTests::pyroProgressGate);
    public static final GameTests.Function ADVANCED_OIL_COMBUSTION_GATE =
            TESTS.function("advanced_oil_combustion_gate", 40, 8, () -> AdvancedOilParityGameTests::combustionOperationGate);
    public static final GameTests.Function ADVANCED_OIL_REFUELER_GATE =
            TESTS.function("advanced_oil_refueler_gate", 40, 8, () -> AdvancedOilParityGameTests::refuelerIdleGate);
    public static final GameTests.Function ADVANCED_OIL_REFUELER_TRANSFER =
            TESTS.function("advanced_oil_refueler_transfer", 40, 8, () -> AdvancedOilParityGameTests::refuelerFillsAcrossTicks);
    public static final GameTests.Function GH254_REFUELER_BARREL_BEHIND = TESTS.function("gh254_refueler_barrel_behind", 100, 8,
            () -> h -> AdvancedOilParityGameTests.refuelerTakesFuelFromBehind(h, 0, true, Fluids.KEROSENE));
    public static final GameTests.Function GH254_REFUELER_DUCT_LINE = TESTS.function("gh254_refueler_duct_line", 100, 8,
            () -> h -> AdvancedOilParityGameTests.refuelerTakesFuelFromBehind(h, 3, false, Fluids.KEROSENE));
    public static final GameTests.Function GH254_REFUELER_DIESEL_IDENTIFIED = TESTS.function("gh254_refueler_diesel_identified", 100, 8,
            () -> h -> AdvancedOilParityGameTests.refuelerTakesFuelFromBehind(h, 0, false, Fluids.DIESEL));
    public static final GameTests.Function GH254_REFUELER_WORN_MODS_ONLY =
            TESTS.function("gh254_refueler_worn_mods_only", 40, 8, () -> AdvancedOilParityGameTests::refuelerFillsWornModsOnly);
    public static final GameTests.Function FLUID_TANK_PARTIAL_BARREL =
            TESTS.function("fluid_tank_partial_barrel", 40, 8, () -> FluidTankGameTests::partialBarrel);
    public static final GameTests.Function FLUID_TANK_EXTRACTION =
            TESTS.function("fluid_tank_extraction", 40, 8, () -> FluidTankGameTests::extractionUsesOutputBay);
    public static final GameTests.Function FLUID_TANK_INVALID_FLUID =
            TESTS.function("fluid_tank_invalid_fluid", 40, 8, () -> FluidTankGameTests::invalidFluidStaysInInput);
    public static final GameTests.Function FLUID_TANK_SLOT_DIRECTION =
            TESTS.function("fluid_tank_slot_direction", 40, 8, () -> FluidTankGameTests::menuSlotsAreOneWay);
    public static final GameTests.Function FLUID_TANK_INFINITE_BARREL =
            TESTS.function("fluid_tank_infinite_barrel", 40, 8, () -> FluidTankGameTests::infiniteBarrelFillsInput);
    public static final GameTests.Function ADVANCED_OIL_MENU_DIRECTION =
            TESTS.function("advanced_oil_menu_direction", 40, 8,
                    () -> AdvancedOilParityGameTests::oilWellMenuKeepsTankInputAboveOutput);
    public static final GameTests.Function CRATER_BIOME_REGISTRY =
            TESTS.function("crater_biome_registry", 20, () -> HbmGameTestFunctions::craterBiomeRegistry);
    public static final GameTests.Function INDUSTRIAL_TURBINE_LAYOUT =
            TESTS.function("industrial_turbine_layout", 100, 8, () -> IndustrialTurbineGameTests::layout);
    public static final GameTests.Function INDUSTRIAL_TURBINE_PORTS =
            TESTS.function("industrial_turbine_ports", 100, 8, () -> IndustrialTurbineGameTests::ports);
    public static final GameTests.Function INDUSTRIAL_TURBINE_CONVERSION =
            TESTS.function("industrial_turbine_conversion", 100, 8, () -> IndustrialTurbineGameTests::conversion);
    public static final GameTests.Function PILE_ASSEMBLY =
            TESTS.function("pile_assembly", 100, 12, () -> PileGameTests::assembly);
    public static final GameTests.Function PILE_CHANNELS =
            TESTS.function("pile_channels", 100, 12, () -> PileGameTests::channels);
    public static final GameTests.Function PILE_REACTION =
            TESTS.function("pile_reaction", 100, 12, () -> PileGameTests::reaction);
    public static final GameTests.Function PILE_DEVICES =
            TESTS.function("pile_devices", 100, 12, () -> PileGameTests::devices);
    public static final GameTests.Function PILE_COLLAPSE =
            TESTS.function("pile_collapse", 100, 12, () -> PileGameTests::collapse);
    public static final GameTests.Function PILE_RODS =
            TESTS.function("pile_rods", 20, () -> PileGameTests::rods);
    public static final GameTests.Function PILE_ASSETS =
            TESTS.function("pile_assets", 20, () -> PileGameTests::assets);
    public static final GameTests.Function SOYUZ_READINESS =
            TESTS.function("soyuz_readiness", 100, 8, () -> SoyuzGameTests::readiness);
    public static final GameTests.Function SOYUZ_LIFTOFF =
            TESTS.function("soyuz_liftoff", 100, 16, () -> SoyuzGameTests::liftoff);
    public static final GameTests.Function SOYUZ_ORBIT =
            TESTS.function("soyuz_orbit", 100, 16, () -> SoyuzGameTests::orbit);
    public static final GameTests.Function SOYUZ_ASSETS =
            TESTS.function("soyuz_assets", 20, () -> SoyuzGameTests::assets);
    public static final GameTests.Function SATELLITE_REGISTRY =
            TESTS.function("satellite_registry", 20, () -> SatelliteGameTests::registry);
    public static final GameTests.Function SATELLITE_ORBIT =
            TESTS.function("satellite_orbit", 20, () -> SatelliteGameTests::orbit);
    public static final GameTests.Function SATELLITE_LINK =
            TESTS.function("satellite_link", 100, 8, () -> SatelliteGameTests::link);
    public static final GameTests.Function SATELLITE_EMISSIONS =
            TESTS.function("satellite_emissions", 20, () -> SatelliteGameTests::emissions);
    public static final GameTests.Function SATELLITE_CHIP =
            TESTS.function("satellite_chip", 100, 8, () -> SatelliteGameTests::chip);
    public static final GameTests.Function SATELLITE_ASSETS =
            TESTS.function("satellite_assets", 20, () -> SatelliteGameTests::assets);
    public static final GameTests.Function SATELLITE_PERSISTENCE =
            TESTS.function("satellite_persistence", 20, () -> SatelliteGameTests::persistence);
    public static final GameTests.Function SATELLITE_ASAT =
            TESTS.function("satellite_asat", 20, () -> AntiSatelliteGameTests::asat);
    public static final GameTests.Function SATELLITE_POSITIONS =
            TESTS.function("satellite_positions", 20, () -> AntiSatelliteGameTests::positions);
    public static final GameTests.Function SATELLITE_TRACKING_RADAR =
            TESTS.function("satellite_tracking_radar", 20, () -> AntiSatelliteGameTests::trackingRadar);
    public static final GameTests.Function RADIO_RELAY_EXPRESSION =
            TESTS.function("radio_relay_expression", 20, () -> AntiSatelliteGameTests::relay);
    public static final GameTests.Function SATELLITE_WEAPONS =
            TESTS.function("satellite_weapons", 100, 4, () -> SatelliteGameTests::weapons);
    public static final GameTests.Function SATELLITE_SURVEY =
            TESTS.function("satellite_survey", 20, () -> SatelliteGameTests::survey);
    public static final GameTests.Function SATELLITE_LINKER =
            TESTS.function("satellite_linker", 20, () -> SatelliteGameTests::linker);
    public static final GameTests.Function SATELLITE_DOCK =
            TESTS.function("satellite_dock", 100, 4, () -> SatelliteGameTests::dock);
    public static final GameTests.Function RC_SPACE_MINER_TIMING =
            TESTS.function("rc_space_miner_timing", 100, 4, () -> SatelliteGameTests::minerTiming);
    public static final GameTests.Function SPACE_SCIENCE_FLIGHT =
            TESTS.function("space_science_flight", 20, () -> SpaceGameTests::scienceFlightData);
    public static final GameTests.Function SPACE_SCIENCE_SENSORS =
            TESTS.function("space_science_sensors", 20, () -> SpaceGameTests::scienceSensors);
    public static final GameTests.Function SPACE_SCIENCE_ASSEMBLER =
            TESTS.function("space_science_assembler", 20, () -> SpaceGameTests::scienceAssembler);
    public static final GameTests.Function SPACE_RELAY =
            TESTS.function("space_relay_dimension", 20, () -> SpaceGameTests::relay);
    public static final GameTests.Function SPACE_LAMBDA_GATING =
            TESTS.function("space_lambda_gating", 100, 8, () -> SpaceGameTests::lambdaGating);
    public static final GameTests.Function SPACE_SOYUZ_GATING =
            TESTS.function("space_soyuz_gating", 100, 8, () -> SpaceGameTests::soyuzGating);
    public static final GameTests.Function SPACE_SOYUZ_LOADING =
            TESTS.function("space_soyuz_loading", 100, 8, () -> SpaceGameTests::soyuzLoading);
    public static final GameTests.Function SOYUZ_MODES =
            TESTS.function("soyuz_modes", 100, 16, () -> SoyuzGameTests::modes);
    public static final GameTests.Function DFC_BEAM =
            TESTS.function("dfc_beam", 100, 12, () -> DFCGameTests::beam);
    public static final GameTests.Function DFC_REACTION =
            TESTS.function("dfc_reaction", 100, 12, () -> DFCGameTests::reaction);
    public static final GameTests.Function DFC_STABILIZER =
            TESTS.function("dfc_stabilizer", 100, 12, () -> DFCGameTests::stabilizer);
    public static final GameTests.Function DFC_INJECTOR =
            TESTS.function("dfc_injector", 100, 12, () -> DFCGameTests::injector);
    public static final GameTests.Function DFC_MELTDOWN =
            TESTS.function("dfc_meltdown", 100, 24, () -> DFCGameTests::meltdown);
    public static final GameTests.Function DFC_CORES =
            TESTS.function("dfc_cores", 20, () -> DFCGameTests::cores);
    public static final GameTests.Function DFC_ASSETS =
            TESTS.function("dfc_assets", 20, () -> DFCGameTests::assets);
    public static final GameTests.Function BLOCK_INFO_MACHINES =
            TESTS.function("block_info_machines", 20, () -> BlockInfoGameTests::machines);
    public static final GameTests.Function CHUNGUS_STRUCTURE =
            TESTS.function("chungus_structure", 100, 24, () -> ChungusGameTests::structure);
    public static final GameTests.Function CHUNGUS_PORTS =
            TESTS.function("chungus_ports", 100, 24, () -> ChungusGameTests::ports);
    public static final GameTests.Function CHUNGUS_CONVERSION =
            TESTS.function("chungus_conversion", 100, 24, () -> ChungusGameTests::conversion);
    public static final GameTests.Function CHUNGUS_LEVER =
            TESTS.function("chungus_lever", 100, 24, () -> ChungusGameTests::lever);
    public static final GameTests.Function CHUNGUS_ASSETS =
            TESTS.function("chungus_assets", 20, () -> ChungusGameTests::assets);
    public static final GameTests.Function LARGE_TURBINE_LAYOUT =
            TESTS.function("large_turbine_layout", 100, 8, () -> LargeTurbineGameTests::layout);
    public static final GameTests.Function LARGE_TURBINE_PORTS =
            TESTS.function("large_turbine_ports", 100, 8, () -> LargeTurbineGameTests::ports);
    public static final GameTests.Function LARGE_TURBINE_CONVERSION =
            TESTS.function("large_turbine_conversion", 100, 8, () -> LargeTurbineGameTests::conversion);
    public static final GameTests.Function LARGE_TURBINE_MENU =
            TESTS.function("large_turbine_menu", 40, () -> LargeTurbineGameTests::menu);
    public static final GameTests.Function POWER_WOOD_BURNER_ASH =
            TESTS.function("power_wood_burner_ash", 100, 8, () -> PowerAuditGameTests::woodBurnerAsh);
    public static final GameTests.Function POWER_LARGE_TURBINE_DECAY =
            TESTS.function("power_large_turbine_decay", 100, 8, () -> PowerAuditGameTests::largeTurbineDecay);
    public static final GameTests.Function POWER_BATTERY_COMPARATOR =
            TESTS.function("power_battery_comparator", 40, 8, () -> PowerAuditGameTests::batteryComparator);
    public static final GameTests.Function POWER_DIESEL_OUTPUT =
            TESTS.function("power_diesel_output", 40, 8, () -> PowerAuditGameTests::dieselOutput);
    public static final GameTests.Function POWER_DIESEL_AUTOMATION =
            TESTS.function("power_diesel_automation", 40, 8, () -> PowerAuditGameTests::dieselAutomation);
    public static final GameTests.Function POWER_WOOD_BURNER_FULL =
            TESTS.function("power_wood_burner_full_buffer", 40, 8, () -> PowerAuditGameTests::woodBurnerFullBuffer);
    public static final GameTests.Function METAL_ARC_FURNACE_POUR =
            TESTS.function("metal_arc_furnace_pour", 140, 9, () -> MetalAuditGameTests::arcFurnacePoursIntoChannel);
    public static final GameTests.Function METAL_CHANNEL_CLOG =
            TESTS.function("metal_channel_clog", 40, 8, () -> MetalAuditGameTests::channelClog);
    public static final GameTests.Function METAL_CRUCIBLE_WASTE =
            TESTS.function("metal_crucible_waste", 100, 8, () -> MetalAuditGameTests::crucibleWithoutRecipeMakesWaste);
    public static final GameTests.Function METAL_BLAST_FUEL =
            TESTS.function("metal_blast_fuel_cap", 20, 8, () -> MetalAuditGameTests::blastFurnaceFuelCap);
    public static final GameTests.Function METAL_BORON_MELTS =
            TESTS.function("metal_boron_melts", 20, 8, () -> MetalAuditGameTests::boronMelts);
    public static final GameTests.Function METAL_FIREBOX_ASH =
            TESTS.function("metal_firebox_ashpit", 40, 8, () -> MetalAuditGameTests::fireboxFeedsAshpit);
    public static final GameTests.Function RC_BOMB_PAD_AUTOMATION =
            TESTS.function("rc_bomb_pad_automation", 100, 12, () -> RcBombGameTests::padAutomation);
    public static final GameTests.Function RC_BOMB_FISSURE_SWEEP =
            TESTS.function("rc_bomb_fissure_sweep", 40, 12, () -> RcBombGameTests::fissureBombSweep);
    public static final GameTests.Function RC_BOMB_LARGE_CORE_BARE =
            TESTS.function("rc_bomb_large_core_bare", 140, 8, () -> RcBombGameTests::largeLauncherCoreStaysBare);
    public static final GameTests.Function RC_BOMB_NO_FIRE =
            TESTS.function("rc_bomb_tnt_no_fire", 40, 12, () -> RcBombGameTests::tntLeavesNoFire);
    public static final GameTests.Function RC_BOMB_VNT_CHAIN =
            TESTS.function("rc_bomb_vnt_chain", 40, 12, () -> RcBombGameTests::vntBlastChainsDetonatables);
    public static final GameTests.Function RC_BOMB_LEGACY_DAMAGE =
            TESTS.function("rc_bomb_legacy_damage", 40, 12, () -> RcBombGameTests::legacyExplosionDamage);
    public static final GameTests.Function RC_BOMB_PROJECTILE_CREDIT =
            TESTS.function("rc_bomb_projectile_explosion_credit", 40, 12, () -> RcBombGameTests::projectileExplosionCredit);
    public static final GameTests.Function METAL_ANVIL_SHIFT =
            TESTS.function("metal_anvil_shift_count", 20, 8, () -> MetalAuditGameTests::anvilShiftCraftCount);
    public static final GameTests.Function METAL_STRAND_LARGE_MOLD =
            TESTS.function("metal_strand_large_mold", 20, 8, () -> MetalAuditGameTests::strandCasterTakesLargeMold);
    public static final GameTests.Function METAL_COMBINATION_COAL =
            TESTS.function("metal_combination_coal", 20, 8, () -> MetalAuditGameTests::combinationCoal);
    public static final GameTests.Function METAL_COMBINATION_SMELTS =
            TESTS.function("metal_combination_smelts", 100, 8, () -> MetalAuditGameTests::combinationFurnaceSmelts);
    public static final GameTests.Function GAS_TURBINE_LAYOUT =
            TESTS.function("gas_turbine_layout", 100, 8, () -> GasTurbineGameTests::layout);
    public static final GameTests.Function GAS_TURBINE_PORTS =
            TESTS.function("gas_turbine_ports", 100, 8, () -> GasTurbineGameTests::ports);
    public static final GameTests.Function GAS_TURBINE_STARTUP =
            TESTS.function("gas_turbine_startup", 100, 8, () -> GasTurbineGameTests::startup);
    public static final GameTests.Function GAS_TURBINE_COUNTER_SEQUENCE =
            TESTS.function("gas_turbine_counter_sequence", 100, 8, () -> GasTurbineGameTests::counterSequence);
    public static final GameTests.Function GAS_TURBINE_SUSTAINED_RUN =
            TESTS.function("gas_turbine_sustained_run", 100, 8, () -> GasTurbineGameTests::sustainedRun);
    public static final GameTests.Function GAS_TURBINE_MENU_RECIPE =
            TESTS.function("gas_turbine_menu_recipe", 40, () -> GasTurbineGameTests::menuAndRecipe);
    public static final GameTests.Function GAS_TURBINE_GUI_TOOLTIPS =
            TESTS.function("gas_turbine_gui_tooltips", 20, () -> GasTurbineGameTests::guiTooltips);
    public static final GameTests.Function STANDARD_INFO_SHIFT_GATE =
            TESTS.function("standard_info_shift_gate", 20, () -> StandardInfoGameTests::tooltipShiftGate);
    public static final GameTests.Function STANDARD_INFO_EVERY_BLOCK =
            TESTS.function("standard_info_every_block", 20, () -> StandardInfoGameTests::everyBlockHasItsLines);
    public static final GameTests.Function TURBOFAN_LAYOUT =
            TESTS.function("turbofan_layout", 100, 8, () -> TurbofanGameTests::layout);
    public static final GameTests.Function TURBOFAN_PORTS_BURN =
            TESTS.function("turbofan_ports_burn", 100, 8, () -> TurbofanGameTests::portsAndBurn);
    public static final GameTests.Function TURBOFAN_ANY_FUEL_ZERO_OUTPUT =
            TESTS.function("turbofan_any_fuel_zero_output", 100, 8, () -> TurbofanGameTests::anyFuelZeroOutput);
    public static final GameTests.Function TURBOFAN_GIBS_EVERY_TICK =
            TESTS.function("turbofan_gibs_every_tick", 100, 8, () -> TurbofanGameTests::gibsEveryTick);
    public static final GameTests.Function TURBOFAN_MENU =
            TESTS.function("turbofan_menu", 40, () -> TurbofanGameTests::menu);
    public static final GameTests.Function STEAM_ENGINE_LAYOUT =
            TESTS.function("steam_engine_layout", 100, 8, () -> SteamEngineGameTests::layout);
    public static final GameTests.Function STEAM_ENGINE_PORTS =
            TESTS.function("steam_engine_ports", 100, 8, () -> SteamEngineGameTests::ports);
    public static final GameTests.Function STEAM_ENGINE_CONVERSION =
            TESTS.function("steam_engine_conversion", 40, 8, () -> SteamEngineGameTests::conversion);
    public static final GameTests.Function STEAM_ENGINE_GEAR_RECIPE =
            TESTS.function("steam_engine_gear_recipe", 40, () -> SteamEngineGameTests::gearAndRecipe);
    public static final GameTests.Function MACHINE_CONFIG_DEFAULTS =
            TESTS.function("machine_config_defaults", 20, () -> MachineConfigGameTests::defaults);
    public static final GameTests.Function MACHINE_CONFIG_OVERRIDE =
            TESTS.function("machine_config_override", 40, () -> MachineConfigGameTests::override);
    public static final GameTests.Function PUMP_LAYOUT =
            TESTS.function("pump_layout", 100, 8, () -> PumpGameTests::layout);
    public static final GameTests.Function PUMP_PORTS =
            TESTS.function("pump_ports", 40, 8, () -> PumpGameTests::ports);
    public static final GameTests.Function PUMP_CONVERSION =
            TESTS.function("pump_conversion", 40, 8, () -> PumpGameTests::conversion);
    public static final GameTests.Function PUMP_RECIPE =
            TESTS.function("pump_recipe", 40, () -> PumpGameTests::recipe);
    public static final GameTests.Function STEAM_PUMP_LAYOUT =
            TESTS.function("steam_pump_layout", 100, 8, () -> PumpGameTests::steamLayout);
    public static final GameTests.Function STEAM_PUMP_PORTS =
            TESTS.function("steam_pump_ports", 40, 8, () -> PumpGameTests::steamPorts);
    public static final GameTests.Function STEAM_PUMP_CONVERSION =
            TESTS.function("steam_pump_conversion", 40, 8, () -> PumpGameTests::steamConversion);
    public static final GameTests.Function STEAM_PUMP_RECIPE =
            TESTS.function("steam_pump_recipe", 40, () -> PumpGameTests::steamRecipe);
    public static final GameTests.Function GH305_PUMP_CONNECTS_ANY_FLUID =
            TESTS.function("gh305_pump_connects_any_fluid", 40, 8, () -> PumpGameTests::anyFluidConnects);
    public static final GameTests.Function STEAM_PUMP_NETWORK_REACH =
            TESTS.function("steam_pump_network_reach", 40, 8,
                    () -> PumpGameTests::steamNetworkReach);
    public static final GameTests.Function STIRLING_LAYOUT =
            TESTS.function("stirling_layout", 100, 8, () -> StirlingGameTests::layout);
    public static final GameTests.Function STIRLING_PORTS =
            TESTS.function("stirling_ports", 40, 8, () -> StirlingGameTests::ports);
    public static final GameTests.Function STIRLING_CONVERSION =
            TESTS.function("stirling_conversion", 40, 8, () -> StirlingGameTests::conversion);
    public static final GameTests.Function STIRLING_VARIANTS_RECIPES =
            TESTS.function("stirling_variants_recipes", 40, () -> StirlingGameTests::variantsAndRecipes);
    public static final GameTests.Function STIRLING_MISSING_GEAR =
            TESTS.function("stirling_missing_gear", 100, 8, () -> StirlingGameTests::missingGearPlacement);
    public static final GameTests.Function WOOD_BURNER_LAYOUT_AND_FUEL =
            TESTS.function("wood_burner_layout_and_fuel", 100, 8, () -> CombustionHeatGameTests::woodBurnerLayoutAndFuel);
    public static final GameTests.Function FIREBOX_FUEL_AND_HEAT =
            TESTS.function("firebox_fuel_and_heat", 40, 8, () -> CombustionHeatGameTests::fireboxFuelAndHeat);
    public static final GameTests.Function HEATER_OVEN_PULLS_HEAT =
            TESTS.function("heater_oven_pulls_heat", 40, 8, () -> CombustionHeatGameTests::heaterOvenPullsHeat);
    public static final GameTests.Function OILBURNER_FUEL_AND_SETTING =
            TESTS.function("oilburner_fuel_and_setting", 40, 8, () -> CombustionHeatGameTests::oilburnerFuelAndSetting);
    public static final GameTests.Function ELECTRIC_HEATER_CONVERSION =
            TESTS.function("electric_heater_conversion", 40, 8, () -> CombustionHeatGameTests::electricHeaterConversion);
    public static final GameTests.Function INDUSTRIAL_BOILER_CONVERSION =
            TESTS.function("industrial_boiler_conversion", 100, 8, () -> CombustionHeatGameTests::industrialBoilerConversion);
    public static final GameTests.Function FLUID_VALVE_NODE_LIFECYCLE =
            TESTS.function("fluid_valve_node_lifecycle", 100, 8,
                    () -> FluidValveDrainGameTests::valveTypeAndNodeLifecycle);
    public static final GameTests.Function FLUID_IDENTIFIER_SPREAD =
            TESTS.function("fluid_identifier_spread", 100, 8,
                    () -> FluidValveDrainGameTests::identifierSpreadsPipeType);
    public static final GameTests.Function MACHINE_DRAIN_LAYOUT_PORTS =
            TESTS.function("machine_drain_layout_ports", 100, 8,
                    () -> FluidValveDrainGameTests::drainLayoutAndPorts);
    public static final GameTests.Function GH299_DRAIN_OUTLET_EFFECTS =
            TESTS.function("gh299_drain_outlet_effects", 20, () -> FluidValveDrainGameTests::drainOutletEffects);
    public static final GameTests.Function MACHINE_DRAIN_SPILL_RATE =
            TESTS.function("machine_drain_spill_rate", 100, 8,
                    () -> FluidValveDrainGameTests::drainSpillRate);
    public static final GameTests.Function CONDENSER_CONVERSION =
            TESTS.function("condenser_conversion", 20, () -> HbmGameTestFunctions::condenserConversion);
    public static final GameTests.Function STORAGE_DRUM_RECIPES =
            TESTS.function("storage_drum_recipes", 20, () -> HbmGameTestFunctions::storageDrumRecipes);
    public static final GameTests.Function STORAGE_DRUM_MENU =
            TESTS.function("storage_drum_menu", 20, () -> HbmGameTestFunctions::storageDrumMenu);
    public static final GameTests.Function POWERED_CONDENSER_CONVERSION =
            TESTS.function("powered_condenser_conversion", 20, () -> HbmGameTestFunctions::poweredCondenserConversion);
    public static final GameTests.Function POWERED_CONDENSER_PORTS =
            TESTS.function("powered_condenser_ports", 20, () -> HbmGameTestFunctions::poweredCondenserPorts);
    public static final GameTests.Function PUREX_RECIPE_CYCLE =
            TESTS.function("purex_recipe_cycle", 20, () -> HbmGameTestFunctions::purexRecipeCycle);
    public static final GameTests.Function PUREX_HOT_WASTE_REJECTED =
            TESTS.function("purex_hot_waste_rejected", 20, () -> HbmGameTestFunctions::purexHotWasteRejected);
    public static final GameTests.Function PUREX_UPGRADES =
            TESTS.function("purex_upgrades", 20, () -> HbmGameTestFunctions::purexUpgrades);
    public static final GameTests.Function PUREX_MAX_POWER =
            TESTS.function("purex_max_power", 20, () -> HbmGameTestFunctions::purexMaxPower);
    public static final GameTests.Function PUREX_OUTPUT_FLUID =
            TESTS.function("purex_output_fluid", 20, () -> HbmGameTestFunctions::purexOutputFluid);
    public static final GameTests.Function PUREX_SLOTS =
            TESTS.function("purex_slots", 20, () -> HbmGameTestFunctions::purexSlots);
    public static final GameTests.Function PUREX_MENU =
            TESTS.function("purex_menu", 20, () -> HbmGameTestFunctions::purexMenu);
    public static final GameTests.Function PUREX_LAYOUT =
            TESTS.function("purex_layout", 100, 8, () -> HbmGameTestFunctions::purexLayout);
    public static final GameTests.Function MINI_RTG_GENERATION =
            TESTS.function("mini_rtg_generation", 20, () -> RadiationMachineGameTests::miniRtgGeneration);
    public static final GameTests.Function RAD_SENSOR_LADDERS =
            TESTS.function("rad_sensor_ladders", 20, () -> RadiationMachineGameTests::radSensorLadders);
    public static final GameTests.Function RAD_GEN_LAYOUT_PORTS_FUEL =
            TESTS.function("rad_gen_layout_ports_fuel", 100, 8,
                    () -> RadiationMachineGameTests::radGenLayoutPortsAndFuel);
    public static final GameTests.Function RAD_GEN_MENU =
            TESTS.function("rad_gen_menu", 20, () -> RadiationMachineGameTests::radGenMenu);
    public static final GameTests.Function BLAST_FURNACE_RECIPES =
            TESTS.function("blast_furnace_recipes", 20, () -> BlastFurnaceGameTests::recipes);
    public static final GameTests.Function BLAST_FURNACE_LAYOUT =
            TESTS.function("blast_furnace_layout", 100, 8, () -> BlastFurnaceGameTests::layout);
    public static final GameTests.Function BLAST_FURNACE_SLOTS =
            TESTS.function("blast_furnace_slots", 20, () -> BlastFurnaceGameTests::slotsAndMenu);
    public static final GameTests.Function BLAST_FURNACE_PROCESSING =
            TESTS.function("blast_furnace_processing", 300, 8, () -> BlastFurnaceGameTests::processing);
    public static final GameTests.Function GENERIC_FLUID_ATOMICITY =
            TESTS.function("generic_fluid_atomicity", 20, () -> BlastFurnaceGameTests::genericFluidAtomicity);
    public static final GameTests.Function GENERIC_CHANCE_SEMANTICS =
            TESTS.function("generic_chance_semantics", 20, () -> BlastFurnaceGameTests::genericChanceSemantics);
    public static final GameTests.Function FURNACE_BRICK_PROCESSING =
            TESTS.function("furnace_brick_processing", 240, 8, () -> FurnaceGameTests::brickProcessing);
    public static final GameTests.Function FURNACE_IRON_PROCESSING =
            TESTS.function("furnace_iron_processing", 240, 8, () -> FurnaceGameTests::ironProcessing);
    public static final GameTests.Function FURNACE_STEEL_PROCESSING =
            TESTS.function("furnace_steel_processing", 40, 8, () -> FurnaceGameTests::steelProcessing);
    public static final GameTests.Function FURNACE_MENUS_AND_SLOTS =
            TESTS.function("furnace_menus_and_slots", 40, 8, () -> FurnaceGameTests::menusAndSlots);
    public static final GameTests.Function ZIRNOX_GOLDEN_TICK =
            TESTS.function("zirnox_golden_tick", 20, 8, () -> HbmGameTestFunctions::zirnoxGoldenTick);
    public static final GameTests.Function ZIRNOX_LAYOUT =
            TESTS.function("zirnox_layout", 100, 8, () -> HbmGameTestFunctions::zirnoxLayout);
    public static final GameTests.Function WATZ_LAYOUT =
            TESTS.function("watz_layout", 100, 8, () -> HbmGameTestFunctions::watzLayout);
    public static final GameTests.Function WATZ_STRUCT_ASSEMBLY =
            TESTS.function("watz_struct_assembly", 200, 8, () -> HbmGameTestFunctions::watzStructAssembly);
    public static final GameTests.Function STRUCT_PARTIAL_NO_ASSEMBLY =
            TESTS.function("struct_partial_no_assembly", 200, 8, () -> HbmGameTestFunctions::structPartialNoAssembly);
    public static final GameTests.Function BLOWTORCH_FUEL =
            TESTS.function("blowtorch_fuel", 20, () -> HbmGameTestFunctions::blowtorchFuel);
    public static final GameTests.Function MULTIBLOCK_INTERACTION_RANGE =
            TESTS.function("multiblock_interaction_range", 40, 26, () -> HbmGameTestFunctions::multiblockInteractionRange);
    public static final GameTests.Function MULTIBLOCK_CELLS_MATCH_OUTLINE =
            TESTS.function("multiblock_cells_match_outline", 20, () -> HbmGameTestFunctions::multiblockCellsMatchOutline);
    public static final GameTests.Function FUSION_TORUS_LAYOUT =
            TESTS.function("fusion_torus_layout", 200, 20, () -> HbmGameTestFunctions::fusionTorusLayout);
    public static final GameTests.Function FUSION_STRUCT_ASSEMBLY =
            TESTS.function("fusion_struct_assembly", 300, 20, () -> HbmGameTestFunctions::fusionStructAssembly);
    public static final GameTests.Function FUSION_RECIPES =
            TESTS.function("fusion_recipes", 20, () -> HbmGameTestFunctions::fusionRecipes);
    public static final GameTests.Function FUSION_CHAIN =
            TESTS.function("fusion_chain", 100, 24, () -> HbmGameTestFunctions::fusionChain);
    public static final GameTests.Function FUSION_PLASMA_FORGE_BEAM =
            TESTS.function("fusion_plasma_forge_beam", 100, 40, () -> HbmGameTestFunctions::fusionPlasmaForgeBeam);
    public static final GameTests.Function FUSION_PORTS =
            TESTS.function("fusion_ports", 100, 24, () -> HbmGameTestFunctions::fusionPorts);
    public static final GameTests.Function FUSION_PLASMA_FORGE_RECIPES =
            TESTS.function("fusion_plasma_forge_recipes", 20, () -> HbmGameTestFunctions::fusionPlasmaForgeRecipes);
    public static final GameTests.Function FUSION_PLASMA_FORGE_MENU =
            TESTS.function("fusion_plasma_forge_menu", 20, () -> HbmGameTestFunctions::fusionPlasmaForgeMenu);
    public static final GameTests.Function FUSION_PLASMA_FORGE_PROCESSING =
            TESTS.function("fusion_plasma_forge_processing", 100, 8,
                    () -> HbmGameTestFunctions::fusionPlasmaForgeProcessing);
    public static final GameTests.Function FUSION_PLASMA_FORGE_RENDER =
            TESTS.function("fusion_plasma_forge_render", 20, () -> PlasmaForgeRenderGameTests::predicates);
    public static final GameTests.Function FUSION_PLASMA_FORGE_CONTAINER_LAYOUT =
            TESTS.function("fusion_plasma_forge_container_layout", 20,
                    () -> PlasmaForgeContainerGameTests::layoutAndValidation);
    public static final GameTests.Function GH221_PLASMA_FORGE_TICKING_U238M2 =
            TESTS.function("gh221_plasma_forge_takes_ticking_u238m2", 20,
                    () -> PlasmaForgeContainerGameTests::tickingU238m2Accepted);
    public static final GameTests.Function FUSION_PLASMA_FORGE_CONTAINER_TRANSFER =
            TESTS.function("fusion_plasma_forge_container_transfer", 20,
                    () -> PlasmaForgeContainerGameTests::transferRouting);
    public static final GameTests.Function FUSION_PLASMA_FORGE_CONTAINER_OUTPUT =
            TESTS.function("fusion_plasma_forge_container_output", 20,
                    () -> PlasmaForgeContainerGameTests::outputCrafting);
    public static final GameTests.Function FUSION_BREEDER =
            TESTS.function("fusion_breeder", 20, () -> HbmGameTestFunctions::fusionBreeder);
    public static final GameTests.Function FLUID_DISPLAY_NAMES =
            TESTS.function("fluid_display_names", 20, () -> HbmGameTestFunctions::fluidDisplayNames);
    public static final GameTests.Function FLUID_DROPLET_SPRITES =
            TESTS.function("fluid_droplet_sprites", 20, () -> HbmGameTestFunctions::fluidDropletSprites);
    public static final GameTests.Function LANG_COVERAGE =
            TESTS.function("lang_coverage", 20, () -> HbmGameTestFunctions::langCoverage);
    public static final GameTests.Function BATTERY_REDD_LAYOUT_PORTS =
            TESTS.function("battery_redd_layout_ports", 100, 8, () -> BatteryReddGameTests::layoutAndPorts);
    public static final GameTests.Function BATTERY_REDD_BIG_INTEGER_TRANSFER =
            TESTS.function("battery_redd_big_integer_transfer", 40, () -> BatteryReddGameTests::bigIntegerAndTransfer);
    public static final GameTests.Function BATTERY_REDD_PERSISTENCE_SYNC =
            TESTS.function("battery_redd_persistence_sync", 40, () -> BatteryReddGameTests::persistenceAndSync);
    public static final GameTests.Function BATTERY_REDD_MENU =
            TESTS.function("battery_redd_menu", 40, () -> BatteryReddGameTests::menuAndItemContract);
    public static final GameTests.Function BATTERY_REDD_ITEM_MODELS =
            TESTS.function("battery_redd_item_models", 20, () -> BatteryReddGameTests::itemModels);
    public static final GameTests.Function ZIRNOX_WORLD_TICK =
            TESTS.function("zirnox_world_tick", 100, 8, () -> HbmGameTestFunctions::zirnoxWorldTick);
    // padding 12, not 8: the tank's 5x3 footprint reaches x 11 (core 9 + 2). On 26.1 the free space ends `padding`
    // blocks out of the 1x1x1 template, so with 8 the tank stood in the neighbouring plot, and the steam reached it or
    // not depending on what that neighbour built there ("did not travel through the ducts into the tank").
    public static final GameTests.Function ZIRNOX_STEAM_OUTPUT =
            TESTS.function("zirnox_steam_output", 300, 12, () -> HbmGameTestFunctions::zirnoxSteamOutput);
    public static final GameTests.Function ZIRNOX_MELTDOWN =
            TESTS.function("zirnox_meltdown", 100, 8, () -> HbmGameTestFunctions::zirnoxMeltdown);
    public static final GameTests.Function ZIRNOX_WRECK_HAZARDS =
            TESTS.function("zirnox_wreck_hazards", 100, 8, () -> HbmGameTestFunctions::zirnoxWreckHazards);

    // --- ore worldgen (implementations live in OreWorldgenGameTests) ---
    public static final GameTests.Function ORE_VEIN_SHAPE =
            TESTS.function("ore_vein_shape", 200, () -> OreWorldgenGameTests::oreVeinShape);
    public static final GameTests.Function ORE_VEIN_OFFSET =
            TESTS.function("ore_vein_offset", 200, () -> OreWorldgenGameTests::oreVeinOffset);
    public static final GameTests.Function ORE_VEIN_PREDICATE =
            TESTS.function("ore_vein_predicate", 200, () -> OreWorldgenGameTests::oreVeinPredicate);
    public static final GameTests.Function ORE_TARGETS =
            TESTS.function("ore_targets", 200, () -> OreWorldgenGameTests::oreTargets);
    public static final GameTests.Function ORE_DEPTH_DEPOSIT =
            TESTS.function("ore_depth_deposit", 200, () -> OreWorldgenGameTests::oreDepthDeposit);
    public static final GameTests.Function ORE_COUNTS =
            TESTS.function("ore_counts", 200, () -> OreWorldgenGameTests::oreCounts);
    public static final GameTests.Function ORE_SMOLDERING =
            TESTS.function("ore_smoldering", 300, () -> OreWorldgenGameTests::oreSmoldering);
    public static final GameTests.Function ORE_DEEPSLATE_TWIN =
            TESTS.function("ore_deepslate_twin", 200, () -> OreWorldgenGameTests::oreDeepslateTwin);

    // --- SILEX (implementations live in SilexGameTests) ---
    public static final GameTests.Function SILEX_PROCESS =
            TESTS.function("silex_process", 100, () -> SilexGameTests::silexProcess);
    public static final GameTests.Function SILEX_LOAD =
            TESTS.function("silex_load", 100, () -> SilexGameTests::silexLoad);
    public static final GameTests.Function SILEX_LOAD_FLUID =
            TESTS.function("silex_load_fluid", 100, () -> SilexGameTests::silexLoadFluid);
    public static final GameTests.Function SILEX_OUTPUT_WEIGHTS =
            TESTS.function("silex_output_weights", 100, () -> SilexGameTests::silexOutputWeights);
    public static final GameTests.Function SILEX_QUEUE =
            TESTS.function("silex_queue", 100, () -> SilexGameTests::silexQueue);
    public static final GameTests.Function SILEX_SLOTS =
            TESTS.function("silex_slots", 100, () -> SilexGameTests::silexSlots);
    public static final GameTests.Function SILEX_MENU =
            TESTS.function("silex_menu", 100, () -> SilexGameTests::silexMenu);
    public static final GameTests.Function SILEX_LAYOUT =
            TESTS.function("silex_layout", 100, () -> SilexGameTests::silexLayout);
    public static final GameTests.Function SILEX_MODE_RESET =
            TESTS.function("silex_mode_reset", 100, () -> SilexGameTests::silexModeReset);

    // 1.7 X5894 content (implementations in X5894ContentGameTests)
    public static final GameTests.Function X5894_SINGULARITIES =
            TESTS.function("x5894_singularities", 20, () -> X5894ContentGameTests::singularities);
    public static final GameTests.Function X5894_BOG_DIRT_ANTHRAX =
            TESTS.function("x5894_bog_dirt_anthrax", 40, () -> X5894ContentGameTests::bogDirtAndAnthrax);
    public static final GameTests.Function X5894_ALTAR_PEDESTAL =
            TESTS.function("x5894_altar_pedestal_hydrotreating", 20, () -> X5894ContentGameTests::altarAndPedestal);

    // Ingredient items (implementations in IngredientGameTests)
    public static final GameTests.Function INGREDIENT_REGISTRY =
            TESTS.function("ingredient_registry", 20, () -> IngredientGameTests::registry);
    public static final GameTests.Function INGREDIENT_TAGS_RECIPES =
            TESTS.function("ingredient_tags_recipes", 20, () -> IngredientGameTests::tagsAndRecipes);

    // Material catalogue and integration
    public static final GameTests.Function MATERIAL_CATALOGUE_COMPLETE =
            TESTS.function("material_catalogue_complete", 40, () -> MaterialCompletionGameTests::materialCatalogueComplete);
    public static final GameTests.Function MATERIAL_AUTOGEN_SHAPES_COMPLETE =
            TESTS.function("material_autogen_shapes_complete", 40, () -> MaterialCompletionGameTests::materialAutogenShapesComplete);
    public static final GameTests.Function MATERIAL_DISTRIBUTION_COMPLETE =
            TESTS.function("material_distribution_complete", 40, () -> MaterialCompletionGameTests::materialDistributionComplete);
    public static final GameTests.Function MATERIAL_CRUCIBLE_PRESS_CRYSTALLIZER_COMPLETE =
            TESTS.function("material_crucible_press_crystallizer_complete", 80,
                    () -> MaterialCompletionGameTests::materialCruciblePressCrystallizerComplete);
    public static final GameTests.Function MATERIAL_FRAGMENT_RECIPES_COMPLETE =
            TESTS.function("material_fragment_recipes_complete", 40, () -> MaterialCompletionGameTests::materialFragmentRecipesComplete);
    public static final GameTests.Function MATERIAL_TAG_ALIASES_COMPLETE =
            TESTS.function("material_tag_aliases_complete", 40, () -> MaterialCompletionGameTests::materialTagAliasesComplete);
    public static final GameTests.Function MACHINE_RECIPE_COMPLETION =
            TESTS.function("machine_recipe_completion", 40, () -> MaterialCompletionGameTests::machineRecipeCompletion);

    // --- press recipes (implementations live in PressGameTests) ---
    public static final GameTests.Function PRESS_CASING =
            TESTS.function("press_casing", 20, () -> PressGameTests::casingRecipes);
    public static final GameTests.Function PRESS_COKE_GRAPHITE =
            TESTS.function("press_coke_to_graphite", 400, 8, () -> PressGameTests::cokeToGraphite);
    public static final GameTests.Function AMMO_PRESS_RECIPES =
            TESTS.function("ammo_press_recipes", 20, () -> AmmoPressGameTests::recipes);
    public static final GameTests.Function AMMO_PRESS_LAYOUT_MENU =
            TESTS.function("ammo_press_layout_menu", 100, 8, () -> AmmoPressGameTests::layoutAndMenu);
    public static final GameTests.Function AMMO_PRESS_SHIFT_CLICK =
            TESTS.function("ammo_press_shift_click", 40, () -> AmmoPressGameTests::shiftClickInput);
    public static final GameTests.Function AMMO_PRESS_PROCESSING =
            TESTS.function("ammo_press_processing", 40, 8, () -> AmmoPressGameTests::controlAndProcessing);
    public static final GameTests.Function AMMO_PARITY_CATALOG =
            TESTS.function("ammo_parity_catalog", 20, () -> AmmoParityGameTests::enumCatalog);
    public static final GameTests.Function AMMO_PARITY_CONFIGURATION =
            TESTS.function("ammo_parity_configuration", 20, () -> AmmoParityGameTests::configuration);
    public static final GameTests.Function AMMO_PARITY_EXTINGUISHER =
            TESTS.function("ammo_parity_extinguisher", 40, () -> AmmoParityGameTests::extinguisherImpacts);

    // --- standard centrifuge ---
    public static final GameTests.Function CENTRIFUGE_RECIPES =
            TESTS.function("centrifuge_recipes", 20, () -> CentrifugeGameTests::recipes);
    public static final GameTests.Function CENTRIFUGE_LAYOUT_PORTS =
            TESTS.function("centrifuge_layout_ports", 100, 8, () -> CentrifugeGameTests::layoutAndPorts);
    public static final GameTests.Function CENTRIFUGE_PROCESSING =
            TESTS.function("centrifuge_processing", 300, 8, () -> CentrifugeGameTests::processing);
    public static final GameTests.Function CENTRIFUGE_CONSTRUCTION =
            TESTS.function("centrifuge_construction", 40, () -> CentrifugeGameTests::constructionRecipe);
    public static final GameTests.Function CENTRIFUGE_MENU =
            TESTS.function("centrifuge_menu", 40, () -> CentrifugeGameTests::menu);

    // Machine recipes (PUREX, SILEX, crystallizer, crafting)
    public static final GameTests.Function RECIPE_GAP_PUREX_TABLE =
            TESTS.function("recipe_gap_purex_table", 20, () -> RecipeGapGameTests::purexTable);
    public static final GameTests.Function RECIPE_GAP_PUREX_PLATE =
            TESTS.function("recipe_gap_purex_plate", 200, () -> RecipeGapGameTests::purexPlateCycle);
    public static final GameTests.Function RECIPE_GAP_SILEX_TABLE =
            TESTS.function("recipe_gap_silex_table", 20, () -> RecipeGapGameTests::silexTable);
    public static final GameTests.Function RECIPE_GAP_MERCURY =
            TESTS.function("recipe_gap_mercury_cadmium", 20, () -> RecipeGapGameTests::mercuryAndCadmium);
    public static final GameTests.Function RECIPE_GAP_CRAFTING =
            TESTS.function("recipe_gap_crafting", 20, () -> RecipeGapGameTests::craftingCorrections);

    // --- standard cyclotron ---
    public static final GameTests.Function CYCLOTRON_RECIPES =
            TESTS.function("cyclotron_recipes", 20, () -> CyclotronGameTests::recipes);
    public static final GameTests.Function CYCLOTRON_LAYOUT_PORTS_ROUTING =
            TESTS.function("cyclotron_layout_ports_routing", 100, 8, () -> CyclotronGameTests::layoutPortsAndRouting);
    public static final GameTests.Function CYCLOTRON_PROCESSING =
            TESTS.function("cyclotron_processing", 800, 8, () -> CyclotronGameTests::processing);
    public static final GameTests.Function CYCLOTRON_MENU =
            TESTS.function("cyclotron_menu", 40, 8, () -> CyclotronGameTests::menu);
    public static final GameTests.Function CYCLOTRON_SYNC =
            TESTS.function("cyclotron_sync", 40, 8, () -> CyclotronGameTests::sync);
    public static final GameTests.Function CYCLOTRON_CONSTRUCTION =
            TESTS.function("cyclotron_construction", 40, () -> CyclotronGameTests::constructionRecipe);

    // --- gas centrifuge ---

    public static final GameTests.Function GAS_CENTRIFUGE_RECIPES =
            TESTS.function("gas_centrifuge_recipes", 20, () -> GasCentrifugeGameTests::recipes);
    public static final GameTests.Function GAS_CENTRIFUGE_LAYOUT_PORTS =
            TESTS.function("gas_centrifuge_layout_ports", 100, 8, () -> GasCentrifugeGameTests::layoutAndPorts);
    public static final GameTests.Function GAS_CENTRIFUGE_PROCESSING =
            TESTS.function("gas_centrifuge_processing", 300, 8, () -> GasCentrifugeGameTests::processing);
    public static final GameTests.Function GAS_CENTRIFUGE_TWO_BATCHES =
            TESTS.function("gas_centrifuge_two_batches", 400, 8, () -> GasCentrifugeGameTests::twoBatchesResetProgress);
    public static final GameTests.Function GAS_CENTRIFUGE_CASCADE_TARGET =
            TESTS.function("gas_centrifuge_cascade_target", 100, 8, () -> GasCentrifugeGameTests::cascadeIgnoresTargetTank);
    public static final GameTests.Function GAS_CENTRIFUGE_UF6_NETWORK =
            TESTS.function("gas_centrifuge_uf6_network", 100, 8, () -> GasCentrifugeGameTests::uf6FluidNetwork);
    public static final GameTests.Function GAS_CENTRIFUGE_OVERCLOCK =
            TESTS.function("gas_centrifuge_overclock", 200, 8, () -> GasCentrifugeGameTests::overclock);
    public static final GameTests.Function GAS_CENTRIFUGE_MENU =
            TESTS.function("gas_centrifuge_menu", 40, () -> GasCentrifugeGameTests::menu);
    public static final GameTests.Function GAS_CENTRIFUGE_TOOLTIPS =
            TESTS.function("gas_centrifuge_tooltips", 20, () -> GasCentrifugeGameTests::tooltips);
    public static final GameTests.Function GAS_CENTRIFUGE_CONSTRUCTION =
            TESTS.function("gas_centrifuge_construction", 40, () -> GasCentrifugeGameTests::constructionRecipe);

    // --- electrolyser ---

    public static final GameTests.Function ELECTROLYSER_RECIPES =
            TESTS.function("electrolyser_recipes", 20, () -> ElectrolyserGameTests::recipes);
    public static final GameTests.Function ELECTROLYSER_LAYOUT_PORTS =
            TESTS.function("electrolyser_layout_ports", 100, 16, () -> ElectrolyserGameTests::layoutAndPorts);
    public static final GameTests.Function ELECTROLYSER_FLUID_PROCESSING =
            TESTS.function("electrolyser_fluid_processing", 200, 8, () -> ElectrolyserGameTests::fluidProcessing);
    public static final GameTests.Function ELECTROLYSER_METAL_PROCESSING =
            TESTS.function("electrolyser_metal_processing", 700, 8, () -> ElectrolyserGameTests::metalProcessing);
    public static final GameTests.Function ELECTROLYSER_MULTI_IDENTIFIER =
            TESTS.function("electrolyser_multi_identifier", 20, () -> ElectrolyserGameTests::multiIdentifier);
    public static final GameTests.Function FLUID_IDENTIFIER_STACK_MOVE =
            TESTS.function("fluid_identifier_stack_move", 20, () -> ElectrolyserGameTests::identifierStackMove);
    public static final GameTests.Function ELECTROLYSER_PAUSES =
            TESTS.function("electrolyser_pauses", 40, 8, () -> ElectrolyserGameTests::pausesAndResumes);
    public static final GameTests.Function ELECTROLYSER_POURED_STACK_CLEARS =
            TESTS.function("electrolyser_poured_stack_clears", 40, 8, () -> ElectrolyserGameTests::pouredStackClears);
    public static final GameTests.Function ELECTROLYSER_POUR_STREAM =
            TESTS.function("electrolyser_pour_stream", 40, 15, () -> ElectrolyserGameTests::pourStream);
    public static final GameTests.Function ELECTROLYSER_MOLTEN_POUR_RATE =
            TESTS.function("electrolyser_molten_pour_rate", 40, 8, () -> ElectrolyserGameTests::moltenPourRate);
    public static final GameTests.Function ELECTROLYSER_MENUS =
            TESTS.function("electrolyser_menus", 40, () -> ElectrolyserGameTests::menus);
    // --- miscellaneous nuclear machines (radiolysis, legacy reactors, legacy pile) ---

    public static final GameTests.Function NUCLEAR_MISC_RECIPES =
            TESTS.function("nuclear_misc_recipes", 20, () -> NuclearMiscGameTests::recipes);
    public static final GameTests.Function NUCLEAR_MISC_RADIOLYSIS =
            TESTS.function("nuclear_misc_radiolysis_cracking", 60, 8, () -> NuclearMiscGameTests::radiolysisCracking);
    public static final GameTests.Function NUCLEAR_MISC_PILE_INSERT =
            TESTS.function("nuclear_misc_pile_insert", 40, () -> NuclearMiscGameTests::pileInsert);
    public static final GameTests.Function NUCLEAR_MISC_MENUS =
            TESTS.function("nuclear_misc_menus", 40, 8, () -> NuclearMiscGameTests::menus);
    public static final GameTests.Function NUCLEAR_MISC_PILE_NEUTRONS =
            TESTS.function("nuclear_misc_pile_neutrons", 100, () -> NuclearMiscGameTests::pileNeutrons);

    // --- reactors audit ---
    public static final GameTests.Function RC_NUKE_FUEL_DATA =
            TESTS.function("rc_nuke_fuel_data", 20, () -> RcNukeGameTests::fuelDataMatchesCode);
    public static final GameTests.Function RC_NUKE_ROD_RUN =
            TESTS.function("rc_nuke_rod_run", 40, 8, () -> RcNukeGameTests::rodRunMatchesFormula);
    public static final GameTests.Function RC_NUKE_CONTROL =
            TESTS.function("rc_nuke_control", 40, 8, () -> RcNukeGameTests::controlRates);
    public static final GameTests.Function RC_NUKE_CONTROL_AUTO =
            TESTS.function("rc_nuke_control_auto", 40, 8, () -> RcNukeGameTests::controlAutoCurves);
    public static final GameTests.Function RC_NUKE_BOILER =
            TESTS.function("rc_nuke_boiler", 40, 8, () -> RcNukeGameTests::boilerSteamTypes);
    public static final GameTests.Function RC_NUKE_COOLER_HEATER =
            TESTS.function("rc_nuke_cooler_heater", 40, 8, () -> RcNukeGameTests::coolerAndHeater);
    public static final GameTests.Function RC_NUKE_MELTDOWN_DEBRIS =
            TESTS.function("rc_nuke_meltdown_debris", 60, 8, () -> RcNukeGameTests::meltdownDebris);
    public static final GameTests.Function RC_NUKE_MELTDOWN_DIGAMMA =
            TESTS.function("rc_nuke_meltdown_digamma", 60, 8, () -> RcNukeGameTests::meltdownDigamma);
    public static final GameTests.Function RC_NUKE_LIDS =
            TESTS.function("rc_nuke_lids", 40, 8, () -> RcNukeGameTests::lidDropsAndScrewdriver);
    public static final GameTests.Function RC_NUKE_ROUND_TRIP =
            TESTS.function("rc_nuke_columns_round_trip", 60, 8, () -> RcNukeGameTests::columnsRoundTrip);
    public static final GameTests.Function RC_NUKE_ICF_SEED =
            TESTS.function("rc_nuke_icf_seed", 120, 8, () -> RcNukeGameTests::icfSeedSurvivesBare);

    public static final GameTests.Function RC_NUKE_BOILER_VENT =
            TESTS.function("rc_nuke_boiler_vent", 40, 8, () -> RcNukeGameTests::boilerVent);
    public static final GameTests.Function RC_NUKE_HOT_ROD_REMOVAL =
            TESTS.function("rc_nuke_hot_rod_removal", 60, 8, () -> RcNukeGameTests::hotRodRemoval);
    public static final GameTests.Function RC_NUKE_WATZ_MELTDOWN =
            TESTS.function("rc_nuke_watz_meltdown", 100, 8, () -> RcNukeGameTests::watzMeltdown);
    public static final GameTests.Function RC_NUKE_MACHINES_ROUND_TRIP =
            TESTS.function("rc_nuke_machines_round_trip", 100, 12, () -> RcNukeGameTests::machinesRoundTrip);
    public static final GameTests.Function RC_NUKE_CRANE =
            TESTS.function("rc_nuke_crane", 80, 8, () -> RcNukeGameTests::craneLoadUnload);
    public static final GameTests.Function RC_NUKE_DFC_CHAIN =
            TESTS.function("rc_nuke_dfc_chain", 100, 12, () -> DFCGameTests::chainNumbers);
    public static final GameTests.Function RC_NUKE_DIALS_DEFAULTS =
            TESTS.function("rc_nuke_dials_defaults", 20, () -> RbmkDialGameTests::defaults);
    public static final GameTests.Function RC_NUKE_DIALS_COMMANDS =
            TESTS.function("rc_nuke_dials_commands", 20, () -> RbmkDialGameTests::commandsAndRanges);
    public static final GameTests.Function RC_NUKE_DIALS_CONTROL_SPEED =
            TESTS.function("rc_nuke_dials_control_speed", 40, 8, () -> RbmkDialGameTests::controlSpeed);
    public static final GameTests.Function RC_NUKE_DIALS_MELTDOWNS =
            TESTS.function("rc_nuke_dials_meltdowns", 60, 8, () -> RbmkDialGameTests::meltdowns);
    public static final GameTests.Function RC_NUKE_DIALS_COLUMN_HEIGHT =
            TESTS.function("rc_nuke_dials_column_height", 60, 12, () -> RbmkDialGameTests::columnHeight);
    public static final GameTests.Function RC_NUKE_PWR_HEAT =
            TESTS.function("rc_nuke_pwr_heat", 60, 8, () -> PwrGameTests::heatAndMeltdown);
    public static final GameTests.Function RC_NUKE_REASIM_BOILER =
            TESTS.function("rc_nuke_reasim_boiler_steam", 60, () -> RcNukeGameTests::reasimBoilerSteam);
    public static final GameTests.Function RC_NUKE_REASIM_PIPED =
            TESTS.function("rc_nuke_reasim_boiler_piped", 140, 10, () -> RcNukeGameTests::reasimBoilerPiped);

    // --- reactors audit, round two: long runs against 1.7 numbers ---
    public static final GameTests.Function RC_NUKE2_FUSION_TABLE =
            TESTS.function("rc_nuke2_fusion_table", 40, () -> RcNuke2GameTests::fusionRecipeTable);
    public static final GameTests.Function RC_NUKE2_FUSION_CHAIN =
            TESTS.function("rc_nuke2_fusion_chain", 900, RcNuke2GameTests.FUSION_PADDING, () -> RcNuke2GameTests::fusionChainRun);
    public static final GameTests.Function RC_NUKE2_CYCLOTRON =
            TESTS.function("rc_nuke2_cyclotron", 1100, 12, () -> RcNuke2GameTests::cyclotronRun);
    public static final GameTests.Function RC_NUKE2_CYCLOTRON_UPGRADES =
            TESTS.function("rc_nuke2_cyclotron_upgrades", 400, 12, () -> RcNuke2GameTests::cyclotronUpgrades);
    public static final GameTests.Function RC_NUKE2_CYCLOTRON_HOPPERS =
            TESTS.function("rc_nuke2_cyclotron_hoppers", 200, 12, () -> RcNuke2GameTests::cyclotronHoppers);
    public static final GameTests.Function RC_NUKE2_WATZ_RUN =
            TESTS.function("rc_nuke2_watz_run", 300, 8, () -> RcNuke2GameTests::watzPelletRun);
    public static final GameTests.Function RC_NUKE2_WATZ_COOLING =
            TESTS.function("rc_nuke2_watz_cooling", 200, 8, () -> RcNuke2GameTests::watzCoolingAndIdle);
    public static final GameTests.Function RC_NUKE2_PWR_RUN =
            TESTS.function("rc_nuke2_pwr_run", 100, 8, () -> RcNuke2GameTests::pwrFuelRun);
    public static final GameTests.Function RC_NUKE2_WASTE_DRUM =
            TESTS.function("rc_nuke2_waste_drum", 1000, RcNuke2GameTests.WASTE_PADDING, () -> RcNuke2GameTests::wasteDrumCooling);
    public static final GameTests.Function RC_NUKE2_WASTE_ITEMS =
            TESTS.function("rc_nuke2_waste_items", 60, 8, () -> RcNuke2GameTests::wasteItems);
    public static final GameTests.Function RC_NUKE2_AUTOLOADER =
            TESTS.function("rc_nuke2_rbmk_autoloader", 700, 10, () -> RcNuke2GameTests::rbmkAutoloaderRun);
    public static final GameTests.Function RC_NUKE2_AUTOLOADER_GATES =
            TESTS.function("rc_nuke2_rbmk_autoloader_gates", 200, 10, () -> RcNuke2GameTests::rbmkAutoloaderGates);
    public static final GameTests.Function RC_NUKE2_CONSOLE =
            TESTS.function("rc_nuke2_rbmk_console", 300, 16, () -> RcNuke2GameTests::rbmkConsoleScan);
    public static final GameTests.Function RC_NUKE2_REACTOR_HOPPERS =
            TESTS.function("rc_nuke2_reactor_hoppers", 200, 10, () -> RcNuke2GameTests::reactorHoppers);
    public static final GameTests.Function RC_NUKE2_TOOL =
            TESTS.function("rc_nuke2_rbmk_tool", 100, 16, () -> RcNuke2GameTests::rbmkToolLinks);
    public static final GameTests.Function RC_NUKE2_INTAKE =
            TESTS.function("rc_nuke2_intake", 100, 12, () -> RcNuke2GameTests::intakeRun);
    public static final GameTests.Function RC_NUKE2_PWR_HOPPER =
            TESTS.function("rc_nuke2_pwr_hopper", 200, 8, () -> RcNuke2GameTests::pwrHopper);
    public static final GameTests.Function RC_NUKE2_WATZ_PLACE =
            TESTS.function("rc_nuke2_watz_place", 20, 16, () -> RcNuke2GameTests::watzPlacesWithoutDrops);

    // --- production machines (group A) ---

    public static final GameTests.Function PRODUCTION_ROTARY_FURNACE =
            TESTS.function("production_rotary_furnace_processing", 200, 16, () -> ProductionMachineGameTests::rotaryFurnaceProcessing);
    public static final GameTests.Function PRODUCTION_MICROWAVE =
            TESTS.function("production_microwave_processing", 200, () -> ProductionMachineGameTests::microwaveProcessing);
    public static final GameTests.Function PRODUCTION_MICROWAVE_BATTERY =
            TESTS.function("production_microwave_battery", 40, () -> ProductionMachineGameTests::microwaveBattery);
    public static final GameTests.Function PRODUCTION_AUTOCRAFTER =
            TESTS.function("production_autocrafter_processing", 100, () -> ProductionMachineGameTests::autocrafterProcessing);
    public static final GameTests.Function PRODUCTION_CONVEYOR_PRESS =
            TESTS.function("production_conveyor_press_idle", 60, 8, () -> ProductionMachineGameTests::conveyorPressIdle);

    // --- production machines (group B): excavator, ore slopper, RTG furnaces ---

    public static final GameTests.Function PRODUCTION2_ORE_SLOPPER =
            TESTS.function("production2_ore_slopper_processing", 200, 8, () -> Production2GameTests::oreSlopperProcessing);
    public static final GameTests.Function PRODUCTION2_RTG_FURNACE =
            TESTS.function("production2_rtg_furnace_processing", 40, () -> Production2GameTests::rtgFurnaceProcessing);
    public static final GameTests.Function PRODUCTION2_DIFURNACE_RTG =
            TESTS.function("production2_difurnace_rtg_processing", 40, () -> Production2GameTests::diFurnaceRtgProcessing);
    public static final GameTests.Function PRODUCTION2_EXCAVATOR =
            TESTS.function("production2_excavator_drilling", 100, 16, () -> Production2GameTests::excavatorDrilling);

    // --- large power generation: Leviathan, LPW-2, Hephaestus, IGen memorial, siren ---

    public static final GameTests.Function POWERGEN_CHUNGUS =
            TESTS.function("powergen_chungus_conversion", 60, 16, () -> PowerGenGameTests::chungusConversion);
    public static final GameTests.Function POWERGEN_HEPHAESTUS =
            TESTS.function("powergen_hephaestus_heating", 60, 16, () -> PowerGenGameTests::hephaestusHeating);
    public static final GameTests.Function POWERGEN_SIREN =
            TESTS.function("powergen_siren_latch", 40, () -> PowerGenGameTests::sirenLatch);
    public static final GameTests.Function POWERGEN_LPW2 =
            TESTS.function("powergen_lpw2_layout", 60, 16, () -> PowerGenGameTests::lpw2Layout);
    public static final GameTests.Function POWERGEN_LPW2_CLOCK =
            TESTS.function("powergen_lpw2_animation_clock", 20, () -> PowerGenGameTests::lpw2AnimationClock);
    public static final GameTests.Function POWERGEN_IGEN =
            TESTS.function("powergen_igen_memorial", 40, () -> PowerGenGameTests::igenMemorial);

    // --- doors ---

    public static final GameTests.Function DOOR_FIRE_DOOR_CYCLE =
            TESTS.function("door_fire_door_cycle", 400, 8, () -> DoorGameTests::fireDoorOpensAndCloses);
    public static final GameTests.Function DOOR_DECLARATIONS =
            TESTS.function("door_declarations", 20, () -> DoorGameTests::declarationsAreConsistent);
    public static final GameTests.Function DOOR_BLAST_DOOR_LEAF =
            TESTS.function("door_blast_door_leaf", 200, 8, () -> DoorGameTests::blastDoorLeaf);
    public static final GameTests.Function DOOR_WATER_DOOR_HOLDS_WATER =
            TESTS.function("door_water_door_holds_water", 400, 12, () -> DoorGameTests::waterDoorHoldsWater);
    public static final GameTests.Function DOOR_CELL_IN_FEATURE_REGION =
            TESTS.function("dc_door_cell_in_feature_region", 40, DoorGameTests.REGION_PADDING,
                    () -> DoorGameTests::cellInFeatureRegion);

    public static final GameTests.Function ELECTROLYSER_CONSTRUCTION =
            TESTS.function("electrolyser_construction", 40, () -> ElectrolyserGameTests::constructionRecipe);

    // --- pressurized water reactor ---
    public static final GameTests.Function PWR_ASSEMBLY =
            TESTS.function("pwr_assembly", 60, 8, () -> PwrGameTests::assembly);
    public static final GameTests.Function PWR_SIMULATION_TICK =
            TESTS.function("pwr_simulation_tick", 60, 8, () -> PwrGameTests::simulationTick);

    // --- isotope processing ---
    public static final GameTests.Function F6_TANK_CONTRACT =
            TESTS.function("f6_tank_contract", 100, () -> IsotopeProcessingGameTests::f6TankContract);
    public static final GameTests.Function DEUTERIUM_EXTRACTOR_RATIO =
            TESTS.function("deuterium_extractor_ratio", 40, () -> IsotopeProcessingGameTests::deuteriumExtractorRatio);
    public static final GameTests.Function DEUTERIUM_TOWER_CONTRACT =
            TESTS.function("deuterium_tower_contract", 100, 8, () -> IsotopeProcessingGameTests::deuteriumTowerContract);
    public static final GameTests.Function GIANT_TANK_LAYOUTS_PORTS =
            TESTS.function("giant_tank_layouts_ports", 100, 8, () -> GiantTankGameTests::layoutsAndPorts);
    public static final GameTests.Function GIANT_TANK_CONTAINER =
            TESTS.function("giant_tank_container", 100, 8, () -> GiantTankGameTests::containerBehavior);
    public static final GameTests.Function GIANT_TANK_MODE_ANTIMATTER =
            TESTS.function("giant_tank_mode_antimatter", 100, 8, () -> GiantTankGameTests::modeAndAntimatter);
    public static final GameTests.Function GIANT_TANK_TILTED_OUTPUT =
            TESTS.function("giant_tank_tilted_output", 100, 8, () -> GiantTankGameTests::tiltedOutputShutdown);
    public static final GameTests.Function GIANT_TANK_DROPS =
            TESTS.function("giant_tank_drops", 100, 8, () -> GiantTankGameTests::dropsAndReplacesWithFluid);

    // --- Albion particle accelerator ---
    public static final GameTests.Function GH213_PA_RFC_POWER =
            TESTS.function("gh213_pa_rfc_takes_power", 100, 20, () -> AlbionGameTests::rfcTakesPower);
    public static final GameTests.Function GH213_PA_QUADRUPOLE_POWER =
            TESTS.function("gh213_pa_quadrupole_takes_power", 100, 20, () -> AlbionGameTests::quadrupoleTakesPower);
    public static final GameTests.Function GH213_PA_DIPOLE_POWER =
            TESTS.function("gh213_pa_dipole_takes_power", 100, 20, () -> AlbionGameTests::dipoleTakesPower);
    public static final GameTests.Function GH213_PA_SOURCE_POWER =
            TESTS.function("gh213_pa_source_takes_power", 100, 20, () -> AlbionGameTests::sourceTakesPower);
    public static final GameTests.Function GH213_PA_DETECTOR_POWER =
            TESTS.function("gh213_pa_detector_takes_power", 100, 20, () -> AlbionGameTests::detectorTakesPower);
    public static final GameTests.Function GH213_PA_CABLE_FED_RUN =
            TESTS.function("gh213_pa_cable_fed_run", 260, 56, () -> AlbionGameTests::cableFedRun);
    public static final GameTests.Function PA_STRUCTURE =
            TESTS.function("pa_structure", 40, 16, () -> AlbionGameTests::structure);
    public static final GameTests.Function PA_SOURCE_FIRES =
            TESTS.function("pa_source_fires", 40, 16, () -> AlbionGameTests::sourceFires);
    public static final GameTests.Function PA_SOURCE_ONE_CAPSULE =
            TESTS.function("pa_source_one_capsule", 40, 16, () -> AlbionGameTests::sourceTakesOneCapsule);
    public static final GameTests.Function PA_BEAM_WALKS =
            TESTS.function("pa_beam_walks", 40, 24, () -> AlbionGameTests::beamWalks);
    public static final GameTests.Function PA_BEAMLINE =
            TESTS.function("pa_beamline", 40, 16, () -> AlbionGameTests::beamlineCarries);
    public static final GameTests.Function PA_RFC =
            TESTS.function("pa_rfc", 40, 20, () -> AlbionGameTests::rfcAccelerates);
    public static final GameTests.Function PA_QUADRUPOLE =
            TESTS.function("pa_quadrupole", 40, 16, () -> AlbionGameTests::quadrupoleFocuses);
    public static final GameTests.Function PA_DIPOLE =
            TESTS.function("pa_dipole", 40, 16, () -> AlbionGameTests::dipoleSteers);
    public static final GameTests.Function PA_DETECTOR =
            TESTS.function("pa_detector", 40, 20, () -> AlbionGameTests::detectorRuns);
    public static final GameTests.Function PA_DETECTOR_SUPER_DENSE =
            TESTS.function("pa_detector_super_dense_matter", 40, 20, () -> AlbionGameTests::detectorSuperDenseMatter);
    public static final GameTests.Function PA_COOLING =
            TESTS.function("pa_cooling", 40, 8, () -> AlbionGameTests::coolingAndTanks);
    public static final GameTests.Function PA_RADIO =
            TESTS.function("pa_radio", 40, 16, () -> AlbionGameTests::redstoneOverRadio);
    public static final GameTests.Function PA_PARTICLE_USERS =
            TESTS.function("pa_particle_users", 40, 16, () -> AlbionGameTests::componentsAreParticleUsers);
    public static final GameTests.Function PA_RECIPES =
            TESTS.function("pa_recipes", 20, () -> AlbionGameTests::recipes);
    public static final GameTests.Function PA_CONSTRUCTION =
            TESTS.function("pa_construction", 40, () -> AlbionGameTests::construction);
    public static final GameTests.Function PA_COILS =
            TESTS.function("pa_coils", 20, () -> AlbionGameTests::coils);
    public static final GameTests.Function PA_ASSETS =
            TESTS.function("pa_assets", 20, () -> AlbionGameTests::assets);

    // Ilmenite chain, raw nuggets and liquefaction
    public static final GameTests.Function ILMENITE_CHAIN =
            TESTS.function("ilmenite_chain", 20, () -> IlmeniteGameTests::chain);
    public static final GameTests.Function RAW_NUGGETS =
            TESTS.function("raw_nugget_mold_and_crafting", 20, () -> IlmeniteGameTests::nuggets);
    public static final GameTests.Function LIQUEFACTION_YIELDS =
            TESTS.function("liquefaction_yields_and_time", 20, () -> IlmeniteGameTests::liquefaction);

    // Network blocks
    public static final GameTests.Function FLOW_CONTROL_PUMP_LIMIT =
            TESTS.function("flow_control_pump_limit", 200, 12, () -> NetworkBlockGameTests::pumpLimit);
    public static final GameTests.Function NETWORK_SEPARATOR_LIMIT =
            TESTS.function("network_separator_limit", 300, 12, () -> NetworkBlockGameTests::separatorLimit);
    public static final GameTests.Function FLUID_PUMP_DEPRECATED =
            TESTS.function("fluid_pump_deprecated_passthrough", 100, 8, () -> NetworkBlockGameTests::deprecatedPump);
    public static final GameTests.Function CABLE_DIODE_DEPRECATED =
            TESTS.function("cable_diode_deprecated_cable", 100, 8, () -> NetworkBlockGameTests::deprecatedDiode);
    public static final GameTests.Function PIPE_ANCHORS =
            TESTS.function("pipe_anchors_three_networks", 40, 10, () -> NetworkBlockGameTests::anchors);
    public static final GameTests.Function COUNTER_VALVE_COUNT =
            TESTS.function("fluid_counter_valve_counts_closing_tick", 100, 8, () -> NetworkBlockGameTests::counterValve);
    public static final GameTests.Function STEEL_BARREL_CORRODES =
            TESTS.function("barrel_steel_corrodes", 40, 6, () -> NetworkBlockGameTests::steelBarrelCorrodes);
    public static final GameTests.Function CATALYTIC_REFORMER_POWER =
            TESTS.function("catalytic_reformer_port_power", 100, 12, () -> NetworkBlockGameTests::reformerPower);

    // Rock mill, supercomputer and drive enclosure
    public static final GameTests.Function ROCK_MILL_TABLE =
            TESTS.function("rock_mill_table", 20, () -> RockMillGameTests::table);
    public static final GameTests.Function ROCK_MILL_PROCESSING =
            TESTS.function("rock_mill_processing", 40, 8, () -> RockMillGameTests::processing);
    public static final GameTests.Function ROCK_MILL_AUTOSWITCH =
            TESTS.function("rock_mill_autoswitch", 40, 8, () -> RockMillGameTests::autoSwitch);
    public static final GameTests.Function ROCK_MILL_LAYOUT =
            TESTS.function("rock_mill_layout", 40, 8, () -> RockMillGameTests::layout);
    public static final GameTests.Function ROCK_MILL_MENU =
            TESTS.function("rock_mill_menu", 40, 8, () -> RockMillGameTests::menu);
    public static final GameTests.Function SUPERCOMPUTER_TABLE =
            TESTS.function("supercomputer_table", 20, () -> SuperComputerGameTests::table);
    public static final GameTests.Function SUPERCOMPUTER_PROCESSING =
            TESTS.function("supercomputer_processing", 40, 20, () -> SuperComputerGameTests::processing);
    public static final GameTests.Function SUPERCOMPUTER_FAILURE_CHANCE =
            TESTS.function("supercomputer_failure_chance", 40, 20, () -> SuperComputerGameTests::failureChance);
    public static final GameTests.Function SUPERCOMPUTER_LAYOUT =
            TESTS.function("supercomputer_layout", 40, 20, () -> SuperComputerGameTests::layout);
    public static final GameTests.Function TAPE_DRIVE_SATELLITE =
            TESTS.function("tape_drive_satellite", 100, 10, () -> SuperComputerGameTests::tapeDrive);
    public static final GameTests.Function TAPE_DRIVE_MENU =
            TESTS.function("tape_drive_menu", 20, () -> SuperComputerGameTests::tapeDriveMenu);

    // Doors, conveyors, reactors, AUTOCAL and redstone-over-radio
    public static final GameTests.Function MACHINE_UPDATE_DOORS =
            TESTS.function("machine_update_door_skins_larp", 20, () -> MachineUpdateGameTests::doorSkinsAndLarp);
    public static final GameTests.Function MACHINE_UPDATE_BLAST_DOOR =
            TESTS.function("machine_update_blast_door_placement", 20, 8, () -> MachineUpdateGameTests::blastDoorPlacement);
    public static final GameTests.Function MACHINE_UPDATE_CONVEYOR_CRAM =
            TESTS.function("machine_update_conveyor_cram", 20, 8, () -> MachineUpdateGameTests::conveyorCram);
    public static final GameTests.Function GH311_THRESHER =
            TESTS.function("gh311_thresher", 60, 10, () -> MachineUpdateGameTests::thresherOilAndHemp);
    public static final GameTests.Function MACHINE_UPDATE_THRESHER =
            TESTS.function("machine_update_thresher_crops", 20, () -> MachineUpdateGameTests::thresherCrops);
    public static final GameTests.Function MACHINE_UPDATE_PILE_THORIUM =
            TESTS.function("machine_update_pile_thorium", 20, () -> MachineUpdateGameTests::pileThoriumBreeding);
    public static final GameTests.Function MACHINE_UPDATE_ZIRNOX_SLOT =
            TESTS.function("machine_update_zirnox_monitor_slot", 20, () -> MachineUpdateGameTests::zirnoxMonitorSlot);
    public static final GameTests.Function MACHINE_UPDATE_COOLANT_LOCKS =
            TESTS.function("machine_update_coolant_locks", 20, () -> MachineUpdateGameTests::coolantLocks);
    public static final GameTests.Function MACHINE_UPDATE_AUTOCAL =
            TESTS.function("machine_update_autocal_states", 20, 8, () -> MachineUpdateGameTests::autocalReturnStates);
    public static final GameTests.Function MACHINE_UPDATE_LANTERN =
            TESTS.function("machine_update_lantern_repair", 20, () -> MachineUpdateGameTests::lanternRepair);
    public static final GameTests.Function MACHINE_UPDATE_BATTERY_SOCKET =
            TESTS.function("machine_update_battery_socket_extraction", 20, 8, () -> MachineUpdateGameTests::batterySocketExtraction);
    public static final GameTests.Function MACHINE_UPDATE_ROR_COMMANDS =
            TESTS.function("machine_update_ror_commands", 20, () -> MachineUpdateGameTests::rorMachineCommands);

    // --- Exposure Chamber ---
    public static final GameTests.Function EXPOSURE_CHAMBER_RECIPES =
            TESTS.function("exposure_chamber_recipes", 20, () -> ExposureChamberGameTests::recipes);
    public static final GameTests.Function EXPOSURE_CHAMBER_LAYOUT_PORTS =
            TESTS.function("exposure_chamber_layout_ports", 100, 14,
                    () -> ExposureChamberGameTests::layoutAndPorts);
    public static final GameTests.Function EXPOSURE_CHAMBER_PROCESSING =
            TESTS.function("exposure_chamber_processing", 1_700, 14,
                    () -> ExposureChamberGameTests::processing);
    public static final GameTests.Function EXPOSURE_CHAMBER_CONSTRUCTION =
            TESTS.function("exposure_chamber_construction", 40, () -> ExposureChamberGameTests::constructionRecipe);
    public static final GameTests.Function EXPOSURE_CHAMBER_MENU =
            TESTS.function("exposure_chamber_menu", 40, () -> ExposureChamberGameTests::menu);
    public static final GameTests.Function EXPOSURE_CHAMBER_OUTPUT_FULL =
            TESTS.function("exposure_chamber_output_full", 40, () -> ExposureChamberGameTests::outputFullStopsCycles);
    public static final GameTests.Function EXPOSURE_CHAMBER_UPGRADES =
            TESTS.function("exposure_chamber_upgrades", 40, () -> ExposureChamberGameTests::upgrades);

    // --- Precision Assembler ---
    public static final GameTests.Function PRECISION_ASSEMBLER_RECIPES =
            TESTS.function("precision_assembler_recipes", 40, () -> PrecisionAssemblerGameTests::recipes);
    public static final GameTests.Function PRECISION_ASSEMBLER_LAYOUT =
            TESTS.function("precision_assembler_layout", 40, () -> PrecisionAssemblerGameTests::layoutAndValidation);
    public static final GameTests.Function PRECISION_ASSEMBLER_PROCESSING =
            TESTS.function("precision_assembler_processing", 140, () -> PrecisionAssemblerGameTests::processing);
    public static final GameTests.Function PRECISION_ASSEMBLER_BLUEPRINTS =
            TESTS.function("precision_assembler_blueprints", 40, () -> PrecisionAssemblerGameTests::blueprints);

    // --- Mixer ---
    public static final GameTests.Function MIXER_RECIPES =
            TESTS.function("mixer_recipes", 20, () -> MixerGameTests::recipes);
    public static final GameTests.Function MIXER_LAYOUT_PORTS =
            TESTS.function("mixer_layout_ports", 100, 8, () -> MixerGameTests::layoutAndPorts);
    public static final GameTests.Function MIXER_PROCESSING =
            TESTS.function("mixer_processing", 40, 8, () -> MixerGameTests::processing);
    public static final GameTests.Function MIXER_MENU =
            TESTS.function("mixer_menu", 40, () -> MixerGameTests::menu);
    public static final GameTests.Function MIXER_RECIPE_INDEX =
            TESTS.function("mixer_recipe_index", 40, () -> MixerGameTests::recipeIndexNormalization);
    public static final GameTests.Function MIXER_SELECTION_ROUND_TRIP =
            TESTS.function("mixer_selection_round_trip", 40, () -> MixerGameTests::selectionRoundTrip);
    public static final GameTests.Function MIXER_IDENTIFIER_KEEPS_INDEX =
            TESTS.function("mixer_identifier_keeps_index", 40, () -> MixerGameTests::identifierKeepsIndex);

    // --- sawmill ---
    public static final GameTests.Function SAWMILL_RECIPES =
            TESTS.function("sawmill_recipes", 20, () -> SawmillGameTests::recipes);
    public static final GameTests.Function SAWMILL_LAYOUT =
            TESTS.function("sawmill_layout", 100, 8, () -> SawmillGameTests::layout);
    public static final GameTests.Function SAWMILL_PROCESSING =
            TESTS.function("sawmill_processing", 100, 8, () -> SawmillGameTests::processing);
    public static final GameTests.Function SAWMILL_CONTRACTS =
            TESTS.function("sawmill_contracts", 40, 8, () -> SawmillGameTests::contracts);
    public static final GameTests.Function SAWMILL_BLADE_STATE =
            TESTS.function("sawmill_blade_state", 100, 8, () -> SawmillGameTests::bladeState);
    public static final GameTests.Function SAWMILL_BLADE_COLLISION =
            TESTS.function("sawmill_blade_collision", 40, 8, () -> SawmillGameTests::bladeCollision);

    // --- medicine (implementations live in MedicineGameTests) ---
    public static final GameTests.Function MEDICINE =
            TESTS.function("medicine", 40, () -> MedicineGameTests::medicine);
    public static final GameTests.Function RC_ARMOR_MEDICINE =
            TESTS.function("rc_armor_medicine", 40, () -> MedicineGameTests::medicineArmorRc);
    public static final GameTests.Function RC_ARMOR_FILTER =
            TESTS.function("rc_armor_filter", 40, () -> MedicineGameTests::filterSwap);
    public static final GameTests.Function RC_GEAR2_EUTHANIZED =
            TESTS.function("rc_gear2_euthanized", 60, () -> RcGear2GameTests::euthanizedAttacker);
    public static final GameTests.Function RC_GEAR2_DAMAGE_TYPES =
            TESTS.function("rc_gear2_damage_types", 40, () -> RcGear2GameTests::damageTypes);
    public static final GameTests.Function RC_GEAR2_TAU_OVERCHARGE =
            TESTS.function("rc_gear2_tau_overcharge", 400, () -> RcGear2GameTests::tauOvercharge);
    public static final GameTests.Function RC_GEAR2_TAU_SHOT =
            TESTS.function("rc_gear2_tau_shot", 200, () -> RcGear2GameTests::tauChargedShot);
    public static final GameTests.Function RC_GEAR2_INSERTS =
            TESTS.function("rc_gear2_inserts", 60, () -> RcGear2GameTests::inserts);
    public static final GameTests.Function RC_GEAR2_CHARMS =
            TESTS.function("rc_gear2_charms", 60, () -> RcGear2GameTests::charmsAndInjector);

    // --- FEL (implementations live in FelGameTests) ---
    public static final GameTests.Function FEL_BEAM =
            TESTS.function("fel_beam", 100, () -> FelGameTests::felBeam);
    public static final GameTests.Function FEL_BEAM_ILLEGAL =
            TESTS.function("fel_beam_illegal", 100, () -> FelGameTests::felBeamIllegal);
    public static final GameTests.Function FEL_ROTATION =
            TESTS.function("fel_rotation", 100, () -> FelGameTests::felRotation);
    public static final GameTests.Function FEL_POWER =
            TESTS.function("fel_power", 100, () -> FelGameTests::felPower);
    public static final GameTests.Function FEL_BURN =
            TESTS.function("fel_burn", 200, () -> FelGameTests::felBurn);
    public static final GameTests.Function FEL_BURN_INFRARED =
            TESTS.function("fel_burn_infrared", 200, () -> FelGameTests::felBurnInfrared);
    public static final GameTests.Function FEL_POWER_PORT =
            TESTS.function("fel_power_port", 100, () -> FelGameTests::felPowerPort);
    public static final GameTests.Function FEL_LAYOUT =
            TESTS.function("fel_layout", 100, () -> FelGameTests::felLayout);
    public static final GameTests.Function FEL_SLOTS =
            TESTS.function("fel_slots", 100, () -> FelGameTests::felSlots);
    public static final GameTests.Function FEL_MENU =
            TESTS.function("fel_menu", 100, () -> FelGameTests::felMenu);

    // --- Sedna guns (implementations live in GunGameTests) ---
    public static final GameTests.Function GUN_RELOAD =
            TESTS.function("gun_reload", 200, () -> GunGameTests::gunReload);
    public static final GameTests.Function GUN_VALUES_CONFIG =
            TESTS.function("gun_values_config", 20, () -> GunGameTests::gunValuesConfig);
    public static final GameTests.Function GUN_RELOAD_KEEPS_TYPE =
            TESTS.function("gun_reload_keeps_type", 300, () -> GunGameTests::gunReloadKeepsType);
    public static final GameTests.Function GUN_FIRE =
            TESTS.function("gun_fire", 200, () -> GunGameTests::gunFire);
    public static final GameTests.Function GUN_FIRING_ROUTES =
            TESTS.function("gun_firing_routes", 20, () -> GunGameTests::gunFiringRoutes);
    public static final GameTests.Function GUN_MOB_HELD_KEYBINDS =
            TESTS.function("gun_mob_held_keybinds", 100, () -> GunGameTests::gunMobHeldKeybinds);
    public static final GameTests.Function GUN_FLAMER_FUEL =
            TESTS.function("gun_flamer_fuel", 20, () -> GunGameTests::gunFlamerFuel);
    public static final GameTests.Function MINING_PICKAXE_EFFECTIVE =
            TESTS.function("mining_pickaxe_effective", 20, () -> MiningToolGameTests::pickaxeEffective);
    public static final GameTests.Function MINING_BREAK_SPEED =
            TESTS.function("mining_break_speed", 20, () -> MiningToolGameTests::breakSpeed);
    public static final GameTests.Function GUN_DEBUG_SECONDARY_FIRE =
            TESTS.function("gun_debug_secondary_fire", 200, () -> GunGameTests::gunDebugSecondaryFire);
    public static final GameTests.Function GUN_MINIGUN_FIRING_ROUTES =
            TESTS.function("gun_minigun_firing_routes", 300, () -> GunGameTests::minigunFiringRoutes);
    public static final GameTests.Function GUN_LAG_FIRING_ROUTE =
            TESTS.function("gun_lag_firing_route", 200, () -> GunGameTests::gunLagFiringRoute);
    public static final GameTests.Function RC_GUN_AMMO_SWEEP =
            TESTS.function("rc_gun_ammo_sweep", 600, () -> RcGunGameTests::gunAmmoSweep);
    public static final GameTests.Function RC_GUN_ANIMATION_SPEED =
            TESTS.function("rc_gun_animation_speed", 20, () -> RcGunGameTests::gunAnimationSpeed);
    public static final GameTests.Function RC_GRENADE_FILLINGS =
            TESTS.function("rc_grenade_fillings", 600, () -> RcGrenadeGameTests::grenadeFillings);
    public static final GameTests.Function GUN_DRY_FIRE =
            TESTS.function("gun_dry_fire", 100, () -> GunGameTests::gunDryFire);
    public static final GameTests.Function GUN_CHEMTHROWER_TANK =
            TESTS.function("gun_chemthrower_tank", 20, () -> GunGameTests::chemthrowerTank);
    public static final GameTests.Function GUN_AMMO_STATS =
            TESTS.function("gun_ammo_stats", 20, () -> GunGameTests::ammoStats);
    public static final GameTests.Function GUN_AMMO_22_STATS =
            TESTS.function("gun_ammo22_stats", 20, () -> GunGameTests::ammo22Stats);
    public static final GameTests.Function GUN_AMMO_9_STATS =
            TESTS.function("gun_ammo9_stats", 20, () -> GunGameTests::ammo9Stats);
    public static final GameTests.Function GUN_AMMO_44_STATS =
            TESTS.function("gun_ammo44_stats", 20, () -> GunGameTests::ammo44Stats);
    public static final GameTests.Function GUN_44_CONFIGS =
            TESTS.function("gun_44_configs", 20, () -> GunGameTests::gun44Configs);
    public static final GameTests.Function GUN_44_SINGLE_RELOAD =
            TESTS.function("gun_44_single_reload", 400, () -> GunGameTests::gun44SingleReload);
    public static final GameTests.Function GUN_9MM_CONFIGS =
            TESTS.function("gun_9mm_configs", 20, () -> GunGameTests::gun9Configs);
    public static final GameTests.Function GUN_AUTO_REFIRE =
            TESTS.function("gun_auto_refire", 100, () -> GunGameTests::gunAutoRefire);
    public static final GameTests.Function GUN_STAR_F_RELOAD =
            TESTS.function("gun_star_f_reload", 200, () -> GunGameTests::gunStarFReload);
    public static final GameTests.Function GUN_AMMO_REGISTRY =
            TESTS.function("gun_ammo_registry", 20, () -> GunGameTests::ammoRegistry);
    public static final GameTests.Function GUN_WEAR_CURVES =
            TESTS.function("gun_wear_curves", 20, () -> GunGameTests::gunWearCurves);
    public static final GameTests.Function GUN_WEAR_ACCUMULATES =
            TESTS.function("gun_wear_accumulates", 200, () -> GunGameTests::gunWearAccumulates);
    public static final GameTests.Function GUN_STATE_PERSISTS =
            TESTS.function("gun_state_persists", 200, () -> GunGameTests::gunStatePersists);
    public static final GameTests.Function GUN_RESETS_WHEN_STOWED =
            TESTS.function("gun_resets_when_stowed", 100, () -> GunGameTests::gunResetsWhenStowed);
    public static final GameTests.Function GUN_DOES_NOT_MINE =
            TESTS.function("gun_does_not_mine", 20, () -> GunGameTests::gunDoesNotMine);
    public static final GameTests.Function GUN_RECOIL_BINDINGS =
            TESTS.function("gun_recoil_bindings", 20, () -> GunGameTests::gunRecoilBindings);
    public static final GameTests.Function GUN_RECOIL_RESET =
            TESTS.function("gun_recoil_reset", 20, () -> GunGameTests::gunRecoilReset);
    public static final GameTests.Function GUN_ANIMATION_MATH =
            TESTS.function("gun_animation_math", 20, () -> GunGameTests::gunAnimationMath);
    public static final GameTests.Function GUN_FOV_MATH =
            TESTS.function("gun_fov_math", 20, () -> GunGameTests::gunFovMath);
    public static final GameTests.Function GUN_PROJECTILE_ENTITY_REGISTRATIONS =
            TESTS.function("gun_projectile_entity_registrations", 20,
                    () -> GunProjectileEntityGameTests::projectileEntityRegistrations);
    public static final GameTests.Function GUN_PROJECTILE_CHUNK_LIFECYCLE =
            TESTS.function("gun_projectile_chunk_lifecycle", 40,
                    () -> GunProjectileEntityGameTests::chunkloadingBulletClaimLifecycle);
    public static final GameTests.Function GUN_PROJECTILE_BEAM_STOP =
            TESTS.function("gun_projectile_beam_stop", 40,
                    () -> GunProjectileEntityGameTests::beamStopsAtNearestBlock);
    public static final GameTests.Function GUN_PROJECTILE_BEAM_CLIENT_STATE =
            TESTS.function("gun_projectile_beam_client_state", 20,
                    () -> GunProjectileEntityGameTests::beamPayloadAppliesClientState);
    public static final GameTests.Function GUN_PROJECTILE_ROTATION_INTERPOLATION =
            TESTS.function("gun_projectile_rotation_interpolation", 20,
                    () -> GunProjectileEntityGameTests::bulletRotationInterpolatesDisplacement);
    public static final GameTests.Function GUN_PROJECTILE_CHEMICAL_STYLE =
            TESTS.function("gun_projectile_chemical_style", 20,
                    () -> GunProjectileEntityGameTests::chemicalFluidStyleAndLifetime);
    public static final GameTests.Function B92_REGISTRY =
            TESTS.function("b92_registry", 20, () -> B92GameTests::registry);
    public static final GameTests.Function B92_FIRES_BEAMS =
            TESTS.function("b92_fires_beams", 40, () -> B92GameTests::firesBeams);
    public static final GameTests.Function B92_CELL_DRAWS_CHARGE =
            TESTS.function("b92_cell_draws_charge", 40, () -> B92GameTests::cellDrawsCharge);
    // Per-entity HBM state through the loaders' attachment/capability storage, plus the v1 child-tag migration.
    public static final GameTests.Function ENTITY_DATA_MOB_ROUND_TRIP =
            TESTS.function("entity_data_mob_round_trip", 20, () -> EntityDataGameTests::mobRoundTrip);
    public static final GameTests.Function ENTITY_DATA_PLAYER_ROUND_TRIP =
            TESTS.function("entity_data_player_round_trip", 20, () -> EntityDataGameTests::playerRoundTrip);
    public static final GameTests.Function ENTITY_DATA_LEGACY_MIGRATION =
            TESTS.function("entity_data_legacy_migration", 20, () -> EntityDataGameTests::legacyMigration);
    public static final GameTests.Function ENTITY_DATA_LEGACY_NO_OVERRIDE =
            TESTS.function("entity_data_legacy_no_override", 20, () -> EntityDataGameTests::legacyDoesNotOverride);
    public static final GameTests.Function ENTITY_DATA_FALLING_BLOCK =
            TESTS.function("entity_data_falling_block_round_trip", 20, () -> EntityDataGameTests::fallingBlockRoundTrip);
    public static final GameTests.Function GUN_CREATIVE_QUALITY_VISIBILITY =
            TESTS.function("gun_creative_quality_visibility", 20, () -> GunGameTests::gunCreativeQualityVisibility);
    public static final GameTests.Function GUN_OBTAINMENT_AMMO_PRESS_CATALOGUE =
            TESTS.function("gun_obtainment_ammo_press_catalogue", 40,
                    () -> GunObtainmentDataAuditGameTests::ammoPressCatalogue);
    public static final GameTests.Function GUN_OBTAINMENT_REGISTRY_NAMES =
            TESTS.function("gun_obtainment_registry_names", 40,
                    () -> GunObtainmentDataAuditGameTests::gunRegistryNames);
    public static final GameTests.Function GUN_OBTAINMENT_CATALOGUE_REGISTRATION =
            TESTS.function("gun_obtainment_catalogue_registration", 40,
                    () -> GunObtainmentDataAuditGameTests::catalogueRegistration);
    public static final GameTests.Function GUN_FIRE_SOUNDS =
            TESTS.function("gun_fire_sounds", 40,
                    () -> GunObtainmentDataAuditGameTests::gunFireSounds);
    public static final GameTests.Function GUN_OBTAINMENT_ANVIL_AMMO_GATEWAY =
            TESTS.function("gun_obtainment_anvil_ammo_gateway", 40,
                    () -> GunObtainmentDataAuditGameTests::anvilAmmoGateway);
    public static final GameTests.Function BULLET_DAMAGES_MOB =
            TESTS.function("bullet_damages_mob", 100, () -> GunGameTests::bulletDamagesMob);
    public static final GameTests.Function BULLET_ARMOR_PIERCING =
            TESTS.function("bullet_armor_piercing", 100, () -> GunGameTests::bulletArmorPiercing);
    public static final GameTests.Function BULLET_BREAKS_GLASS =
            TESTS.function("bullet_breaks_glass", 100, () -> GunGameTests::bulletBreaksGlass);

    // --- particles (implementations live in ParticleGameTests) ---
    public static final GameTests.Function PARTICLE_PAYLOAD_ROUND_TRIP =
            TESTS.function("particle_payload_round_trip", 20, () -> ParticleGameTests::payloadRoundTrip);
    public static final GameTests.Function PARTICLE_EFFECT_NAMES =
            TESTS.function("particle_effect_names", 20, () -> ParticleGameTests::effectNamesResolve);
    public static final GameTests.Function PARTICLE_UNHANDLED_IS_SILENT =
            TESTS.function("particle_unhandled_is_silent", 20, () -> ParticleGameTests::unhandledEffectIsSilent);
    public static final GameTests.Function PARTICLE_SEND =
            TESTS.function("particle_send", 20, () -> ParticleGameTests::sendDoesNotThrow);

    // --- power armour (implementations live in ArmorGameTests) ---
    public static final GameTests.Function ARMOR_CONFIGURED =
            TESTS.function("armor_configured", 20, () -> ArmorGameTests::configured);
    public static final GameTests.Function ARMOR_SET_DETECTION =
            TESTS.function("armor_set_detection", 20, () -> ArmorGameTests::setDetection);
    public static final GameTests.Function ARMOR_SET_BONUS =
            TESTS.function("armor_set_bonus", 20, () -> ArmorGameTests::setBonusApplies);
    public static final GameTests.Function ARMOR_CHARGE_DRAINS =
            TESTS.function("armor_charge_drains", 20, () -> ArmorGameTests::chargeDrains);
    public static final GameTests.Function ARMOR_FLAT_DISABLES =
            TESTS.function("armor_flat_disables", 20, () -> ArmorGameTests::flatSuitDisablesBonuses);
    public static final GameTests.Function ARMOR_PROTECTION =
            TESTS.function("armor_protection", 20, () -> ArmorGameTests::protectionRegistered);
    public static final GameTests.Function ARMOR_HIDES_HAT =
            TESTS.function("armor_hides_hat", 20, () -> ArmorGameTests::hidesHatLayer);
    // --- final armor sets A (implementations live in ArmorSetGameTests) ---
    public static final GameTests.Function ARMOR_SET_A_CONFIGURED =
            TESTS.function("armor_set_a_configured", 20, () -> ArmorSetGameTests::configured);
    public static final GameTests.Function ARMOR_SET_A_POWER =
            TESTS.function("armor_set_a_power", 40, () -> ArmorSetGameTests::powerDrain);
    public static final GameTests.Function ARMOR_SET_A_EUPHEMIUM =
            TESTS.function("armor_set_a_euphemium", 20, () -> ArmorSetGameTests::euphemium);
    public static final GameTests.Function ARMOR_SET_A_TRENCHMASTER =
            TESTS.function("armor_set_a_trenchmaster", 20, () -> ArmorSetGameTests::trenchmaster);
    public static final GameTests.Function ARMOR_SET_A_DASH =
            TESTS.function("armor_set_a_dash", 20, () -> ArmorSetGameTests::bismuthDash);
    public static final GameTests.Function ARMOR_SET_A_DIGAMMA =
            TESTS.function("armor_set_a_digamma", 20, () -> ArmorSetGameTests::digamma);
    // --- final armor B (implementations live in ArmorSetBGameTests) ---
    public static final GameTests.Function ARMOR_SET_B_FUELED =
            TESTS.function("armor_set_b_fueled", 20, () -> ArmorSetBGameTests::fueled);
    public static final GameTests.Function ARMOR_SET_B_IV_BAGS =
            TESTS.function("armor_set_b_iv_bags", 20, () -> ArmorSetBGameTests::ivBags);
    public static final GameTests.Function ARMOR_SET_B_KITS =
            TESTS.function("armor_set_b_kits", 20, () -> ArmorSetBGameTests::kits);
    public static final GameTests.Function ARMOR_EFFECT_VISIBLE =
            TESTS.function("armor_effect_visible", 20, () -> ArmorGameTests::setBonusEffectIsVisible);
    public static final GameTests.Function ARMOR_HARD_LANDING =
            TESTS.function("armor_hard_landing", 40, () -> ArmorGameTests::hardLandingThrowsEntities);
    public static final GameTests.Function ARMOR_RESISTANCE_WAVE =
            TESTS.function("armor_resistance_wave", 40, () -> ArmorWaveGameTests::resistancePrecedenceAndMath);
    public static final GameTests.Function ARMOR_FULL_SET_ABSORPTION =
            TESTS.function("armor_full_set_absorption", 40, () -> ArmorWaveGameTests::fullSetAndAbsorption);
    public static final GameTests.Function ARMOR_FAMILIES =
            TESTS.function("armor_families", 40, () -> ArmorWaveGameTests::familiesStatsAndHazards);
    public static final GameTests.Function ARMOR_MODULE_STORAGE =
            TESTS.function("armor_module_storage", 40, () -> ArmorWaveGameTests::moduleStorageRoundTrip);
    public static final GameTests.Function ARMOR_TABLE_LIFECYCLE =
            TESTS.function("armor_table_lifecycle", 40, () -> ArmorWaveGameTests::tableSlotsAndLifecycle);
    public static final GameTests.Function ARMOR_MOD_MODIFIERS =
            TESTS.function("armor_mod_modifiers", 40, () -> ArmorModGameTests::modifiersFollowTheWornStack);
    public static final GameTests.Function GH226_ARMOR_MOD_HEALTH_RELOAD =
            TESTS.function("gh226_armor_mod_health_survives_reload", 40, () -> ArmorModGameTests::healthSurvivesReload);
    public static final GameTests.Function ARMOR_MOD_TICK =
            TESTS.function("armor_mod_tick", 40, () -> ArmorModGameTests::medalAndMilkTick);
    public static final GameTests.Function ARMOR_MOD_REVIVE =
            TESTS.function("armor_mod_revive", 40, () -> ArmorModGameTests::whiskeyRevivesThreeTimes);
    public static final GameTests.Function PT1012_ARMOR_VANILLA =
            TESTS.function("pt1012_armor_vanilla", 40, () -> Pt1012ArmorGameTests::vanillaArmorTakesModules);
    public static final GameTests.Function PT1012_ARMOR_TAKEN_MODULE =
            TESTS.function("pt1012_armor_taken_module", 40, () -> Pt1012ArmorGameTests::takenModuleLeavesArmor);
    public static final GameTests.Function PT1012_ARMOR_ELYTRA =
            TESTS.function("pt1012_armor_elytra", 40, () -> Pt1012ArmorGameTests::elytraModuleGlides);
    public static final GameTests.Function PT1012_TANK_FILLS_GLIDER =
            TESTS.function("pt1012_tank_fills_glider", 40, 8, () -> Pt1012ArmorGameTests::tankFillsGlider);

    public static final GameTests.Function ARMOR_SHORT_FALL =
            TESTS.function("armor_short_fall", 40, () -> ArmorGameTests::shortFallDoesNothing);
    public static final GameTests.Function ARMOR_STEEL_TITANIUM =
            TESTS.function("armor_steel_titanium", 40, () -> SteelTitaniumArmorGameTests::registryAndStats);

    // --- hand-registered block families ---
    public static final GameTests.Function BLOCK_FAMILY_REGISTRY =
            TESTS.function("block_family_registry", 40, () -> BlockFamilyGameTests::registryAndTags);
    public static final GameTests.Function BLOCK_FAMILY_BEHAVIOUR =
            TESTS.function("block_family_behaviour", 40, () -> BlockFamilyGameTests::familyBehaviour);

    // --- rotation (implementations live in RotationGameTests) ---
    public static final GameTests.Function ROTATION_DIRECTIONAL_BLOCKS =
            TESTS.function("rotation_directional_blocks", 40, () -> RotationGameTests::everyDirectionalBlockStatesItsRotation);

    // --- tickers declared at registration (implementations live in TickerGameTests) ---
    public static final GameTests.Function TICKER_BLOCKS_ANSWER =
            TESTS.function("ticker_blocks_answer", 40, () -> TickerGameTests::everyTickingBlockAnswersWithItsTicker);
    public static final GameTests.Function TICKER_DECLARATIONS_USED =
            TESTS.function("ticker_declarations_used", 40, () -> TickerGameTests::everyDeclaredTickerBelongsToABlock);

    // --- code-declared block models (implementations live in DejsonGameTests) ---
    public static final GameTests.Function DEJSON_STATE_COVERAGE =
            TESTS.function("dejson_state_coverage", 40, () -> DejsonGameTests::coversEveryBlockState);
    public static final GameTests.Function DEJSON_BLOCKSTATE_PARITY =
            TESTS.function("dejson_blockstate_parity", 40, () -> DejsonGameTests::matchesShippedBlockStates);
    public static final GameTests.Function DEJSON_MODEL_PARITY =
            TESTS.function("dejson_model_parity", 40, () -> DejsonGameTests::matchesShippedModels);
    public static final GameTests.Function DEJSON_ITEM_PARITY =
            TESTS.function("dejson_item_parity", 40, () -> DejsonGameTests::matchesShippedItems);
    public static final GameTests.Function DEJSON_DATA_PARITY =
            TESTS.function("dejson_data_parity", 40, () -> DejsonGameTests::matchesShippedData);
    public static final GameTests.Function DEJSON_AUTOGEN_SPRITES =
            TESTS.function("dejson_autogen_sprites", 40, () -> DejsonGameTests::everyAutogenSpriteIsDrawn);
    public static final GameTests.Function REG_BLOCK_ITEM_TAGS_RESOLVE =
            TESTS.function("reg_block_item_tags_resolve", 20, () -> DejsonGameTests::blockItemTagsResolve);

    // --- code-declared material tags (implementations live in MaterialTagGameTests) ---
    public static final GameTests.Function MATERIAL_TAG_COMPLETENESS =
            TESTS.function("material_tag_completeness", 40, () -> MaterialTagGameTests::everyShapeItemIsTagged);
    public static final GameTests.Function MATERIAL_TAGS_LOADED =
            TESTS.function("material_tags_loaded", 40, () -> MaterialTagGameTests::declaredTagsAreLoaded);

    // --- code-declared damage types (implementations live in DamageTypeGameTests) ---
    public static final GameTests.Function DAMAGE_TYPES_KEYED =
            TESTS.function("damage_types_keyed", 40, () -> DamageTypeGameTests::everyDamageTypeIsKeyedAndTagged);
    public static final GameTests.Function DAMAGE_ABSOLUTE_1_7 =
            TESTS.function("damage_absolute_1_7", 40, () -> DamageTypeGameTests::absoluteDamageFollows17);
    public static final GameTests.Function DAMAGE_DEATH_MESSAGES_TRANSLATED =
            TESTS.function("damage_death_messages_translated", 40, () -> DamageTypeGameTests::deathMessagesAreTranslated);
    public static final GameTests.Function DAMAGE_CLASS_GLYPHID =
            TESTS.function("damage_class_glyphid_resistance", 40, () -> DamageClassGameTests::glyphidResistsDamageClasses);
    public static final GameTests.Function DAMAGE_CLASS_ELECTRIC_POWERED =
            TESTS.function("damage_class_electric_powered_chest", 40,
                    () -> DamageClassGameTests::electricHitsPoweredChestFivefold);
    public static final GameTests.Function DAMAGE_SOURCELESS_NO_KNOCKBACK =
            TESTS.function("damage_sourceless_no_knockback", 40, () -> DamageTypeGameTests::sourcelessDamageDoesNotKnockBack);

    // --- creative wands + missile_test (implementations live in WandGameTests) ---
    public static final GameTests.Function WAND_K_FILLS_BOX =
            TESTS.function("wand_k_fills_box", 40, () -> WandGameTests::constructionWandFillsBox);
    public static final GameTests.Function WAND_MISSILE_TEST_LAUNCHABLE =
            TESTS.function("wand_missile_test_launchable", 40, () -> WandGameTests::testMissileIsLaunchable);

    public static final GameTests.Function CONVEYOR_ROUTE_VERTICAL_THEN_TURN =
            TESTS.function("conveyor_route_vertical_then_turn", 40, 16, () -> ConveyorRouteGameTests::verticalThenTurn);
    public static final GameTests.Function RAIL_CAR_COUPLED_TRAIN_MOVES_TOGETHER =
            TESTS.function("rail_car_coupled_train_moves_together", 100, 40, () -> RailCarCouplingGameTests::coupledTrainMovesTogether);
    public static final GameTests.Function RAIL_CAR_DERAIL_DECOUPLES =
            TESTS.function("rail_car_derail_decouples", 40, 40, () -> RailCarCouplingGameTests::derailedCarDecouplesNeighbours);

    public static final GameTests.Function RC_LOGI_BOXER_SURVIVES =
            TESTS.function("rc_logi_boxer_survives", 20, () -> RcLogiGameTests::boxerSurvives);
    public static final GameTests.Function RC_LOGI_BELT_SPEEDS =
            TESTS.function("rc_logi_belt_speeds", 120, 16, () -> RcLogiGameTests::beltSpeeds);
    public static final GameTests.Function RC_LOGI_CRANE_CHAIN =
            TESTS.function("rc_logi_crane_chain", 400, 16, () -> RcLogiGameTests::craneChain);
    public static final GameTests.Function RC_LOGI_CRATE_LOCKABLE =
            TESTS.function("rc_logi_crate_lockable", 40, 16, () -> RcLogiGameTests::crateLockable);
    public static final GameTests.Function RC_LOGI_CRATE_PLAYER_BREAK =
            TESTS.function("rc_logi_crate_player_break", 20, () -> RcLogiGameTests::crateKeepsContentsOnPlayerBreak);
    public static final GameTests.Function RC_LOGI_CRATE_NO_NESTING =
            TESTS.function("rc_logi_crate_no_nesting", 20, () -> RcLogiGameTests::crateNoNesting);

    public static final GameTests.Function RC_LOGI_DOOR_PADLOCK =
            TESTS.function("rc_logi_door_padlock", 40, 16, () -> RcLogiGameTests::doorPadlockAndKey);
    public static final GameTests.Function RC_LOGI_DOOR_REDSTONE =
            TESTS.function("rc_logi_door_redstone", 40, 16, () -> RcLogiGameTests::doorRedstone);
    public static final GameTests.Function RC_LOGI_MASS_STORAGE_INFINITE =
            TESTS.function("rc_logi_mass_storage_infinite", 40, 16, () -> RcLogiGameTests::massStorageInfinite);

    public static final GameTests.Function RC_LOGI_TICKERS =
            TESTS.function("ticker_every_ticking_block_entity_ticks", 40, () -> RcLogiGameTests::everyTickingBlockEntityHasATicker);

    public static final GameTests.Function RC_LOGI_ROUTER =
            TESTS.function("rc_logi_router_filters", 40, 16, () -> RcLogiGameTests::routerFilters);
    public static final GameTests.Function RC_LOGI_SPLITTER =
            TESTS.function("rc_logi_splitter_ratio", 40, 16, () -> RcLogiGameTests::splitterRatio);
    public static final GameTests.Function RC_LOGI_BOXER_CHAIN =
            TESTS.function("rc_logi_boxer_unboxer_chain", 700, 16, () -> RcLogiGameTests::boxerUnboxerChain);
    public static final GameTests.Function RC_LOGI_GRABBER =
            TESTS.function("rc_logi_grabber_whitelist", 600, 16, () -> RcLogiGameTests::grabberWhitelist);

    public static final GameTests.Function RC_LOGI_MASS_LOCK =
            TESTS.function("rc_logi_mass_storage_lockable", 40, 16, () -> RcLogiGameTests::massStorageLockable);

    public static final GameTests.Function RC_LOGI_CRATE_OLD_NAME =
            TESTS.function("rc_logi_crate_old_custom_name", 40, 16, () -> RcLogiGameTests::crateOldCustomName);

    public static final GameTests.Function RC_LOGI_PNEUMATIC =
            TESTS.function("rc_logi_pneumatic_import_export", 400, 16, () -> RcLogiGameTests::pneumaticImportExport);
    public static final GameTests.Function RC_LOGI_PNEUMATIC_ACCESS =
            TESTS.function("rc_logi_pneumatic_access_no_dupe", 200, 16, () -> RcLogiGameTests::pneumaticAccessNoDupe);
    public static final GameTests.Function RC_LOGI_ELEVATOR =
            TESTS.function("rc_logi_cargo_elevator_carries", 200, 16, () -> RcLogiGameTests::cargoElevatorCarries);
    public static final GameTests.Function RC_LOGI_ELEVATOR_GROWTH =
            TESTS.function("rc_logi_cargo_elevator_growth", 40, 16, () -> RcLogiGameTests::cargoElevatorGrowth);

    public static final GameTests.Function RC_LOGI_KEY_KIT =
            TESTS.function("rc_logi_key_kit", 40, 16, () -> RcLogiGameTests::keyKitCopiesLocks);

    // Pick and fallout (implementations in PickAndFalloutGameTests)
    public static final GameTests.Function PICK_BOBBLEHEAD_TYPE =
            TESTS.function("pick_bobblehead_type", 20, () -> PickAndFalloutGameTests::bobblePick);
    public static final GameTests.Function PICK_CONVEYOR_WAND =
            TESTS.function("pick_conveyor_wand", 20, () -> PickAndFalloutGameTests::conveyorPick);
    public static final GameTests.Function FALLOUT_NOT_ON_WATER =
            TESTS.function("fallout_not_on_water", 20, 16, () -> PickAndFalloutGameTests::falloutPlacement);
    public static final GameTests.Function FALLOUT_POPS_WITHOUT_DROPS =
            TESTS.function("fallout_pops_without_drops", 20, () -> PickAndFalloutGameTests::falloutPopsWithoutDrops);
    public static final GameTests.Function FALLOUT_HOLDS_WATER =
            TESTS.function("fallout_holds_water", 60, () -> PickAndFalloutGameTests::falloutHoldsWater);

    public static final GameTests.Function FALLOUT_BURNS_TALL_TREES =
            TESTS.function("pt1012_fallout_burns_tall_trees", 100, 24, () -> PickAndFalloutGameTests::falloutBurnsTallTrees);

    public static final GameTests.Function FALLOUT_SPARED_LEAVES_NOT_SOLID =
            TESTS.function("pt1012_fallout_spared_leaves_not_solid", 100, 24, () -> PickAndFalloutGameTests::falloutSparedLeavesAreNotSolid);
    public static final GameTests.Function FALLOUT_URANIUM_TO_SCHRABIDIUM =
            TESTS.function("fallout_uranium_to_schrabidium", 100, () -> PickAndFalloutGameTests::falloutUraniumToSchrabidium);
    public static final GameTests.Function FALLOUT_RAIN_CONVERTS_URANIUM =
            TESTS.function("fallout_rain_converts_uranium", 400, 40, () -> PickAndFalloutGameTests::falloutRainConvertsUranium);
    public static final GameTests.Function FALLOUT_URANIUM_OUTGAS_ONLY_ON_BREAK =
            TESTS.function("fallout_uranium_outgas_only_on_break", 20, () -> PickAndFalloutGameTests::uraniumOutgasOnlyOnBreak);

    // --- volcano cores + blobs (implementations live in VolcanoGameTests) ---
    public static final GameTests.Function VOLCANO_GROWING_CORE_CLIMBS =
            TESTS.function("volcano_growing_core_climbs", 400, 64, () -> VolcanoGameTests::growingCoreClimbs);
    public static final GameTests.Function VOLCANO_SHRAPNEL_POOLS_LAVA =
            TESTS.function("volcano_shrapnel_pools_lava", 80, 16, () -> VolcanoGameTests::volcanoShrapnelPoolsLavaAndMonoxide);
    public static final GameTests.Function VOLCANO_LAVA_BLAST =
            TESTS.function("volcano_lava_blast", 20, 24, () -> VolcanoGameTests::lavaBlastFillsDestroyedCubesOnly);

    // World fluid flow (implementations in FlowingFluidGameTests)
    public static final GameTests.Function FLUID_WATER_TAG_MEMBERS =
            TESTS.function("fluid_water_tag_members", 20, () -> FlowingFluidGameTests::waterTagMembers);
    public static final GameTests.Function FLUID_SULFURIC_MEETS_LAVA =
            TESTS.function("fluid_sulfuric_meets_lava", 40, 14, () -> FlowingFluidGameTests::sulfuricMeetsLava);
    public static final GameTests.Function FLUID_MUD_REACH =
            TESTS.function("fluid_mud_reach", 400, 14, () -> FlowingFluidGameTests::mudReach);
    public static final GameTests.Function FLUID_TOXIC_REACH =
            TESTS.function("fluid_toxic_reach", 400, 14, () -> FlowingFluidGameTests::toxicReach);
    public static final GameTests.Function FLUID_SCHRABIDIC_REACH =
            TESTS.function("fluid_schrabidic_reach", 400, 14, () -> FlowingFluidGameTests::schrabidicReach);
    public static final GameTests.Function FLUID_SULFURIC_REACH =
            TESTS.function("fluid_sulfuric_reach", 400, 14, () -> FlowingFluidGameTests::sulfuricReach);
    public static final GameTests.Function FLUID_CORIUM_VOLUME =
            TESTS.function("fluid_corium_volume", 40, 14, () -> FlowingFluidGameTests::coriumConservesVolume);
    public static final GameTests.Function FLUID_ACID_DISSOLVES =
            TESTS.function("fluid_acid_dissolves", 40, 14, () -> FlowingFluidGameTests::acidDissolvesNeighbours);
    public static final GameTests.Function FLUID_VOLCANIC_LAVA =
            TESTS.function("fluid_volcanic_lava", 620, 14, () -> FlowingFluidGameTests::volcanicLavaFlowsAndSets);
    public static final GameTests.Function FLUID_REGISTRATION =
            TESTS.function("fluid_registration", 20, () -> FlowingFluidGameTests::registration);
    public static final GameTests.Function FLUID_LIQUID_BLOCKS =
            TESTS.function("fluid_liquid_blocks", 20, () -> FlowingFluidGameTests::liquidBlocks);
    public static final GameTests.Function FLUID_NO_VANILLA_LIQUID_HOOKS =
            TESTS.function("fluid_no_vanilla_liquid_hooks", 40, 14, () -> FlowingFluidGameTests::noVanillaLiquidHooks);

    // --- chunk loading + missiles (implementations live in MissileGameTests) ---
    public static final GameTests.Function CHUNK_REFCOUNTING =
            TESTS.function("chunk_refcounting", 40, () -> MissileGameTests::chunkRefcounting);
    public static final GameTests.Function CHUNK_CLAIM_LEAVES_FORCED_TICKING =
            TESTS.function("chunk_claim_leaves_forced_chunk_ticking", 100, () -> MissileGameTests::chunkClaimLeavesForcedChunkTicking);
    public static final GameTests.Function CHUNK_FOLLOWS_MOVEMENT =
            TESTS.function("chunk_follows_movement", 40, () -> MissileGameTests::chunkFollowsMovement);
    public static final GameTests.Function CHUNK_RELEASED_TICKET_INERT =
            TESTS.function("chunk_released_ticket_inert", 40, () -> MissileGameTests::releasedTicketIsInert);
    public static final GameTests.Function MISSILE_HOLDS_CHUNK =
            TESTS.function("missile_holds_chunk", 60, () -> MissileGameTests::missileHoldsItsChunk);
    public static final GameTests.Function MISSILE_PITCH_NOSES_OVER =
            TESTS.function("missile_pitch_noses_over", 60, () -> MissileGameTests::missilePitchNosesOver);
    public static final GameTests.Function MISSILE_AIMED_AT_ITSELF =
            TESTS.function("missile_aimed_at_itself", 60, () -> MissileGameTests::missileAimedAtItself);
    public static final GameTests.Function MISSILE_LOST_IN_VOID =
            TESTS.function("missile_lost_in_void", 60, () -> MissileGameTests::missileLostInVoid);
    public static final GameTests.Function LAUNCH_PAD_LARGE_REFILLED =
            TESTS.function("launch_pad_large_refilled_at_launch", 60, 14, () -> MissileGameTests::largePadRefilledAtLaunch);
    public static final GameTests.Function LAUNCH_PAD_LARGE_RELOADED =
            TESTS.function("launch_pad_large_reloaded_mid_erect", 60, 14, () -> MissileGameTests::largePadReloadedMidErect);
    public static final GameTests.Function RADAR_UTILITY_RADAR =
            TESTS.function("radar_utility_radar_redstone", 20, () -> RadarUtilityGameTests::radarDetectionAndRedstone);
    public static final GameTests.Function RADAR_UTILITY_SEAL =
            TESTS.function("radar_utility_seal_hatch", 20, () -> RadarUtilityGameTests::sealTogglesHatch);
    public static final GameTests.Function RADAR_UTILITY_TELEPORTER =
            TESTS.function("radar_utility_teleporter", 20, () -> RadarUtilityGameTests::teleporterMovesEntity);
    public static final GameTests.Function RADAR_MAP_NEVER_SAVED =
            TESTS.function("radar_map_never_saved", 60, () -> RadarUtilityGameTests::radarMapNeverSavedChunks);
    public static final GameTests.Function CUSTOM_MISSILE_ASSEMBLE_LAUNCH =
            TESTS.function("custom_missile_assemble_launch", 40, () -> CustomMissileGameTests::assembleAndLaunch);
    public static final GameTests.Function ICF_PRESS_FILLS =
            TESTS.function("icf_press_fills", 20, () -> IcfGameTests::pressFillsPellets);
    public static final GameTests.Function ICF_REACTOR_TICK =
            TESTS.function("icf_reactor_tick", 20, () -> IcfGameTests::reactorTick);
    public static final GameTests.Function ICF_LASER_ARRAY =
            TESTS.function("icf_laser_array", 20, 8, () -> IcfGameTests::laserArrayScan);
    public static final GameTests.Function DUNGEON_REBAR_FILL =
            TESTS.function("dungeon_rebar_fill", 20, () -> DungeonGameTests::rebarFillsLowestLayer);
    public static final GameTests.Function DUNGEON_REBAR_PORT =
            TESTS.function("dungeon_rebar_fed_from_above_only", 80, 4, () -> DungeonGameTests::rebarFedFromAbove);
    public static final GameTests.Function DIESEL_SMOKE_NEEDS_ON =
            TESTS.function("diesel_smoke_needs_on", 20, 2, () -> MachineDetailGameTests::dieselSmokeNeedsOn);
    public static final GameTests.Function RBMK_ROD_DESCRIPTION =
            TESTS.function("rbmk_rod_description_flux", 20, () -> MachineDetailGameTests::rbmkRodDescription);
    public static final GameTests.Function BEDROCK_ORE_CHUNK_CENTRE =
            TESTS.function("bedrock_ore_level_chunk_centre", 20, () -> MachineDetailGameTests::bedrockOreChunkCentre);
    public static final GameTests.Function DUNGEON_PEDESTAL_RITUAL =
            TESTS.function("dungeon_pedestal_ritual", 40, 10, () -> DungeonGameTests::pedestalRitual);
    public static final GameTests.Function MISSILE_LAUNCH_TABLE =
            TESTS.function("missile_launch_table", 20, () -> MissileGameTests::launchTableResolves);
    public static final GameTests.Function MISSILE_MICRO_PAYLOAD =
            TESTS.function("missile_micro_payload", 60, 80, () -> MissileGameTests::microPayloadPath);
    public static final GameTests.Function MISSILE_TAINT_BLOCK =
            TESTS.function("missile_taint_block", 20, () -> MissileGameTests::taintBlockContract);
    public static final GameTests.Function MISSILE_EMP_FIELD =
            TESTS.function("missile_emp_field", 60, () -> MissileGameTests::empFieldDrainsHbmEnergy);
    public static final GameTests.Function MISSILE_AIM_CONSTANTS =
            TESTS.function("missile_aim_constants", 20, () -> MissileGameTests::missileAimConstants);
    public static final GameTests.Function MISSILE_PAD_TANKS =
            TESTS.function("missile_pad_tanks", 20, () -> MissileGameTests::padConformsTanks);
    public static final GameTests.Function MISSILE_PAD_GATE =
            TESTS.function("missile_pad_gate", 20, () -> MissileGameTests::padLaunchGate);
    public static final GameTests.Function MISSILE_PAD_LAUNCHES =
            TESTS.function("missile_pad_launches", 60, () -> MissileGameTests::padLaunches);
    public static final GameTests.Function MISSILE_UNLAUNCHABLE =
            TESTS.function("missile_unlaunchable", 20, () -> MissileGameTests::unlaunchableMissileIsRefused);
    public static final GameTests.Function MISSILE_PAD_PORTS =
            TESTS.function("missile_pad_ports", 60, 8, () -> MissileGameTests::padPorts);
    public static final GameTests.Function MISSILE_REDSTONE_LAUNCH =
            TESTS.function("missile_redstone_launch", 60, 8, () -> MissileGameTests::padRedstoneLaunch);
    public static final GameTests.Function MISSILE_PLAYER_PATH =
            TESTS.function("missile_player_path", 60, 8, () -> MissileGameTests::padPlayerPath);
    public static final GameTests.Function MISSILE_DETONATOR_LAUNCH =
            TESTS.function("missile_detonator_launch", 60, 8, () -> MissileGameTests::detonatorLaunch);
    public static final GameTests.Function MISSILE_FORMERLY_BLOCKED_ACCEPTED =
            TESTS.function("missile_formerly_blocked_accepted", 20, () -> MissileGameTests::formerlyBlockedMissilesAccepted);
    public static final GameTests.Function MISSILE_FORMERLY_BLOCKED_LAUNCH =
            TESTS.function("missile_formerly_blocked_launch", 60, () -> MissileGameTests::formerlyBlockedMissilesLaunch);
    public static final GameTests.Function MISSILE_RARE_DROPS =
            TESTS.function("missile_rare_drops", 20, () -> MissileGameTests::missileRareDrops);
    public static final GameTests.Function MISSILE_VOLCANO_CORE =
            TESTS.function("missile_volcano_core", 60, MissileGameTests.BLAST_PADDING,
                    () -> MissileGameTests::volcanoMissilePlacesCore);
    public static final GameTests.Function MISSILE_ERODING_BLAST =
            TESTS.function("missile_eroding_blast", 60, MissileGameTests.BLAST_PADDING,
                    () -> MissileGameTests::erodingBlastTurnsConcreteToGravel);
    public static final GameTests.Function MISSILE_PAD_SYNC =
            TESTS.function("missile_pad_sync", 20, () -> MissileGameTests::padSyncsLoadedMissile);
    public static final GameTests.Function MISSILE_LAUNCHABLE_SET =
            TESTS.function("missile_launchable_set", 20, () -> MissileGameTests::launchableSet);
    public static final GameTests.Function MISSILE_STEALTH_RECIPE =
            TESTS.function("missile_stealth_recipe", 20, () -> MissileGameTests::stealthRecipe);
    public static final GameTests.Function MISSILE_DESIGNATOR =
            TESTS.function("missile_designator", 20, () -> MissileGameTests::designatorRecordsTarget);

    /** A real crater, timed. See {@link NukePerfGameTests}; it logs the phase split. */
    public static final GameTests.Function NUKE_CRATER_BENCHMARK =
            TESTS.function("nuke_crater_benchmark", 20 * 90, () -> NukePerfGameTests::craterBenchmark);

    /** Real WarForge in the mods folder: a safe-zone chunk survives a blast. Skips without WarForge. */
    public static final GameTests.Function WARFORGE_SAFE_ZONE_BLAST =
            TESTS.function("warforge_safe_zone_blast", 20 * 180, () -> WarforgeProtectionGameTests::safeZoneSurvivesBlast);

    /** Claim provider closing and halving chunks of a crater; timed against none and an all-open provider. */
    public static final GameTests.Function NUKE_CRATER_PROTECTION =
            TESTS.function("nuke_crater_protection", 20 * 180, () -> NukePerfGameTests::craterProtection);

    /** Complete per-chunk hit-set parity between resident rays and event-driven chunk resumes. */
    public static final GameTests.Function NUKE_RAY_RESUME_EQUIVALENCE =
            TESTS.function("nuke_ray_resume_equivalence", 20 * 90,
                    () -> NukePerfGameTests::rayResumeEquivalence);

    // Explosion values from 1.7 (Fix1DGameTests)
    public static final GameTests.Function FIX1D_SMALL_NUKE_RADIATION =
            TESTS.function("fix1d_small_nuke_radiation", 20, () -> Fix1DGameTests::smallNukeRadiation);
    public static final GameTests.Function FIX1D_CROSS_SMOOTH_DENSITY =
            TESTS.function("fix1d_cross_smooth_density", 20, () -> Fix1DGameTests::crossSmoothDensityGate);
    public static final GameTests.Function FIX1D_NUKE_DAMAGE_SOURCE =
            TESTS.function("fix1d_nuke_damage_source", 40, () -> Fix1DGameTests::nukeDamageSource);
    public static final GameTests.Function FIX1D_WASTE_CONVERSIONS =
            TESTS.function("fix1d_waste_conversions", 20, () -> Fix1DGameTests::wasteConversions);
    public static final GameTests.Function FIX1D_CLOUD_FUNCTION =
            TESTS.function("fix1d_cloud_function", 20, () -> Fix1DGameTests::cloudFunction);
    public static final GameTests.Function FIX1D_CUSTOM_NUCLEAR_CLOUD =
            TESTS.function("fix1d_custom_nuclear_cloud", 40, () -> Fix1DGameTests::customNuclearCloud);
    public static final GameTests.Function FIX1D_TOREX_SCALE =
            TESTS.function("fix1d_torex_scale", 20, () -> Fix1DGameTests::torexScale);
    public static final GameTests.Function TOREX_RENDER_ROWS =
            TESTS.function("torex_render_rows", 40, () -> Fix1DGameTests::torexRenderRows);

    /** setBlock vs direct section write: the number behind the destruction-phase design. */
    public static final GameTests.Function NUKE_WRITE_THROUGHPUT =
            TESTS.function("nuke_write_throughput", 20 * 90, () -> NukePerfGameTests::writeThroughput);

    /** The section carve against the setBlock path it replaces: states, block entities, heightmaps. */
    public static final GameTests.Function NUKE_CARVE_EQUIVALENCE =
            TESTS.function("nuke_carve_equivalence", 20 * 90, () -> NukePerfGameTests::carveEquivalence);

    /** A crater reaching only some of a multiblock's cells still removes the whole machine (carve path). */
    public static final GameTests.Function NUKE_CARVE_MULTIBLOCK_TEARDOWN =
            TESTS.function("nuke_carve_multiblock_teardown", 20 * 30, () -> NukePerfGameTests::carveTearsDownMultiblock);

    /** The same through the per-block setBlock path, where 26.1 skips the removal hook without neighbour updates. */
    public static final GameTests.Function NUKE_WRITE_MULTIBLOCK_TEARDOWN =
            TESTS.function("nuke_write_multiblock_teardown", 20 * 30, () -> NukePerfGameTests::writeTearsDownMultiblock);

    /** Does a carved pocket actually relight? The one thing a block-state comparison cannot see. */
    public static final GameTests.Function NUKE_CARVE_LIGHTING =
            TESTS.function("nuke_carve_lighting", 20 * 400, () -> NukePerfGameTests::carveLighting);

    /** The same question asked of a real blast: whole sections emptied across many chunks. */
    public static final GameTests.Function NUKE_CRATER_LIGHTING =
            TESTS.function("nuke_crater_lighting", 20 * 400, () -> NukePerfGameTests::craterLighting);

    /** The phase after the crater: the fallout sweep's ash, fire and sellafite conversions, timed. */
    public static final GameTests.Function NUKE_FALLOUT_BENCHMARK =
            TESTS.function("nuke_fallout_benchmark", 20 * 900, () -> NukePerfGameTests::falloutBenchmark);

    /** How a fallout conversion reaches the world: setBlock vs the references' section write. */
    public static final GameTests.Function NUKE_FALLOUT_WRITE_THROUGHPUT =
            TESTS.function("nuke_fallout_write_throughput", 20 * 180,
                    () -> NukePerfGameTests::falloutWriteThroughput);

    /** Worker output retains old last-state/first-falling position-map semantics. */
    public static final GameTests.Function NUKE_FALLOUT_WRITE_DEDUPLICATION =
            TESTS.function("nuke_fallout_write_deduplication", 20,
                    () -> NukePerfGameTests::falloutWriteDeduplication);

    /** What the ash layer's self-rescheduling block tick costs, during and after the sweep. */
    public static final GameTests.Function NUKE_FALLOUT_ASH_LOAD =
            TESTS.function("nuke_fallout_ash_load", 20 * 180, () -> NukePerfGameTests::falloutAshLoad);

    /** Where the sweep's notify pass actually goes: neighbour updates vs the shape pass, by terrain. */
    public static final GameTests.Function NUKE_FALLOUT_NOTIFY_COST =
            TESTS.function("nuke_fallout_notify_cost", 20 * 300, () -> NukePerfGameTests::falloutNotifyCost);

    public static final GameTests.Function NUKE_BOMB_SLOT_PREDICATES =
            TESTS.function("nuke_bomb_slot_predicates", 40, () -> NukeBombGameTests::slotPredicates);
    public static final GameTests.Function NUKE_BOMB_RADIUS_EFFECTS =
            TESTS.function("nuke_bomb_radius_effects", 40, 40, () -> NukeBombGameTests::n2RadiusAndEffects);
    public static final GameTests.Function NUKE_BOMB_MENU_ROUTING =
            TESTS.function("nuke_bomb_menu_routing", 40, () -> NukeBombGameTests::menuRoutesComponents);
    public static final GameTests.Function NUKE_BOMB_PERSISTENCE_SYNC =
            TESTS.function("nuke_bomb_persistence_sync", 40, () -> NukeBombGameTests::persistenceAndSync);
    public static final GameTests.Function NUKE_BOMB_REDSTONE_DETONATOR =
            TESTS.function("nuke_bomb_redstone_detonator", 40, 40, () -> NukeBombGameTests::redstoneAndDetonator);
    public static final GameTests.Function NUKE_BOMB_CHUNK_LIFECYCLE =
            TESTS.function("nuke_bomb_chunk_lifecycle", 40, 40, () -> NukeBombGameTests::consumptionAndChunkLifecycle);
    public static final GameTests.Function NUKE_DETONATOR_LOADS_TARGET =
            TESTS.function("nuke_detonator_loads_target", 600, 40, () -> NukeBombGameTests::detonatorLoadsTarget);
    public static final GameTests.Function NUKE_TOREX_TRACKING_AGE =
            TESTS.function("nuke_torex_tracking_age", 40, () -> NukeBombGameTests::torexTrackingAge);

    // --- RBMK (implementations live in RBMKGameTests) ---
    public static final GameTests.Function RBMK_REGISTRY =
            TESTS.function("rbmk_registry", 40, () -> RBMKGameTests::registry);
    public static final GameTests.Function RBMK_FOLDED_COLUMN =
            TESTS.function("rbmk_folded_column", 100, () -> RBMKGameTests::foldedColumn);
    public static final GameTests.Function RBMK_FUEL =
            TESTS.function("rbmk_fuel", 40, () -> RBMKGameTests::fuel);
    public static final GameTests.Function RBMK_CONTROL =
            TESTS.function("rbmk_control", 40, () -> RBMKGameTests::control);
    public static final GameTests.Function RBMK_NEUTRONS =
            TESTS.function("rbmk_neutrons", 100, () -> RBMKGameTests::neutrons);
    public static final GameTests.Function RBMK_BOILER =
            TESTS.function("rbmk_boiler", 40, () -> RBMKGameTests::boiler);
    public static final GameTests.Function RBMK_DEBRIS =
            TESTS.function("rbmk_debris", 40, () -> RBMKGameTests::debris);
    public static final GameTests.Function RBMK_ROR_PANELS =
            TESTS.function("rbmk_ror_panels", 40, () -> RBMKGameTests::rorPanels);
    public static final GameTests.Function LOOK_OVERLAY_SERVER_CLASSES =
            TESTS.function("look_overlay_server_classes", 20,
                    () -> LookOverlayGameTests::blockClassesAreDedicatedServerSafe);
    public static final GameTests.Function FOUNDRY_REMOVAL_SCRAPS =
            TESTS.function("foundry_removal_scraps", 20, () -> CompatibilityBoundaryGameTests::foundryRemovalScraps);
    public static final GameTests.Function LEGACY_CUSTOM_RENDERER_ITEMS =
            TESTS.function("legacy_custom_renderer_items", 40, () -> LegacyCompatGameTests::customRendererItemsUseCompatBases);
    public static final GameTests.Function LEGACY_SMELTING_COUNT =
            TESTS.function("legacy_smelting_count", 300, () -> LegacyCompatGameTests::smeltingKeepsResultCount);
    public static final GameTests.Function CRUCIBLE_REMOVAL_SCRAPS =
            TESTS.function("crucible_removal_scraps", 20, () -> CompatibilityBoundaryGameTests::crucibleRemovalScraps);
    public static final GameTests.Function COMPATIBILITY_FACADE_CONTRACTS =
            TESTS.function("compatibility_facade_contracts", 20, () -> CompatibilityBoundaryGameTests::facadeContracts);
    public static final GameTests.Function CRATE_CARRIED_ROUND_TRIP =
            TESTS.function("crate_carried_round_trip", 40, () -> CompatibilityBoundaryGameTests::crateCarriedRoundTrip);
    public static final GameTests.Function ENUM_MULTI_TAB_VARIANTS =
            TESTS.function("enum_multi_tab_variants", 20, () -> HbmGameTestFunctions::enumMultiTabVariants);
    public static final GameTests.Function DEJSON_VARIANT_MODELS =
            TESTS.function("dejson_variant_models", 40, () -> DejsonGameTests::variantModelsPerConstant);

    // --- security: locksmith table ---

    public static final GameTests.Function KEY_FORGE =
            TESTS.function("key_forge", 60, () -> SecurityGameTests::keyForge);
    public static final GameTests.Function KEY_FORGE_MENU =
            TESTS.function("key_forge_menu", 20, () -> SecurityGameTests::keyForgeMenu);

    // --- conventional explosives (com.hbm.explosives) ---

    public static final GameTests.Function EXPLOSIVES_LANDMINE =
            TESTS.function("explosives_landmine_priming_defuse", 40, () -> ExplosivesGameTests::landminePrimingAndDefuse);
    public static final GameTests.Function EXPLOSIVES_CHARGE =
            TESTS.function("explosives_charge_timer_defuse", 40, () -> ExplosivesGameTests::chargeTimerAndDefuse);

    public static final GameTests.Function CUSTOM_MACHINE_CONFIG =
            TESTS.function("custom_machine_config", 40, () -> CustomMachineGameTests::defaultConfig);
    public static final GameTests.Function CUSTOM_MACHINE_STRUCTURE_RECIPE =
            TESTS.function("custom_machine_structure_recipe", 100, 8, () -> CustomMachineGameTests::structureAndRecipe);
    public static final GameTests.Function CUSTOM_MACHINE_CONTROLLER_RECIPE =
            TESTS.function("custom_machine_controller_recipe", 40, () -> CustomMachineGameTests::controllerRecipe);
    public static final GameTests.Function CUSTOM_MACHINE_GENERATOR_POWERS_CONSUMER =
            TESTS.function("custom_machine_generator_powers_consumer", 80, 10, () -> CustomMachineGameTests::generatorPowersConsumer);

    // --- the generated id constants (implementations live in IdGameTests) ---
    public static final GameTests.Function IDS_MATCH_REGISTRY =
            TESTS.function("ids_match_registry", 40, () -> IdGameTests::constantsMatchTheRegistry);
    // A tool, not a test: writes hbm-registry-dump.json (registration-refactor evidence) and never fails, so it is
    // declared only when the GameTest filter names it (-Pgametest.filter=.*registry_dump.*) and never counts
    // towards a full run's pass total. See RegistryDumpGameTests.
    public static final GameTests.Function REGISTRY_DUMP = RegistryDumpGameTests.requested()
            ? TESTS.function("registry_dump", 100, () -> RegistryDumpGameTests::dump) : null;

    // --- the 1.7 NBT structure system (implementations live in StructureWandGameTests) ---
    public static final GameTests.Function STRUCTURE_LEGACY_PALETTE =
            TESTS.function("structure_legacy_palette", 20, () -> StructureWandGameTests::legacyPalette);
    public static final GameTests.Function STRUCTURE_BUNDLED_BUILD =
            TESTS.function("structure_bundled_build", 20, () -> StructureWandGameTests::bundledStructure);
    public static final GameTests.Function STRUCTURE_SAVE_LOAD =
            TESTS.function("structure_save_load", 20, () -> StructureWandGameTests::saveAndLoad);
    public static final GameTests.Function STRUCTURE_WANDS_CREATIVE_ONLY =
            TESTS.function("structure_wands_creative_only", 20, () -> StructureWandGameTests::wandsAreCreativeOnly);
    // --- NBT structure world generation (implementations live in NTMStructureGameTests) ---
    public static final GameTests.Function NTM_STRUCTURE_REGION_PICK =
            TESTS.function("ntm_structure_region_pick", 20, () -> NTMStructureGameTests::regionPick);
    public static final GameTests.Function NTM_STRUCTURE_SPAWNS =
            TESTS.function("ntm_structure_spawns", 20, () -> NTMStructureGameTests::spawnsRegistered);
    public static final GameTests.Function NTM_STRUCTURE_PALETTES =
            TESTS.function("ntm_structure_palettes", 200, () -> NTMStructureGameTests::palettesResolve);
    public static final GameTests.Function NTM_STRUCTURE_COMPONENT_BUILD =
            TESTS.function("ntm_structure_component_build", 60, 48, () -> NTMStructureGameTests::componentBuild);
    public static final GameTests.Function NTM_STRUCTURE_NEW_BIOMES =
            TESTS.function("ntm_structure_new_biomes", 20, () -> NTMStructureGameTests::newStructureBiomes);
    public static final GameTests.Function NTM_STRUCTURE_BOUNDS_MISMATCH =
            TESTS.function("ntm_structure_bounds_mismatch", 40, 48, () -> NTMStructureGameTests::boundsMismatch);
    public static final GameTests.Function GH215_FLAT_WORLD_STRUCTURES =
            TESTS.function("gh215_flat_world_structures", 20, () -> NTMStructureGameTests::flatWorldStructures);
    // --- legacy hardcoded dungeons + scattered world blocks, WG-D (implementations live in LegacyDungeonGameTests) ---
    public static final GameTests.Function WGD_BUILDERS = TESTS.function("wgd_builders", 200, () -> LegacyDungeonGameTests::builders);
    public static final GameTests.Function WGD_APPLY = TESTS.function("wgd_apply", 40, 16, () -> LegacyDungeonGameTests::apply);
    public static final GameTests.Function WGD_FEATURES = TESTS.function("wgd_features", 40, 16, () -> LegacyDungeonGameTests::features);
    // --- multi-piece 1.7 structures, WG-C (implementations live in NTMComponentStructureGameTests) ---
    public static final GameTests.Function WGC_SPAWNS = TESTS.function("wgc_spawns", 20, () -> NTMComponentStructureGameTests::spawnsRegistered);
    public static final GameTests.Function WGC_METEOR_ASSEMBLY = TESTS.function("wgc_meteor_assembly", 200, () -> NTMComponentStructureGameTests::meteorAssembly);
    public static final GameTests.Function WGC_METEOR_PALETTES = TESTS.function("wgc_meteor_palettes", 100, () -> NTMComponentStructureGameTests::meteorPalettes);
    public static final GameTests.Function WGC_METEOR_BLOCK_TABLE = TESTS.function("wgc_meteor_block_table", 40, 24, () -> NTMComponentStructureGameTests::meteorBlockTable);
    public static final GameTests.Function WGC_FEATURES_ASSEMBLY = TESTS.function("wgc_features_assembly", 200, () -> NTMComponentStructureGameTests::featuresAssembly);
    public static final GameTests.Function WGC_BUNKER_ASSEMBLY = TESTS.function("wgc_bunker_assembly", 40, () -> NTMComponentStructureGameTests::bunkerAssembly);
    public static final GameTests.Function WGC_HOUSE1 = TESTS.function("wgc_house1", 40, 20, () -> NTMComponentStructureGameTests::house1);
    public static final GameTests.Function WGC_HOUSE2 = TESTS.function("wgc_house2", 40, 24, () -> NTMComponentStructureGameTests::house2);
    public static final GameTests.Function WGC_LAB1 = TESTS.function("wgc_lab1", 40, 20, () -> NTMComponentStructureGameTests::lab1);
    public static final GameTests.Function WGC_LAB2 = TESTS.function("wgc_lab2", 40, 24, () -> NTMComponentStructureGameTests::lab2);
    public static final GameTests.Function WGC_RURAL_HOUSE = TESTS.function("wgc_rural_house", 40, 24, () -> NTMComponentStructureGameTests::ruralHouse);
    public static final GameTests.Function WGC_LARGE_OFFICE = TESTS.function("wgc_large_office", 40, 24, () -> NTMComponentStructureGameTests::largeOffice);
    public static final GameTests.Function WGC_LARGE_OFFICE_CORNER = TESTS.function("wgc_large_office_corner", 40, 24, () -> NTMComponentStructureGameTests::largeOfficeCorner);
    public static final GameTests.Function WGC_SILO = TESTS.function("wgc_silo", 60, 56, () -> NTMComponentStructureGameTests::silo);
    public static final GameTests.Function WGC_BUNKER_HUB = TESTS.function("wgc_bunker_hub", 40, 20, () -> NTMComponentStructureGameTests::bunkerHub);

    // --- 1.7 world features (implementations live in WorldFeatureGameTests) ---
    public static final GameTests.Function WG_OVERWORLD_FEATURES =
            TESTS.function("wg_overworld_features", 20, () -> WorldFeatureGameTests::overworldFeatureLists);
    public static final GameTests.Function WG_GLYPHID_HIVE =
            TESTS.function("wg_glyphid_hive", 20, () -> WorldFeatureGameTests::glyphidHive);
    public static final GameTests.Function WG_METEOR_CHARMS =
            TESTS.function("wg_meteor_charms", 20, () -> WorldFeatureGameTests::meteorCharms);
    public static final GameTests.Function WG_CONFIG_DEFAULTS =
            TESTS.function("wg_config_defaults", 20, () -> WorldgenConfigGameTests::defaults);
    public static final GameTests.Function WG_CONFIG_OVERRIDE =
            TESTS.function("wg_config_override", 20, () -> WorldgenConfigGameTests::override);
    public static final GameTests.Function WG_CONFIG_BOUNDS =
            TESTS.function("wg_config_bounds", 20, () -> WorldgenConfigGameTests::bounds);
    public static final GameTests.Function WG_CONFIG_FEATURE_GATES =
            TESTS.function("wg_config_feature_gates", 20, () -> WorldgenConfigGameTests::featureGates);

    // --- 1.7 fluid traits: vent radiation, poison, pheromone, simple tags, tooltip order (FluidTraitGameTests) ---
    public static final GameTests.Function FLUID_TRAIT_VENT_RADIATION =
            TESTS.function("fluid_trait_vent_radiation", 40, 8, () -> FluidTraitGameTests::ventRadiationMist);
    public static final GameTests.Function FLUID_TRAIT_POISON =
            TESTS.function("fluid_trait_poison", 40, 8, () -> FluidTraitGameTests::poisonMist);
    public static final GameTests.Function FLUID_TRAIT_PHEROMONE =
            TESTS.function("fluid_trait_pheromone", 40, 8, () -> FluidTraitGameTests::pheromone);
    public static final GameTests.Function FLUID_TRAIT_SIMPLE =
            TESTS.function("fluid_trait_simple_counts", 20, () -> FluidTraitGameTests::simpleTraitCounts);
    public static final GameTests.Function FLUID_TRAIT_TOOLTIP_ORDER =
            TESTS.function("fluid_trait_tooltip_order", 20, () -> FluidTraitGameTests::tooltipOrder);
    public static final GameTests.Function TOOLTIP_COLOURS =
            TESTS.function("tooltip_colours", 20, () -> TooltipColourGameTests::colours);
    public static final GameTests.Function ARMOR_TOOLTIPS =
            TESTS.function("armor_tooltips", 20, () -> ArmorTooltipGameTests::tooltips);

    // --- 1.7 chemical spray / mist: temperature, flamethrower, XP and ender juice, isDispersable (ChemicalSprayGameTests) ---
    public static final GameTests.Function CHEMICAL_SPRAY_TEMPERATURE =
            TESTS.function("chemical_spray_temperature", 40, 8, () -> ChemicalSprayGameTests::temperature);
    public static final GameTests.Function CHEMICAL_SPRAY_FLAMETHROWER =
            TESTS.function("chemical_spray_flamethrower", 40, 8, () -> ChemicalSprayGameTests::flamethrower);
    public static final GameTests.Function CHEMICAL_SPRAY_XP_JUICE =
            TESTS.function("chemical_spray_xp_juice", 40, 8, () -> ChemicalSprayGameTests::experienceJuice);
    public static final GameTests.Function CHEMICAL_ENDER_TELEPORT_TO =
            TESTS.function("chemical_ender_teleport_to", 40, 8, () -> ChemicalSprayGameTests::enderTeleportTo);
    public static final GameTests.Function CHEMICAL_ENDER_JUICE =
            TESTS.function("chemical_ender_juice", 100, ChemicalSprayGameTests.ENDER_JUICE_PADDING,
                    () -> ChemicalSprayGameTests::enderJuice);
    public static final GameTests.Function FLUID_DISPERSABLE =
            TESTS.function("fluid_dispersable_containers", 20, () -> ChemicalSprayGameTests::dispersable);

    // --- 1.7 chemical drag / block impact / creative rule, mist final tick + armour, Fritz fuel (ChemicalImpactGameTests) ---
    public static final GameTests.Function CHEMICAL_DRAG =
            TESTS.function("chemical_drag", 20, 8, () -> ChemicalImpactGameTests::drag);
    public static final GameTests.Function CHEMICAL_CREATIVE =
            TESTS.function("chemical_creative", 40, 8, () -> ChemicalImpactGameTests::creative);
    public static final GameTests.Function CHEMICAL_MIST_TICK =
            TESTS.function("chemical_mist_final_tick", 40, 8, () -> ChemicalImpactGameTests::mist);
    public static final GameTests.Function CHEMICAL_IMPACT_FIRE =
            TESTS.function("chemical_impact_fire", 20, 8, () -> ChemicalImpactGameTests::fire);
    public static final GameTests.Function CHEMICAL_IMPACT_EXTINGUISH =
            TESTS.function("chemical_impact_extinguish", 40, 20, () -> ChemicalImpactGameTests::extinguish);
    public static final GameTests.Function CHEMICAL_IMPACT_SEED_SLURRY =
            TESTS.function("chemical_impact_seed_slurry", 40, 8, () -> ChemicalImpactGameTests::seedSlurry);
    public static final GameTests.Function TURRET_FRITZ_FUEL =
            TESTS.function("chemical_fritz_fuel", 20, () -> ChemicalImpactGameTests::fritzFuel);
    public static final GameTests.Function CHEMICAL_MIST_ON_MIST =
            TESTS.function("chemical_mist_on_mist", 40, 8, () -> ChemicalImpactGameTests::mistOnMist);
    public static final GameTests.Function CHEMICAL_ARMOUR_UNBREAKING =
            TESTS.function("chemical_armour_unbreaking", 40, 8, () -> ChemicalImpactGameTests::unbreaking);
    public static final GameTests.Function FOREIGN_ITEMS_READ_ONLY_VIEW =
            TESTS.function("foreign_items_read_only_view", 20, () -> ForeignItemsGameTests::readOnlyView);
    public static final GameTests.Function FOREIGN_ITEMS_HOPPER_RULES =
            TESTS.function("foreign_items_hopper_rules", 20, 12, () -> ForeignItemsGameTests::hopperRules);
    public static final GameTests.Function FOREIGN_ITEMS_VIEWER_TOTALS =
            TESTS.function("foreign_items_viewer_totals", 20, 16, () -> ForeignItemsGameTests::viewerTotals);

    public static void init() {}

    private static void coolingRecipes(GameTestHelper helper) {
        Fluids.init();
        check(helper, Fluids.STEAM, 100, Fluids.SPENTSTEAM, 1, 200);
        check(helper, Fluids.HOTSTEAM, 1, Fluids.STEAM, 10, 2);
        check(helper, Fluids.SUPERHOTSTEAM, 1, Fluids.HOTSTEAM, 10, 18);
        check(helper, Fluids.ULTRAHOTSTEAM, 1, Fluids.SUPERHOTSTEAM, 10, 120);
        helper.succeed();
    }

    private static void assertSlot(GameTestHelper helper, AbstractContainerMenu menu,
                                   int index, int x, int y) {
        var slot = menu.slots.get(index);
        helper.assertTrue(slot.x == x && slot.y == y,
                "Slot " + index + " sits at " + slot.x + "," + slot.y + ", expected " + x + "," + y);
    }

    /** The condenser closes the loop: spent steam in, the same amount of water out. */
    private static void condenserConversion(GameTestHelper helper) {
        Fluids.init();
        var pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, ModMachineBlocks.machine_condenser.get().defaultBlockState());
        var condenser = GameTestHelpers.blockEntity(helper, pos, TileEntityCondenser.class);
        condenser.input.setFill(100);
        TileEntityCondenser.serverTick(helper.getLevel(), helper.absolutePos(pos),
                condenser.getBlockState(), condenser);
        helper.assertTrue(condenser.input.getFill() == 0, "Condenser must consume the spent steam");
        helper.assertTrue(condenser.output.getTankType() == Fluids.WATER && condenser.output.getFill() == 100,
                "Condenser must return the spent steam as water 1:1");
        helper.succeed();
    }

    // --- PUREX ---------------------------------------------------------------------------------------

    /** One full ZIRNOX reprocessing cycle: 100 ticks at 1000 HE/t, exact reagent draw and the four products. */
    private static void purexRecipeCycle(GameTestHelper helper) {
        Fluids.init();
        var pos = new BlockPos(1, 1, 1);
        TileEntityMachinePUREX purex = placePurex(helper, pos);

        purex.purexModule.recipe = "purex.zirnoxnu";
        tick(helper, pos, purex); // lets setupTanks conform the reagent tanks to the recipe
        helper.assertTrue(purex.inputTanks[0].getTankType() == Fluids.KEROSENE
                        && purex.inputTanks[1].getTankType() == Fluids.NITRIC_ACID,
                "PUREX reagent tanks must conform to the selected recipe");

        purex.inputTanks[0].setFill(24_000);
        purex.inputTanks[1].setFill(24_000);
        purex.inventory.setStackInSlot(4, new ItemStack(
                ModZirnoxItems.waste(ZirnoxFuel.NATURAL_URANIUM)));
        purex.power = 1_000_000;

        for (int i = 0; i < 100; i++) tick(helper, pos, purex);

        helper.assertTrue(purex.power == 900_000, "PUREX must draw 1000 HE/t for 100 ticks, power is " + purex.power);
        helper.assertTrue(purex.inputTanks[0].getFill() == 23_500 && purex.inputTanks[1].getFill() == 23_750,
                "PUREX must consume 500 mB kerosene + 250 mB nitric acid per cycle");
        helper.assertTrue(purex.inventory.getStackInSlot(4).isEmpty(), "PUREX must consume the spent-fuel input");
        assertOutput(helper, purex, 7, ModItems.nugget_u238.get(), 1);
        assertOutput(helper, purex, 8, ModItems.nugget_pu_mix.get(), 2);
        assertOutput(helper, purex, 9, ModItems.nugget_pu239.get(), 1);
        assertOutput(helper, purex, 10, ModItems.nuclear_waste_tiny.get(), 2);
        helper.succeed();
    }

    /** Hot spent fuel must be cooled in a waste drum first; the recipes only match cold stacks. */
    private static void purexHotWasteRejected(GameTestHelper helper) {
        Fluids.init();
        var pos = new BlockPos(1, 1, 1);
        TileEntityMachinePUREX purex = placePurex(helper, pos);
        purex.purexModule.recipe = "purex.zirnoxnu";

        var cold = new ItemStack(ModZirnoxItems.waste(ZirnoxFuel.NATURAL_URANIUM));
        var hot = cold.copy();
        ModDataComponents.wasteHot(hot, true);

        helper.assertTrue(PUREXRecipes.INSTANCE.matchesInput(cold), "Cold waste must match a PUREX recipe");
        helper.assertFalse(PUREXRecipes.INSTANCE.matchesInput(hot), "Hot waste must not match any PUREX recipe");
        helper.assertTrue(purex.isItemValidForSlot(4, cold), "Cold waste must be insertable");
        helper.assertFalse(purex.isItemValidForSlot(4, hot), "Hot waste must be rejected by the input slot");
        helper.succeed();
    }

    /** The 1.12.2 upgrade formulas, pinned through observable speed (progress/tick) and draw (HE/tick). */
    private static void purexUpgrades(GameTestHelper helper) {
        Fluids.init();
        var pos = new BlockPos(1, 1, 1);

        // SPEED 3: speed 2.0 (progress 0.02/t), pow 4.0 (4000 HE/t)
        assertUpgradeRun(helper, pos, ModUpgradeItems.upgrade_speed_3.get(), 25, 0.5D, 4_000L * 25);
        // POWER 3: speed 1.0 (progress 0.01/t), pow 0.25 (250 HE/t)
        assertUpgradeRun(helper, pos, ModUpgradeItems.upgrade_power_3.get(), 25, 0.25D, 250L * 25);
        // OVERDRIVE 3: speed 4.0 (progress 0.04/t), pow 11.0 (11000 HE/t)
        assertUpgradeRun(helper, pos, ModUpgradeItems.upgrade_overdrive_3.get(), 20, 0.8D, 11_000L * 20);
        helper.succeed();
    }

    private static void assertUpgradeRun(GameTestHelper helper, BlockPos pos,
                                         Item upgrade, int ticks, double expectedProgress, long expectedDraw) {
        TileEntityMachinePUREX purex = placePurex(helper, pos);
        purex.purexModule.recipe = "purex.zirnoxnu";
        purex.inventory.setStackInSlot(2, new ItemStack(upgrade));
        tick(helper, pos, purex);
        purex.inputTanks[0].setFill(24_000);
        purex.inputTanks[1].setFill(24_000);
        purex.inventory.setStackInSlot(4, new ItemStack(
                ModZirnoxItems.waste(ZirnoxFuel.NATURAL_URANIUM), 64));
        purex.power = 1_000_000;

        for (int i = 0; i < ticks; i++) tick(helper, pos, purex);

        double progress = purex.purexModule.progress;
        helper.assertTrue(Math.abs(progress - expectedProgress) < 1.0E-6,
                upgrade + " progress after " + ticks + " ticks was " + progress + ", expected " + expectedProgress);
        long drawn = 1_000_000L - purex.power;
        helper.assertTrue(drawn == expectedDraw, upgrade + " drew " + drawn + " HE, expected " + expectedDraw);
    }

    /** The dynamic power ceiling: {@code recipe.power * 100}, floored at the buffer and at 1,000,000. */
    private static void purexMaxPower(GameTestHelper helper) {
        Fluids.init();
        var pos = new BlockPos(1, 1, 1);

        TileEntityMachinePUREX purex = placePurex(helper, pos);
        purex.purexModule.recipe = "purex.zirnoxnu"; // 1000 HE/t -> 100k, floored to the 1M base
        tick(helper, pos, purex);
        helper.assertTrue(purex.maxPower == TileEntityMachinePUREX.BASE_MAX_POWER,
                "A cheap recipe must keep the 1,000,000 HE base ceiling, got " + purex.maxPower);

        purex.purexModule.recipe = "purex.schrabzirnox"; // 50,000 HE/t -> 5M
        tick(helper, pos, purex);
        helper.assertTrue(purex.maxPower == 5_000_000L,
                "maxPower must track recipe.power * 100, got " + purex.maxPower);

        // dropping back to a cheap recipe must not strand power above the ceiling
        purex.power = 5_000_000L;
        purex.purexModule.recipe = "purex.zirnoxnu";
        tick(helper, pos, purex);
        helper.assertTrue(purex.maxPower >= purex.power, "maxPower must never fall below the stored power");
        helper.succeed();
    }

    /** A recipe with a fluid product fills the output tank, and that tank is offered to the network. */
    private static void purexOutputFluid(GameTestHelper helper) {
        Fluids.init();
        var pos = new BlockPos(1, 1, 1);
        TileEntityMachinePUREX purex = placePurex(helper, pos);

        purex.purexModule.recipe = "purex.icf";
        tick(helper, pos, purex);
        purex.inventory.setStackInSlot(4, new ItemStack(ModItems.icf_pellet_depleted.get()));
        // 305 ticks, not 300: progress accumulates 1/300 per tick in double precision, so the sum reaches
        // 1.0 a tick or two late. The machine is not tick-exact, so the assertion does not pretend it is.
        for (int i = 0; i < 305; i++) {
            purex.power = purex.maxPower; // the ICF recipe draws 10k HE/t throughout
            tick(helper, pos, purex);
        }

        helper.assertTrue(purex.outputTanks[0].getTankType() == Fluids.HELIUM4 && purex.outputTanks[0].getFill() == 1_250,
                "The ICF recipe must leave 1250 mB of helium-4 in the product tank");
        helper.assertTrue(purex.getSendingTanks().length == 1 && purex.getSendingTanks()[0] == purex.outputTanks[0],
                "The product tank must be offered to the fluid network");
        assertOutput(helper, purex, 7, ModItems.icf_pellet_empty.get(), 1);
        helper.succeed();
    }

    /** The 13-slot layout: what each slot accepts, and what automation may reach. */
    private static void purexSlots(GameTestHelper helper) {
        Fluids.init();
        var pos = new BlockPos(1, 1, 1);
        TileEntityMachinePUREX purex = placePurex(helper, pos);
        purex.purexModule.recipe = "purex.zirnoxnu";

        var battery = new ItemStack(
                ModBatteryItems.PACKS.get(ItemBatteryPack.EnumBatteryPack.BATTERY_LEAD).get());
        var blueprint = new ItemStack(ModMachineItems.blueprint_plate.get());
        var upgrade = new ItemStack(ModUpgradeItems.upgrade_speed_3.get());
        var waste = new ItemStack(ModZirnoxItems.waste(ZirnoxFuel.NATURAL_URANIUM));
        var junk = new ItemStack(Items.STONE);

        helper.assertTrue(purex.isItemValidForSlot(0, battery) && !purex.isItemValidForSlot(0, junk), "Slot 0 takes batteries only");
        helper.assertTrue(purex.isItemValidForSlot(1, blueprint) && !purex.isItemValidForSlot(1, junk), "Slot 1 takes blueprints only");
        helper.assertTrue(purex.isItemValidForSlot(2, upgrade) && !purex.isItemValidForSlot(2, junk), "Slot 2 takes upgrades only");
        helper.assertTrue(purex.isItemValidForSlot(4, waste) && !purex.isItemValidForSlot(4, junk),
                "Slot 4 takes the selected recipe's ingredients only");

        int[] faceSlots = purex.getSlotsForFace(Direction.NORTH);
        helper.assertTrue(faceSlots.length == 9 && faceSlots[0] == 4 && faceSlots[8] == 12,
                "Automation must see slots 4..12");
        helper.assertTrue(purex.canPlaceItemThroughFace(4, waste, Direction.NORTH)
                        && !purex.canPlaceItemThroughFace(7, waste, Direction.NORTH),
                "Automation may only insert into the item inputs");
        helper.assertTrue(purex.canTakeItemThroughFace(7, waste, Direction.NORTH),
                "Automation must be able to pull the outputs");

        // an unusable item in an input slot must be extractable again, or it would deadlock the machine
        purex.inventory.setStackInSlot(5, junk.copy());
        helper.assertTrue(purex.canTakeItemThroughFace(5, junk, Direction.NORTH),
                "A clogged input slot must be extractable");
        helper.succeed();
    }

    /** The menu layout: the original slot count and coordinates. */
    private static void purexMenu(GameTestHelper helper) {
        Fluids.init();
        var pos = new BlockPos(1, 1, 1);
        TileEntityMachinePUREX purex = placePurex(helper, pos);
        var player = GameTestHelpers.mockPlayer(helper, GameType.SURVIVAL);
        var menu = new ContainerMachinePUREX(0, player.getInventory(), purex);

        helper.assertTrue(menu.slots.size() == 13 + 36, "PUREX menu must have 13 machine slots + the player inventory");
        assertSlot(helper, menu, 0, 152, 81);
        assertSlot(helper, menu, 1, 35, 126);
        assertSlot(helper, menu, 2, 152, 108);
        assertSlot(helper, menu, 3, 152, 126);
        assertSlot(helper, menu, 4, 8, 90);
        assertSlot(helper, menu, 6, 44, 90);
        assertSlot(helper, menu, 7, 80, 36);
        assertSlot(helper, menu, 12, 98, 72);
        helper.assertFalse(menu.slots.get(7).mayPlace(new ItemStack(Items.STONE)),
                "PUREX output slots must be take-only");
        helper.succeed();
    }

    /** The 5×5 footprint and the ring of 20 network ports around it, built through the real placement path. */
    private static void purexLayout(GameTestHelper helper) {
        Fluids.init();
        var block = ModMachineBlocks.machine_purex.get();
        var clicked = new BlockPos(4, 1, 2);
        // setPlacedBy resolves the facing from the placer's yaw (0 maps to NORTH) and puts the core `offset`
        // blocks along it: NORTH with offset 2 gives two blocks +Z from the clicked cell.
        var core = clicked.offset(0, 0, 2);
        var player = GameTestHelpers.mockPlayer(helper, GameType.SURVIVAL);
        player.setYRot(0F);
        helper.setBlock(clicked, block.defaultBlockState());
        block.setPlacedBy(helper.getLevel(), helper.absolutePos(clicked), block.defaultBlockState(), player,
                new ItemStack(block));

        TileEntityMachinePUREX purex = GameTestHelpers.blockEntity(helper, core, TileEntityMachinePUREX.class);
        helper.assertTrue(purex != null, "PUREX controller setup failed");

        int cells = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (helper.getBlockState(core.offset(dx, 0, dz)).getBlock() == block) cells++;
            }
        }
        helper.assertTrue(cells == 25, "The PUREX footprint must fill 5x5 cells, found " + cells);

        helper.assertTrue(purex.getConPos().length == 20, "PUREX must expose 20 network ports");
        var eastEdge = helper.absolutePos(core.offset(2, 0, 0));
        helper.assertTrue(block.canConnect(helper.getLevel(), eastEdge, ForgeDirection.EAST),
                "The east edge cell must accept a connection outward");
        helper.assertFalse(block.canConnect(helper.getLevel(), eastEdge, ForgeDirection.WEST),
                "An edge cell must not connect back into the machine");
        helper.succeed();
    }

    private static TileEntityMachinePUREX placePurex(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, Blocks.AIR.defaultBlockState());
        helper.setBlock(pos, ModMachineBlocks.machine_purex.get().defaultBlockState());
        return GameTestHelpers.blockEntity(helper, pos, TileEntityMachinePUREX.class);
    }

    private static void tick(GameTestHelper helper, BlockPos pos, TileEntityMachinePUREX purex) {
        TileEntityMachinePUREX.serverTick(helper.getLevel(), helper.absolutePos(pos), purex.getBlockState(), purex);
    }

    private static void assertOutput(GameTestHelper helper, TileEntityMachinePUREX purex, int slot,
                                     Item item, int count) {
        var stack = purex.inventory.getStackInSlot(slot);
        helper.assertTrue(stack.is(item) && stack.getCount() == count,
                "PUREX output slot " + slot + " holds " + stack + ", expected " + count + "x " + item);
    }

    private static void zirnoxGoldenTick(GameTestHelper helper) {
        var pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, ModMachineBlocks.machine_zirnox.get().defaultBlockState());
        TileEntityReactorZirnox reactor = GameTestHelpers.blockEntity(helper, pos, TileEntityReactorZirnox.class);
        reactor.heat = 50_000;
        reactor.isOn = true;
        reactor.carbonDioxide.setFill(14_000);
        reactor.water.setFill(32_000);
        reactor.inventory.setStackInSlot(0, new ItemStack(ModZirnoxItems.active(ZirnoxFuel.NATURAL_URANIUM)));
        TileEntityReactorZirnox.serverTick(helper.getLevel(), helper.absolutePos(pos), reactor.getBlockState(), reactor);
        helper.assertTrue(reactor.pressure == 71_776, "ZIRNOX pressure formula regressed");
        // 1.7.10 factor 25 * 7.5: (50,030 - 10,256) / 100,000 * 187.5 = 74.6 -> 74 mB per tick
        helper.assertTrue(reactor.steam.getFill() == 74 && reactor.water.getFill() == 31_926,
                "ZIRNOX steam conversion regressed: steam " + reactor.steam.getFill() + ", water " + reactor.water.getFill());
        helper.assertTrue(reactor.heat == 46_440, "ZIRNOX cooling order regressed");
        helper.succeed();
    }

    /**
     * The blowtorch's fuel contract: a pristine torch is FULL (upstream filled its NBT lazily on first
     * read), a weld costs gas even in creative, and an emptied torch stays empty rather than reading as
     * full again through the absent component.
     */
    /**
     * Every fluid must have a real {@code hbmfluid.*} name, not the title-cased id.
     *
     * <p>The two are indistinguishable for the 39 fluids whose name happens to match their id, so a spot check on
     * {@code DEUTERIUM} passes either way. The guard is that the key <b>resolves at all</b>, plus a handful of
     * fluids whose real name is nothing like the id.
     */
    /**
     * Every registered {@code hbm:} item must have a lang entry: an item whose name renders as
     * {@code item.hbm.foo} is shipped-looking but unfinished, and nothing else catches it.
     */
    private static void langCoverage(GameTestHelper helper) {
        List<String> missing = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            Identifier id =
                    BuiltInRegistries.ITEM.getKey(item);
            if (id == null || !Constants.MOD_ID.equals(id.getNamespace())) continue;
            // The EFFECTIVE name, not the key: the autogen material items and the fluid containers
            // build their name in getName() and legitimately have no lang entry of their own.
            String shown = item.getName(item.getDefaultInstance()).getString();
            if (shown.equals(item.getDescriptionId())) missing.add(id.getPath());
        }
        Collections.sort(missing);
        helper.assertTrue(missing.isEmpty(),
                missing.size() + " hbm items have no lang entry: " + missing);
        helper.succeed();
    }

    /**
     * Every fluid's droplet sprite is the shared art plus that fluid's own key, and no two fluids name
     * the same sprite.
     *
     * <p>Two places must agree on that id and neither can see the other: {@link com.hbm.client.FluidSprites}
     * mints it while the atlas is stitched (the fluid's key is the remap's permutation name), and a screen asks
     * {@link com.hbm.inventory.fluid.FluidType#getIconSprite()} for it at draw time. If the shapes differ, every
     * lookup quietly returns the missing-texture sprite on a client with nothing logged. The client class cannot
     * be named here (loading it on a dedicated server pulls in {@code GuiGraphicsExtractor}), so the test pins
     * the shape both sides build.
     */
    private static void enumMultiTabVariants(GameTestHelper helper) {
        List<ItemStack> shown = new ArrayList<>();
        for (var entry : ModTabs.CONTENTS.entrySet()) {
            for (var item : entry.getValue()) {
                if (ModTabs.shouldDisplay(entry.getKey(), item.get())) {
                    shown.add(new ItemStack(item.get()));
                }
            }
        }
        ModTabs.STACK_CONTENTS.values()
                .forEach(list -> list.forEach(supplier -> shown.addAll(supplier.get())));
        for (Item item : BuiltInRegistries.ITEM) {
            if (!(item instanceof ItemEnumMulti family)) continue;
            boolean anywhere = shown.stream().anyMatch(stack -> stack.is(item));
            if (!anywhere) continue;
            for (Enum<?> variant : family.theEnum.getEnumConstants()) {
                ItemStack wanted = family.of(variant);
                helper.assertTrue(
                        shown.stream().anyMatch(stack -> ItemStacks.sameItemAndData(stack, wanted)),
                        BuiltInRegistries.ITEM.getKey(item) + " is in a creative tab "
                                + "but its " + variant.name().toLowerCase(Locale.US) + " variant is not");
            }
        }
        helper.succeed();
    }

    private static void fluidDropletSprites(GameTestHelper helper) {
        Map<String, String> bySprite = new HashMap<>();
        int checked = 0;
        for (FluidType fluid : Fluids.getAll()) {
            // a placed fluid that stands for a network fluid shows that fluid's droplet
            if (Fluids.kindOf(fluid) != fluid) continue;
            checked++;
            String sprite = fluid.getIconSprite().toString();
            // in the fluid's own namespace (an addon fluid gets its own droplet, minted by FluidSprites.install(ns))
            String expected = fluid.getNamespace() + ":"
                    + FluidType.ICON_ART + "_" + fluid.getKey();
            helper.assertTrue(sprite.equals(expected),
                    "Fluid " + fluid.getName() + " must name the droplet " + expected + ", names " + sprite);
            String clash = bySprite.put(sprite, fluid.getName());
            helper.assertTrue(clash == null,
                    "Fluids " + clash + " and " + fluid.getName() + " both name the droplet " + sprite);
        }
        helper.assertTrue(bySprite.size() == checked,
                "Every fluid must have its own droplet, " + bySprite.size() + " for " + checked + " fluids");
        helper.succeed();
    }

    private static void fluidDisplayNames(GameTestHelper helper) {
        for (FluidType type : Fluids.getAll()) {
            String key = type.getTranslationKey();
            String shown = type.getDisplayNameString();
            helper.assertTrue(!shown.equals(key),
                    "Fluid " + type.getName() + " has no lang entry - shows the raw key " + key);
            helper.assertTrue(!shown.isEmpty(), "Fluid " + type.getName() + " has an empty display name");
        }

        // Fluids whose real name is not a title-cased id. If a call site ever falls back to the id
        // again, these are the ones that catch it.
        record Named(FluidType type, String expected) {}
        Named[] cases = {
                new Named(Fluids.OIL, "Crude Oil"),
                new Named(Fluids.HEAVYOIL, "Heavy Oil"),
                new Named(Fluids.SMEAR, "Industrial Oil"),
                new Named(Fluids.GAS, "Natural Gas"),
                new Named(Fluids.WATZ, "Poisonous Mud"),
                new Named(Fluids.UF6, "Uranium Hexafluoride"),
                new Named(Fluids.HOTSTEAM, "Dense Steam"),
        };
        for (Named c : cases) {
            helper.assertTrue(c.expected().equals(c.type().getDisplayNameString()),
                    "Fluid " + c.type().getName() + " should display as '" + c.expected()
                            + "' but shows '" + c.type().getDisplayNameString() + "'");
        }
        helper.succeed();
    }

    private static void blowtorchFuel(GameTestHelper helper) {
        var torch = ModToolItems.blowtorch.get();
        var stack = new ItemStack(torch);
        helper.assertTrue(torch.getFill(stack) == ItemBlowtorch.MAX_FILL,
                "A fresh blowtorch must be full, was " + torch.getFill(stack));

        torch.setFill(stack, ItemBlowtorch.COST);
        helper.assertTrue(torch.getFill(stack) == ItemBlowtorch.COST,
                "Blowtorch fill did not round-trip");

        torch.setFill(stack, 0);
        helper.assertTrue(torch.getFill(stack) == 0,
                "An emptied blowtorch must stay empty, read " + torch.getFill(stack));

        // Welding a raw fusion component consumes exactly one charge and swaps the block.
        var cell = new BlockPos(1, 1, 1);
        helper.setBlock(cell, ModMachineBlocks.fusion_component.get().defaultBlockState());
        var full = new ItemStack(torch);
        var player = GameTestHelpers.mockPlayer(helper, GameType.CREATIVE);
        // The conversion also wants a steel cast plate; hand the player one.
        player.getInventory().add(new ItemStack(
                ModAutogenItems.get(MaterialShapes.CASTPLATE,
                        Mats.MAT_STEEL)));

        boolean welded = ModMachineBlocks.fusion_component.get().onScrew(helper.getLevel(), player,
                helper.absolutePos(cell), Direction.UP,
                Vec3.ZERO, InteractionHand.MAIN_HAND,
                IToolable.ToolType.TORCH);
        helper.assertTrue(welded, "Blowtorch failed to weld a raw fusion component");
        helper.assertTrue(helper.getBlockState(cell).getBlock() == ModMachineBlocks.fusion_component_bscco_welded.get(),
                "Welded component did not become the BSCCO coil");

        torch.setFill(full, torch.getFill(full) - ItemBlowtorch.COST);
        helper.assertTrue(torch.getFill(full) == ItemBlowtorch.MAX_FILL
                        - ItemBlowtorch.COST,
                "A weld must cost exactly one charge, left " + torch.getFill(full));
        helper.succeed();
    }

    /**
     * A multiblock's menu range must reach every cell of its own structure. The menu binds to the CORE,
     * but the player stands at whatever cell they clicked, so measuring vanilla's interaction range to
     * the core locks you out of a big machine while you are pressed against it.
     *
     * <p>Checks all three axes: the horizontal footprint alone would miss the tall machines (coker 22 high over a
     * 1-block footprint, gas flare, oil well).
     */
    /** 1.7 fills the same boxes its placement highlight outlines, so a machine with several boxes occupies exactly them. */
    private static void multiblockCellsMatchOutline(GameTestHelper helper) {
        // 1.7 MachineChungus.fillSpace sets one more block above the front, outside its highlight.
        Map<Block, Integer> extras = Map.of(ModPowerGenBlocks.MACHINE_CHUNGUS.get(), 1);
        List<String> wrong = new ArrayList<>();
        BlockPos core = helper.absolutePos(new BlockPos(1, 1, 1));
        for (Block block : BuiltInRegistries.BLOCK) {
            if (!(block instanceof BlockMultiblockCore machine)) continue;
            int[][] boxes = machine.getAllDimensions();
            boolean plain = boxes.length > 1;
            for (int[] box : boxes) plain &= box.length == 6;
            if (!plain) continue;
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                Set<BlockPos> outlined = new HashSet<>();
                for (int[] box : boxes) MultiblockHandlerXR.visitBox(core, box, facing, (pos, toward) -> outlined.add(pos.immutable()));
                Set<BlockPos> cells = new HashSet<>();
                machine.visitPlacedCells(helper.getLevel(), core, facing, (pos, mask) -> cells.add(pos.immutable()));
                if (outlined.equals(cells)) continue;
                Set<BlockPos> missing = new HashSet<>(outlined);
                missing.removeAll(cells);
                cells.removeAll(outlined);
                if (missing.isEmpty() && cells.size() == extras.getOrDefault(block, 0)) continue;
                wrong.add(BuiltInRegistries.BLOCK.getKey(block) + " " + facing + ": " + missing.size() + " outlined but not occupied, "
                        + cells.size() + " occupied but not outlined");
            }
        }
        helper.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
        helper.succeed();
    }

    private static void multiblockInteractionRange(GameTestHelper helper) {
        // Every multiblock must be usable from any cell it occupies, plus a player's reach.
        // Mixed while the migration runs: a folded core answers its own range, a dummyable the old one.
        record Case(String name, double rangeSq, int[] dimensions) {}
        var cases = new Case[]{
                new Case("fusion_torus", ModMachineBlocks.fusion_torus.get().getInteractionRangeSq(),
                        ModMachineBlocks.fusion_torus.get().getDimensions()),
                new Case("watz", ModMachineBlocks.watz.get().getInteractionRangeSq(),
                        ModMachineBlocks.watz.get().getDimensions()),
                new Case("coker", ModMachineBlocks.machine_coker.get().getInteractionRangeSq(),
                        ModMachineBlocks.machine_coker.get().getDimensions()),
                new Case("gas flare", ModMachineBlocks.machine_flare.get().getInteractionRangeSq(),
                        ModMachineBlocks.machine_flare.get().getDimensions()),
                new Case("oil well", ModMachineBlocks.machine_well.get().getInteractionRangeSq(),
                        ModMachineBlocks.machine_well.get().getDimensions()),
                new Case("fracking tower", ModMachineBlocks.machine_fracking_tower.get().getInteractionRangeSq(),
                        ModMachineBlocks.machine_fracking_tower.get().getDimensions()),
                new Case("assembly machine", ModMachineBlocks.machine_assembly_machine.get().getInteractionRangeSq(),
                        ModMachineBlocks.machine_assembly_machine.get().getDimensions()),
        };
        for (Case c : cases) {
            int[] dim = c.dimensions();
            double y = Math.max(dim[0], dim[1]);
            double z = Math.max(dim[2], dim[3]);
            double x = Math.max(dim[4], dim[5]);
            double corner = Math.sqrt(x * x + y * y + z * z);
            double range = Math.sqrt(c.rangeSq());
            helper.assertTrue(range >= corner + 4D,
                    c.name() + " range " + Math.round(range) + " must clear its furthest cell ("
                            + Math.round(corner) + ") plus reach");
        }

        // The tall machines are the ones a horizontal-only radius silently misses.
        double coker = Math.sqrt(ModMachineBlocks.machine_coker.get().getInteractionRangeSq());
        helper.assertTrue(coker > 22D,
                "The coker is 22 blocks tall; its range must exceed that, was " + Math.round(coker));

        // And the live predicate must agree, at the torus's edge and at the top of a tall machine.
        var core = new BlockPos(8, 1, 8);
        var torus = ModMachineBlocks.fusion_torus.get();
        FoldedTestSupport.assemble(helper, torus, core);

        var player = GameTestHelpers.mockPlayer(helper, GameType.SURVIVAL);
        var absCore = helper.absolutePos(core);
        player.setPos(absCore.getX() + 8.5D, absCore.getY(), absCore.getZ() + 0.5D);
        helper.assertTrue(BlockMultiblockCore.isWithinInteractionRange(helper.getLevel(), absCore, player),
                "A player at the torus's edge must be able to use it");

        player.setPos(absCore.getX() + 64.5D, absCore.getY(), absCore.getZ() + 0.5D);
        helper.assertFalse(BlockMultiblockCore.isWithinInteractionRange(helper.getLevel(), absCore, player),
                "The range must still cut off at distance");

        // The fracking tower is the case a dimensions-derived radius cannot cover: getDimensions says
        // three and the derrick is twenty-four tall. The reach comes off the baked footprint instead.
        var towerCore = new BlockPos(2, 1, 2);
        var tower = ModMachineBlocks.machine_fracking_tower.get();
        FoldedTestSupport.assemble(helper, tower, towerCore);
        var absTower = helper.absolutePos(towerCore);

        helper.assertTrue(Math.sqrt(tower.getInteractionRangeSq()) > 20D,
                "The tower's reach must come from its baked footprint, not its declared dimensions");

        // Standing at the crown, 20 blocks up the derrick.
        player.setPos(absTower.getX() + 0.5D, absTower.getY() + 20D, absTower.getZ() + 0.5D);
        helper.assertTrue(BlockMultiblockCore.isWithinInteractionRange(helper.getLevel(), absTower, player),
                "A player on top of the fracking tower must be able to use it");

        // But standing 20 blocks up in open air well to the side must not count.
        player.setPos(absTower.getX() + 40.5D, absTower.getY() + 20D, absTower.getZ() + 0.5D);
        helper.assertFalse(BlockMultiblockCore.isWithinInteractionRange(helper.getLevel(), absTower, player),
                "Being high up near nothing must not grant access");
        helper.succeed();
    }

    /** The long/short metadata families, byproduct amounts, and neutron-contamination input gate. */
    private static void storageDrumRecipes(GameTestHelper helper) {
        Fluids.init();
        StorageDrumRecipes.registerRecipes();
        helper.assertTrue(StorageDrumRecipes.getAll().size() == 32,
                "Storage drum available recipe count regressed");

        var input = ModStorageDrumItems.make(
                ModStorageDrumItems.nuclear_waste_short.get(),
                ItemWasteStorage.ShortWasteClass.PLUTONIUM240.ordinal(), 1);
        var output = StorageDrumRecipes.getOutput(input);
        var waste = StorageDrumRecipes.getWaste(input);
        helper.assertTrue(output != null
                        && ModStorageDrumItems.nuclear_waste_short_depleted.is(output.getItem())
                        && ((ItemWasteStorage) output.getItem()).variant(output)
                                == ItemWasteStorage.ShortWasteClass.PLUTONIUM240.ordinal(),
                "Short-waste transformation lost its subtype");
        // 1.7 VersatileConfig.getShortDecayChance: 15 min (the 1.12.2 table had 3 h)
        helper.assertTrue(waste != null && waste[0] == 18_000 && waste[1] == 350 && waste[2] == 1_000,
                "Short-waste liquid/gas output regressed");

        var longTinyInput = ModStorageDrumItems.make(
                ModStorageDrumItems.nuclear_waste_long_tiny.get(),
                ItemWasteStorage.LongWasteClass.URANIUM233.ordinal(), 1);
        var longTinyOutput = StorageDrumRecipes.getOutput(longTinyInput);
        var longTinyWaste = StorageDrumRecipes.getWaste(longTinyInput);
        helper.assertTrue(longTinyOutput != null
                        && ModStorageDrumItems.nuclear_waste_long_depleted_tiny.is(longTinyOutput.getItem())
                        && ((ItemWasteStorage) longTinyOutput.getItem()).variant(longTinyOutput)
                                == ItemWasteStorage.LongWasteClass.URANIUM233.ordinal()
                        && longTinyWaste != null && longTinyWaste[0] == 21_600
                        && longTinyWaste[1] == 0 && longTinyWaste[2] == 5,
                "Long-tiny waste must scale liquid and gas by 0.1");

        var shortTinyInput = ModStorageDrumItems.make(
                ModStorageDrumItems.nuclear_waste_short_tiny.get(),
                ItemWasteStorage.ShortWasteClass.PLUTONIUM240.ordinal(), 1);
        var shortTinyWaste = StorageDrumRecipes.getWaste(shortTinyInput);
        helper.assertTrue(shortTinyWaste != null && shortTinyWaste[0] == 1_800
                        && shortTinyWaste[1] == 35 && shortTinyWaste[2] == 100,
                "Short-tiny waste must scale liquid and gas by 0.1");

        // 1.7 TileEntityStorageDrum looks short waste up with ItemWasteLong.rectify (meta % 5, five long classes), so
        // the last three short classes wrap: Pu-241 -> U-235 (0/100), Am-242 -> U-233 (50/100), Sa-326 -> Np-237
        // (150/500); tiny waste a tenth of that.
        int[][] wrapped = {{5, 0, 100}, {6, 50, 100}, {7, 150, 500}};
        for (int[] w : wrapped) {
            for (boolean tiny : new boolean[]{false, true}) {
                var stack = ModStorageDrumItems.make(tiny
                        ? ModStorageDrumItems.nuclear_waste_short_tiny.get()
                        : ModStorageDrumItems.nuclear_waste_short.get(), w[0], 1);
                var out = StorageDrumRecipes.getWaste(stack);
                int div = tiny ? 10 : 1;
                helper.assertTrue(out != null && out[1] == w[1] / div && out[2] == w[2] / div,
                        "Short waste class " + w[0] + (tiny ? " (tiny)" : "") + " must release 1.7's wrapped "
                                + w[1] / div + "/" + w[2] / div + ", got "
                                + (out == null ? "none" : out[1] + "/" + out[2]));
            }
        }

        // 1.7 TileEntityStorageDrum: Au-198 decays into the mercury droplet (ingot_mercury = hbm:nugget_mercury) at
        // shortChance / 20, the Pb-209 / Sr-90 ingots, nuggets and powder into bismuth / zirconium.
        var au = StorageDrumRecipes.getOutput(
                new ItemStack(ModItems.ingot_au198.get()));
        var auWaste = StorageDrumRecipes.getWaste(
                new ItemStack(ModItems.ingot_au198.get()));
        helper.assertTrue(au != null && au.getItem() == ModItems.nugget_mercury.get()
                        && auWaste != null && auWaste[0] == 900 && auWaste[1] == 0 && auWaste[2] == 0,
                "Au-198 must decay into the mercury droplet at 1.7's 900-tick chance");
        var sr = StorageDrumRecipes.getWaste(
                new ItemStack(ModItems.nugget_sr90.get()));
        helper.assertTrue(sr != null && sr[0] == 360, "Sr-90 nugget must decay at shortChance / 50");

        var contaminated = new ItemStack(Items.IRON_INGOT);
        ContaminationUtil.neutronActivateItem(contaminated, 1F, 1F);
        helper.assertTrue(ContaminationUtil.isContaminated(contaminated),
                "Neutron-contaminated items must remain valid drum inputs");
        helper.succeed();
    }

    /** The original six-by-six ring's 24 slots and player-inventory coordinates. */
    private static void storageDrumMenu(GameTestHelper helper) {
        var pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, ModMachineBlocks.machine_storage_drum.get().defaultBlockState());
        var drum = GameTestHelpers.blockEntity(helper, pos,
                TileEntityStorageDrum.class);
        var player = GameTestHelpers.mockPlayer(helper, GameType.SURVIVAL);
        var menu = new ContainerStorageDrum(0, player.getInventory(), drum);
        helper.assertTrue(menu.slots.size() == 60, "Storage drum menu must have 24 + 36 slots");
        int[][] expected = {
                {71, 24}, {89, 24},
                {53, 42}, {71, 42}, {89, 42}, {107, 42},
                {35, 60}, {53, 60}, {71, 60}, {89, 60}, {107, 60}, {125, 60},
                {35, 78}, {53, 78}, {71, 78}, {89, 78}, {107, 78}, {125, 78},
                {53, 96}, {71, 96}, {89, 96}, {107, 96},
                {71, 114}, {89, 114}
        };
        for (int i = 0; i < expected.length; i++) assertSlot(helper, menu, i, expected[i][0], expected[i][1]);
        helper.assertTrue(drum.getSlotsForFace(Direction.UP).length == 24,
                "All storage drum slots must be sided-accessible");
        helper.assertTrue(drum.liquid.getMaxFill() == 16_000 && drum.gas.getMaxFill() == 16_000,
                "Storage drum tank capacity regressed");
        helper.succeed();
    }

    /** Powered condenser conversion needs 95% of 10 HE per mB and consumes the full amount, down to zero. */
    private static void poweredCondenserConversion(GameTestHelper helper) {
        Fluids.init();
        var pos = new BlockPos(1, 1, 1);
        var state = ModMachineBlocks.machine_condenser_powered.get().defaultBlockState();
        helper.setBlock(pos, state);
        var condenser = GameTestHelpers.blockEntity(helper, pos,
                TileEntityCondenserPowered.class);
        condenser.input.setFill(100);
        condenser.power = 949;
        TileEntityCondenserPowered.serverTick(helper.getLevel(), helper.absolutePos(pos),
                state, condenser);
        helper.assertTrue(condenser.input.getFill() == 100 && condenser.output.getFill() == 0,
                "Powered condenser must be energy-gated");
        condenser.power = 950;
        TileEntityCondenserPowered.serverTick(helper.getLevel(), helper.absolutePos(pos),
                state, condenser);
        helper.assertTrue(condenser.input.getFill() == 0 && condenser.output.getFill() == 100
                        && condenser.power == 0 && condenser.waterTimer == 20,
                "Powered condenser must convert 1:1 at 10 HE per mB");
        helper.succeed();
    }

    /** The six anchored fluid/power positions are the legacy powered-condenser ports. */
    private static void poweredCondenserPorts(GameTestHelper helper) {
        var pos = new BlockPos(1, 1, 1);
        var state = ModMachineBlocks.machine_condenser_powered.get().defaultBlockState();
        helper.setBlock(pos, state);
        var condenser = GameTestHelpers.blockEntity(helper, pos,
                TileEntityCondenserPowered.class);
        var ports = condenser.getConPos();
        helper.assertTrue(ports.length == 6, "Powered condenser must expose six ports");
        helper.assertTrue(ports[0].getPos().equals(helper.absolutePos(pos).offset(4, 1, 0))
                        && ports[0].getDir() == ForgeDirection.EAST,
                "Powered condenser lateral port geometry regressed");
        helper.assertTrue(ports[2].getPos().equals(helper.absolutePos(pos).offset(-1, 1, -2))
                        && ports[2].getDir() == ForgeDirection.NORTH,
                "Powered condenser front port geometry regressed");
        helper.succeed();
    }

    private static void combinationRecipes(GameTestHelper helper) {
        var recipes = CombinationRecipes.getRecipes();
        helper.assertTrue(recipes.size() == 20, "Expected 20 feasible combination recipes, found " + recipes.size());
        var coal = CombinationRecipes.getOutput(
                new ItemStack(Items.COAL));
        helper.assertTrue(coal != null && coal.itemOutput().is(ModOilItems.coke(
                        ItemEnums.EnumCokeType.COAL))
                        && coal.fluidOutput().type == Fluids.COALCREOSOTE
                        && coal.fluidOutput().fill == 100,
                "Coal must produce coal coke and 100 mB of coal creosote");
        helper.assertTrue(CombinationRecipes.getOutput(
                new ItemStack(Items.DIAMOND)) == null,
                "Unregistered items must not match a combination recipe");
        helper.succeed();
    }

    private static void combinationTick(GameTestHelper helper) {
        var pos = new BlockPos(1, 1, 1);
        var block = ModMachineBlocks.machine_furnace_combination.get();
        helper.setBlock(pos, block.defaultBlockState());
        var furnace = GameTestHelpers.blockEntity(helper, pos,
                TileEntityFurnaceCombination.class);
        furnace.inventory.setStackInSlot(0, new ItemStack(Items.COAL));
        furnace.heat = 200;
        furnace.progress = TileEntityFurnaceCombination.processTime - 1;
        TileEntityFurnaceCombination.serverTick(helper.getLevel(),
                helper.absolutePos(pos), furnace.getBlockState(), furnace);
        helper.assertTrue(furnace.inventory.getStackInSlot(0).isEmpty(), "A completed cycle must consume one input");
        helper.assertTrue(furnace.inventory.getStackInSlot(1).is(ModOilItems.coke(
                ItemEnums.EnumCokeType.COAL)), "A completed cycle must write the item output");
        helper.assertTrue(furnace.tank.getTankType() == Fluids.COALCREOSOTE
                        && furnace.tank.getFill() == 100, "A completed cycle must write its fluid byproduct");
        helper.succeed();
    }

    private static void combinationMenu(GameTestHelper helper) {
        var pos = new BlockPos(1, 1, 1);
        var block = ModMachineBlocks.machine_furnace_combination.get();
        helper.setBlock(pos, block.defaultBlockState());
        var furnace = GameTestHelpers.blockEntity(helper, pos,
                TileEntityFurnaceCombination.class);
        var player = GameTestHelpers.mockPlayer(helper, GameType.SURVIVAL);
        var menu = new ContainerFurnaceCombination(0, player.getInventory(), furnace);
        helper.assertTrue(menu.slots.size() == 40, "Combination furnace menu must have 4 machine slots + 36 player slots");
        assertSlot(helper, menu, 0, 26, 36);
        assertSlot(helper, menu, 1, 89, 36);
        assertSlot(helper, menu, 2, 136, 18);
        assertSlot(helper, menu, 3, 136, 54);
        helper.assertFalse(menu.slots.get(1).mayPlace(new ItemStack(Items.STONE)),
                "The item output must be take-only");
        helper.assertFalse(menu.slots.get(3).mayPlace(new ItemStack(Items.BUCKET)),
                "The filled-container output must be take-only");
        helper.assertFalse(furnace.isItemValidForSlot(3,
                        new ItemStack(Items.STONE)),
                "The filled-container output must reject direct insertion");
        helper.succeed();
    }

    /** The fuel cycles must be registered, or they are dead data until the torus asks for them. */
    private static void fusionRecipes(GameTestHelper helper) {
        var set = FusionRecipes.INSTANCE;
        set.registerRecipes();
        helper.assertTrue(set.recipeOrderedList.size() == 10,
                "Expected 10 fusion fuel cycles, found " + set.recipeOrderedList.size());

        var dd = set.getRecipe("fus.dd");
        helper.assertTrue(dd instanceof FusionRecipe, "fus.dd must be a FusionRecipe");
        var fusion = (FusionRecipe) dd;
        helper.assertTrue(fusion.ignitionTemp == 750_000L, "D-D ignition must be 750k, was " + fusion.ignitionTemp);
        helper.assertTrue(fusion.outputTemp == 1_000_000L, "D-D output must be 1M, was " + fusion.outputTemp);

        // maxInput drives the creative klystron, so it must be the largest ignition of the set.
        long highest = 0;
        for (var recipe : set.recipeOrderedList) {
            if (recipe instanceof FusionRecipe f) highest = Math.max(highest, f.ignitionTemp);
        }
        helper.assertTrue(set.maxInput == highest && highest == 10_000_000L,
                "maxInput must be the highest ignition (10M), was " + set.maxInput);
        helper.succeed();
    }

    /**
     * 1.7 connects the forge on its sides, 13 blocks from a torus core: a south-facing forge takes the beam from the west
     * (getRotation(UP) is clockwise) and sends it east.
     * D-D with one receiver is 1,000,000 TU; the forge passes on ceil(0.75 x that) = 750,000.
     */
    private static void fusionPlasmaForgeBeam(GameTestHelper helper) {
        BlockPos torusCore = new BlockPos(9, 1, 9);
        FoldedTestSupport.assemble(helper, ModMachineBlocks.fusion_torus.get(), torusCore);
        FoldedTestSupport.assemble(helper, ModMachineBlocks.fusion_klystron_creative.get(), new BlockPos(9, 1, 21), Direction.SOUTH);
        BlockPos forgeCore = new BlockPos(22, 1, 9);
        FoldedTestSupport.assemble(helper, ModMachineBlocks.fusion_plasma_forge.get(), forgeCore, Direction.SOUTH);
        BlockPos boilerCore = new BlockPos(32, 1, 9);
        FoldedTestSupport.assemble(helper, ModMachineBlocks.fusion_boiler.get(), boilerCore, Direction.EAST);

        TileEntityFusionTorus torus = GameTestHelpers.blockEntity(helper, torusCore, TileEntityFusionTorus.class);
        FusionRecipes.INSTANCE.registerRecipes();
        torus.fusionModule.recipe = "fus.dd";
        torus.fusionModule.setupTanks(torus.fusionModule.getRecipe());
        torus.tanks[0].setFill(torus.tanks[0].getMaxFill());
        torus.power = torus.getMaxPower();
        torus.coolantTanks[0].setFill(torus.coolantTanks[0].getMaxFill());
        torus.temperature = TileEntityCooledBase.temperature_target;

        TileEntityFusionPlasmaForge forge = GameTestHelpers.blockEntity(helper, forgeCore, TileEntityFusionPlasmaForge.class);
        TileEntityFusionBoiler boiler = GameTestHelpers.blockEntity(helper, boilerCore, TileEntityFusionBoiler.class);
        boiler.tanks[0].setFill(boiler.tanks[0].getMaxFill());
        helper.succeedWhen(() -> {
            helper.assertTrue(forge.plasmaEnergySync == 1_000_000L, "forge plasma " + forge.plasmaEnergySync);
            helper.assertTrue(forge.connected, "forge sees the boiler on its far side");
            helper.assertTrue(boiler.plasmaEnergySync() == 750_000L, "boiler plasma " + boiler.plasmaEnergySync());
        });
    }

    /**
     * The chain end to end: a creative klystron lights a torus, and the torus pushes plasma into a
     * boiler that turns water into superheated steam. This is the whole point of the fusion family -
     * each machine on its own proves nothing.
     */
    private static void fusionChain(GameTestHelper helper) {
        var torusCore = new BlockPos(9, 1, 9);
        var torus = ModMachineBlocks.fusion_torus.get();
        FoldedTestSupport.assemble(helper, torus, torusCore);
        var torusTe = GameTestHelpers.blockEntity(helper, torusCore,
                TileEntityFusionTorus.class);
        helper.assertTrue(torusTe != null, "Torus setup failed");

        // Pick a cycle and stock it: D-D burns deuterium alone.
        FusionRecipes.INSTANCE.registerRecipes();
        torusTe.fusionModule.recipe = "fus.dd";
        torusTe.fusionModule.setupTanks(torusTe.fusionModule.getRecipe());
        torusTe.tanks[0].setFill(torusTe.tanks[0].getMaxFill());
        torusTe.power = torusTe.getMaxPower();
        torusTe.coolantTanks[0].setFill(torusTe.coolantTanks[0].getMaxFill());
        // Chill it below the operating threshold; otherwise it spends the test warming up.
        torusTe.temperature = TileEntityCooledBase.temperature_target;

        // The klystron beam is delivered straight into the torus, exactly as the network does it.
        torusTe.receiveKlystronEnergy(FusionRecipes.INSTANCE.maxInput);

        var boilerCore = new BlockPos(2, 1, 2);
        var boiler = ModMachineBlocks.fusion_boiler.get();
        FoldedTestSupport.assemble(helper, boiler, boilerCore);
        var boilerTe = GameTestHelpers.blockEntity(helper, boilerCore,
                TileEntityFusionBoiler.class);
        helper.assertTrue(boilerTe != null, "Boiler setup failed");
        boilerTe.tanks[0].setFill(boilerTe.tanks[0].getMaxFill());

        helper.assertTrue(boilerTe.receivesFusionPower(), "The boiler must take a share of the plasma");
        // One tick of a lit D-D cycle, handed over the way the torus hands it over.
        boilerTe.receiveFusionPower(1_000_000L, 0D, 1F, 0.2F, 0.2F);

        helper.assertTrue(boilerTe.tanks[1].getFill() > 0,
                "The boiler must have made superheated steam from plasma");
        helper.assertTrue(boilerTe.tanks[0].getFill() < boilerTe.tanks[0].getMaxFill(),
                "The boiler must have consumed water");

        // The collector boosts without consuming; the coupler consumes like any other receiver.
        var collector = new TileEntityFusionCollector(
                BlockPos.ZERO, ModMachineBlocks.fusion_collector.get().defaultBlockState());
        helper.assertFalse(collector.receivesFusionPower(), "The collector must not take a share of the output");
        helper.assertTrue(collector.providesCollectorBonus(), "The collector must grant the reactor its bonus");
        helper.succeed();
    }

    /**
     * Every port a fusion machine advertises must be reachable: the cell beside it has to belong to
     * that machine and accept a connection on that face. A port whose cell is buried inside the
     * machine's own mass is worse than no port, because the machine looks connectable and is not.
     */
    private static void fusionPorts(GameTestHelper helper) {
        checkPorts(helper, new BlockPos(9, 1, 9), ModMachineBlocks.fusion_torus.get(),
                te -> ((TileEntityFusionTorus) te).getConPos());
        checkPorts(helper, new BlockPos(9, 1, 27), ModMachineBlocks.fusion_plasma_forge.get(),
                te -> ((TileEntityFusionPlasmaForge) te).getConPos());
        checkPorts(helper, new BlockPos(2, 1, 2), ModMachineBlocks.fusion_klystron.get(),
                te -> ((TileEntityFusionKlystron) te).getConPos());
        checkPorts(helper, new BlockPos(2, 1, 16), ModMachineBlocks.fusion_boiler.get(),
                te -> ((TileEntityFusionBoiler) te).getConPos());
        checkPorts(helper, new BlockPos(20, 1, 2), ModMachineBlocks.fusion_mhdt.get(),
                te -> ((TileEntityFusionMHDT) te).getConPos());
        checkPorts(helper, new BlockPos(20, 1, 16), ModMachineBlocks.fusion_breeder.get(),
                te -> ((TileEntityFusionBreeder) te).getConPos());
        helper.succeed();
    }

    private static void fusionPlasmaForgeRecipes(GameTestHelper helper) {
        var recipes = PlasmaForgeRecipes.INSTANCE;
        recipes.registerRecipes();
        // 20 base recipes; +12 ICF parts (plsm.icf*) and plsm.schrabhammer make 33 of
        // the original's 34; plsm.gerald (the construction satellite) completes them; the 35th is
        // ass.fensusan (the REDD); the nine expensive-mode parts and the CMB tubes make 45;
        // plsm.bhole and plsm.sparksing (the singularities) make 47; the four DFC cores make 51.
        helper.assertTrue(recipes.recipeOrderedList.size() == 51,
                "Expected 51 plasma-forge recipes, found " + recipes.recipeOrderedList.size());
        helper.assertTrue(recipes.autoSwitchGroups.getOrDefault("autoswitch.weldPlates", List.of()).size() == 11,
                "Expected 11 welded-plate variants in the auto-switch group");

        var euphemium = (PlasmaForgeRecipe) recipes.getRecipe("plsm.plateeuphemium");
        helper.assertTrue(euphemium != null && euphemium.ignitionTemp == 1_000_000L
                        && euphemium.duration == 600 && euphemium.power == 10_000_000L
                        && euphemium.outputItem[0].getCount() == 4,
                "Euphemium plate recipe lost its legacy timing, ignition, power, or output");

        var dfcCore = (PlasmaForgeRecipe) recipes.getRecipe("plsm.dfccore");
        helper.assertTrue(dfcCore != null && dfcCore.ignitionTemp == 50_000_000L
                        && dfcCore.duration == 12_000 && dfcCore.power == 100_000_000L
                        && dfcCore.inputFluid.length == 1
                        && dfcCore.inputFluid[0].type == Fluids.STELLAR_FLUX
                        && dfcCore.inputFluid[0].fill == 12_000,
                "Dark fusion core recipe lost its legacy timing, ignition, power, or stellar flux");

        var hde = (PlasmaForgeRecipe) recipes.getRecipe("plsm.hde");
        helper.assertTrue(hde != null && hde.inputFluid.length == 1
                        && hde.inputFluid[0].type == Fluids.STELLAR_FLUX
                        && hde.inputFluid[0].fill == 4_000,
                "HDE must require 4,000 mB of stellar flux");
        helper.assertTrue(!recipes.getRecipe("plsm.weldsteel").isPooled(),
                "Feasible plasma-forge recipes must not require an unavailable blueprint pool");

        var pos = new BlockPos(1, 1, 1);
        var block = ModMachineBlocks.fusion_plasma_forge.get();
        helper.setBlock(pos, block.defaultBlockState());
        var forge = GameTestHelpers.blockEntity(helper, pos,
                TileEntityFusionPlasmaForge.class);
        forge.plasmaModule.recipe = hde.getInternalName();
        TileEntityFusionPlasmaForge.serverTick(
                helper.getLevel(), helper.absolutePos(pos), forge.getBlockState(), forge);
        helper.assertTrue(forge.maxPower == hde.power * 100L,
                "Plasma-forge capacity did not follow the selected high-power recipe");

        var weldIron = (PlasmaForgeRecipe) recipes.getRecipe("plsm.weldiron");
        forge.plasmaModule.recipe = weldIron.getInternalName();
        TileEntityFusionPlasmaForge.serverTick(
                helper.getLevel(), helper.absolutePos(pos), forge.getBlockState(), forge);
        helper.assertTrue(forge.maxPower == 100_000L,
                "Plasma-forge capacity did not decrease when switching to a lower-power recipe");
        helper.succeed();
    }

    private static void fusionPlasmaForgeMenu(GameTestHelper helper) {
        var pos = new BlockPos(1, 1, 1);
        var block = ModMachineBlocks.fusion_plasma_forge.get();
        helper.setBlock(pos, block.defaultBlockState());
        var forge = GameTestHelpers.blockEntity(helper, pos,
                TileEntityFusionPlasmaForge.class);
        var player = GameTestHelpers.mockPlayer(helper, GameType.SURVIVAL);
        var menu = new ContainerMachinePlasmaForge(0, player.getInventory(), forge);

        helper.assertTrue(menu.slots.size() == 52,
                "Plasma-forge menu must have 16 machine slots plus 36 player slots");
        helper.assertFalse(menu.slots.get(TileEntityFusionPlasmaForge.SLOT_OUTPUT)
                        .mayPlace(new ItemStack(Items.IRON_INGOT)),
                "The plasma-forge output slot must be take-only");
        var castIron = ModAutogenItems.get(
                MaterialShapes.CASTPLATE,
                Mats.MAT_IRON);
        forge.plasmaModule.recipe = "plsm.weldiron";
        helper.assertTrue(forge.isItemValidForSlot(
                        TileEntityFusionPlasmaForge.FIRST_INPUT,
                        new ItemStack(castIron)),
                "A welded-plate cast input must be accepted by the plasma-forge input area");
        helper.succeed();
    }

    private static void fusionPlasmaForgeProcessing(GameTestHelper helper) {
        var pos = new BlockPos(1, 1, 1);
        var block = ModMachineBlocks.fusion_plasma_forge.get();
        helper.setBlock(pos, block.defaultBlockState());
        var forge = GameTestHelpers.blockEntity(helper, pos,
                TileEntityFusionPlasmaForge.class);
        var castIron = ModAutogenItems.get(
                MaterialShapes.CASTPLATE,
                Mats.MAT_IRON);
        var weldedIron = ModAutogenItems.get(
                MaterialShapes.WELDEDPLATE,
                Mats.MAT_IRON);
        forge.plasmaModule.recipe = "plsm.weldiron";
        forge.power = 5_000L;
        forge.inventory.setStackInSlot(TileEntityFusionPlasmaForge.FIRST_INPUT,
                new ItemStack(castIron, 2));

        for (int tick = 0; tick < 50; tick++) forge.plasmaModule.update(1D, 1D, true,
                ItemStack.EMPTY);

        helper.assertTrue(forge.inventory.getStackInSlot(
                        TileEntityFusionPlasmaForge.SLOT_OUTPUT).is(weldedIron),
                "A complete 50-tick iron weld must produce a welded iron plate");
        helper.assertTrue(forge.inventory.getStackInSlot(
                        TileEntityFusionPlasmaForge.FIRST_INPUT).isEmpty(),
                "A completed weld must consume both cast plates");
        helper.assertTrue(forge.power == 0L,
                "The weld must consume exactly 5,000 HE over 50 ticks, left " + forge.power);
        helper.succeed();
    }

    private static void fusionBreeder(GameTestHelper helper) {
        var core = new BlockPos(2, 1, 2);
        var block = ModMachineBlocks.fusion_breeder.get();
        FoldedTestSupport.assemble(helper, block, core);

        var breeder = GameTestHelpers.blockEntity(helper, core,
                TileEntityFusionBreeder.class);
        helper.assertTrue(breeder != null, "Breeder setup failed");
        helper.assertFalse(breeder.receivesFusionPower(), "Breeder must not consume a plasma power share");

        breeder.inventory.setStackInSlot(1, new ItemStack(
                Items.GOLD_NUGGET));
        breeder.receiveFusionPower(0L, TileEntityFusionBreeder.CAPACITY + 1D,
                0F, 0F, 0F);
        helper.assertTrue(breeder.inventory.getStackInSlot(2).is(
                        ModItems.nugget_au198.get()),
                "Gold nugget irradiation must produce gold-198");

        breeder.tanks[0].setTankType(Fluids.GAS);
        breeder.tanks[0].setFill(1_000);
        breeder.receiveFusionPower(0L, TileEntityFusionBreeder.CAPACITY + 1D,
                0F, 0F, 0F);
        helper.assertTrue(breeder.tanks[1].getTankType() == Fluids.SYNGAS
                        && breeder.tanks[1].getFill() == 1_000,
                "Gas irradiation must produce 1,000 mB of syngas");
        helper.succeed();
    }

    private static void checkPorts(GameTestHelper helper, BlockPos core,
                                   Block block,
                                   Function<BlockEntity,
                                           List<DirPos>> ports) {
        String name = block.getName().getString();
        FoldedTestSupport.assemble(helper, (BlockMultiblockCore) block, core);
        var te = helper.getLevel().getBlockEntity(helper.absolutePos(core));
        helper.assertTrue(te != null, name + " controller setup failed");

        var declared = ports.apply(te);
        helper.assertFalse(declared.isEmpty(), name + " declares no ports at all");

        for (DirPos port : declared) {
            var dir = port.getDir();
            // The cell that hosts this connection is the one the pipe would touch.
            var cell = port.getPos().offset(-dir.offsetX, -dir.offsetY, -dir.offsetZ);
            var state = helper.getLevel().getBlockState(cell);
            helper.assertTrue(state.getBlock() == block,
                    name + " port at " + port.getPos() + " has no machine cell beside it");

            // And the pipe's own position must NOT be part of the machine, or nothing can sit there.
            helper.assertFalse(helper.getLevel().getBlockState(port.getPos()).getBlock() == block,
                    name + " port at " + port.getPos() + " is buried inside the machine");

            if (block instanceof IFluidConnectorBlockMK2 fluid) {
                helper.assertTrue(fluid.canConnect(Fluids.WATER, helper.getLevel(),
                                cell.getX(), cell.getY(), cell.getZ(), dir),
                        name + " refuses a fluid connection at its own port " + port.getPos());
            }
            if (block instanceof IEnergyConnectorBlock energy) {
                helper.assertTrue(energy.canConnect(helper.getLevel(), cell, dir),
                        name + " refuses an energy connection at its own port " + port.getPos());
            }
        }
    }

    // --- Fusion torus ---

    private static void fusionTorusLayout(GameTestHelper helper) {
        var core = new BlockPos(8, 1, 8);
        var block = ModMachineBlocks.fusion_torus.get();
        FoldedTestSupport.assemble(helper, block, core);
        helper.assertTrue(GameTestHelpers.blockEntity(helper, core,
                TileEntityFusionTorus.class) != null, "Torus controller setup failed");

        // Every non-zero mask cell must be filled, and every zero one must not be. That hollow centre
        // is what makes it a torus rather than a cylinder.
        int occupied = 0;
        for (int iy = 0; iy < MachineFusionTorus.HEIGHT; iy++) {
            int[][] layer = MachineFusionTorus.layerFor(iy);
            int half = layer.length / 2;
            for (int ix = 0; ix < layer.length; ix++) {
                for (int iz = 0; iz < layer[ix].length; iz++) {
                    boolean expected = layer[ix][iz] > 0;
                    var cell = core.offset(ix - half, iy, iz - half);
                    boolean present = helper.getBlockState(cell).getBlock() == block;
                    helper.assertTrue(present == expected,
                            "Incorrect torus cell at " + (ix - half) + "," + iy + "," + (iz - half));
                    if (present) occupied++;
                }
            }
        }
        helper.assertTrue(occupied == 925, "Torus must contain exactly 925 cells, found " + occupied);

        // The centre-top port plus the twenty-four ring ports.
        FoldedTestSupport.assertPort(helper, core, core.above(4));
        for (int dy : new int[]{0, 4}) {
            for (int off : new int[]{-2, 0, 2}) {
                for (int[] p : new int[][]{{6, dy, off}, {-6, dy, off}, {off, dy, 6}, {off, dy, -6}}) {
                    FoldedTestSupport.assertPort(helper, core, core.offset(p[0], p[1], p[2]));
                }
            }
        }

        var torus = GameTestHelpers.blockEntity(helper, core,
                TileEntityFusionTorus.class);
        helper.assertTrue(torus.getConPos().size() == 26,
                "Torus must expose 26 ports, found " + torus.getConPos().size());
        helper.succeed();
    }

    private static void fusionStructAssembly(GameTestHelper helper) {
        var seed = new BlockPos(8, 1, 8);
        helper.setBlock(seed, ModMachineBlocks.struct_torus_core.get().defaultBlockState());
        var struct = GameTestHelpers.blockEntity(helper, seed,
                TileEntityFusionTorusStruct.class);
        helper.assertTrue(struct != null, "Torus struct core setup failed");
        // 924 component blocks: the whole mask except the seed's own cell.
        helper.assertTrue(struct.pattern().cells().size() == 924,
                "Torus pattern must ask for 924 components, asks for " + struct.pattern().cells().size());
        for (var cell : struct.pattern().cells()) {
            helper.setBlock(seed.offset(cell.offset()), cell.block().get().defaultBlockState());
        }

        helper.runAfterDelay(45, () -> {
            var block = ModMachineBlocks.fusion_torus.get();
            helper.assertTrue(helper.getBlockState(seed).getBlock() == block,
                    "Torus struct core did not become a fusion reactor");
            helper.assertBlockProperty(seed, BlockMultiblockCore.FACING,
                    Direction.NORTH);
            helper.assertTrue(GameTestHelpers.blockEntity(helper, seed,
                    TileEntityFusionTorus.class) != null,
                    "Assembled torus has no controller");
            helper.assertTrue(helper.getBlockState(seed.offset(7, 0, 0)).getBlock() == block,
                    "Assembled torus did not fill its outer ring");
            helper.succeed();
        });
    }

    // --- Watz power plant + the struct-core assembly framework ---

    /** Builds the reactor's component shape around {@code seed}, which must be a struct core. */
    private static void buildWatzShape(GameTestHelper helper, BlockPos seed) {
        var struct = GameTestHelpers.blockEntity(helper, seed,
                TileEntityWatzStruct.class);
        helper.assertTrue(struct != null, "Watz struct core setup failed");
        for (var cell : struct.pattern().cells()) {
            helper.setBlock(seed.offset(cell.offset()), cell.block().get().defaultBlockState());
        }
    }

    private static void watzLayout(GameTestHelper helper) {
        var core = new BlockPos(4, 1, 4);
        var block = ModMachineBlocks.watz.get();
        FoldedTestSupport.assemble(helper, block, core);
        helper.assertTrue(GameTestHelpers.blockEntity(helper, core,
                TileEntityWatz.class) != null, "Watz controller setup failed");
        // The cross: |x| + |z| reaches 3 along the axes and 2 on the diagonals, three blocks tall.
        int occupied = 0;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = 0; dy <= 2; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    if (helper.getBlockState(core.offset(dx, dy, dz)).getBlock() == block) occupied++;
                }
            }
        }
        // 63 (the 3x3x7 core box) + 15 + 15 (the x = +/-2 arms, 1x3x5) + 9 + 9 (the x = +/-3 tips, 1x3x3).
        helper.assertTrue(occupied == 111, "Watz must contain exactly 111 cells, found " + occupied);

        // The nine promoted port cells.
        for (int[] p : new int[][]{{2, 0, 0}, {-2, 0, 0}, {0, 0, 2}, {0, 0, -2},
                {2, 2, 0}, {-2, 2, 0}, {0, 2, 2}, {0, 2, -2}, {0, 2, 0}}) {
            FoldedTestSupport.assertPort(helper, core, core.offset(p[0], p[1], p[2]));
        }

        var watz = GameTestHelpers.blockEntity(helper, core,
                TileEntityWatz.class);
        var ports = watz.getConPos();
        helper.assertTrue(ports.size() == 10, "Watz must expose five intake and five outlet ports, found " + ports.size());
        helper.assertTrue(ports.stream().anyMatch(p -> p.getPos().equals(helper.absolutePos(core.above(3)))
                && p.getDir() == ForgeDirection.UP), "Missing centre coolant intake");
        helper.assertTrue(ports.stream().anyMatch(p -> p.getPos().equals(helper.absolutePos(core.below()))
                && p.getDir() == ForgeDirection.DOWN), "Missing centre outlet");
        helper.succeed();
    }

    /** The whole struct ritual: build the shape, wait a second, get a reactor. */
    private static void watzStructAssembly(GameTestHelper helper) {
        var seed = new BlockPos(4, 1, 4);
        helper.setBlock(seed, ModMachineBlocks.struct_watz_core.get().defaultBlockState());
        buildWatzShape(helper, seed);

        // The scan runs on the 20-tick boundary, so allow a full cycle plus slack.
        helper.runAfterDelay(45, () -> {
            var block = ModMachineBlocks.watz.get();
            helper.assertTrue(helper.getBlockState(seed).getBlock() == block,
                    "Struct core did not become a Watz reactor");
            helper.assertBlockProperty(seed, BlockMultiblockCore.FACING,
                    Direction.NORTH);
            helper.assertTrue(GameTestHelpers.blockEntity(helper, seed,
                    TileEntityWatz.class) != null, "Assembled Watz has no controller");
            // The shell must have formed too, not just the core.
            helper.assertTrue(helper.getBlockState(seed.offset(3, 0, 0)).getBlock() == block,
                    "Assembled Watz did not fill its dummy shell");
            helper.succeed();
        });
    }

    /** One wrong block must keep the seed a seed, however long it waits. */
    private static void structPartialNoAssembly(GameTestHelper helper) {
        var seed = new BlockPos(4, 1, 4);
        helper.setBlock(seed, ModMachineBlocks.struct_watz_core.get().defaultBlockState());
        buildWatzShape(helper, seed);
        // Swap one riveted casing cell for the un-riveted kind: correct block family, wrong variant.
        helper.setBlock(seed.offset(3, 0, 0), ModMachineBlocks.watz_casing.get().defaultBlockState());

        helper.runAfterDelay(45, () -> {
            helper.assertTrue(helper.getBlockState(seed).getBlock() == ModMachineBlocks.struct_watz_core.get(),
                    "Struct core assembled despite an incomplete shape");
            helper.succeed();
        });
    }

    private static void zirnoxLayout(GameTestHelper helper) {
        var core = new BlockPos(3, 1, 3);
        var block = ModMachineBlocks.machine_zirnox.get();
        FoldedTestSupport.assemble(helper, block, core);
        helper.assertTrue(GameTestHelpers.blockEntity(helper, core, TileEntityReactorZirnox.class) != null,
                "ZIRNOX controller setup failed");
        int occupied = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = 0; dy <= 4; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    boolean expected = dy <= 1
                            || (Math.abs(dx) <= 1 && Math.abs(dz) <= 1)
                            || (dz == 0 && Math.abs(dx) == 2);
                    boolean present = helper.getBlockState(core.offset(dx, dy, dz)).getBlock() == block;
                    helper.assertTrue(present == expected,
                            "Incorrect ZIRNOX cell at " + dx + "," + dy + "," + dz);
                    if (present) occupied++;
                }
            }
        }
        helper.assertTrue(occupied == 83, "ZIRNOX must contain exactly 83 cells, found " + occupied);
        FoldedTestSupport.assertPort(helper, core, core.offset(2, 1, 0));
        FoldedTestSupport.assertPort(helper, core, core.offset(2, 3, 0));
        FoldedTestSupport.assertPort(helper, core, core.offset(-2, 1, 0));
        FoldedTestSupport.assertPort(helper, core, core.offset(-2, 3, 0));
        FoldedTestSupport.assertProxy(helper, core, core.above(4),
                BlockMultiblockCore.PASSIVE_ITEMS);

        TileEntityReactorZirnox reactor = GameTestHelpers.blockEntity(helper, core, TileEntityReactorZirnox.class);
        var ports = List.of(reactor.getConPos());
        helper.assertTrue(ports.size() == 4, "ZIRNOX must expose four lateral duct ports");
        helper.assertTrue(ports.stream().anyMatch(p -> p.getPos().equals(helper.absolutePos(core.offset(3, 1, 0)))
                        && p.getDir() == ForgeDirection.EAST), "Missing lower east port");
        helper.assertTrue(ports.stream().anyMatch(p -> p.getPos().equals(helper.absolutePos(core.offset(3, 3, 0)))
                        && p.getDir() == ForgeDirection.EAST), "Missing upper east port");
        helper.assertTrue(ports.stream().anyMatch(p -> p.getPos().equals(helper.absolutePos(core.offset(-3, 1, 0)))
                        && p.getDir() == ForgeDirection.WEST), "Missing lower west port");
        helper.assertTrue(ports.stream().anyMatch(p -> p.getPos().equals(helper.absolutePos(core.offset(-3, 3, 0)))
                        && p.getDir() == ForgeDirection.WEST), "Missing upper west port");
        var lowerEastCell = helper.absolutePos(core.offset(2, 1, 0));
        helper.assertTrue(block.canConnect(Fluids.WATER, helper.getLevel(), lowerEastCell.getX(), lowerEastCell.getY(),
                lowerEastCell.getZ(), ForgeDirection.EAST), "Lower east shell must connect to its external duct");
        helper.assertFalse(block.canConnect(Fluids.WATER, helper.getLevel(), lowerEastCell.getX(), lowerEastCell.getY(),
                lowerEastCell.getZ(), ForgeDirection.NORTH), "Port must not connect through the wrong shell face");
        helper.succeed();
    }

    private static void zirnoxWorldTick(GameTestHelper helper) {
        var core = new BlockPos(3, 1, 3);
        var block = ModMachineBlocks.machine_zirnox.get();
        FoldedTestSupport.assemble(helper, block, core);
        TileEntityReactorZirnox reactor = GameTestHelpers.blockEntity(helper, core, TileEntityReactorZirnox.class);
        helper.assertTrue(reactor != null, "ZIRNOX controller setup failed");
        var rod = new ItemStack(ModZirnoxItems.active(ZirnoxFuel.NATURAL_URANIUM));
        reactor.inventory.setStackInSlot(0, rod);
        reactor.isOn = true;

        helper.succeedWhen(() -> {
            helper.assertTrue(reactor.heat > 0, "Registered ZIRNOX world ticker did not generate heat");
            helper.assertTrue(((ItemZirnoxRod) rod.getItem()).getLife(rod) > 0,
                    "Registered ZIRNOX world ticker did not consume rod life");
        });
    }

    private static void zirnoxSteamOutput(GameTestHelper helper) {
        var core = new BlockPos(3, 1, 3);
        var reactorBlock = ModMachineBlocks.machine_zirnox.get();
        FoldedTestSupport.assemble(helper, reactorBlock, core);
        TileEntityReactorZirnox reactor = GameTestHelpers.blockEntity(helper, core, TileEntityReactorZirnox.class);
        helper.assertTrue(reactor != null, "ZIRNOX controller setup failed");

        var reactorDuctPos = core.offset(3, 1, 0);
        var tankDuctPos = core.offset(4, 1, 0);
        helper.setBlock(reactorDuctPos, ModFluidNetBlocks.fluid_duct_neo.get().defaultBlockState());
        helper.setBlock(tankDuctPos, ModFluidNetBlocks.fluid_duct_neo.get().defaultBlockState());
        var reactorDuct = GameTestHelpers.blockEntity(helper, reactorDuctPos, TileEntityFluidDuctNT.class);
        var tankDuct = GameTestHelpers.blockEntity(helper, tankDuctPos, TileEntityFluidDuctNT.class);
        reactorDuct.setFluidType(Fluids.SUPERHOTSTEAM);
        tankDuct.setFluidType(Fluids.SUPERHOTSTEAM);

        // facing east the tank's long sides face west and east, so its north-west port reaches the tank duct
        var tankCore = core.offset(6, 1, 1);
        helper.setBlock(tankCore, ModMachineBlocks.machine_fluidtank.get().defaultBlockState()
                .setValue(BlockMultiblockCore.FACING, Direction.EAST));
        var tank = GameTestHelpers.blockEntity(helper, tankCore, TileEntityMachineFluidTank.class);
        helper.assertTrue(tank != null, "Fluid tank controller setup failed");
        tank.mode = 1; // Buffer mode owns the network node at its physical port cells.
        tank.tank.setTankType(Fluids.SUPERHOTSTEAM);

        reactor.heat = 50_000;
        reactor.carbonDioxide.setFill(14_000);
        reactor.water.setFill(32_000);

        helper.succeedWhen(() -> {
            helper.assertTrue(reactor.water.getFill() < 32_000,
                    "ZIRNOX did not consume water for steam production");
            helper.assertTrue(tank.tank.getFill() > 0,
                    "ZIRNOX steam did not travel through the ducts into the tank");
            helper.assertTrue(tank.tank.getTankType() == Fluids.SUPERHOTSTEAM,
                    "ZIRNOX steam changed type while entering the tank");
        });
    }

    private static void zirnoxMeltdown(GameTestHelper helper) {
        var core = new BlockPos(3, 1, 3);
        var block = ModMachineBlocks.machine_zirnox.get();
        FoldedTestSupport.assemble(helper, block, core);
        TileEntityReactorZirnox reactor = GameTestHelpers.blockEntity(helper, core, TileEntityReactorZirnox.class);
        helper.assertTrue(reactor != null, "ZIRNOX controller setup failed");
        reactor.heat = TileEntityReactorZirnox.MAX_HEAT + 1;
        TileEntityReactorZirnox.serverTick(helper.getLevel(), helper.absolutePos(core), reactor.getBlockState(), reactor);

        helper.assertTrue(helper.getBlockState(core).getBlock() == ModMachineBlocks.zirnox_destroyed.get(),
                "Meltdown did not form the destroyed ZIRNOX core");
        var debris = helper.getLevel().getEntitiesOfClass(EntityZirnoxDebris.class,
                new AABB(helper.absolutePos(core)).inflate(16.0D));
        helper.assertTrue(debris.size() == 72, "Expected 72 ZIRNOX debris entities, found " + debris.size());
        assertDebrisCount(helper, debris, EntityZirnoxDebris.DebrisType.EXCHANGER, 2);
        assertDebrisCount(helper, debris, EntityZirnoxDebris.DebrisType.CONCRETE, 20);
        assertDebrisCount(helper, debris, EntityZirnoxDebris.DebrisType.BLANK, 20);
        assertDebrisCount(helper, debris, EntityZirnoxDebris.DebrisType.ELEMENT, 10);
        assertDebrisCount(helper, debris, EntityZirnoxDebris.DebrisType.GRAPHITE, 10);
        assertDebrisCount(helper, debris, EntityZirnoxDebris.DebrisType.SHRAPNEL, 10);
        helper.succeed();
    }

    private static void assertDebrisCount(GameTestHelper helper,
                                          List<EntityZirnoxDebris> debris,
                                          EntityZirnoxDebris.DebrisType type, int expected) {
        long count = debris.stream().filter(entity -> entity.getDebrisType() == type).count();
        helper.assertTrue(count == expected, "Expected " + expected + " " + type + " debris, found " + count);
    }

    private static void zirnoxWreckHazards(GameTestHelper helper) {
        var core = new BlockPos(3, 1, 3);
        helper.setBlock(core, ModMachineBlocks.zirnox_destroyed.get().defaultBlockState());
        var wreck = GameTestHelpers.blockEntity(helper, core, TileEntityZirnoxDestroyed.class);
        helper.assertTrue(wreck != null && wreck.isOnFire(), "Fresh ZIRNOX wreck must start burning");
        wreck.extinguish();
        helper.assertFalse(wreck.isOnFire(), "ZIRNOX wreck extinguish did not persist");
        helper.setBlock(core.above(), ModNuclearBlocks.gas_meltdown.get().defaultBlockState());
        helper.assertBlockPresent(ModNuclearBlocks.gas_meltdown.get(), core.above());
        helper.succeed();
    }

    private static void craterBiomeRegistry(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        for (ModBiomes.Type type : ModBiomes.Type.values()) {
            var holder = ModBiomes.holder(registries, type);
            helper.assertTrue(holder.value() != null, "Missing crater biome holder for " + type);
        }

        var plains = Biomes.holder(registries, Biomes.key("minecraft", "plains"));
        helper.assertTrue(ModBiomes.changeFor(14.99, 150, plains) == ModBiomes.Type.INNER,
                "Inner crater threshold is incorrect");
        helper.assertTrue(ModBiomes.changeFor(54.99, 100, plains) == ModBiomes.Type.CRATER,
                "Crater threshold is incorrect");
        helper.assertTrue(ModBiomes.changeFor(99.0, 25, plains) == ModBiomes.Type.OUTER,
                "Outer crater threshold is incorrect");
        helper.assertTrue(ModBiomes.changeFor(10.0, 100, ModBiomes.holder(registries, ModBiomes.Type.INNER)) == null,
                "Inner crater must be preserved");

        var position = helper.absolutePos(new BlockPos(1, 1, 1));
        var chunk = helper.getLevel().getChunk(position.getX() >> 4, position.getZ() >> 4);
        var target = ModBiomes.holder(registries, ModBiomes.Type.INNER);
        boolean changed = Biomes.apply(chunk, List.of(new Biomes.Change(
                position.getX(), position.getZ(), target, holder -> false)));
        helper.assertTrue(changed, "Biome section mutation did not report a change");
        helper.assertTrue(chunk.getNoiseBiome(position.getX() >> 2, position.getY() >> 2, position.getZ() >> 2)
                        .is(ModBiomes.crater_inner),
                "Biome section mutation did not write the requested holder");

        boolean preserved = Biomes.apply(chunk, List.of(new Biomes.Change(
                position.getX(), position.getZ(), ModBiomes.holder(registries, ModBiomes.Type.OUTER),
                ModBiomes.preserve(ModBiomes.Type.OUTER))));
        helper.assertFalse(preserved, "Outer crater must preserve an existing inner crater cell");

        // GameTest origins are not quart-aligned; choose a second column explicitly inside the same
        // quart cell so this assertion does not depend on the random test placement.
        var quartOrigin = new BlockPos((position.getX() >> 2) << 2, position.getY(),
                (position.getZ() >> 2) << 2);
        var secondColumn = quartOrigin.offset(1, 0, 1);
        boolean sameQuartCell = Biomes.apply(chunk, List.of(
                new Biomes.Change(position.getX(), position.getZ(), ModBiomes.holder(registries, ModBiomes.Type.OUTER),
                        holder -> false),
                new Biomes.Change(secondColumn.getX(), secondColumn.getZ(), target, holder -> false)));
        helper.assertTrue(sameQuartCell, "Multiple columns in one quart cell did not produce one replacement");
        helper.assertTrue(chunk.getNoiseBiome(secondColumn.getX() >> 2, secondColumn.getY() >> 2,
                        secondColumn.getZ() >> 2).is(ModBiomes.crater_inner),
                "Last replacement did not win within one quart cell");
        helper.succeed();
    }

    private static void check(GameTestHelper helper, FluidType input, int inputAmount,
                              FluidType output, int outputAmount, int heat) {
        CoolingRecipes.CoolingRecipe recipe = CoolingRecipes.get(input);
        helper.assertTrue(recipe != null, "Missing cooling recipe for " + input.getName());
        helper.assertTrue(recipe.inputAmount() == inputAmount && recipe.output() == output
                        && recipe.outputAmount() == outputAmount && recipe.heatEnergy() == heat,
                "Incorrect cooling recipe for " + input.getName());
    }
}
