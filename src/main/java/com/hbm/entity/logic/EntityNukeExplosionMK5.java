package com.hbm.entity.logic;

import com.hbm.Constants;
import com.hbm.advancement.AwardRegions;
import com.hbm.advancement.DetonationTrigger;
import com.hbm.advancement.HbmCriteria;
import com.hbm.api.environment.Environment;
import com.hbm.config.GeneralConfig;
import com.hbm.saveddata.satellites.SatelliteDetector;
import dev.golem.core.data.SynchedData;
import dev.golem.core.data.Tags;

import dev.golem.core.data.CompatEntity;
import com.hbm.config.BombConfig;
import com.hbm.entity.ModEntities;
import com.hbm.entity.effect.EntityFalloutRain;
import com.hbm.explosion.ExclusiveWork;
import com.hbm.explosion.ExplosionNukeGeneric;
import com.hbm.explosion.ExplosionNukeRayBatched;
import com.hbm.explosion.SubLevelBlasts;
import com.hbm.interfaces.IExplosionRay;
import com.hbm.util.ContaminationUtil;
import com.hbm.util.Owners;
import com.hbm.util.ContaminationUtil.ContaminationType;
import com.hbm.util.ContaminationUtil.HazardType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import dev.golem.core.data.DataIn;
import dev.golem.core.data.DataOut;
import dev.golem.core.hook.Hook;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jspecify.annotations.Nullable;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.UUID;

/**
 * The invisible logic entity that drives a nuclear blast over many ticks: each tick it damages nearby
 * entities and advances the {@link ExplosionNukeRayBatched} crater, removing itself when the crater
 * completes. Ported from 1.12.2's {@code EntityNukeExplosionMK5}.
 *
 * <p>It carries no model: a vanilla {@code NoopRenderer} is registered for it (see
 * {@code HbmEntityRenderers}). The strength is {@code 2 * radius}; for the Fat Man that is
 * {@code 2 * 175}.
 *
 * <p>While the blast is young (first 10 ticks, strength ≥ 75) it also pulses radiation into every
 * living entity in range ({@link #radiate}), and when the crater completes it spawns the
 * {@link EntityFalloutRain} sweep (scale {@code radius·2.5 + falloutAdd}, scaled by
 * {@code BombConfig.falloutRange}%).
 *
 * <p>Like 1.12.2's {@code EntityExplosionChunkloading}, it holds its own chunk forced for as long as
 * the crater is running: a blast that outlives the player walking away must keep carving.
 *
 * <p><b>Deferred vs 1.12.2:</b> the glowing-one conversion (tick-42 seam below: the mob isn't ported),
 * the Manhattan advancement, and the threaded explosion algorithms. The detonator is
 * tracked for those future hooks but otherwise unused.
 */
public class EntityNukeExplosionMK5 extends CompatEntity implements Owners.Carrier {

    @FunctionalInterface
    public interface RayFactory {
        /** Another mod's crater ray for this blast, or null to leave it to the next listener or HBM's own. */
        @Nullable IExplosionRay create(Level level, int x, int y, int z, int strength, int radius);
    }

    /** The first non-null ray wins; with none, {@link ExplosionNukeRayBatched} runs. */
    public static final Hook<RayFactory> RAY = Hook.of(listeners -> (level, x, y, z, strength, radius) -> {
        for (RayFactory listener : listeners) {
            IExplosionRay ray = listener.create(level, x, y, z, strength, radius);
            if (ray != null) return ray;
        }
        return null;
    });

    private int strength;
    private int radius;
    private boolean fallout = true;
    private int falloutAdd = 0;
    /** The layer this blast's fallout rain lays in place of {@code hbm:fallout}; saved with the blast. */
    private @Nullable Block falloutLayer;

    private IExplosionRay explosion;
    private boolean initialized = false;
    /** {@link com.hbm.api.environment.Environment#NUCLEAR_BLAST} told (not saved: 1.7's ticksExisted was not either). */
    private boolean announced = false;

    public @Nullable UUID detonator;

    @Override
    public @Nullable UUID protectionOwner() {
        return detonator;
    }

    @Override
    public void setProtectionOwner(@Nullable UUID owner) {
        detonator = owner;
    }

    /** Radius 0: upstream's explosion base claims only the chunk it sits in. */
    private final EntityChunkLoader chunkLoader = new EntityChunkLoader(this, 0);

    public EntityNukeExplosionMK5(EntityType<?> type, Level level) {
        super(type, level);
    }

    /** Builds (but does not spawn) a blast of the given radius centred at the coordinates. */
    public static EntityNukeExplosionMK5 statFac(Level level, int r, double x, double y, double z) {
        if (r == 0) r = 25;

        EntityNukeExplosionMK5 mk5 = new EntityNukeExplosionMK5(ModEntities.NUKE_EXPLOSION_MK5.get(), level);
        mk5.strength = 2 * r;
        mk5.radius = r;
        mk5.setPos(x, y, z);
        if (BombConfig.disableNuclear) mk5.fallout = false;
        return mk5;
    }

    /** Like {@link #statFac} but with the radiation pulse + fallout disabled. */
    public static EntityNukeExplosionMK5 statFacNoRad(Level level, int r, double x, double y, double z) {
        EntityNukeExplosionMK5 mk5 = statFac(level, r, x, y, z);
        mk5.fallout = false;
        return mk5;
    }

    /** Extends the fallout scale by the given number of blocks (dirty-bomb style additions). */
    public EntityNukeExplosionMK5 moreFallout(int falloutAdd) {
        this.falloutAdd = falloutAdd;
        return this;
    }

    /** The layer this blast's fallout rain lays in place of {@code hbm:fallout}; saved with the blast. */
    public EntityNukeExplosionMK5 falloutLayer(Block layer) {
        this.falloutLayer = layer;
        return this;
    }

    @Override
    protected void defineData(SynchedData data) {
        // No synced data: the entity is invisible and purely server-driven.
    }

    @Override
    protected boolean onHurt(DamageSource source, float damage) {
        // The blast cannot be damaged/killed by anything.
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) return;

        chunkLoader.tick();

        // hbm-space CelestialNukeShockHandler.onEntityJoinWorld: announced once, on the blast's first server tick
        if (!announced) {
            announced = true;
            if (level() instanceof ServerLevel server) {
                Environment.nuclearBlast(server, getX(), getY(), getZ(), radius, strength);
            }
        }

        if (strength == 0) {
            discard();
            return;
        }

        // 1.7 MK5.onUpdate: achManhattan for every player in the world, on every tick the blast lives
        if (level() instanceof ServerLevel server) {
            AwardRegions.inLevel(server, p -> HbmCriteria.detonation(p,
                    DetonationTrigger.Kind.NUKE));
        }

        ExclusiveWork.run(this, () -> {
            // entity gather, ray reads and victim hand-offs span foreign regions
            double r2 = this.radius * 2.0D;
            List<Entity> list = level().getEntities(this,
                    new AABB(getX() - r2, getY() - r2, getZ() - r2, getX() + r2, getY() + r2, getZ() + r2));

            // The initial radiation pulse: enormous at detonation, falling off hard over the first 10
            // ticks (the explosion != null gate means it starts on tick 2, like the original).
            if (fallout && explosion != null && tickCount < 10 && strength >= 75) {
                radiate(list, 2_500_000F / (tickCount * 5 + 1));
            }

            ExplosionNukeGeneric.dealDamage(level(), Owners.sourceOf(this), list, getX(), getY(), getZ(), r2, 250F);

            if (fallout && tickCount == 42) {
                // TODO(mobs): EntityGlowingOne.convertInRadiusToGlow(level, x, y, z, radius * 1.5) once the mob lands
            }

            // Create the crater raytracer once.
            if (!initialized) {
                int x = (int) getX(), y = (int) getY(), z = (int) getZ();
                IExplosionRay custom = RAY.isEmpty() ? null : RAY.invoker().create(level(), x, y, z, strength, radius);
                explosion = custom != null ? custom : new ExplosionNukeRayBatched(level(), x, y, z, strength, radius);
                explosion.setDetonator(detonator);
                SatelliteDetector.reportEvent(level(), SatelliteDetector.DURATION_HIGH,
                        SatelliteDetector.BurstIntensity.HIGH, getX(), getZ());
                SubLevelBlasts.crater(level(), position(), radius);
                initialized = true;
            }

            if (!explosion.isComplete()) {
                explosion.update(BombConfig.mk5);
            } else {
                if (explosion instanceof ExplosionNukeRayBatched batched && batched.hasFailed()) {
                    Constants.LOG.error("[NUKE] blast aborted after a ray worker failure; fallout suppressed");
                    discard();
                    return;
                }
                if (GeneralConfig.logDiagnostics()) Constants.LOG.info("[NUKE] blast entity finished at tick {}", tickCount);
                spawnFallout();
                discard();
            }
        });
    }

    private void spawnFallout() {
        if (!fallout) return;
        // 1.7 EntityNukeExplosionMK5:90: (int)(length * 2.5 + falloutAdd) * falloutRange / 100.
        EntityFalloutRain rain = new EntityFalloutRain(ModEntities.FALLOUT_RAIN.get(), level());
        rain.setPos(getX(), getY(), getZ());
        rain.setScale((int) (this.radius * 2.5 + falloutAdd) * BombConfig.falloutRange / 100);
        if (falloutLayer != null) rain.falloutLayer(falloutLayer);
        Owners.give(rain, detonator);
        if (level().addFreshEntity(rain)) rain.startChunkLoading();
    }

    /**
     * The early-blast radiation pulse: per living entity, a ray from the blast centre to its eyes
     * accumulates the explosion resistance of every block on the way; the dose falls off with the
     * summed resistance and the squared distance, then applies as RAD_BYPASS (no hazmat reduction).
     */
    private void radiate(List<Entity> entities, float rads) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (Entity entity : entities) {
            if (!(entity instanceof LivingEntity living)) continue;

            double dx = living.getX() - getX();
            double dy = (living.getY() + living.getEyeHeight()) - getY();
            double dz = living.getZ() - getZ();
            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len <= 0.0001D) continue;
            dx /= len; dy /= len; dz /= len;

            double res = 0D;
            int steps = (int) Math.floor(len);
            for (int i = 1; i < steps; i++) {
                int ix = (int) Math.floor(getX() + dx * i);
                int iy = (int) Math.floor(getY() + dy * i);
                int iz = (int) Math.floor(getZ() + dz * i);
                res += level().getBlockState(pos.set(ix, iy, iz)).getBlock().getExplosionResistance();
            }
            if (res < 1.0) res = 1.0;

            double eRads = rads;
            eRads /= res;
            eRads /= len * len;
            final double dose = eRads;
            ExclusiveWork.onVictim((ServerLevel) level(), living, () ->
                    ContaminationUtil.contaminate(living, HazardType.RADIATION, ContaminationType.RAD_BYPASS, dose,
                            Owners.sourceOf(this)));
        }
    }

    public EntityNukeExplosionMK5 setDetonator(Entity detonator) {
        this.detonator = Owners.of(detonator);
        return this;
    }

    /** Diagnostics and GameTests: whether this blast will emit the later fallout sweep. */
    public boolean hasFallout() {
        return fallout;
    }

    /** Diagnostics and GameTests: the configured crater radius, before the strength multiplier. */
    public int getRadius() {
        return radius;
    }

    /** Diagnostics and deterministic crater benchmark assertion. */
    public int getBlocksDestroyed() {
        return explosion instanceof ExplosionNukeRayBatched batched ? batched.getBlocksDestroyed() : -1;
    }

    /** Claims the source chunk before a spawning bomb or missile releases its own ticket. */
    public void startChunkLoading() {
        chunkLoader.tick();
    }

    public boolean isChunkLoading() {
        return chunkLoader.isLoading();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (explosion != null) explosion.cancel();
        chunkLoader.clearChunkLoader();
        super.remove(reason);
    }

    @Override
    protected void loadData(DataIn input) {
        chunkLoader.markRestoredFromNbt();
        radius = input.getIntOr("radius", 0);
        strength = input.getIntOr("strength", 0);
        fallout = input.getBooleanOr("fallout", true);
        falloutAdd = input.getIntOr("falloutAdd", 0);
        detonator = input.read("detonator", UUIDUtil.CODEC).orElse(null);
        falloutLayer = input.read("fallout_layer", BuiltInRegistries.BLOCK.byNameCodec()).orElse(null);
        // The in-flight crater bitsets are not persisted: a blast interrupted by a save restarts.
    }

    @Override
    protected void saveData(DataOut output) {
        output.putInt("radius", radius);
        output.putInt("strength", strength);
        output.putBoolean("fallout", fallout);
        output.putInt("falloutAdd", falloutAdd);
        if (detonator != null) output.store("detonator", UUIDUtil.CODEC, detonator);
        if (falloutLayer != null) output.store("fallout_layer", BuiltInRegistries.BLOCK.byNameCodec(), falloutLayer);
    }
}
