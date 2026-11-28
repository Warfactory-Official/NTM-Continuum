package com.hbm.client.render;

import com.hbm.Constants;
import com.hbm.tileentity.machine.TileEntityZirnoxDestroyed;
import dev.golem.core.Ids;

/** 1.7 {@code RenderZirnoxDestroyed}: the wreck alone; its fire is the {@code rbmkflame} effect the block entity sends. */
public class ZirnoxDestroyedRenderer extends MachineObjRenderer<TileEntityZirnoxDestroyed> {

    public ZirnoxDestroyedRenderer() {
        super(90F, 1F, new ModelDef(
                Ids.of(Constants.MOD_ID, "models/zirnox_destroyed.obj"),
                Ids.of(Constants.MOD_ID, "textures/models/machines/zirnox_destroyed.png")));
        doubleSided();
    }
}
