package com.hbm.gametest.portimport;

import com.hbm.portimport.steps.SavedDataStep;
import com.hbm.portimport.toolkit.TableCtx;
import com.hbm.portimport.toolkit.TableSource;
import java.util.List;
import java.util.Map;

/** A made-up port for the engine's GameTests: mod and namespace {@code portprobe}. Never listed as a service. */
public final class ProbeSource extends TableSource {
    public static final ProbeSource SOURCE = new ProbeSource();

    private ProbeSource() {
        super("probe", "Port Probe", "Probe", "portprobe", List.of("portprobe"), "/hbm/gametest/portimport/probe");
    }

    @Override
    protected List<String> dataPrefixes() {
        return List.of("portprobe_");
    }

    @Override
    protected Map<String, SavedDataStep.Handler<TableCtx>> savedData() {
        return Map.of("portprobe_power", (ctx, dim, folder, content) -> ctx.report.count("probe power nodes", content.getCompound("data").getLongArray("nodes").length));
    }
}
