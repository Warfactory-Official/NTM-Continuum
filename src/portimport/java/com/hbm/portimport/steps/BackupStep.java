package com.hbm.portimport.steps;

import com.hbm.config.GeneralConfig;
import com.hbm.portimport.Names;
import com.hbm.portimport.engine.AtomicNbt;
import com.hbm.portimport.engine.Ctx;
import com.hbm.portimport.engine.ImportState;
import com.hbm.portimport.engine.Step;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Set;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/**
 * Copies the whole world next to itself before anything is written, and refuses when the disk cannot hold the copy.
 * {@code 1.93_deImportBackup=false} in {@code hbm.cfg} or {@code -Dhbm.<id>import.backup=none} skips it. The finished
 * backup's folder name is written to {@code Names.backupRecord()} in the world; an earlier or interrupted backup can lie
 * beside it.
 */
public final class BackupStep<C extends Ctx> implements Step<C> {

    @Override
    public String id() {
        return "backup@1";
    }

    @Override
    public boolean applies(C ctx) {
        return GeneralConfig.deImportBackup && !"none".equals(System.getProperty("hbm." + ctx.names.id() + "import.backup"));
    }

    @Override
    public boolean run(C ctx, @Nullable MinecraftServer server) throws IOException {
        Path world = ctx.world;
        Names names = ctx.names;
        // this import's own files stay behind, or opening the backup would carry on converting it
        Set<String> skipped = Set.of("session.lock", names.stateFile(), names.stateFile() + ImportState.PREV, names.journal(),
                names.backupRecord());
        long size = size(world);
        if (Files.getFileStore(world).getUsableSpace() < size + (64L << 20))
            throw new IOException("not enough disk space for a backup of " + (size >> 20) + " MB; free some or set 1.93_deImportBackup=false in hbm.cfg");
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path target = names.backupFolder(world, stamp);
        Files.walkFileTree(world, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                Files.createDirectories(target.resolve(world.relativize(dir).toString()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                if (!skipped.contains(file.getFileName().toString()))
                    Files.copy(file, target.resolve(world.relativize(file).toString()));
                return FileVisitResult.CONTINUE;
            }
        });
        AtomicNbt.write(target.getFileName().toString().getBytes(StandardCharsets.UTF_8), world.resolve(names.backupRecord()));
        ctx.report.line("backup: " + target);
        ctx.report.count("backup MB", size >> 20);
        return true;
    }

    private static long size(Path world) throws IOException {
        long[] total = new long[1];
        Files.walkFileTree(world, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                total[0] += attrs.size();
                return FileVisitResult.CONTINUE;
            }
        });
        return total[0];
    }
}
