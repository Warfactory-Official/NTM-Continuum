package com.hbm.uninos;

import com.hbm.Constants;
import dev.golem.core.platform.Lifecycle;
import dev.golem.core.world.Regions;
import net.minecraft.server.MinecraftServer;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Single-owner inbox for the net bookkeeping (graphs, endpoint tables, port nodes). Mutations arriving while a region
 * worker may run queue here and apply in the exclusive window, in arrival order. Host-less, {@link #deferring} is
 * false and every mutation is inline: the queue stays empty.
 *
 * <p>Reads need no coordination: outside the window nothing writes.
 */
public final class NetInbox {

    private static final ConcurrentLinkedQueue<Runnable> QUEUE = new ConcurrentLinkedQueue<>();
    private static volatile boolean pending;
    private static Thread drainingThread;
    private static boolean installed;
    private static volatile MinecraftServer server;

    private NetInbox() {}

    /** Registers the drain; MUST precede the drivers' own {@link Regions#exclusive} registration. */
    public static synchronized void install() {
        if (installed) return;
        installed = true;
        Lifecycle.onBeforeLevelTicks(started -> server = started);
        // Edits queued after the last server's final save belong to levels that are gone.
        Lifecycle.onServerStarting(starting -> clear());
        Regions.exclusive(NetInbox::drain, NetInbox::pending, () -> {});
    }

    /** A per-tick driver run in the exclusive window, after the drain. */
    public static void exclusive(Consumer<MinecraftServer> driver) {
        Regions.exclusive(() -> driver.accept(server));
    }

    /** {@link #exclusive(Consumer)} for an often-idle driver: {@link Regions#exclusive(Runnable, BooleanSupplier, Runnable)}. */
    public static void exclusive(Consumer<MinecraftServer> driver, Predicate<MinecraftServer> due, Consumer<MinecraftServer> idle) {
        Regions.exclusive(() -> driver.accept(server), () -> due.test(server), () -> idle.accept(server));
    }

    public static boolean deferring() {
        return !Regions.inExclusive() && drainingThread != Thread.currentThread();
    }

    /** Any op queued and not yet applied. */
    public static boolean pending() {
        return pending;
    }

    public static void defer(Runnable op) {
        QUEUE.add(op);
        pending = true;
    }

    public static void drain() {
        if (!pending) return;
        pending = false;
        for (Runnable op; (op = QUEUE.poll()) != null; ) {
            try {
                op.run();
            } catch (RuntimeException e) {
                // One broken edit must not drop the rest of the queue.
                Constants.LOG.error("Deferred net mutation failed", e);
            }
        }
    }

    private static void clear() {
        QUEUE.clear();
        pending = false;
        server = null;
    }

    /**
     * Main thread with every region worker quiesced: a save must see the queued edits. Tessellate's save, stop and
     * command boundaries quiesce first; a save from elsewhere while workers run is unsupported. Workers never see
     * the draining mark: it is keyed to the draining thread.
     */
    public static void drainForSave() {
        Regions.assertMainOrExclusive("net save");
        Thread was = drainingThread;
        drainingThread = Thread.currentThread();
        try {
            drain();
        } finally {
            drainingThread = was;
        }
    }
}
