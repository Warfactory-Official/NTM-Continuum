package com.hbm.portimport.source.reinhardt;

import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.toolkit.TableCtx;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;

/**
 * Players a run without NTM: Space finds on one of the port's bodies, which no level then names. Each is set aside under
 * its UUID and stands at its overworld spawn; once NTM: Space converts the bodies it goes back where it stood.
 */
public final class DeferredPlayers {
    private static final List<String> PLACE = List.of("Dimension", "Pos", "Rotation");
    private static final List<String> SPAWN = List.of("SpawnDimension", "SpawnX", "SpawnY", "SpawnZ", "SpawnAngle", "SpawnForced", "respawn");

    private DeferredPlayers() {}

    static Path file(TableCtx ctx) {
        return ctx.world.resolve("data").resolve(ctx.names.prefix() + "_deferred_players.dat");
    }

    /** Sets a player standing or spawning on an unconverted body aside and puts it at the overworld spawn. */
    static synchronized void setAside(ReinhardtCtx ctx, CompoundTag player, String where) {
        boolean stands = onBody(player.getString("Dimension"));
        boolean spawns = onBody(player.getString("SpawnDimension")) || onBody(player.getCompound("respawn").getString("dimension"));
        if (!stands && !spawns || !player.hasUUID("UUID")) return;
        CompoundTag record = new CompoundTag();
        for (String key : stands ? PLACE : List.<String>of()) if (player.contains(key)) record.put(key, player.get(key).copy());
        for (String key : spawns ? SPAWN : List.<String>of()) {
            if (!player.contains(key)) continue;
            record.put(key, player.get(key).copy());
            player.remove(key);
        }
        if (stands) {
            CompoundTag spawn = ctx.levelData();
            ListTag pos = new ListTag();
            pos.add(DoubleTag.valueOf(spawn.getInt("SpawnX") + 0.5D));
            pos.add(DoubleTag.valueOf(spawn.getInt("SpawnY")));
            pos.add(DoubleTag.valueOf(spawn.getInt("SpawnZ") + 0.5D));
            player.putString("Dimension", "minecraft:overworld");
            player.put("Pos", pos);
        }
        String uuid = player.getUUID("UUID").toString();
        try {
            CompoundTag aside = read(ctx);
            // a redone conversion reads the port's own file again: the first record stands
            if (!aside.contains(uuid)) {
                aside.put(uuid, record);
                AtomicNbt.write(aside, file(ctx));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        ctx.report.count("players on a body NTM: Space will convert, set at the overworld spawn");
        ctx.report.line(where + " stood or spawned on " + record.getString(stands ? "Dimension" : "SpawnDimension") + "; kept for NTM: Space");
    }

    /**
     * Puts every player set aside back on its body under NTM: Space's name, the player's file and level.dat's host each
     * replaced whole; a restored record leaves the file, so a redo skips it.
     */
    public static void restore(ReinhardtCtx ctx) throws IOException {
        CompoundTag aside = read(ctx);
        if (aside.isEmpty()) return;
        Path level = ctx.world.resolve("level.dat");
        CompoundTag root = Files.isRegularFile(level) ? AtomicNbt.readCompressed(level) : null;
        CompoundTag host = root == null ? null : root.getCompound("Data").getCompound("Player");
        for (String uuid : List.copyOf(aside.getAllKeys())) {
            CompoundTag record = aside.getCompound(uuid);
            ctx.dimensions(record);
            Path file = ctx.world.resolve("playerdata").resolve(uuid + ".dat");
            if (Files.isRegularFile(file)) {
                CompoundTag player = AtomicNbt.readCompressed(file);
                player.merge(record);
                AtomicNbt.write(player, file);
            }
            if (host != null && host.hasUUID("UUID") && host.getUUID("UUID").toString().equals(uuid)) {
                host.merge(record);
                AtomicNbt.write(root, level);
            }
            aside.remove(uuid);
            AtomicNbt.write(aside, file(ctx));
            ctx.report.count("players put back on NTM: Space's bodies");
        }
        Files.deleteIfExists(file(ctx));
    }

    private static CompoundTag read(TableCtx ctx) {
        CompoundTag saved = AtomicNbt.read(file(ctx));
        return saved == null ? new CompoundTag() : saved;
    }

    private static boolean onBody(String dim) {
        return dim.startsWith(ReinhardtSource.NAMESPACE + ":");
    }
}
