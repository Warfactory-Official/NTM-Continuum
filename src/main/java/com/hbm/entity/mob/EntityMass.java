package com.hbm.entity.mob;

import com.hbm.api.entity.IResistanceProvider;
import com.hbm.items.weapon.sedna.factory.ConfettiUtil;
import com.hbm.lib.ModDamageSources;
import com.hbm.particle.helper.LivingEffects;
import com.hbm.sound.ModSounds;
import com.hbm.util.EntityDamageUtil;
import dev.golem.core.data.CompatPathfinderMob;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.7 {@code EntityMass}: the clanking ball of machine parts let loose from the shaft's pedestal. It flies through
 * blocks, patrols within 50 of where it first ticked chewing up what it touches, chases any player it can see within
 * 150, and shreds whatever it bumps into. Damage never hurts it; a player's hit removes it, as 1.7's debug path did.
 */
public class EntityMass extends CompatPathfinderMob implements Enemy, IResistanceProvider {

    public int homeX;
    public int homeY = Integer.MIN_VALUE;
    public int homeZ;

    public int moveTimer;
    public @Nullable Direction moveDir;

    /** Client-side animation parts, positioned around the centre and spun independently. */
    public final List<MassFragment> frags = new ArrayList<>();

    public EntityMass(EntityType<? extends EntityMass> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        setNoGravity(true);
        for (int i = 0; i < 250; i++) {
            MassFragmentType fragType = MassFragmentType.values()[random.nextInt(MassFragmentType.values().length)];
            frags.add(new MassFragment(fragType, random));
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes();
    }

    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean onClimbable() { return false; }
    @Override public void push(double x, double y, double z) { }
    @Override protected void checkFallDamage(double ya, boolean onGround, BlockState onState, BlockPos pos) { }

    @Override
    public void travel(Vec3 travelVector) {
        move(MoverType.SELF, getDeltaMovement());
        setDeltaMovement(getDeltaMovement().scale(0.9));
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.getEntity() instanceof Player) discard();
        return false;
    }

    @Override
    protected void doPush(Entity touching) {
        touching.push(this);
        if (touching instanceof LivingEntity living && living.isAlive() && level() instanceof ServerLevel level) {
            EntityDamageUtil.attackEntityFromNT(living, ModDamageSources.turbofan(level), 1_000F, true, false, 0F, 1000F, 2F);
            if (!living.isAlive()) ConfettiUtil.gib(living);
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();

        if (level().isClientSide()) {
            for (MassFragment frag : frags) frag.updateMovement();
        } else {
            if (random.nextInt(40) == 0) LivingEffects.sweat(this, 5, Blocks.REDSTONE_BLOCK, 50D);
            LivingEntity target = getTarget();
            if (target != null) {
                Vec3 vec = new Vec3(target.getX() - getX(), target.getY() - getY(), target.getZ() - getZ());
                if (vec.length() > 1) setDeltaMovement(vec.normalize().scale(0.25));
            } else {
                patrol();
            }

            if ((tickCount + getId()) % 100 == 0)
                level().playSound(null, getX(), getY(), getZ(), ModSounds.MASS_SCREAM.get(), SoundSource.HOSTILE, 10F, 1F);
            if (random.nextInt(2) == 0)
                level().playSound(null, getX(), getY(), getZ(), ModSounds.ASSEMBLER_STRIKE.get(), SoundSource.HOSTILE, 1F, 0.5F + random.nextFloat() * 0.25F);
            if (random.nextInt(20) == 0)
                level().playSound(null, getX(), getY(), getZ(), ModSounds.CRATE_BREAK.get(), SoundSource.HOSTILE, 1F, 0.5F + random.nextFloat() * 0.25F);
        }
    }

    protected void patrol() {
        Level level = level();
        moveTimer--;

        if (moveTimer <= 0) {
            Direction newDir = Direction.values()[random.nextInt(6)];
            if (moveDir == null || newDir != moveDir.getOpposite()) {
                moveDir = newDir;
                moveTimer = 100 + random.nextInt(200);
            }
            if (random.nextInt(3) == 0 && level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(getX()), Mth.floor(getZ())) < getY() - 2) {
                moveDir = Direction.DOWN;
            }
        }

        if (homeY == Integer.MIN_VALUE) {
            homeX = Mth.floor(getX());
            homeY = Mth.floor(getY());
            homeZ = Mth.floor(getZ());
        }

        int range = 50;
        if (getY() > homeY + range) moveDir = Direction.DOWN;
        else if (getY() < homeY - range) moveDir = Direction.UP;
        else if (getX() > homeX + range) moveDir = Direction.WEST;
        else if (getX() < homeX - range) moveDir = Direction.EAST;
        else if (getZ() > homeZ + range) moveDir = Direction.NORTH;
        else if (getZ() < homeZ - range) moveDir = Direction.SOUTH;

        // 1.7 turned back up below y 0, the bottom of its world
        if (getY() < level.getMinY()) moveDir = Direction.UP;

        if (moveDir == null) {
            setDeltaMovement(Vec3.ZERO);
        } else {
            setDeltaMovement(moveDir.getStepX() * 0.2, moveDir.getStepY() * 0.2, moveDir.getStepZ() * 0.2);
        }

        // break intersecting blocks
        if ((tickCount + getId()) % 10 == 0) {
            int x = Mth.floor(getX());
            int y = Mth.floor(getY() + 1.5);
            int z = Mth.floor(getZ());
            for (int i = x - 1; i <= x + 1; i++) {
                for (int j = y - 1; j <= y + 1; j++) {
                    for (int k = z - 1; k <= z + 1; k++) {
                        if (j > level.getMinY()) level.destroyBlock(new BlockPos(i, j, k), false);
                    }
                }
            }
        }
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        LivingEntity target = getTarget();
        if (target != null) {
            if (distanceToSqr(target) > 150 * 150 || !target.isAlive()) setTarget(null);
        }

        if (tickCount % 20 == 0 && getTarget() == null) {
            for (Player player : level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(150, 150, 150))) {
                if (getSensing().hasLineOfSight(player)) {
                    setTarget(player);
                    break;
                }
            }
        }
    }

    @Override
    public float[] getCurrentDTDR(DamageSource damage, float amount, float pierceDT, float pierce) {
        return new float[]{10_000F, 5F};
    }

    @Override public void onDamageDealt(DamageSource damage, float amount) { }

    public static class MassFragment {

        public final MassFragmentType type;
        public double posX, posY, posZ;
        public double prevX, prevY, prevZ;
        public double targetX, targetY, targetZ;
        public final RandomSource rand;
        public double yaw, pitch, roll;
        public double prevYaw, prevPitch, prevRoll;
        public double yawSpeed, pitchSpeed, rollSpeed;

        /** Per-axis speed of a moving part. */
        public static final double SPEED = 0.05D;
        /** Radius the parts stay within. */
        public static final double LIMIT = 1.25D;

        public MassFragment(MassFragmentType type, RandomSource rand) {
            this.type = type;
            this.rand = rand;
            setDefaultPos(rand);
        }

        public MassFragment setPos(double x, double y, double z) {
            this.posX = this.prevX = this.targetX = x;
            this.posY = this.prevY = this.targetY = y;
            this.posZ = this.prevZ = this.targetZ = z;
            return this;
        }

        public MassFragment setDefaultPos(RandomSource rand) {
            double x = rand.nextDouble() * LIMIT * 2 - LIMIT;
            double y = rand.nextDouble() * LIMIT * 2 - LIMIT;
            double z = rand.nextDouble() * LIMIT * 2 - LIMIT;
            if (rand.nextInt(3) != 0) {
                if (rand.nextInt(3) == 0) {
                    x = 1D;
                } else if (rand.nextBoolean()) {
                    y = 1D;
                } else {
                    z = 1D;
                }
                if (rand.nextBoolean()) {
                    x *= -1;
                    y *= -1;
                    z *= -1;
                }
            }
            return setPos(x, y, z);
        }

        public void updateMovement() {
            prevX = posX;
            prevY = posY;
            prevZ = posZ;
            prevYaw = yaw;
            prevPitch = pitch;
            prevRoll = roll;

            if (Math.abs(posX - targetX) < SPEED && Math.abs(posY - targetY) < SPEED && Math.abs(posZ - targetZ) < SPEED) {
                // target reached: pick a new point on one axis
                if (rand.nextInt(3) == 0) {
                    targetX = rand.nextDouble() * LIMIT * 2 - LIMIT;
                } else if (rand.nextBoolean()) {
                    targetY = rand.nextDouble() * LIMIT * 2 - LIMIT;
                } else {
                    targetZ = rand.nextDouble() * LIMIT * 2 - LIMIT;
                }
            } else {
                if (Math.abs(posX - targetX) >= SPEED) posX += posX < targetX ? SPEED : -SPEED;
                if (Math.abs(posY - targetY) >= SPEED) posY += posY < targetY ? SPEED : -SPEED;
                if (Math.abs(posZ - targetZ) >= SPEED) posZ += posZ < targetZ ? SPEED : -SPEED;
            }

            double speedVariation = 5D;
            if (rand.nextInt(20) == 0) yawSpeed += rand.nextGaussian() * speedVariation;
            if (rand.nextInt(20) == 0) pitchSpeed += rand.nextGaussian() * speedVariation;
            if (rand.nextInt(20) == 0) rollSpeed += rand.nextGaussian() * speedVariation;

            double angularVelocityLimit = 15;
            yawSpeed = Mth.clamp(yawSpeed, -angularVelocityLimit, angularVelocityLimit);
            pitchSpeed = Mth.clamp(pitchSpeed, -angularVelocityLimit, angularVelocityLimit);
            rollSpeed = Mth.clamp(rollSpeed, -angularVelocityLimit, angularVelocityLimit);

            yaw += yawSpeed;
            pitch += pitchSpeed;
            roll += rollSpeed;

            if (yaw >= 360D) { yaw -= 360D; prevYaw -= 360D; }
            if (yaw < 0D) { yaw += 360D; prevYaw += 360D; }
            if (pitch >= 360D) { pitch -= 360D; prevPitch -= 360D; }
            if (pitch < 0D) { pitch += 360D; prevPitch += 360D; }
            if (roll >= 360D) { roll -= 360D; prevRoll -= 360D; }
            if (roll < 0D) { roll += 360D; prevRoll += 360D; }
        }
    }

    public enum MassFragmentType {
        GEAR("Gear"),
        BEAM("Beam"),
        PANEL("Panel"),
        BAR("Bar"),
        ANGLE("Angle"),
        PIPE("Pipe"),
        DRILL("Drill");

        public final String model;

        MassFragmentType(String model) {
            this.model = model;
        }
    }
}
