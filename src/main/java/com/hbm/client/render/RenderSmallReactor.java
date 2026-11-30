package com.hbm.client.render;

import com.hbm.Constants;
import com.hbm.client.model.WavefrontObj;
import com.hbm.tileentity.machine.TileEntityReactorResearch;
import dev.golem.core.Ids;
import dev.golem.core.render.CompatRenderState;
import dev.golem.core.render.gem.Gem;
import dev.golem.core.render.gem.GemBER;
import dev.golem.core.render.gem.Surface;
import net.minecraft.world.phys.Vec3;

/** The research reactor: the fixed base (turned 180 like the old TESR) and the control-rod bundle riding the interpolated level. */
public final class RenderSmallReactor extends GemBER<TileEntityReactorResearch, RenderSmallReactor.State> {

    private final WavefrontObj base = WavefrontObj.load(Ids.of(Constants.MOD_ID, "models/reactors/reactor_small_base.obj"));
    private final WavefrontObj rods = WavefrontObj.load(Ids.of(Constants.MOD_ID, "models/reactors/reactor_small_rods.obj"));
    private final Surface baseSurface = Surface.cutoutNoCull(Constants.MOD_ID + ":textures/models/reactors/reactor_small_base.png");
    private final Surface rodSurface = Surface.cutoutNoCull(Constants.MOD_ID + ":textures/models/reactors/reactor_small_rods.png");

    public static final class State extends CompatRenderState {
        public float level;
    }

    @Override
    protected void setup(Gem.Model<State> declaration) {
        Gem.Part<State> machine = declaration.offScreen().viewDistance(256)
                .joint()
                .translate(0.5F, 0F, 0.5F)
                .rotate(Gem.Axes.Y, 180F);
        machine.child(base.all(), baseSurface);
        machine.child(rods.all(), rodSurface).slide(Gem.Axes.Y, state -> state.level);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extract(TileEntityReactorResearch reactor, State state, float partialTicks, Vec3 cameraPosition) {
        state.level = (float) (reactor.lastRodLevel + (reactor.rodLevel - reactor.lastRodLevel) * partialTicks);
    }
}
