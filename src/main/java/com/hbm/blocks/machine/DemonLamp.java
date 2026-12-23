package com.hbm.blocks.machine;

import com.hbm.util.ContaminationUtil;
import com.hbm.util.Shielding;
import dev.golem.core.data.CompatBlockEntity;
import dev.golem.core.hook.Hook;
import dev.golem.core.world.Compat;
import dev.golem.core.world.SubLevels;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import dev.golem.core.registry.TickingBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import com.hbm.client.render.DemonLampRenderer;
import com.hbm.tileentity.ModDecoBlockEntities;

/**
 * 1.7 {@code DemonLamp} + {@code TileEntityDemonLamp}: a demon core in a lamp housing, mounted on the
 * clicked face. Every tick it irradiates every living thing within 25 blocks with 100,000 RAD/s,
 * divided by the summed blast resistance of the blocks in the way and by the distance squared, and
 * sets anything within two blocks on fire for 100 damage. Drawn (with its additive light fan) by
 * {@code DemonLampRenderer}.
 */
public class DemonLamp extends Block implements TickingBlock {

    public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;

    public DemonLamp(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace());
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TileEntityDemonLamp(pos, state);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    public static class TileEntityDemonLamp extends CompatBlockEntity {

        /** One living thing the lamp just irradiated, with its dose (after the RADIATION contamination). */
        @FunctionalInterface
        public interface Irradiated {
            void irradiated(ServerLevel level, BlockPos lamp, LivingEntity entity, float dose);
        }

        /** Plain HBM registers none (H-79); NTM: Space adds the dose as neutrons too (hbm-space). */
        public static final Hook<Irradiated> IRRADIATED = Hook.notifying();

        public TileEntityDemonLamp(BlockPos pos, BlockState state) {
            super(ModDecoBlockEntities.DEMON_LAMP.get(), pos, state);
        }

        public void serverTick() {
            if (getLevel() instanceof ServerLevel level) radiate(level, worldPosition);
        }

        public static void radiate(ServerLevel world, BlockPos at) {
            double range = 25D;
            Vec3 lamp = SubLevels.toWorld(world, at);
            List<LivingEntity> entities = world.getEntitiesOfClass(LivingEntity.class, new AABB(lamp, lamp).inflate(range));
            for (LivingEntity e : entities) {
                Vec3 eye = SubLevels.toWorld(world, e.getX(), e.getY() + e.getEyeHeight(), e.getZ());
                double len = eye.distanceTo(lamp);
                float eRads = len == 0D ? 100000F : Shielding.dose(world, lamp, eye, 100000F);
                ContaminationUtil.contaminate(e, ContaminationUtil.HazardType.RADIATION, ContaminationUtil.ContaminationType.CREATIVE, eRads);
                for (Irradiated listener : IRRADIATED) listener.irradiated(world, at, e, eRads);
                if (len < 2) {
                    Compat.hurt(e, world, world.damageSources().inFire(), 100);
                }
            }
        }
    }
}
