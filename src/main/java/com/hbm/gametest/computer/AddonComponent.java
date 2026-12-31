package com.hbm.gametest.computer;

import com.hbm.api.computer.ComputerComponents;
import com.hbm.tileentity.machine.TileEntityMachineChemicalPlant;
import java.util.Map;
import net.minecraft.world.level.block.Blocks;

/** An addon's component on a multiblock; registered before any lookup, which remembers a class without one. */
final class AddonComponent {

    static final String NAME = "hbm_test_addon";

    private static boolean registered;

    private AddonComponent() {}

    static synchronized void register() {
        if (registered) return;
        registered = true;
        ComputerComponents.register(TileEntityMachineChemicalPlant.class, NAME,
                Map.of("echo", (plant, arguments) -> arguments), () -> Blocks.BEDROCK);
    }
}
