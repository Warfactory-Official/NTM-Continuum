package com.hbm.items;

import dev.golem.core.dejson.Atlases;
import dev.golem.core.dejson.Dejson;
import dev.golem.core.dejson.Models;
import dev.golem.core.dejson.Slots;
import dev.golem.core.render.display.DisplaySlot;
import dev.golem.core.render.display.Pose17;
import java.util.EnumMap;
import java.util.Map;
import org.joml.Matrix4f;

/**
 * Shared item model frames and sprite atlases for the nuclear-bombs-only build.
 */
public final class ModItemModels {

    private static final String NS = "hbm";
    private static boolean declared;

    private ModItemModels() {}

    public static void declare() {
        if (declared) return;
        declared = true;

        machineFrames();
        Atlases.directories("minecraft", "blocks", "blocks", "blocks/", "gui/fluids", "gui/fluids/");
        Atlases.directories("minecraft", "items", "items", "items/");
    }

    private static void machineFrames() {
        machineFrame("machine", Pose17.Klass.ITEM_RENDER_BASE);
        machineFrame("weapon", Pose17.Klass.ITEM_RENDER_WEAPON);
        machineFrame("weapon_full3d", ItemRenderTransformerPoses.withVanillaLeftHands(
                Pose17.frames(Pose17.Klass.ITEM_RENDER_WEAPON_FULL3D)));
        weaponFlatFrame();
        spriteFrames();
        handheldFull3D();
    }

    private static void machineFrame(String name, Pose17.Klass klass) {
        machineFrame(name, Pose17.frames(klass));
    }

    private static void machineFrame(String name, Map<DisplaySlot, Matrix4f> frame) {
        Dejson.item(NS, name + "_obj_context_base")
                .models(Models.guiLight("side", Models.display(frame,
                        Models.parented("minecraft:block/block",
                                Slots.of("particle", "minecraft:block/iron_block")))))
                .register();
        Dejson.item(NS, name + "_obj_context_legacy")
                .models(Models.guiLight("side", Models.display(frame,
                        Models.parented("minecraft:builtin/entity", Slots.EMPTY))))
                .register();
    }

    private static void weaponFlatFrame() {
        Dejson.item(NS, "weapon_obj_flat_legacy")
                .models(Models.guiLight("front", Models.display(Pose17.frames(Pose17.Klass.ITEM_RENDER_WEAPON),
                        Models.parented("minecraft:builtin/entity", Slots.EMPTY))))
                .register();
        Dejson.item(NS, "weapon_full3d_obj_flat_legacy")
                .models(Models.guiLight("front", Models.display(ItemRenderTransformerPoses.withVanillaLeftHands(
                        Pose17.frames(Pose17.Klass.ITEM_RENDER_WEAPON_FULL3D)),
                        Models.parented("minecraft:builtin/entity", Slots.EMPTY))))
                .register();
    }

    private static void spriteFrames() {
        Map<DisplaySlot, Matrix4f> generated = new EnumMap<>(DisplaySlot.class);
        generated.put(DisplaySlot.GUI, new Matrix4f());
        generated.put(DisplaySlot.GROUND, vanillaPose(DisplaySlot.GROUND, 0, 0, 0, 0, 2, 0, 0.5F));
        generated.put(DisplaySlot.HEAD, vanillaPose(DisplaySlot.HEAD, 0, 180, 0, 0, 13, 7, 1F));
        generated.put(DisplaySlot.FIXED, vanillaPose(DisplaySlot.FIXED, 0, 180, 0, 0, 0, 0, 1F));
        for (DisplaySlot slot : new DisplaySlot[]{DisplaySlot.THIRD_PERSON_RIGHT_HAND, DisplaySlot.THIRD_PERSON_LEFT_HAND}) {
            generated.put(slot, vanillaPose(slot, 0, 0, 0, 0, 3, 1, 0.55F));
        }
        for (DisplaySlot slot : new DisplaySlot[]{DisplaySlot.FIRST_PERSON_RIGHT_HAND, DisplaySlot.FIRST_PERSON_LEFT_HAND}) {
            generated.put(slot, vanillaPose(slot, 0, -90, 25, 1.13F, 3.2F, 1.13F, 0.68F));
        }
        Map<DisplaySlot, Matrix4f> handheld = new EnumMap<>(generated);
        handheld.put(DisplaySlot.THIRD_PERSON_RIGHT_HAND,
                vanillaPose(DisplaySlot.THIRD_PERSON_RIGHT_HAND, 0, -90, 55, 0, 4, 0.5F, 0.85F));
        handheld.put(DisplaySlot.THIRD_PERSON_LEFT_HAND,
                vanillaPose(DisplaySlot.THIRD_PERSON_LEFT_HAND, 0, 90, -55, 0, 4, 0.5F, 0.85F));
        handheld.put(DisplaySlot.FIRST_PERSON_LEFT_HAND,
                vanillaPose(DisplaySlot.FIRST_PERSON_LEFT_HAND, 0, 90, -25, 1.13F, 3.2F, 1.13F, 0.68F));
        for (Map.Entry<String, Map<DisplaySlot, Matrix4f>> frame : Map.of("generated", generated, "handheld", handheld).entrySet()) {
            Dejson.item(NS, frame.getKey() + "_sprite_legacy")
                    .models(Models.guiLight("front", Models.display(frame.getValue(),
                            Models.parented("minecraft:builtin/entity", Slots.EMPTY))))
                    .register();
        }
    }

    private static void handheldFull3D() {
        Dejson.model(NS + ":item/handheld_full3d", Models.display(ItemRenderTransformerPoses.full3D(),
                Models.parented("minecraft:item/handheld", Slots.EMPTY)));
    }

    private static Matrix4f vanillaPose(DisplaySlot slot, float rx, float ry, float rz, float tx, float ty, float tz,
                                        float scale) {
        boolean left = slot.leftHand();
        return new Matrix4f()
                .translate(0.5F, 0.5F, 0.5F)
                .translate((left ? -tx : tx) / 16F, ty / 16F, tz / 16F)
                .rotateXYZ((float) Math.toRadians(rx), (float) Math.toRadians(left ? -ry : ry),
                        (float) Math.toRadians(left ? -rz : rz))
                .scale(scale)
                .translate(-0.5F, -0.5F, -0.5F);
    }
}
