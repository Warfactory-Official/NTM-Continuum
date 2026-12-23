package com.hbm.client.particle;

import com.hbm.client.VanishedEntities;
import dev.golem.core.data.Tags;
import dev.golem.core.render.Particles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * Something burned down to ash: a cloud of embers and ash flakes filling the volume the entity
 * occupied.
 *
 * <p>Ported from 1.12.2 {@code AshesCreator}.
 */
public class AshesCreator implements IParticleCreator {

    @Override
    public void makeParticle(ClientLevel level, Player player, RandomSource rand,
            double x, double y, double z, CompoundTag data) {

        Entity entity = level.getEntity(Tags.getIntOr(data, "entityID", -1));
        if (entity == null) return;
        VanishedEntities.vanish(entity.getId());

        int amount = Tags.getIntOr(data, "ashesCount", 0);
        float scale = Tags.getFloatOr(data, "ashesScale", 1F);

        float width = entity.getBbWidth();
        float height = entity.getBbHeight();

        for (int i = 0; i < amount; i++) {
            double px = entity.getX() + (width + scale * 2) * (rand.nextDouble() - 0.5);
            double py = entity.getY() + height * rand.nextDouble();
            double pz = entity.getZ() + (width + scale * 2) * (rand.nextDouble() - 0.5);

            Particles.add(new ParticleAshes(level, px, py, pz, scale));

            // Upstream pairs each ash flake with a ParticleFlameNT, which was an empty subclass of
            // vanilla's flame that existed only to dodge 1.12's @SideOnly construction rules. The
            // modern flame particle's constructor is private, so the vanilla particle is requested
            // directly. Same particle, one indirection fewer.
            level.addParticle(ParticleTypes.FLAME, px, py, pz, 0, 0, 0);
        }
    }
}
