package com.hbm.api.script;

import com.hbm.api.environment.Environment;
import com.hbm.api.event.HbmEvents;
import dev.golem.core.script.ScriptEvent;
import dev.golem.core.script.Scripts;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.server.level.ServerLevel;

/**
 * HBM's offer to scripts (KubeJS), through Golem Core's neutral {@link Scripts}: the {@code HBM} global
 * ({@link HbmScriptApi}) and the observe-only {@code HBMEvents} for nuclear blasts, detonations, explosions,
 * and entity irradiation. Inert when KubeJS is not installed.
 */
public final class HbmScripts {

    private HbmScripts() {}

    public static final Scripts.Group EVENTS = Scripts.group("HBMEvents");

    /** {@link Environment#NUCLEAR_BLAST} as a payload: a nuclear blast of {@code radius} blocks at {@code x}/{@code z}. */
    public record NuclearBlast(ServerLevel level, double x, double z, float radius) {}

    public static final ScriptEvent<NuclearBlast> NUCLEAR_BLAST = EVENTS.server("nuclearBlast", NuclearBlast.class);
    public static final ScriptEvent<HbmEvents.Explosion> EXPLOSION = EVENTS.server("explosion", HbmEvents.Explosion.class);
    public static final ScriptEvent<HbmEvents.BombDetonated> BOMB_DETONATED =
            EVENTS.server("bombDetonated", HbmEvents.BombDetonated.class);
    public static final ScriptEvent<HbmEvents.EntityIrradiated> ENTITY_IRRADIATED =
            EVENTS.server("entityIrradiated", HbmEvents.EntityIrradiated.class);

    private static final AtomicBoolean DECLARED = new AtomicBoolean();

    /** From {@code HbmEntry.declare}: the binding and event forwarding. Idempotent. */
    public static void declare() {
        if (!DECLARED.compareAndSet(false, true)) return;
        Scripts.binding("HBM", () -> HbmScriptApi.INSTANCE);
        Scripts.onStartupScriptsLoaded(HbmScripts::forward);
    }

    /** One forwarding listener per hook; each posts only when a script listens. */
    private static void forward() {
        Environment.NUCLEAR_BLAST.register((level, x, z, radius) -> {
            if (NUCLEAR_BLAST.active()) NUCLEAR_BLAST.post(new NuclearBlast(level, x, z, radius));
        });
        HbmEvents.EXPLOSION.register(event -> {
            if (EXPLOSION.active()) EXPLOSION.post(event);
        });
        HbmEvents.BOMB_DETONATED.register(event -> {
            if (BOMB_DETONATED.active()) BOMB_DETONATED.post(event);
        });
        HbmEvents.ENTITY_IRRADIATED.register(event -> {
            if (ENTITY_IRRADIATED.active()) ENTITY_IRRADIATED.post(event);
        });
    }
}
