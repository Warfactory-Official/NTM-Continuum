package com.hbm.client.render;

import dev.golem.core.render.CompatRenderState;


/** Render state for {@link MachineObjRenderer}: the core's facing (yaw) and whether its frame shows. */
public class MachineRenderState extends CompatRenderState {
    public float yaw;
    /** Whether to draw the conditional "Frame" part: true when a block sits above the machine. */
    public boolean showFrame = true;
}
