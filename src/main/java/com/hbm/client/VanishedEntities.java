package com.hbm.client;

import dev.golem.core.client.ClientTicks;
import dev.golem.core.client.EntityRenderHooks;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

/**
 * 1.7 {@code ClientProxy.vanish}/{@code isVanished}: a living entity this client stops drawing for a while, two
 * seconds unless given, so a corpse disappears the moment its ashes, skeleton or giblets take its place. Kept by
 * entity id, as 1.7 kept it, so a vanish that arrives before its entity still applies once the entity is known.
 */
public final class VanishedEntities {

    /** 1.7 {@code vanish(ent)}: two seconds. */
    public static final int DEFAULT_MILLIS = 2_000;

    private static final Int2LongOpenHashMap VANISHED = new Int2LongOpenHashMap();
    private static boolean installed;

    private VanishedEntities() {}

    /** 1.7 cancelled {@code RenderLivingEvent.Pre} for a vanished entity, so only living ones are hidden. */
    public static void install() {
        if (installed) return;
        installed = true;
        EntityRenderHooks.HIDDEN.register(entity -> entity instanceof LivingEntity && isVanished(entity));
        ClientTicks.onEndTick(VanishedEntities::prune);
    }

    public static void vanish(int entityId) {
        vanish(entityId, DEFAULT_MILLIS);
    }

    /** 1.7 {@code vanish(ent, duration)}: hidden for {@code millis} from now, replacing an earlier window. */
    public static void vanish(int entityId, int millis) {
        VANISHED.put(entityId, System.currentTimeMillis() + millis);
    }

    public static boolean isVanished(@Nullable Entity entity) {
        return entity != null && VANISHED.get(entity.getId()) > System.currentTimeMillis();
    }

    private static void prune() {
        if (VANISHED.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (var iterator = VANISHED.int2LongEntrySet().fastIterator(); iterator.hasNext(); ) {
            if (iterator.next().getLongValue() <= now) iterator.remove();
        }
    }
}
