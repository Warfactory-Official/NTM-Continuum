import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Expect;
import dev.golem.harness.api.Fixtures;
import dev.golem.harness.api.Scenario;

/**
 * Discord report A (Chunky crash). The player looks at a silo hatch near spawn, so the client remembers its core; a
 * second hatch far away, whose core sits one chunk east of its west cells, is then asked about by a cave feature
 * through real feature regions (eight chunks out), one holding it whole and one whose edge runs between cell and
 * core, as on a world-generation thread. Neither ask may read outside its region.
 */
public final class DcChunkyDoorRegion implements Scenario {

    private static final int Y = 100, L = Y + 1;
    private static final int AX = 8, AZ = 8;
    // placed from x = 16 * 38, the far hatch's core lands three blocks west in chunk 37 and this cell stays in chunk 38
    private static final int BX = 608, BZ = 8;

    @Override
    public void run(Client c) throws Exception {
        c.useFlatWorld();
        c.resetWorld();
        c.waitInWorld(120_000L);
        c.markLog();
        c.cmd("gamemode creative");
        Fixtures.platform(c, BX, Y, BZ, 10);
        Fixtures.placeOnTop(c, "hbm:silo_hatch_large", BX, Y, BZ);
        c.waitTicks(10);
        Expect.block(c, BX, L, BZ, "hbm:silo_hatch_large");

        Fixtures.platform(c, AX, Y, AZ, 10);
        Fixtures.placeOnTop(c, "hbm:silo_hatch_large", AX, Y, AZ);
        c.waitTicks(10);
        c.teleport(AX + 0.5, L + 3, AZ - 4.5);
        c.lookAt(AX + 2.5, L + 0.5, AZ + 0.5);
        c.waitTicks(10);
        c.screenshot("near-hatch");

        JsonObject whole = region(c, BX, BX >> 4, BZ >> 4);
        JsonObject cut = region(c, BX, (BX >> 4) + 8, BZ >> 4);
        System.out.println("[DcChunkyDoorRegion] whole=" + whole + " cut=" + cut);
        Expect.that(!whole.has("error"), "a cell read past its generation region: " + whole);
        Expect.that(!cut.has("error"), "a cell read past its generation region: " + cut);
        String core = (BX - 3) + ", " + L + ", " + BZ;
        Expect.equal(core, whole.get("core").getAsString(), "server index core of the far hatch's cell");
        Expect.equal(core, whole.get("region_core").getAsString(), "core found inside a region holding it");
        Expect.equal("", cut.get("region_core").getAsString(), "core found outside the region");
        Expect.that(cut.get("full_cube").getAsBoolean(), "a cell with its core outside the region is not a full cube");
        Expect.that(!whole.get("spike").getAsBoolean() && !cut.get("spike").getAsBoolean(),
                "a cave spike hangs from a silo hatch (1.7: never from a BlockDummyable)");
        Expect.logCleanSinceMark(c, "/(Exception|ERROR|FATAL)[]]?");
    }

    private static JsonObject region(Client c, int x, int chunkX, int chunkZ) {
        JsonObject params = new JsonObject();
        params.addProperty("mode", "region_cell");
        params.addProperty("x", x);
        params.addProperty("y", L);
        params.addProperty("z", BZ);
        params.addProperty("chunkX", chunkX);
        params.addProperty("chunkZ", chunkZ);
        return c.query("hbm_worldgen", params);
    }
}
