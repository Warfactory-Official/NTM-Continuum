package com.hbm.client.render.world.skyfx;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

/** 1.7 {@code SkyEffect}: a client-only effect drawn after the world, positioned relative to the camera. */
public abstract class SkyEffect {

    public final ClientLevel world;

    // not actually the in-world coordinates, these are just relative to the camera
    public double posX;
    public double posY;
    public double posZ;
    public double prevPosX;
    public double prevPosY;
    public double prevPosZ;
    protected double motionX;
    protected double motionY;
    protected double motionZ;
    protected float yaw;
    protected float pitch;
    protected float prevYaw;
    protected float prevPitch;

    protected int ticksExisted = 0;
    protected boolean isExpired = false;

    public SkyEffect(ClientLevel world) {
        this.world = world;
    }

    public SkyEffect withPos(double x, double y, double z) {
        this.prevPosX = this.posX = x;
        this.prevPosY = this.posY = y;
        this.prevPosZ = this.posZ = z;
        return this;
    }

    public SkyEffect withMotion(double x, double y, double z) {
        this.motionX = x;
        this.motionY = y;
        this.motionZ = z;
        return this;
    }

    public SkyEffect withAngleMotion(float yaw, float pitch, double speed) {
        this.prevYaw = this.yaw = yaw;
        this.prevPitch = this.pitch = pitch;

        Vec3 vec = new Vec3(0, -speed, 0).zRot((float) Math.toRadians(pitch)).yRot((float) Math.toRadians(yaw));
        return this.withMotion(vec.x, vec.y, vec.z);
    }

    public void updateTick() {
        this.ticksExisted++;

        this.prevPosX = this.posX;
        this.prevPosY = this.posY;
        this.prevPosZ = this.posZ;

        this.posX += this.motionX;
        this.posY += this.motionY;
        this.posZ += this.motionZ;
    }

    /** Submits this frame's geometry; {@code pose} is camera-relative with world axes. */
    public abstract void renderTick(PoseStack pose, float interp);

    public boolean getExpired() { return this.isExpired; }
    public void expire() { this.isExpired = true; }
}
