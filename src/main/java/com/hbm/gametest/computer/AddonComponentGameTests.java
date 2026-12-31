package com.hbm.gametest.computer;

//? if computercraft {
import com.hbm.Constants;
import com.hbm.blocks.machine.ModMachineBlocks;
import dev.golem.core.computer.ComputerComponent;
import dev.golem.core.gametest.GameTests;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;

/** Another mod's component as a CC: Tweaked peripheral; registered only with CC: Tweaked loaded. */
public final class AddonComponentGameTests {

    private AddonComponentGameTests() {}

    public static final GameTests.Suite TESTS = GameTests.suite(Constants.MOD_ID);

    public static final GameTests.Function CELLS = TESTS.function(
            "cc_addon_component_cells", 60, AlbionPeripheralGameTests.PAD, () -> AddonComponentGameTests::cells);

    static {
        AddonComponent.register();
    }

    private static void cells(GameTestHelper helper) {
        BlockPos core = AlbionPeripheralGameTests.assemble(helper, ModMachineBlocks.machine_chemical_plant.get());
        ComputerComponent component = PeripheralTestSupport.expect(helper, core, null, ComputerComponent.class,
                AddonComponent.NAME);
        AlbionPeripheralGameTests.assertCells(helper, core, component);
        int echo = component.methods().indexOf("echo");
        Object[] echoed = component.methods().call(component, echo, new Object[]{"a", 2.0D});
        helper.assertTrue(Arrays.equals(echoed, new Object[]{"a", 2.0D}), "echo " + Arrays.toString(echoed));
        helper.succeed();
    }
}
//?}
