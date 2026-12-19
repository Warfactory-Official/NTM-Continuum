package com.hbm.inventory;

import com.hbm.Constants;
import com.hbm.inventory.container.ContainerNukeBoy;
import com.hbm.inventory.container.ContainerNukeGadget;
import com.hbm.inventory.container.ContainerNukeMan;
import com.hbm.inventory.container.ContainerNukeMike;
import com.hbm.inventory.container.ContainerNukeN2;
import com.hbm.inventory.container.ContainerNukeTsar;
import com.hbm.registration.Reg;
import dev.golem.core.gui.Menus;
import dev.golem.core.registry.DeferredRegister;
import dev.golem.core.registry.RegistryObject;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;

public final class ModMenus {

    private ModMenus() {}

    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, Constants.MOD_ID);
    private static final Reg REG = Reg.of(MENUS);

    public static final RegistryObject<MenuType<ContainerNukeMan>> NUKE_MAN =
            REG.menu("nuke_man", () -> Menus.typeWithPos(ContainerNukeMan::new));
    public static final RegistryObject<MenuType<ContainerNukeN2>> NUKE_N2 =
            REG.menu("nuke_n2", () -> Menus.typeWithPos(ContainerNukeN2::new));
    public static final RegistryObject<MenuType<ContainerNukeBoy>> NUKE_BOY =
            REG.menu("nuke_boy", () -> Menus.typeWithPos(ContainerNukeBoy::new));
    public static final RegistryObject<MenuType<ContainerNukeGadget>> NUKE_GADGET =
            REG.menu("nuke_gadget", () -> Menus.typeWithPos(ContainerNukeGadget::new));
    public static final RegistryObject<MenuType<ContainerNukeTsar>> NUKE_TSAR =
            REG.menu("nuke_tsar", () -> Menus.typeWithPos(ContainerNukeTsar::new));
    public static final RegistryObject<MenuType<ContainerNukeMike>> NUKE_MIKE =
            REG.menu("nuke_mike", () -> Menus.typeWithPos(ContainerNukeMike::new));

    public static void init() {}
}
