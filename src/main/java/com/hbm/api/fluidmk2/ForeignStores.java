package com.hbm.api.fluidmk2;

import com.hbm.api.energymk2.IEnergyHandlerMK2.ConnectionPriority;
import com.hbm.capability.ForeignFluidReceiver;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.uninos.PortNet;
import com.hbm.uninos.graph.Distribution;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * One round's foreign tanks that give fluid, served like HBM tanks in buffer mode: they cover what the net's own
 * providers cannot, and otherwise even out with the net's buffers and each other. A store only gives or only takes in
 * one round, so a settled net moves nothing.
 */
final class ForeignStores {

    private static final int LOW = ConnectionPriority.LOW.ordinal();

    private final List<ForeignFluidReceiver> stores = new ArrayList<>();
    private long[] drawn = new long[4];

    void clear() {
        stores.clear();
    }

    void add(ForeignFluidReceiver store) {
        stores.add(store);
    }

    /**
     * Files the stores with room to fill as LOW receivers and takes the others' part out of them. It is really taken:
     * two faces of one tank each offer all of its fluid.
     *
     * @return mB taken, to be spent before any provider is charged
     */
    long draw(FluidType type, PortNet<?> net, List<Distribution.Share<IFluidProviderMK2>> providers, long supply,
              List<Distribution.Share<IFluidReceiverMK2>>[] receivers, long[] demand) {
        if (stores.isEmpty()) return 0L;
        long held = 0L, capacity = 0L;
        for (ForeignFluidReceiver store : stores) {
            held += store.held();
            capacity += store.held() + store.room();
        }
        long contents = held;
        for (Distribution.Share<IFluidProviderMK2> share : providers) {
            long fill = share.endpoint().getFluidAvailable(type, 0);
            contents += fill;
            if (net.receiverEntries.contains(share.endpoint())) capacity += fill;
        }
        // what only takes is served first; a buffer's headroom is room to even out into
        long consumed = 0L, wanted = 0L;
        for (List<Distribution.Share<IFluidReceiverMK2>> tier : receivers) {
            for (Distribution.Share<IFluidReceiverMK2> share : tier) {
                wanted += share.amount();
                if (net.providerEntries.contains(share.endpoint())) capacity += share.endpoint().getDemand(type, 0);
                else consumed += share.amount();
            }
        }

        if (drawn.length < stores.size()) drawn = new long[stores.size()];
        Arrays.fill(drawn, 0L);
        long owed = Math.min(consumed - supply, held);
        for (int i = 0; i < stores.size(); i++) {
            ForeignFluidReceiver store = stores.get(i);
            if (owed > 0L) {
                drawn[i] = Distribution.weightedShare(owed, store.held(), held, store.held());
                owed -= drawn[i];
                held -= store.held();
                continue;
            }
            if (consumed > supply) continue;
            long size = store.held() + store.room();
            long change = Distribution.weightedShare(contents - consumed, size, capacity, size) - store.held();
            if (change > 0L) {
                net.receiverEntries.add(store);
                receivers[LOW].add(new Distribution.Share<>(store, change));
                demand[LOW] += change;
                wanted += change;
            } else {
                drawn[i] = -change;
            }
        }

        long taken = 0L;
        for (int i = 0; i < stores.size(); i++) {
            drawn[i] = drawn[i] > 0L ? stores.get(i).draw(type, Math.min(drawn[i], wanted - taken)) : 0L;
            taken += drawn[i];
        }
        return taken;
    }

    /** Puts back what {@link #draw} took and no receiver did. */
    void giveBack(FluidType type, long unspent) {
        for (int i = 0; i < stores.size() && unspent > 0L; i++) {
            long back = Math.min(unspent, drawn[i]);
            if (back <= 0L) continue;
            stores.get(i).giveBack(type, back);
            unspent -= back;
        }
    }
}
