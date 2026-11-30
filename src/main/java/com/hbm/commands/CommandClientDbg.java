package com.hbm.commands;

import com.hbm.client.particle.ASATCreator;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/** 1.7 {@code CommandClientDbg}, the client command {@code /ntmclientdbg sat}: plays a satellite break-up overhead. */
public final class CommandClientDbg {

    private CommandClientDbg() {}

    public static <S> LiteralArgumentBuilder<S> build() {
        return LiteralArgumentBuilder.<S>literal("ntmclientdbg")
                .then(LiteralArgumentBuilder.<S>literal("sat").executes(ctx -> {
                    ClientLevel world = Minecraft.getInstance().level;
                    if (world == null) return 0;
                    ASATCreator.spawn(world);
                    return 1;
                }));
    }
}
