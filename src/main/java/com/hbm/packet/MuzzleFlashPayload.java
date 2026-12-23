package com.hbm.packet;

import com.hbm.Constants;
import dev.golem.core.Ids;
import dev.golem.core.net.GolemCodec;
import dev.golem.core.net.GolemPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;

/** S2C: a tracked gun holder fired the gun in {@code hand}; the client records the observer-side flash timestamp. */
public record MuzzleFlashPayload(int entityId, InteractionHand hand) implements GolemPayload {

    public static final GolemCodec<MuzzleFlashPayload> CODEC = GolemCodec.of(MuzzleFlashPayload.class,
            Ids.of(Constants.MOD_ID, "muzzle_flash"),
            (payload, buffer) -> {
                buffer.writeVarInt(payload.entityId);
                buffer.writeEnum(payload.hand);
            },
            buffer -> new MuzzleFlashPayload(buffer.readVarInt(), buffer.readEnum(InteractionHand.class)));

    @Override
    public Identifier id() {
        return CODEC.id();
    }
}
