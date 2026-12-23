package com.hbm.entity.missile;

import net.minecraft.world.entity.Entity;
import dev.golem.core.world.Protection;
import java.util.UUID;
import com.hbm.util.Owners;
import com.hbm.api.entity.IRadarDetectableNT;
import com.hbm.api.event.HbmEvents;
import com.hbm.items.weapon.ItemMissileStandard;
import dev.golem.core.data.Tags;

import com.hbm.entity.logic.EntityChunkLoader;
import com.hbm.entity.logic.IChunkLoader;
import com.hbm.explosion.ExplosionLarge;
import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.explosion.vanillant.standard.BlockAllocatorStandard;
import com.hbm.explosion.vanillant.standard.BlockMutatorFire;
import com.hbm.explosion.vanillant.standard.BlockProcessorStandard;
import com.hbm.explosion.vanillant.standard.EntityProcessorCross;
import com.hbm.explosion.vanillant.standard.PlayerProcessorStandard;
import com.hbm.particle.helper.HbmEffectNT;
import dev.golem.core.data.CompatEntity;
import dev.golem.core.data.DataIn;
import dev.golem.core.data.DataOut;
import dev.golem.core.data.SynchedData;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import dev.golem.core.hook.Hook;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import dev.golem.core.world.EntityInterpolation;
import org.jspecify.annotations.Nullable;

/**
 * A ballistic missile in flight, 1.12.2's {@code EntityMissileBaseNT}.
 *
 * <p><b>The flight model is not vanilla projectile physics.</b> A missile is launched straight up at
 * {@code motionY = 2} and never steers: it is aimed once, at launch, by two constants derived from the horizontal
 * distance {@code d} to the target, {@code accelXZ = 1/d} and {@code decelY = 2/d}. Every tick
 * {@code decelY·velocity} is taken off the vertical motion (a gravity substitute), and {@code accelXZ·velocity} is
 * added to the horizontal motion <em>towards</em> the target while climbing and <em>away</em> from it while falling.
 * The result is a symmetric arc that lands on the target regardless of range (a far target gets a flatter, longer
 * arc), which is why the missile carries no guidance.
 *
 * <p>{@code velocity} is a per-tick step multiplier that ramps from 0 to 4 over the first minute of flight
 * ({@code ticksExisted/60 · 0.05}, capped at 0.05 per tick). It is the missile's {@code motionMult}: the entity is
 * swept from its position to {@code position + motion · velocity} each tick and impacts on the first block in that
 * span, so a 4-blocks-per-tick missile cannot tunnel through the ground.
 *
 * <p>Missiles are chunkloaders because an ICBM outruns the player who fired it. The loading ticket is
 * asynchronous, so the missile holds the 3×3 around its current chunk, which gives the next border chunk time to
 * become resident before the entity crosses.
 *
 * <p>The flight runs on the server only. The client follows it as 1.7's {@code EntityThrowableInterp} did, a third of
 * the way to the last server position each tick.
 *
 * <p><b>Pitch does not live in {@code xRot}.</b> Upstream's convention is 0° pointing straight up, −90°
 * horizontal and −180° straight down, and from 26.1 {@code Entity.setXRot} clamps to [−90, 90], so a missile stored
 * there would flatten out at horizontal. Below 26.1 the field is unclamped, but every target carries the value the
 * same way: {@link #PITCH} holds it, and the renderer and the contrail read it through {@link #getMissilePitch}.
 *
 * <p>Radar: every missile is seen, blips by its item's tier and names itself after it, answers only a radar
 * that scans for missiles, and in smart mode drives the redstone only once it is coming down.
 */
public abstract class EntityMissileBaseNT extends CompatEntity implements IChunkLoader, IMissilePitch,
        IRadarDetectableNT, Owners.Carrier {

    public int startX;
    public int startZ;
    public int targetX;
    public int targetZ;
    public double velocity;
    public double decelY;
    public double accelXZ;
    public boolean isCluster = false;
    public int health = 50;

    public @Nullable LivingEntity thrower;
    protected @Nullable UUID owner;

    /**
     * The missile's pitch in upstream's convention: 0° straight up, −90° horizontal, −180° straight
     * down. Synchronized rather than derived, because the client does not run the flight simulation
     * and vanilla's {@code xRot} cannot hold a value outside [−90, 90].
     */
    public static final EntityDataAccessor<Float> PITCH =
            SynchedEntityData.defineId(EntityMissileBaseNT.class, EntityDataSerializers.FLOAT);

    /** Client-side interpolation of {@link #PITCH}: last tick's value and this tick's. */
    protected float pitchO;
    protected float pitchNow;

    /** Client-side: where the missile was when the contrail last ran, for the trail's direction. */
    protected double contrailX;
    protected double contrailY;
    protected double contrailZ;
    protected boolean contrailStarted;

    protected final EntityChunkLoader chunkLoader = new EntityChunkLoader(this, 1);
    protected final EntityInterpolation interpolation = new EntityInterpolation(this);

    public EntityMissileBaseNT(EntityType<?> type, Level world) {
        super(type, world);
        startX = (int) getX();
        startZ = (int) getZ();
        targetX = (int) getX();
        targetZ = (int) getZ();
    }

    /** The launch constructor. {@code (a, b)} is the target, in world X/Z. */
    public EntityMissileBaseNT(EntityType<?> type, Level world, float x, float y, float z, int a, int b) {
        this(type, world);
        this.setPos(x, y, z);
        startX = (int) x;
        startZ = (int) z;
        targetX = a;
        targetZ = b;
        this.setDeltaMovement(0, 2, 0);

        Vec3 vector = new Vec3(targetX - startX, 0, targetZ - startZ);
        accelXZ = decelY = 1 / vector.length();
        decelY *= 2;
        velocity = 0;

        this.setYRot((float) (Math.atan2(targetX - getX(), targetZ - getZ()) * 180.0D / Math.PI));
    }

    @Override
    protected void defineData(SynchedData data) {
        super.defineData(data);
        data.define(PITCH, 0F);
    }

    /** This missile's pitch for rendering, interpolated across the frame. See {@link #PITCH}. */
    @Override
    public float getMissilePitch(float partialTick) {
        return Mth.lerp(partialTick, this.pitchO, this.pitchNow);
    }

    /** The item this missile came from. Everything a radar wants to say about it is read off that. */
    public abstract ItemStack getMissileItemForInfo();

    // 1.7 IRadarDetectableNT

    @Override
    public boolean canBeSeenBy(Object radar) {
        return true;
    }

    @Override
    public boolean paramsApplicable(RadarScanParams params) {
        return params.scanMissiles;
    }

    @Override
    public boolean suppliesRedstone(RadarScanParams params) {
        return !(params.smartMode && this.getDeltaMovement().y >= 0);
    }

    @Override
    public String getRadarName() {
        ItemStack item = this.getMissileItemForInfo();
        if (item != null && item.getItem() instanceof ItemMissileStandard missile) {
            return switch (missile.tier) {
                case TIER0 -> "radar.target.tier0";
                case TIER1 -> "radar.target.tier1";
                case TIER2 -> "radar.target.tier2";
                case TIER3 -> "radar.target.tier3";
                case TIER4 -> "radar.target.tier4";
            };
        }
        return "Unknown";
    }

    @Override
    public int getBlipLevel() {
        ItemStack item = this.getMissileItemForInfo();
        if (item != null && item.getItem() instanceof ItemMissileStandard missile) {
            return switch (missile.tier) {
                case TIER0 -> TIER0;
                case TIER1 -> TIER1;
                case TIER2 -> TIER2;
                case TIER3 -> TIER3;
                case TIER4 -> TIER4;
            };
        }
        return SPECIAL;
    }

    public abstract void onMissileImpact(HitResult hit);

    /** The parts scattered when this missile is destroyed in flight. */
    public abstract List<ItemStack> getDebris();

    /** The warhead, dropped one time in ten. */
    public abstract @Nullable ItemStack getDebrisRareDrop();

    /** Cluster missiles split instead of landing; everything else keeps this empty. */
    public void cluster() {}

    public boolean hasPropulsion() {
        return true;
    }

    /** Contrail thickness. Tier 0 and 1 halve it. */
    protected float getContrailScale() {
        return 1F;
    }

    @Override
    protected EntityInterpolation interpolation() {
        return interpolation;
    }

    @Override
    public void tick() {
        this.xo = getX();
        this.yo = getY();
        this.zo = getZ();

        if (level().isClientSide()) {
            interpolation.interpolate();
            this.pitchO = this.pitchNow;
            this.pitchNow = this.entityData.get(PITCH);

            // The trail is drawn along the step the missile just took, so it needs the position it
            // held when this ran last, not xo, which vanilla resets to the current position at the
            // top of every client tick. The first tick has no such step and only records one.
            if (this.contrailStarted) this.spawnContrail();
            this.contrailX = getX();
            this.contrailY = getY();
            this.contrailZ = getZ();
            this.contrailStarted = true;
            return;
        }

        chunkLoader.tick();
        move();

        if (isRemoved()) return;

        if (this.health <= 0) { // shot down
            this.killMissile();
            return;
        }

        if (velocity < 4) {
            velocity += Math.max(0, Math.min(this.tickCount / 60D * 0.05D, 0.05));
        }

        {
            Vec3 motion = getDeltaMovement();

            if (hasPropulsion()) {
                double motionY = motion.y - decelY * velocity;

                Vec3 heading = new Vec3(targetX - startX, 0, targetZ - startZ).normalize().scale(accelXZ);

                double motionX = motion.x;
                double motionZ = motion.z;
                // Towards the target on the way up, away from it on the way down: the arc is symmetric
                // about its apex, so the second half undoes exactly the horizontal speed the first half
                // built up and the missile lands on the aim point.
                if (motionY > 0) {
                    motionX += heading.x * velocity;
                    motionZ += heading.z * velocity;
                }
                if (motionY < 0) {
                    motionX -= heading.x * velocity;
                    motionZ -= heading.z * velocity;
                }

                setDeltaMovement(motionX, motionY, motionZ);
            } else {
                double motionY = motion.y;
                if (motionY > -1.5) motionY -= 0.05;
                setDeltaMovement(motion.x * 0.99, motionY, motion.z * 0.99);
            }

            if (getDeltaMovement().y < -1.5 && this.isCluster) {
                cluster();
                discard();
                return;
            }

            this.setYRot((float) (Math.atan2(targetX - getX(), targetZ - getZ()) * 180.0D / Math.PI));
            Vec3 now = getDeltaMovement();
            float horizontal = (float) Math.sqrt(now.x * now.x + now.z * now.z);
            float pitch = (float) (Math.atan2(now.y, horizontal) * 180.0D / Math.PI) - 90;
            this.entityData.set(PITCH, pitch);
            // Kept in step for anything that reads vanilla rotation, but it is not the value that is
            // rendered: from 26.1 setXRot clamps this to −90 on the way down.
            this.setXRot(pitch);
        }
    }

    @FunctionalInterface
    public interface EntityCollision {
        /** The entity struck on the swept step from {@code from} to {@code to} (already cut at any block hit), or null. */
        @Nullable EntityHitResult hit(EntityMissileBaseNT missile, Vec3 from, Vec3 to);
    }

    /** Lets another mod report an entity hit along a missile's step. The first non-null answer wins; the missile detonates there. */
    public static final Hook<EntityCollision> ENTITY_HIT = Hook.of(listeners -> (missile, from, to) -> {
        for (EntityCollision listener : listeners) {
            EntityHitResult result = listener.hit(missile, from, to);
            if (result != null) return result;
        }
        return null;
    });

    /**
     * The movement half of upstream's {@code EntityThrowableNT}, reduced to what a missile uses: no
     * gravity, no drag, no entity collision ({@code doesImpactEntities} is false for every missile:
     * they are hit by ABMs through {@code health}, not by flying into things).
     */
    protected void move() {
        Vec3 from = position();
        Vec3 to = from.add(getDeltaMovement().scale(velocity));

        BlockHitResult hit = level().clip(new ClipContext(from, to,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));

        if (!ENTITY_HIT.isEmpty()) {
            EntityHitResult entityHit = ENTITY_HIT.invoker().hit(this, from, hit.getType() == HitResult.Type.MISS ? to : hit.getLocation());
            if (entityHit != null) {
                setPos(entityHit.getLocation());
                HbmEvents.missileImpact(this, BlockPos.containing(entityHit.getLocation()), targetX, targetZ, thrower);
                this.onMissileImpact(entityHit);
                discard();
                return;
            }
        }

        if (hit.getType() != HitResult.Type.MISS) {
            HbmEvents.missileImpact(this, hit.getBlockPos(), targetX, targetZ, thrower);
            this.onMissileImpact(hit);
            discard();
            return;
        }

        setPos(to);
    }

    /** The exhaust trail. Client-side only, once per client tick. */
    protected void spawnContrail() {
        this.spawnContrailWithOffset(0, 0, 0);
    }

    /**
     * One trail, offset from the missile's axis; missiles with several engines call this per nozzle.
     *
     * <p>Puffs are dropped along the step just taken, one per block, but thrown backwards along the
     * missile's <em>own axis</em> rather than its path, which is what makes the trail flare sideways
     * when it turns over at apogee.
     */
    protected void spawnContrailWithOffset(double offsetX, double offsetY, double offsetZ) {
        Vec3 step = new Vec3(this.contrailX - getX(), this.contrailY - getY(), this.contrailZ - getZ());
        double len = step.length();
        Vec3 dir = step.normalize();

        // The body axis: (0,1,0) rolled by the pitch, then yawed onto the missile's heading.
        Vec3 thrust = rotateYaw(rotateRoll(new Vec3(0, 1, 0), contrailPitchRadians()), contrailYawRadians());

        int puffs = (int) Math.max(Math.min(len, 10), 1);
        for (int i = 0; i < puffs; i++) {
            double j = i - len;
            CompoundTag data = new CompoundTag();
            data.putFloat("scale", this.getContrailScale());
            data.putDouble("moX", -thrust.x);
            data.putDouble("moY", -thrust.y);
            data.putDouble("moZ", -thrust.z);
            data.putInt("maxAge", 60 + this.random.nextInt(20));
            HbmEffectNT.MissileContrail.summonParticle(level(),
                    getX() - dir.x * j + offsetX,
                    getY() - dir.y * j + offsetY,
                    getZ() - dir.z * j + offsetZ, data);
        }
    }

    /** @see #spawnContrailWithOffset */
    protected float contrailPitchRadians() {
        return getMissilePitch(1F) * (float) Math.PI / 180F;
    }

    /** The yaw the contrail is built from, in radians: the body axis is 90° off the heading. */
    protected float contrailYawRadians() {
        return (getYRot() + 90F) * (float) Math.PI / 180F;
    }

    /**
     * 1.12's {@code Vec3.rotateAroundY}. These three are copied out rather than expressed with
     * {@code Axis.*.rotation} because 1.12's sign convention is not the same one.
     */
    protected static Vec3 rotateYaw(Vec3 v, double angle) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        return new Vec3(v.x * cos + v.z * sin, v.y, v.z * cos - v.x * sin);
    }

    /** 1.12's {@code Vec3.rotateAroundX}. */
    protected static Vec3 rotatePitch(Vec3 v, double angle) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        return new Vec3(v.x, v.y * cos + v.z * sin, v.z * cos - v.y * sin);
    }

    /** 1.12's {@code Vec3.rotateAroundZ}. */
    protected static Vec3 rotateRoll(Vec3 v, double angle) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        return new Vec3(v.x * cos + v.y * sin, v.y * cos - v.x * sin, v.z);
    }

    @Override
    protected boolean onHurt(DamageSource source, float amount) {
        if (this.health > 0 && !level().isClientSide()) {
            health -= amount;
            if (this.health <= 0) this.killMissile();
        }
        return true;
    }

    /** Destroyed in flight: a modest blast, a shower of shrapnel, and the missile's parts. */
    protected void killMissile() {
        if (isRemoved()) return;
        discard();
        ExplosionLarge.explode(level(), thrower, Protection.Source.of(this), getX(), getY(), getZ(), 5, true, false, true);
        Vec3 motion = getDeltaMovement();
        ExplosionLarge.spawnShrapnelShower(level(), getX(), getY(), getZ(), motion.x, motion.y, motion.z, 15, 0.075);
        ExplosionLarge.spawnMissileDebris(level(), getX(), getY(), getZ(), motion.x, motion.y, motion.z, 0.25,
                getDebris(), getDebrisRareDrop());
    }

    /**
     * The standard warhead: a VNT blast at the given resolution, optionally leaving fire, with the
     * cross entity processor at node distance 7.5 and double entity range.
     */
    public void explodeStandard(float strength, int resolution, boolean fire) {
        ExplosionVNT xnt = new ExplosionVNT(level(), getX(), getY(), getZ(), strength).setSource(Protection.Source.of(this));
        xnt.setBlockAllocator(new BlockAllocatorStandard(resolution));
        xnt.setBlockProcessor(new BlockProcessorStandard().setNoDrop().withBlockEffect(fire ? new BlockMutatorFire() : null));
        xnt.setEntityProcessor(new EntityProcessorCross(7.5D).withRangeMod(2));
        xnt.setPlayerProcessor(new PlayerProcessorStandard());
        xnt.explode();
    }

    public void setThrower(@Nullable LivingEntity thrower) {
        this.thrower = thrower;
        this.owner = Owners.of(thrower);
    }

    @Override
    public @Nullable UUID protectionOwner() {
        return owner;
    }

    @Override
    public void setProtectionOwner(@Nullable UUID owner) {
        this.owner = owner;
    }

    @Override
    public boolean isPickable() {
        return true; // a missile must be shootable, which is the whole point of the ABM
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return true;
    }

    // IChunkLoader

    @Override public void initChunkLoading() { chunkLoader.initChunkLoading(); }
    @Override public void loadNeighboringChunks(int chunkX, int chunkZ) { chunkLoader.loadNeighboringChunks(chunkX, chunkZ); }
    @Override public void clearChunkLoader() { chunkLoader.clearChunkLoader(); }

    @Override
    public void remove(RemovalReason reason) {
        chunkLoader.clearChunkLoader();
        super.remove(reason);
    }

    // Persistence

    @Override
    protected void loadData(DataIn input) {
        chunkLoader.markRestoredFromNbt();
        setDeltaMovement(input.getDoubleOr("moX", 0), input.getDoubleOr("moY", 0), input.getDoubleOr("moZ", 0));
        setPos(input.getDoubleOr("poX", getX()), input.getDoubleOr("poY", getY()), input.getDoubleOr("poZ", getZ()));
        decelY = input.getDoubleOr("decel", 0);
        accelXZ = input.getDoubleOr("accel", 0);
        targetX = input.getIntOr("tX", 0);
        targetZ = input.getIntOr("tZ", 0);
        startX = input.getIntOr("sX", 0);
        startZ = input.getIntOr("sZ", 0);
        velocity = input.getDoubleOr("veloc", 0);
        owner = Owners.load(input);
    }

    @Override
    protected void saveData(DataOut output) {
        Vec3 motion = getDeltaMovement();
        output.putDouble("moX", motion.x);
        output.putDouble("moY", motion.y);
        output.putDouble("moZ", motion.z);
        output.putDouble("poX", getX());
        output.putDouble("poY", getY());
        output.putDouble("poZ", getZ());
        output.putDouble("decel", decelY);
        output.putDouble("accel", accelXZ);
        output.putInt("tX", targetX);
        output.putInt("tZ", targetZ);
        output.putInt("sX", startX);
        output.putInt("sZ", startZ);
        output.putDouble("veloc", velocity);
        Owners.save(output, owner);
    }
}
