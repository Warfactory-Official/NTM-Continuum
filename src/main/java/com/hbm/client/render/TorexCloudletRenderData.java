package com.hbm.client.render;

import com.hbm.entity.effect.EntityNukeTorex;
import com.hbm.entity.effect.EntityNukeTorex.Cloudlet;
import dev.golem.core.render.Billboards;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Random;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Torex cloudlets and flare as billboard rows. */
public final class TorexCloudletRenderData {

    private static final Comparator<Cloudlet> CLOUD_SORTER = (first, second) -> {
        int distance = Double.compare(second.renderSortDistanceSq, first.renderSortDistanceSq);
        return distance != 0 ? distance
                : Long.compare(first.getCreationOrdinal(), second.getCreationOrdinal());
    };

    private TorexCloudletRenderData() {}

    public static void sort(EntityNukeTorex cloud, Vec3 camera) {
        if (cloud.lastRenderSortTick == cloud.tickCount
                && Double.compare(cloud.lastRenderSortCameraX, camera.x) == 0
                && Double.compare(cloud.lastRenderSortCameraY, camera.y) == 0
                && Double.compare(cloud.lastRenderSortCameraZ, camera.z) == 0) return;
        for (Cloudlet cloudlet : cloud.cloudlets) {
            double dx = camera.x - cloudlet.posX;
            double dy = camera.y - cloudlet.posY;
            double dz = camera.z - cloudlet.posZ;
            cloudlet.renderSortDistanceSq = dx * dx + dy * dy + dz * dz;
        }
        sort(cloud.cloudlets);
        cloud.lastRenderSortTick = cloud.tickCount;
        cloud.lastRenderSortCameraX = camera.x;
        cloud.lastRenderSortCameraY = camera.y;
        cloud.lastRenderSortCameraZ = camera.z;
    }

    private static final int DIGIT_BITS = 11;
    private static final int DIGITS = 1 << DIGIT_BITS;
    private static final int[] ENDS = new int[DIGITS];
    // render thread only; reused, as new ones would be hundreds of kilobytes of garbage per frame
    private static Cloudlet[] items = {}, nextItems = {};
    private static int[] keys = {}, nextKeys = {};

    /** The order of {@code cloudlets.sort(CLOUD_SORTER)}, by a stable radix sort on the distance rounded to a float. */
    private static void sort(ArrayList<Cloudlet> cloudlets) {
        int size = cloudlets.size();
        if (items.length < size) {
            items = new Cloudlet[size + size / 2];
            nextItems = new Cloudlet[items.length];
            keys = new int[items.length];
            nextKeys = new int[items.length];
        }
        cloudlets.toArray(items);
        // inverted, so the farthest comes first; floatToIntBits puts a NaN before every number, as Double.compare does
        for (int i = 0; i < size; i++) keys[i] = ~Float.floatToIntBits((float) items[i].renderSortDistanceSq);
        for (int shift = 0; shift < Integer.SIZE; shift += DIGIT_BITS) sortByDigit(size, shift);
        sortTies(size);
        for (int i = 0; i < size; i++) cloudlets.set(i, items[i]);
        // do not keep a removed cloud reachable
        Arrays.fill(items, 0, size, null);
        Arrays.fill(nextItems, 0, size, null);
    }

    private static void sortByDigit(int size, int shift) {
        Arrays.fill(ENDS, 0);
        for (int i = 0; i < size; i++) ENDS[keys[i] >>> shift & DIGITS - 1]++;
        for (int digit = 1; digit < DIGITS; digit++) ENDS[digit] += ENDS[digit - 1];
        for (int i = size - 1; i >= 0; i--) {
            int to = --ENDS[keys[i] >>> shift & DIGITS - 1];
            nextKeys[to] = keys[i];
            nextItems[to] = items[i];
        }
        int[] sortedKeys = nextKeys;
        nextKeys = keys;
        keys = sortedKeys;
        Cloudlet[] sortedItems = nextItems;
        nextItems = items;
        items = sortedItems;
    }

    /** Equal keys may be distances that only differ as doubles. */
    private static void sortTies(int size) {
        int from = 0;
        for (int i = 1; i <= size; i++) {
            if (i < size && keys[i] == keys[from]) continue;
            if (i - from > 1) Arrays.sort(items, from, i, CLOUD_SORTER);
            from = i;
        }
    }

    /** 1.7 FULLBRIGHT: the entity's getBrightnessForRender (15728880) lights every cloudlet and flare. */
    private static final int FULLBRIGHT = 0x00F000F0;

    /**
     * 1.7 RenderTorex.tessellateCloudlet: the interpolated, scale-mapped position; the cloudlet's own
     * scale as the half edge; colour times 0.9 (condensation) or 0.75 * colorMod, clamped as the 1.7
     * tessellator clamped; the cloudlet alpha; fullbright.
     */
    public static void write(EntityNukeTorex cloud, float partialTicks, Billboards.RowWriter writer) {
        double originX = cloud.getX(), originY = cloud.getY(), originZ = cloud.getZ();
        float scale = (float) cloud.getScale();
        double greying = cloud.getGreying();
        float cloudAlpha = cloud.getAlpha();
        for (Cloudlet c : cloud.cloudlets) {
            float brightness = c.type == EntityNukeTorex.TorexType.CONDENSATION ? 0.9F : 0.75F * c.colorMod;
            if (c.getClass() != Cloudlet.class) {
                // an addon's cloudlet may override any getter
                writer.row(c.getInterpX(partialTicks), c.getInterpY(partialTicks), c.getInterpZ(partialTicks),
                        c.getScale(),
                        channel(c.getInterpColor(0, partialTicks), brightness),
                        channel(c.getInterpColor(1, partialTicks), brightness),
                        channel(c.getInterpColor(2, partialTicks), brightness),
                        c.getAlpha(), FULLBRIGHT);
                continue;
            }
            // same results as the getters, but the cloud's own values are read only once per frame
            boolean shock = c.type == EntityNukeTorex.TorexType.SHOCK;
            boolean condensation = c.type == EntityNukeTorex.TorexType.CONDENSATION;
            double x = c.prevPosX + (c.posX - c.prevPosX) * partialTicks;
            double y = c.prevPosY + (c.posY - c.prevPosY) * partialTicks;
            double z = c.prevPosZ + (c.posZ - c.prevPosZ) * partialTicks;
            float life = (float) c.age / (float) c.cloudletLife;
            float size = c.startingScale + life * c.growingScale;
            if (!shock) {
                x = (x - originX) * scale + originX;
                y = (y - originY) * scale + originY;
                z = (z - originZ) * scale + originZ;
                size *= scale;
            }
            double red = 1D, green = 1D, blue = 1D;
            float alpha = (1F - life) * cloudAlpha;
            if (condensation) {
                alpha *= 0.25;
            } else {
                double grey = c.type == EntityNukeTorex.TorexType.RING ? greying + 1 : greying;
                red = (c.prevColorR + (c.colorR - c.prevColorR) * partialTicks) * grey;
                green = (c.prevColorG + (c.colorG - c.prevColorG) * partialTicks) * grey;
                blue = (c.prevColorB + (c.colorB - c.prevColorB) * partialTicks) * grey;
            }
            writer.row(x, y, z, size, channel(red, brightness), channel(green, brightness),
                    channel(blue, brightness), Mth.clamp(alpha, 0.0001F, 1F), FULLBRIGHT);
        }
    }

    /**
     * 1.7 RenderTorex.flashWrapper: for the first 100 ticks, three white additive billboards of half edge
     * {@code 25 * rollerSize} scattered around the core head by a {@code new Random(entityId)} gaussian, fading
     * linearly to nothing. Simulation-space values, not mapped by the scale, as 1.7 drew them.
     */
    public static void writeFlare(EntityNukeTorex cloud, float partialTicks, Billboards.RowWriter writer) {
        if (cloud.tickCount >= 101) return;
        double age = Math.min(cloud.tickCount + partialTicks, 100);
        float alpha = (float) ((100D - age) / 100F);

        Random rand = new Random(cloud.getId());
        for (int i = 0; i < 3; i++) {
            float x = (float) (rand.nextGaussian() * 0.5F * cloud.rollerSize);
            float y = (float) (rand.nextGaussian() * 0.5F * cloud.rollerSize);
            float z = (float) (rand.nextGaussian() * 0.5F * cloud.rollerSize);
            writer.row(cloud.getX() + x, cloud.getY() + y + cloud.coreHeight, cloud.getZ() + z,
                    (float) (25 * cloud.rollerSize), 1F, 1F, 1F, alpha, FULLBRIGHT);
        }
    }

    private static float channel(double color, float brightness) {
        float value = (float) color * brightness;
        return value < 0F ? 0F : value > 1F ? 1F : value;
    }
}
