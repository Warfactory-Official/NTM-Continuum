package com.hbm.lib;

import dev.golem.core.dejson.Tags;

/**
 * Gameplay tags for nuclear bombs and radiation immunity.
 */
public final class ModTagDeclarations {

    private static boolean declared;

    private ModTagDeclarations() {}

    public static void declare() {
        if (declared) return;
        declared = true;

        Tags.of("block", "hbm", "fleija_immune")
                .register();
        Tags.of("block", "hbm", "radiation_resistant")
                .register();
        Tags.of("entity_type", "hbm", "radiation_immune")
                .values("minecraft:mooshroom",
                        "minecraft:zombie", "minecraft:husk", "minecraft:drowned", "minecraft:zombie_villager",
                        "minecraft:zombified_piglin", "minecraft:skeleton", "minecraft:stray", "minecraft:wither_skeleton",
                        "minecraft:ocelot", "minecraft:cat", "minecraft:zombie_horse", "minecraft:skeleton_horse",
                        "minecraft:armor_stand")
                .optional("minecraft:bogged", "minecraft:parched")
                .register();
    }
}
