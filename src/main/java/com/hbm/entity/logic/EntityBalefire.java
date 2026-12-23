package com.hbm.entity.logic;

import com.hbm.explosion.ExclusiveWork;
import com.hbm.util.Owners;
import com.hbm.Constants;
import dev.golem.core.Ids;
import dev.golem.core.data.Tags;

import com.hbm.config.GeneralConfig;
import com.hbm.explosion.ExplosionBalefire;
import com.hbm.explosion.ExplosionNukeGeneric;
import com.hbm.explosion.SubLevelBlasts;
import dev.golem.core.hook.Hook;
import net.minecraft.world.entity.EntityType;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import net.minecraft.world.level.Level;
import dev.golem.core.data.DataIn;
import dev.golem.core.data.DataOut;

/**
 * Ticking driver for the balefire blast: owns an ExplosionBalefire spiral and steps it speed columns per tick,
 * keeping its chunk force-loaded.
 */
public class EntityBalefire extends EntityExplosionChunkloading {

    public int age = 0;
    public int destructionRange = 0;
    public ExplosionBalefire exp;
    public int speed = 1;
    public boolean did = false;
    /**
     * The crater variant ({@link ExplosionBalefire#registerVariant}); null is 1.7's balefire. Saved by name
     * ({@code variant}). NTM: Space's antimatter balefire is {@code ntmspace:antimatter}.
     */
    public @Nullable Identifier variant;

    /** A listener on every balefire tick. */
    @FunctionalInterface
    public interface Tick {
        /**
         * Called on the server once per tick after the spiral has advanced and before 1.7's blast damage;
         * {@code finished} is true on the tick the crater completed (the entity is then already removed).
         */
        void tick(EntityBalefire balefire, boolean finished);
    }

    /** Every listener runs on each server tick of every balefire. HBM registers none (1.7 behaviour). */
    public static final Hook<Tick> TICK = Hook.notifying();

    public EntityBalefire(EntityType<? extends EntityBalefire> type, Level level) {
        super(type, level);
    }

    @Override
    public void tick() {
        super.tick();

        // 1.7: loadChunk(own chunk) only; ensureForced re-applies the NBT set after a reload
        if (!level().isClientSide()) {
            forceArea(0);
            ensureForced();
        }

        if (!this.did) {
            if (!level().isClientSide() && GeneralConfig.enableExtendedLogging)
                Constants.LOG.info("[NUKE] Initialized BF explosion at {} / {} / {} with strength {}!", getX(),
                        getY(), getZ(), destructionRange);

            // set by the init itself, which may run in a later window; until then every tick re-queues it
            ExclusiveWork.run(this, () -> {
                if (this.did) return;
                this.did = true;
                exp = createExplosion();
                exp.variant = ExplosionBalefire.variant(this.variant);
                exp.detonator = protectionOwner();
                SubLevelBlasts.crater(level(), position(), destructionRange);
            });
        }

        speed += 1; // increase speed to keep up with expansion

        ExclusiveWork.run(this, () -> {
            boolean flag = false;
            for (int i = 0; i < this.speed; i++) {
                flag = exp.update();

                if (flag) {
                    clearChunkLoader();
                    this.discard();
                }
            }

            if (!level().isClientSide()) {
                for (Tick listener : TICK) listener.tick(this, flag);
            }

            // 1.7 does not break out on finish; damage is skipped on the finishing tick only
            if (!flag) {
                ExplosionNukeGeneric.dealDamage(level(), Owners.sourceOf(this), getX(), getY(), getZ(), this.destructionRange * 2);
            }
        });

        age++;
    }

    /** The crater owned by this entity, also reconstructed through this factory when loaded. */
    protected ExplosionBalefire createExplosion() {
        return new ExplosionBalefire((int) getX(), (int) getY(), (int) getZ(), level(), destructionRange);
    }

    @Override
    protected void loadData(DataIn input) {
        super.loadData(input);
        age = input.getIntOr("age", 0);
        destructionRange = input.getIntOr("destructionRange", 0);
        speed = input.getIntOr("speed", 1);
        did = input.getBooleanOr("did", false);
        String variantName = input.getStringOr("variant", "");
        variant = variantName.isEmpty() ? null : parseVariant(variantName);

        exp = createExplosion();
        exp.variant = ExplosionBalefire.variant(this.variant);
        exp.detonator = protectionOwner();
        exp.readFromNbt(input, "exp_");

        this.did = true;
    }

    @Override
    protected void saveData(DataOut output) {
        super.saveData(output);
        output.putInt("age", age);
        output.putInt("destructionRange", destructionRange);
        output.putInt("speed", speed);
        output.putBoolean("did", did);
        if (variant != null) output.putString("variant", variant.toString());

        if (exp != null) exp.saveToNbt(output, "exp_");
    }

    protected static @Nullable Identifier parseVariant(String name) {
        try {
            return Ids.parse(name);
        } catch (RuntimeException e) {
            Constants.LOG.warn("Balefire with an unreadable variant '{}' runs as plain balefire", name);
            return null;
        }
    }
}
