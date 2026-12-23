import com.google.gson.JsonObject;
import dev.golem.harness.api.Client;
import dev.golem.harness.api.Fixtures;
import java.util.Comparator;

/** Finding and opening HBM machines. Any scenario may use this class by name. */
public final class Machines {

    private Machines() {}

    /**
     * The core of the machine at or beside {@code (x, y, z)}: the nearest block entity on the lowest of five layers whose
     * class name or saved data contains {@code type} (empty for any), or null. Multiblock cells do not count: on 1.20.1
     * Forge each has a {@code TileEntityProxyCell}.
     */
    public static int[] core(Client c, int x, int y, int z, int radius, String type) {
        return c.blockEntities(x - radius, y, z - radius, x + radius, y + 4, z + radius, type).stream()
                .filter(be -> !be.get("block_entity").getAsString().endsWith("TileEntityProxyCell"))
                .min(Comparator.comparingInt((JsonObject be) -> be.get("y").getAsInt())
                        .thenComparingInt(be -> Math.max(Math.abs(be.get("x").getAsInt() - x), Math.abs(be.get("z").getAsInt() - z))))
                .map(be -> new int[] {be.get("x").getAsInt(), be.get("y").getAsInt(), be.get("z").getAsInt()}).orElse(null);
    }

    /** Right-clicks a machine empty-handed from where the player stands and waits for its screen, by class or title. */
    public static void open(Client c, int[] core, String screen) {
        Fixtures.interact(c, core[0], core[1], core[2]);
        c.waitScreen(screen, 5_000L);
    }
}
