package com.hbm.client.render.armor;

import dev.golem.core.render.HumanoidPose;
import dev.golem.core.world.ArmorSlot;
import org.jspecify.annotations.Nullable;

/** What a worn suit's declaration reads: one model for all four slots, replayed once per slot. */
public final class ArmorPose {

    public ArmorSlot slot;
    public HumanoidPose wearer;
    /** Set while only the sleeves are drawn on a first-person view's arms; the wearer is then null. */
    public ArmorRenderer.@Nullable ArmFrames arms;
}
