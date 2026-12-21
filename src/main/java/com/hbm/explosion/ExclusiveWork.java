package com.hbm.explosion;

import com.hbm.Constants;
import dev.golem.core.platform.Lifecycle;
import dev.golem.core.world.Regions;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * Work spanning many regions or loading chunks (blast columns, ray destruction, fallout apply, wasteland sweeps, train
 * motion) runs in the exclusive window, every region worker quiesced. Host-less {@link #run} is an inline call and the
 * queue stays empty.
 */
public final class ExclusiveWork {

    private record Op(Entity owner, Runnable work) {}

    private static final ConcurrentLinkedQueue<Op> QUEUE = new ConcurrentLinkedQueue<>();
    private static boolean installed;

    private ExclusiveWork() {}

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        Regions.exclusive(ExclusiveWork::drain, () -> !QUEUE.isEmpty(), () -> {});
        Lifecycle.onServerStarting(server -> QUEUE.clear());
        Lifecycle.onServerStopping(server -> QUEUE.clear());
    }

    /** Server level, hosted, outside the window: the caller re-submits itself through {@link #run} and returns. */
    public static boolean deferred(Level level) {
        return !level.isClientSide() && !Regions.inExclusive();
    }

    /** Ownerless work always runs. */
    public static void run(Runnable work) {
        if (Regions.inExclusive()) work.run();
        else QUEUE.add(new Op(null, work));
    }

    /**
     * Owned work is skipped when its entity was removed before the window; an op that throws discards its owner. A
     * client copy runs inline: it shares this code and must never reach the server queue.
     */
    public static void run(Entity owner, Runnable work) {
        if (owner.level().isClientSide() || Regions.inExclusive()) work.run();
        else QUEUE.add(new Op(owner, work));
    }

    /** Players are main-owned; every other victim belongs to the region owning its position. */
    public static void onVictim(ServerLevel level, Entity victim, Runnable work) {
        if (victim instanceof ServerPlayer) Regions.onMain(level, null, work);
        else Regions.onOwner(level, victim.blockPosition(), work);
    }

    private static void drain() {
        for (Op op; (op = QUEUE.poll()) != null; ) {
            if (op.owner != null && op.owner.isRemoved()) continue;
            try {
                op.work.run();
            } catch (RuntimeException e) {
                // one failed blast step must not stall the queue or the tick; errors still propagate
                Constants.LOG.error("Deferred blast step failed", e);
                if (op.owner != null) op.owner.discard();
            }
        }
    }
}
