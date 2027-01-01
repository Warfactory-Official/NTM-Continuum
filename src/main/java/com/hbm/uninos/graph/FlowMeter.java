package com.hbm.uninos.graph;

/**
 * A cell that records what its net moves. It is told every round, as a region-parallel host may skip the cell's own tick
 * and the next round overwrites {@link NodeNetwork#tracker}.
 */
public interface FlowMeter {

    void metered(long moved, long gameTime);
}
