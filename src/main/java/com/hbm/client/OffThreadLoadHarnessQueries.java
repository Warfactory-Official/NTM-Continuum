package com.hbm.client;

import com.google.gson.JsonObject;
import dev.golem.core.data.CompatBlockEntity;
import dev.golem.core.harness.HarnessQueryRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * The {@code hbm_off_thread_load} harness query: loads the integrated server's block entity at {@code from} into the
 * client's at {@code to} on a fresh thread, as Krypton Hybrid loads block entity data on the network thread.
 */
public final class OffThreadLoadHarnessQueries {

    private OffThreadLoadHarnessQueries() {}

    public static void register() {
        HarnessQueryRegistry.register("hbm_off_thread_load", OffThreadLoadHarnessQueries::query);
    }

    private static JsonObject query(Minecraft mc, JsonObject params) {
        JsonObject json = new JsonObject();
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.level == null || mc.player == null || server == null) return json;
        BlockPos from = new BlockPos(params.get("fx").getAsInt(), params.get("fy").getAsInt(), params.get("fz").getAsInt());
        BlockPos to = new BlockPos(params.get("tx").getAsInt(), params.get("ty").getAsInt(), params.get("tz").getAsInt());
        ServerPlayer player = server.getPlayerList().getPlayer(mc.player.getUUID());
        // a server level hands out block entities only on its own thread
        BlockEntity found = player == null ? null : server.submit(() -> player.level().getBlockEntity(from)).join();
        if (!(found instanceof CompatBlockEntity source)) {
            json.addProperty("error", "no server block entity at " + from);
            return json;
        }
        if (!(mc.level.getBlockEntity(to) instanceof CompatBlockEntity target)) {
            json.addProperty("error", "no client block entity at " + to);
            return json;
        }
        Throwable[] thrown = new Throwable[1];
        Thread loader = new Thread(() -> {
            try {
                source.copyPersistentDataTo(target);
            } catch (RuntimeException e) {
                thrown[0] = e;
            }
        }, "hbm-off-thread-load");
        loader.start();
        try {
            loader.join(10_000L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        json.addProperty("loaded", !loader.isAlive());
        json.addProperty("error", thrown[0] == null ? "" : thrown[0].toString());
        return json;
    }
}
