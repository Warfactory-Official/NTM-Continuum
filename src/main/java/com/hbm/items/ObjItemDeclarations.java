package com.hbm.items;

import dev.golem.core.dejson.Dejson;

/**
 * OBJ item model definitions for the 11 nuclear bombs (run by Dejson in a plain JVM at build time).
 */
public final class ObjItemDeclarations {

    private static final String NS = "hbm";
    private static boolean declared;

    private ObjItemDeclarations() {}

    public static void declare() {
        if (declared) return;
        declared = true;

        Dejson.item(NS, "nuke_boy")
                .definition(MachineObjModel.of("hbm:models/bombs/lilboy.obj", "hbm:textures/models/bombs/lilboy.png")
                        .scale(1.0).ty(0.0).yaw(0.0).guiScale(5.0).rawLegacyTransform().noCull()
                        .itemTranslate(-1.0, 0.0, 0.0).itemPreTranslate(0.0, 0.0, 0.0).guiTranslate(0.0, 0.0, 0.0)).oversizedInGui().register();
        Dejson.item(NS, "nuke_custom")
                .definition(MachineObjModel.of("hbm:models/bombs/lilboy.obj", "hbm:textures/models/bombs/customnuke.png")
                        .scale(1.0).ty(0.0).yaw(0.0).guiScale(5.0).rawLegacyTransform().noCull()
                        .itemTranslate(-1.0, 0.0, 0.0).itemPreTranslate(0.0, 0.0, 0.0).guiTranslate(0.0, 0.0, 0.0)).oversizedInGui().register();
        Dejson.item(NS, "nuke_fleija")
                .definition(MachineObjModel.of("hbm:models/bombs/fleija.obj", "hbm:textures/models/bombs/fleija.png")
                        .scale(1.0).ty(0.0).yaw(90.0).guiScale(6.8).rawLegacyTransform().noCull()
                        .itemTranslate(0.125, 0.0, 0.0).itemPreTranslate(0.0, 0.0, 0.0).guiTranslate(0.0, 0.0, 0.0)).oversizedInGui().register();
        Dejson.item(NS, "nuke_fstbmb")
                .definition(MachineObjModel.of("hbm:models/bombs/fstbmb.obj", "hbm:textures/models/bombs/fstbmb.png")
                        .scale(1.0).ty(0.0).yaw(90.0).guiScale(2.25).rawLegacyTransform().noCull()
                        .itemTranslate(1.0, 0.0, 0.0).itemPreTranslate(0.0, 0.0, 0.0).guiTranslate(0.0, 0.0, 0.0)).oversizedInGui().register();
        Dejson.item(NS, "nuke_gadget")
                .definition(MachineObjModel.of("hbm:models/bombs/gadget.obj", "hbm:textures/models/bombs/gadget.png").scale(1.0).ty(0.0)
                        .yaw(-90.0).guiScale(5.0).rawLegacyTransform().noCull().itemTranslate(0.0, 0.0, 0.0)
                        .itemPreTranslate(0.0, 0.0, 0.0).guiTranslate(0.0, -3.0, 0.0)).oversizedInGui().register();
        Dejson.item(NS, "nuke_man")
                .definition(MachineObjModel.of("hbm:models/bombs/fatman.obj", "hbm:textures/models/bombs/fatman.png").scale(1.0).ty(0.0)
                        .yaw(180.0).guiScale(5.0).rawLegacyTransform().itemTranslate(0.75, 0.0, 0.0)
                        .itemPreTranslate(0.0, 0.0, 0.0).guiTranslate(0.0, -2.0, 0.0)).oversizedInGui().register();
        Dejson.item(NS, "nuke_mike")
                .definition(MachineObjModel.of("hbm:models/bombs/ivymike.obj", "hbm:textures/models/bombs/ivymike.png").scale(1.0).ty(0.0)
                        .yaw(0.0).guiScale(2.25).rawLegacyTransform().noCull().itemTranslate(0.0, 0.0, 0.0)
                        .itemPreTranslate(0.0, 0.0, 0.0).guiTranslate(0.0, -5.0, 0.0)).oversizedInGui().register();
        Dejson.item(NS, "nuke_n2")
                .definition(MachineObjModel.of("hbm:models/bombs/n2.obj", "hbm:textures/models/bombs/n2.png").scale(1.0).ty(0.0).yaw(0.0)
                        .guiScale(2.25).rawLegacyTransform().noCull().itemTranslate(0.0, 0.0, 0.0)
                        .itemPreTranslate(0.0, 0.0, 0.0).guiTranslate(0.0, -5.0, 0.0)).oversizedInGui().register();
        Dejson.item(NS, "nuke_prototype")
                .definition(MachineObjModel.of("hbm:models/bombs/prototype.obj", "hbm:textures/models/bombs/prototype.png")
                        .scale(1.0).ty(0.0).yaw(90.0).guiScale(3.0).rawLegacyTransform().noCull()
                        .itemTranslate(0.0, 0.0, 0.0).itemPreTranslate(0.0, 0.125, 0.0).guiTranslate(0.0, 0.125, 0.0)).oversizedInGui().register();
        Dejson.item(NS, "nuke_solinium")
                .definition(MachineObjModel.of("hbm:models/bombs/ufp.obj", "hbm:textures/models/bombs/ufp.png")
                        .scale(1.0).ty(0.0).yaw(90.0).guiScale(5.0).rawLegacyTransform().noCull()
                        .itemTranslate(0.0, 0.0, 0.0).itemPreTranslate(0.0, -0.125, 0.0).guiTranslate(0.0, -0.125, 0.0)).oversizedInGui().register();
        Dejson.item(NS, "nuke_tsar")
                .definition(MachineObjModel.of("hbm:models/bombs/tsar.obj", "hbm:textures/models/bombs/tsar.png").scale(1.0).ty(0.0)
                        .yaw(0.0).guiScale(2.25).rawLegacyTransform().noCull().itemTranslate(1.5, 0.0, 0.0)
                        .itemPreTranslate(0.0, 0.0, 0.0).guiTranslate(0.0, 0.0, 0.0)).oversizedInGui().register();
    }
}
