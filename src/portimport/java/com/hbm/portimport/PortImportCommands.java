package com.hbm.portimport;

import com.hbm.portimport.engine.ImportState;
import com.hbm.portimport.engine.Parking;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/** {@code /hbm import status|decline <source>}, and {@code /hbm deimport}, DE's status and decline commands. */
public final class PortImportCommands {
    private PortImportCommands() {}

    /** An operator, or the owner of a singleplayer world, who is no operator without cheats. */
    public static boolean mayRun(ServerPlayer player) {
        return player.hasPermissions(2) || player.server.isSingleplayerOwner(player.getGameProfile());
    }

    private static boolean allowed(CommandSourceStack source) {
        return source.hasPermission(2) || source.getPlayer() != null && mayRun(source.getPlayer());
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> hbm = Commands.literal("hbm");
        hbm.then(Commands.literal("import").requires(PortImportCommands::allowed)
                .then(Commands.literal("status").executes(c -> {
                    int found = 0;
                    for (Source<?> source : PortImport.sources()) found += status(c, source, false);
                    if (found == 0) c.getSource().sendSuccess(() -> Component.literal("No import in this world."), false);
                    return found;
                }).then(sourceArgument().executes(c -> status(c, named(c), true))))
                .then(Commands.literal("decline").then(sourceArgument().executes(c -> decline(c, named(c))))));
        Source<?> de = PortImport.source("de");
        if (de != null)
            hbm.then(Commands.literal("deimport").requires(PortImportCommands::allowed)
                    .then(Commands.literal("status").executes(c -> status(c, de, true)))
                    .then(Commands.literal("decline").executes(c -> decline(c, de))));
        dispatcher.register(hbm);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> sourceArgument() {
        return Commands.argument("source", StringArgumentType.word())
                .suggests((c, builder) -> SharedSuggestionProvider.suggest(PortImport.sources().stream().map(Source::id), builder));
    }

    private static @Nullable Source<?> named(CommandContext<CommandSourceStack> context) {
        Source<?> source = PortImport.source(StringArgumentType.getString(context, "source"));
        if (source == null) context.getSource().sendFailure(Component.literal("No such import: " + StringArgumentType.getString(context, "source")));
        return source;
    }

    private static int status(CommandContext<CommandSourceStack> context, @Nullable Source<?> source, boolean sayNone) {
        if (source == null) return 0;
        Path world = PortImport.world(context.getSource().getServer());
        try {
            ImportState state = ImportState.read(world, source.names());
            if (state == null) {
                if (sayNone) context.getSource().sendSuccess(() -> Component.literal("No " + source.shortName() + " import in this world."), false);
                return 0;
            }
            Map<String, Integer> parked = new Parking(world, source.names()).countsFromRecords();
            String extra = source.status(world);
            context.getSource().sendSuccess(() -> Component.literal(source.shortName() + " import " + state.status() + " (from "
                    + state.sourceVersion() + "), parked: " + parked + extra), false);
            return Command.SINGLE_SUCCESS;
        } catch (IOException e) {
            context.getSource().sendFailure(Component.literal(e.getMessage()));
            return 0;
        }
    }

    private static int decline(CommandContext<CommandSourceStack> context, @Nullable Source<?> source) {
        if (source == null) return 0;
        Path world = PortImport.world(context.getSource().getServer());
        if (PortImport.running(source)) {
            // the files are converted already; the running import would write its own status over this one
            context.getSource().sendFailure(Component.literal("The " + source.shortName() + " import is running; decline after it finishes."));
            return 0;
        }
        try {
            ImportState state = ImportState.read(world, source.names());
            if (state == null) state = ImportState.create(world, source.names(), "none", 0, "declined");
            state.status("declined");
            state.save();
            context.getSource().sendSuccess(() -> Component.literal("The " + source.shortName() + " importer will never touch this world."), true);
            return Command.SINGLE_SUCCESS;
        } catch (IOException e) {
            context.getSource().sendFailure(Component.literal(e.getMessage()));
            return 0;
        }
    }
}
