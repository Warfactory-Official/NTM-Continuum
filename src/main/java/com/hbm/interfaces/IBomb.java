package com.hbm.interfaces;

import com.hbm.util.Owners;
import dev.golem.core.hook.Hook;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * A block that can be detonated. Ported from 1.12.2 ({@code World} to {@code Level}). Used by the
 * detonation paths (right-click detonator, redstone, remote triggers) to fire a bomb and report
 * whether it went off, was missing parts, etc.
 */
public interface IBomb {

    @FunctionalInterface
    interface Resolver {
        /** Another mod's detonatable at {@code pos} as a bomb, or null. */
        @Nullable IBomb resolve(Level level, BlockPos pos, BlockState state);
    }

    /** Asked for blocks that are not {@link IBomb}s; the first non-null answer is the bomb. */
    Hook<Resolver> RESOLVE = Hook.of(listeners -> (level, pos, state) -> {
        for (Resolver listener : listeners) {
            IBomb bomb = listener.resolve(level, pos, state);
            if (bomb != null) return bomb;
        }
        return null;
    });

    /** What every detonator fires at {@code pos}: the block itself, else a {@link #RESOLVE} answer. */
    static @Nullable IBomb at(Level level, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof IBomb bomb) return bomb;
        return RESOLVE.isEmpty() ? null : RESOLVE.invoker().resolve(level, pos, state);
    }

    BombReturnCode explode(Level level, BlockPos pos, @Nullable Entity detonator);

    /** Allows deferred triggers to retain attribution when the originating entity is offline. */
    default BombReturnCode explode(Level level, BlockPos pos, @Nullable Entity detonator,
                                   @Nullable UUID detonatorId) {
        try (Owners.Scope scope = Owners.scope(detonatorId)) {
            return explode(level, pos, detonator);
        }
    }

    enum BombReturnCode {
        UNDEFINED(false, ""),                                    // non-null type for clients that don't process the return code
        DETONATED(true, "bomb.detonated"),                       // success for blowing up bombs
        TRIGGERED(true, "bomb.triggered"),                       // success for triggering other things
        LAUNCHED(true, "bomb.launched"),                         // success for launching missiles
        ERROR_MISSING_COMPONENT(false, "bomb.missingComponent"), // error for bomb parts missing
        ERROR_INCOMPATIBLE(false, "bomb.incompatible"),          // error for an incompatible target
        ERROR_NO_BOMB(false, "bomb.nobomb");                     // generic error for triggering a no-bomb block

        private final String unloc;
        private final boolean success;

        BombReturnCode(boolean success, String unloc) {
            this.unloc = unloc;
            this.success = success;
        }

        public String getUnlocalizedMessage() {
            return this.unloc;
        }

        public boolean wasSuccessful() {
            return this.success;
        }
    }
}
