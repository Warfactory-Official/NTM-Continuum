package com.hbm.handler;

import net.minecraft.world.phys.Vec3;

/**
 * Where a spent casing leaves a weapon and how hard. Ported from 1.12.2's {@code CasingEjector};
 * the 1.12.2 {@code Vec3} triples become {@link Vec3}.
 */
public class CasingEjector implements Cloneable {

    protected Vec3 posOffset = Vec3.ZERO;
    protected Vec3 initialMotion = Vec3.ZERO;
    protected float randomYaw;
    protected float randomPitch;

    public CasingEjector setOffset(double x, double y, double z) {
        this.posOffset = new Vec3(x, y, z);
        return this;
    }

    public CasingEjector setMotion(double x, double y, double z) {
        this.initialMotion = new Vec3(x, y, z);
        return this;
    }

    public CasingEjector setAngleRange(float yaw, float pitch) {
        this.randomYaw = yaw;
        this.randomPitch = pitch;
        return this;
    }

    public Vec3 getOffset() {
        return posOffset;
    }

    public Vec3 getMotion() {
        return initialMotion;
    }

    public float getYawFactor() {
        return randomYaw;
    }

    public float getPitchFactor() {
        return randomPitch;
    }

    @Override
    public CasingEjector clone() {
        try {
            return (CasingEjector) super.clone();
        } catch (CloneNotSupportedException e) {
            return new CasingEjector();
        }
    }
}
