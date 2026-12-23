package com.hbm.client.render;

import com.hbm.Constants;
import com.hbm.client.model.WavefrontObj;
import com.hbm.tileentity.machine.oil.TileEntityMachineFrackingTower;
import dev.golem.core.Ids;
import dev.golem.core.render.gem.Gem;
import dev.golem.core.render.gem.Surface;

import java.util.Set;

/** 1.7 {@code RenderFrackingTower}: the tower, and a silver pipe stub out of the core's four sides, where its ports are. */
public final class RenderFrackingTower extends MachineObjRenderer<TileEntityMachineFrackingTower> {

    private final WavefrontObj pipe = WavefrontObj.load(Ids.of(Constants.MOD_ID, "models/blocks/pipe_neo.obj"));

    public RenderFrackingTower() {
        super(180F, 1F, new ModelDef(Ids.of(Constants.MOD_ID, "models/machines/fracking_tower.obj"),
                Ids.of(Constants.MOD_ID, "textures/models/machines/fracking_tower.png"), true));
        ignoreFacing();
    }

    @Override
    protected void setup(Gem.Model<MachineRenderState> declaration) {
        super.setup(declaration);
        declaration.part(pipe.parts(Set.of("pX", "nX", "pZ", "nZ"), false),
                        Surface.cutoutNoCull(Constants.MOD_ID + ":textures/blocks/pipe_silver.png"))
                .translate(0.5F, 0.5F, 0.5F)
                .rotate(Gem.Axes.Y, 180F);
    }
}
