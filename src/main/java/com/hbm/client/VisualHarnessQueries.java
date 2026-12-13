package com.hbm.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.hbm.client.particle.ParticleHaze;
import com.hbm.client.particle.ParticleRadiationFog;
import com.hbm.client.render.LensBenchmark;
import com.hbm.client.render.armor.ArmorRenderers;
import com.hbm.entity.effect.EntityNukeTorex;
import dev.golem.core.Ids;
import dev.golem.core.harness.HarnessQueryRegistry;
import dev.golem.core.render.BodyAnimations;
import dev.golem.core.render.Particles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.joml.Quaternionf;

/**
 * Harness queries for the visual checks. Inert unless the harness listener is running.
 *
 * <ul>
 *   <li>{@code hbm_lang_missing}: every registered {@code hbm} item, block and entity type whose display name has no
 *       translation in the client's loaded language (the name renders as its raw key).</li>
 *   <li>{@code hbm_sound}: resolves a sound event id ({@code id}) through the client sound manager and reports its
 *       sound count and first sound location; {@code play: true} also plays it at the player.</li>
 * </ul>
 */
public final class VisualHarnessQueries {

    private VisualHarnessQueries() {}

    public static void register() {
        HarnessQueryRegistry.register("hbm_lang_missing", VisualHarnessQueries::langMissing);
        HarnessQueryRegistry.register("hbm_sound", VisualHarnessQueries::sound);
        HarnessQueryRegistry.register("hbm_torex", VisualHarnessQueries::torex);
        HarnessQueryRegistry.register("hbm_haze", VisualHarnessQueries::haze);
        HarnessQueryRegistry.register("hbm_swing", VisualHarnessQueries::swing);
        HarnessQueryRegistry.register("hbm_limb_bends", VisualHarnessQueries::limbBends);
        LensBenchmark.register();
    }

    /** Client-side state of every Torex cloud: local tick, synced age, replay readiness, cloudlet count, shockwave clouds per block y. */
    private static JsonObject torex(Minecraft mc, JsonObject params) {
        JsonObject json = new JsonObject();
        JsonArray clouds = new JsonArray();
        if (mc.level != null) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (!(e instanceof EntityNukeTorex torex)) continue;
                JsonObject o = new JsonObject();
                o.addProperty("tick", torex.tickCount);
                o.addProperty("synced_age", torex.syncedAnimationAge());
                o.addProperty("max_age", torex.getMaxAge());
                o.addProperty("ready", torex.isClientAnimationReady());
                o.addProperty("cloudlets", torex.cloudlets.size());
                o.addProperty("distance", Math.sqrt(e.distanceToSqr(mc.player)));
                JsonObject shockY = new JsonObject();
                for (EntityNukeTorex.Cloudlet cloud : torex.cloudlets) {
                    if (cloud.type != EntityNukeTorex.TorexType.SHOCK) continue;
                    String y = Integer.toString(Mth.floor(cloud.posY));
                    shockY.addProperty(y, (shockY.has(y) ? shockY.get(y).getAsInt() : 0) + 1);
                }
                o.add("shock_y", shockY);
                clouds.add(o);
            }
        }
        json.add("clouds", clouds);
        return json;
    }

    /**
     * Spawns 1.7's white-phosphorus haze at x/y/z, already {@code age} ticks old (default 200, its peak), or with
     * {@code radfog} a new radiation fog cloud (peak at 200 ticks).
     */
    private static JsonObject haze(Minecraft mc, JsonObject params) {
        JsonObject json = new JsonObject();
        if (mc.level == null) return json;
        int age = params.has("age") ? params.get("age").getAsInt() : 200;
        double x = params.get("x").getAsDouble(), y = params.get("y").getAsDouble(), z = params.get("z").getAsDouble();
        Particles.add(params.has("radfog") ? new ParticleRadiationFog(mc.level, x, y, z)
                : new ParticleHaze(mc.level, x, y, z).aged(age));
        json.addProperty("spawned", true);
        return json;
    }

    private static float bendDegrees;
    private static final BodyAnimations.Bends HARNESS_BENDS = (pose, limb) -> {
        if (bendDegrees == 0F) return null;
        float rad = (float) Math.toRadians(bendDegrees);
        return switch (limb) {
            case RIGHT_ARM, LEFT_ARM -> limb.about(new Quaternionf().rotateX(-rad));
            case RIGHT_LEG, LEFT_LEG -> limb.about(new Quaternionf().rotateX(rad));
            case BODY -> limb.about(new Quaternionf().rotateX(rad / 3F));
        };
    };

    /**
     * Bends every limb by {@code degrees} (elbows forward, knees back, the waist a third of it), or with {@code off}
     * removes the bends; either way the suits are rebuilt, as they decide whether to cut when first drawn.
     */
    private static JsonObject limbBends(Minecraft mc, JsonObject params) {
        BodyAnimations.BENDS.remove(HARNESS_BENDS);
        if (!params.has("off")) {
            bendDegrees = params.has("degrees") ? params.get("degrees").getAsFloat() : 0F;
            BodyAnimations.BENDS.register(HARNESS_BENDS);
        }
        ArmorRenderers.reload();
        JsonObject json = new JsonObject();
        json.addProperty("bends", BodyAnimations.bendsLimbs());
        return json;
    }

    /** The local player's arm swing: whether it is swinging and its swing tick (vanilla's own fields). */
    private static JsonObject swing(Minecraft mc, JsonObject params) {
        JsonObject json = new JsonObject();
        if (mc.player == null) return json;
        json.addProperty("swinging", mc.player.swinging);
        json.addProperty("swing_time", mc.player.swingTime);
        return json;
    }

    private static JsonObject langMissing(Minecraft mc, JsonObject params) {
        Language lang = Language.getInstance();
        JsonArray items = new JsonArray(), blocks = new JsonArray(), entities = new JsonArray();
        int itemCount = 0, blockCount = 0, entityCount = 0;
        for (Item item : BuiltInRegistries.ITEM) {
            Identifier key = BuiltInRegistries.ITEM.getKey(item);
            if (!"hbm".equals(key.getNamespace())) continue;
            itemCount++;
            String key0 = item.getDescriptionId();
            String shown;
            try {
                shown = new ItemStack(item).getHoverName().getString();
            } catch (Throwable t) {
                shown = key0;
            }
            if (!lang.has(key0) && (shown.equals(key0) || shown.startsWith("item.") || shown.startsWith("block.")
                    || shown.endsWith(".name"))) {
                items.add(key.getPath() + " = " + shown);
            }
        }
        for (Block block : BuiltInRegistries.BLOCK) {
            Identifier key = BuiltInRegistries.BLOCK.getKey(block);
            if (!"hbm".equals(key.getNamespace())) continue;
            blockCount++;
            if (!lang.has(block.getDescriptionId())) blocks.add(key.getPath() + " = " + block.getDescriptionId());
        }
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            Identifier key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (!"hbm".equals(key.getNamespace())) continue;
            entityCount++;
            if (!lang.has(type.getDescriptionId())) entities.add(key.getPath() + " = " + type.getDescriptionId());
        }
        JsonObject json = new JsonObject();
        json.addProperty("item_count", itemCount);
        json.addProperty("block_count", blockCount);
        json.addProperty("entity_count", entityCount);
        json.add("items", items);
        json.add("blocks", blocks);
        json.add("entities", entities);
        return json;
    }

    private static JsonObject sound(Minecraft mc, JsonObject params) {
        JsonObject json = new JsonObject();
        String id = params.has("id") ? params.get("id").getAsString() : "hbm:rbmk_shutdown";
        Identifier location = Ids.parse(id);
        var events = mc.getSoundManager().getSoundEvent(location);
        json.addProperty("id", id);
        json.addProperty("resolved", events != null);
        if (events != null) {
            json.addProperty("weight", events.getWeight());
            var sound = events.getSound(RandomSource.create(0L));
            json.addProperty("sound", sound == null ? "null" : String.valueOf(sound.getLocation()));
            json.addProperty("stream", sound != null && sound.shouldStream());
        }
        if (params.has("play") && params.get("play").getAsBoolean() && mc.player != null) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(
                    SoundEvent.createVariableRangeEvent(location), 1.0F, 1.0F));
            json.addProperty("played", true);
        }
        return json;
    }
}
