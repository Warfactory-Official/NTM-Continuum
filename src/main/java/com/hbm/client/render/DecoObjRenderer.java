package com.hbm.client.render;

import com.hbm.Constants;
import com.hbm.blocks.ModDecoBlocks;
import com.hbm.client.model.WavefrontObj;
import com.hbm.tileentity.deco.TileEntityDeco;
import dev.golem.core.Ids;
import dev.golem.core.render.gem.Gem;
import dev.golem.core.render.gem.GemBER;
import dev.golem.core.render.gem.Geometry;
import dev.golem.core.render.gem.Surface;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The boxcar, boat and satellite decorations (1.7 {@code RenderDecoBlock}), served by one renderer that
 * looks its model up from the block it is on. Each family poses differently, so the model states one
 * joint per family and fills the one or two mesh-shaped slots under it from the block.
 */
public class DecoObjRenderer extends GemBER<TileEntityDeco, DecoRenderState> {

    protected enum Style { BOXCAR, BOAT, SAT }

    protected record Piece(Geometry mesh, Surface surface) {}

    protected record Config(List<Piece> pieces, Style style, Map<Direction, Float> yaw) {}

    protected final Map<Block, Config> configs = new HashMap<>();
    protected Piece fallback;

    @Override
    protected void setup(Gem.Model<DecoRenderState> declaration) {
        build();
        declaration.offScreen().viewDistance(256);

        style(declaration, Style.BOXCAR)
                .translate(0.5F, 0.0F, 0.5F)
                .angle(Gem.Axes.Y, state -> state.yaw)
                .child(fallback.mesh(), fallback.surface())
                .mesh(state -> piece(state, 0).mesh())
                .skin(state -> piece(state, 0).surface());

        style(declaration, Style.BOAT)
                .translate(0.5F, 0.0F, 0.5F)
                .child(fallback.mesh(), fallback.surface())
                .mesh(state -> piece(state, 0).mesh())
                .skin(state -> piece(state, 0).surface());

        // The port's BER basis is the old bake's post-flip basis (cf. BombObjRenderer), so drop the old
        // rotateZ(180)+1.5 Y-offset compensation; keep the dish-orienting rotateY(90)+yaw.
        Gem.Part<DecoRenderState> satellite = style(declaration, Style.SAT)
                .translate(0.5F, 0.0F, 0.5F)
                .rotate(Gem.Axes.Y, 90F)
                .angle(Gem.Axes.Y, state -> state.yaw);
        satellite.child(fallback.mesh(), fallback.surface())
                .mesh(state -> piece(state, 0).mesh())
                .skin(state -> piece(state, 0).surface());
        satellite.child(fallback.mesh(), fallback.surface())
                .visibleIf(state -> pieces(state).size() > 1)
                .mesh(state -> piece(state, 1).mesh())
                .skin(state -> piece(state, 1).surface());
    }

    protected Gem.Part<DecoRenderState> style(Gem.Model<DecoRenderState> declaration, Style style) {
        return declaration.joint().visibleIf(state -> styleOf(state) == style);
    }

    protected Style styleOf(DecoRenderState state) {
        Config config = configs.get(state.block);
        return config == null ? null : config.style();
    }

    protected List<Piece> pieces(DecoRenderState state) {
        Config config = configs.get(state.block);
        return config == null ? List.of() : config.pieces();
    }

    protected Piece piece(DecoRenderState state, int index) {
        List<Piece> pieces = pieces(state);
        return index < pieces.size() ? pieces.get(index) : fallback;
    }

    /** The yaw maps are copied from StaticDecoBakedModels (boxcarYaw / satelliteYaw / resonatorYaw). */
    protected void build() {
        Map<Direction, Float> boxcarYaw = yawMap(270F, 90F, 0F, 180F);
        Map<Direction, Float> satYaw = yawMap(180F, 0F, 90F, 270F);
        Map<Direction, Float> resonatorYaw = yawMap(180F, 0F, 270F, 90F);
        Map<Direction, Float> noYaw = yawMap(0F, 0F, 0F, 0F);
        put(ModDecoBlocks.boxcar.get(), Style.BOXCAR, boxcarYaw, piece("models/boxcar.obj", "misc/boxcar"));
        put(ModDecoBlocks.boat.get(), Style.BOAT, noYaw, piece("models/duchessgambit.obj", "misc/duchessgambit"));

        // Satellites = a shared sat_base.obj + the per-type dish OBJ (except foeq, one combined mesh).
        Piece base = piece("models/sat_base.obj", "sat/sat_base");
        put(ModDecoBlocks.deco_sat_mapper.get(), Style.SAT, satYaw, base, piece("models/sat_mapper.obj", "sat/sat_mapper"));
        put(ModDecoBlocks.deco_sat_radar.get(), Style.SAT, satYaw, base, piece("models/sat_radar.obj", "sat/sat_radar"));
        put(ModDecoBlocks.deco_sat_scanner.get(), Style.SAT, satYaw, base, piece("models/sat_scanner.obj", "sat/sat_scanner"));
        put(ModDecoBlocks.deco_sat_laser.get(), Style.SAT, satYaw, base, piece("models/sat_laser.obj", "sat/sat_laser"));
        put(ModDecoBlocks.deco_sat_resonator.get(), Style.SAT, resonatorYaw, base, piece("models/sat_resonator.obj", "sat/sat_resonator"));
        put(ModDecoBlocks.deco_sat_foeq.get(), Style.SAT, satYaw, piece("models/sat_foeq.obj", "sat/sat_foeq"));

        fallback = base;
    }

    protected static Map<Direction, Float> yawMap(float north, float south, float west, float east) {
        Map<Direction, Float> map = new HashMap<>();
        map.put(Direction.NORTH, north);
        map.put(Direction.SOUTH, south);
        map.put(Direction.WEST, west);
        map.put(Direction.EAST, east);
        return map;
    }

    protected static Piece piece(String obj, String texture) {
        return new Piece(WavefrontObj.load(Ids.of(Constants.MOD_ID, obj)).all(),
                Surface.cutout(Constants.MOD_ID + ":textures/models/" + texture + ".png"));
    }

    protected void put(Block block, Style style, Map<Direction, Float> yaw, Piece... pieces) {
        configs.put(block, new Config(List.of(pieces), style, yaw));
    }

    @Override
    public DecoRenderState createRenderState() {
        return new DecoRenderState();
    }

    @Override
    public void extract(TileEntityDeco blockEntity, DecoRenderState state, float partialTicks, Vec3 cameraPosition) {
        BlockState bs = blockEntity.getBlockState();
        state.block = bs.getBlock();
        state.yaw = 0F;
        Config cfg = configs.get(state.block);
        if (cfg != null && bs.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            state.yaw = cfg.yaw().getOrDefault(bs.getValue(BlockStateProperties.HORIZONTAL_FACING), 0F);
        }
    }
}
