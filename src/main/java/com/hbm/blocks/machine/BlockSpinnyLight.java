package com.hbm.blocks.machine;

import com.hbm.tileentity.deco.TileEntitySpinnyLight;
import dev.golem.core.Ids;
import dev.golem.core.world.CompatBlock;
import dev.golem.core.world.Dyes;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 1.12.2 {@code BlockSpinnyLight}: a beacon mounted on any sturdy face that turns while powered and is coloured by
 * right-clicking it with a dye ({@code c:dyes/*}, 1.12.2's ore-dictionary dyes). Drawn by {@code SpinnyLightRenderer}.
 */
public class BlockSpinnyLight extends CompatBlock implements EntityBlock {

    public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    protected static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Direction.class);

    static {
        SHAPES.put(Direction.UP, Shapes.box(0.3, 0, 0.3, 0.7, 0.4, 0.7));
        SHAPES.put(Direction.DOWN, Shapes.box(0.3, 0.6, 0.3, 0.7, 1, 0.7));
        SHAPES.put(Direction.NORTH, Shapes.box(0.3, 0.3, 0.6, 0.7, 0.7, 1));
        SHAPES.put(Direction.SOUTH, Shapes.box(0.3, 0.3, 0, 0.7, 0.7, 0.4));
        SHAPES.put(Direction.EAST, Shapes.box(0, 0.3, 0.3, 0.4, 0.7, 0.7));
        SHAPES.put(Direction.WEST, Shapes.box(0.6, 0.3, 0.3, 1, 0.7, 0.7));
    }

    public BlockSpinnyLight(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWERED);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState().setValue(FACING, context.getClickedFace())
                .setValue(POWERED, context.getLevel().hasNeighborSignal(context.getClickedPos()));
        return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockPos support = pos.relative(facing.getOpposite());
        return level.getBlockState(support).isFaceSturdy(level, support, facing);
    }

    @Override
    protected void onNeighborChanged(BlockState state, Level level, BlockPos pos, Block neighbourBlock, boolean movedByPiston) {
        if (level.isClientSide()) return;
        if (!state.canSurvive(level, pos)) {
            level.destroyBlock(pos, true);
            return;
        }
        boolean powered = level.hasNeighborSignal(pos);
        if (powered != state.getValue(POWERED)) level.setBlock(pos, state.setValue(POWERED, powered), 2);
    }

    @Override
    protected InteractionResult onUseItem(BlockState state, Level level, BlockPos pos, Player player,
                                          InteractionHand hand, ItemStack held, BlockHitResult hit) {
        DyeColor color = dyeOf(held);
        if (color == null) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof TileEntitySpinnyLight light) {
            light.setColor(color);
            if (!player.getAbilities().instabuild) held.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    protected static @Nullable DyeColor dyeOf(ItemStack stack) {
        if (stack.isEmpty()) return null;
        for (DyeColor color : DyeColor.values()) {
            TagKey<Item> tag = TagKey.create(Registries.ITEM, Ids.of("c", "dyes/" + color.getName()));
            if (stack.is(tag)) return color;
        }
        return Dyes.colorOf(stack);
    }

    @Override
    @Nullable
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TileEntitySpinnyLight(pos, state);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}
