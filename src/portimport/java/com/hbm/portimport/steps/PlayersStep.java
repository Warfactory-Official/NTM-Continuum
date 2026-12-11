package com.hbm.portimport.steps;

import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.Ctx;
import com.hbm.portimport.engine.Step;
import com.hbm.portimport.engine.Unit;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/**
 * {@code playerdata}'s player files and their {@code .dat_old} backups, which vanilla loads when a file is damaged, and
 * the singleplayer host in {@code level.dat}, which the server has already read and which is written back converted.
 */
public final class PlayersStep<C extends Ctx> implements Step<C> {
    /** Converts one player's tag in place; one converter per run. */
    public interface Players<C extends Ctx> {
        Converter converter(C ctx);
    }

    /** {@code where} names the player for parks and the report. */
    public interface Converter {
        void convert(CompoundTag player, String where);
    }

    private final Players<C> players;

    public PlayersStep(Players<C> players) {
        this.players = players;
    }

    @Override
    public String id() {
        return "players@1";
    }

    @Override
    public boolean applies(C ctx) {
        return true;
    }

    @Override
    public boolean run(C ctx, @Nullable MinecraftServer server) throws IOException {
        Converter converter = players.converter(ctx);
        // vanilla drops unknown keys from a player file when it saves it, so the mark lasts only until the player plays
        String mark = ctx.names.converted();
        Path folder = ctx.world.resolve("playerdata");
        if (Files.isDirectory(folder)) {
            List<Path> files;
            try (Stream<Path> list = Files.list(folder)) {
                files = list.filter(p -> p.getFileName().toString().endsWith(".dat") || p.getFileName().toString().endsWith(".dat_old")).toList();
            }
            for (Path file : files) {
                if (ctx.journal.done(id(), ctx.world, file)) continue;
                CompoundTag player;
                try {
                    player = AtomicNbt.readCompressed(file);
                } catch (IOException | RuntimeException e) {
                    // vanilla would start this player afresh; the file stays as it is and a copy is parked
                    ctx.parking.park("player_file", "player " + file.getFileName(), "unreadable: " + e, new ByteArrayTag(Files.readAllBytes(file)));
                    ctx.report.line("player file " + file.getFileName() + " cannot be read and was left as it is");
                    ctx.journal.mark(id(), ctx.world, file);
                    continue;
                }
                // a crash after the swap and before the journal line finds the mark and does not convert twice
                if (!player.getBoolean(mark)) {
                    Unit unit = ctx.begin("player " + file.getFileName());
                    try {
                        converter.convert(player, "player " + file.getFileName());
                    } catch (RuntimeException e) {
                        // left as it is with a copy kept, as an unreadable file is
                        ctx.abandon(unit);
                        ctx.parking.park("player_file", "player " + file.getFileName(), "not converted: " + e, new ByteArrayTag(Files.readAllBytes(file)));
                        ctx.report.line("player file " + file.getFileName() + " was not converted (" + e + ") and was left as it is");
                        ctx.journal.mark(id(), ctx.world, file);
                        continue;
                    }
                    player.putBoolean(mark, true);
                    Path tmp = file.resolveSibling(file.getFileName() + ctx.names.scratch());
                    AtomicNbt.writeCompressed(player, tmp);
                    ctx.commit(unit);
                    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
                    ctx.report.count("players converted");
                }
                ctx.journal.mark(id(), ctx.world, file);
            }
        }
        CompoundTag host = server == null ? null : server.getWorldData().getLoadedPlayerTag();
        if (host != null && !host.getBoolean(mark)) host(ctx, converter, host);
        return true;
    }

    /**
     * The host's tag is the one the server keeps in memory and loads the owner from, so it is converted in place; it is
     * also written into {@code level.dat} before the world loads, or a crash before the first save would load the
     * source's.
     */
    public static void host(Ctx ctx, Converter converter, CompoundTag host) throws IOException {
        Unit unit = ctx.begin("player level.dat");
        CompoundTag converted = host.copy();
        try {
            converter.convert(converted, "level.dat player");
        } catch (RuntimeException e) {
            // left as it is with a copy kept, as a player file is
            ctx.abandon(unit);
            ctx.parking.park("player_file", "level.dat player", "not converted: " + e, host);
            ctx.report.line("the level.dat player was not converted (" + e + ") and was left as it is");
            return;
        }
        converted.putBoolean(ctx.names.converted(), true);
        for (String key : List.copyOf(host.getAllKeys())) host.remove(key);
        host.merge(converted);
        Path file = ctx.world.resolve("level.dat");
        CompoundTag root;
        try {
            root = AtomicNbt.readCompressed(file);
        } catch (IOException | RuntimeException e) {
            // the server read it a moment ago; if it cannot now, the converted host is written at the first save
            ctx.commit(unit);
            ctx.report.line("level.dat could not be read again, so its converted player is written at the first save");
            ctx.report.count("players converted");
            return;
        }
        root.getCompound("Data").put("Player", host.copy());
        Path tmp = file.resolveSibling("level.dat" + ctx.names.scratch());
        AtomicNbt.writeCompressed(root, tmp);
        ctx.commit(unit);
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        ctx.report.count("players converted");
    }
}
