package com.hbm.handler.neutron;

import com.hbm.uninos.NetInbox;

/** Loader-neutral bootstrap for the server-side neutron queue driver. */
public final class NeutronLifecycle {
    private static boolean initialized;
    private NeutronLifecycle() {}
    public static void init() {
        if (initialized) return;
        initialized = true;
        NetInbox.install();
        NetInbox.exclusive(NeutronHandler::onServerTick, NeutronHandler::due, NeutronHandler::idle);
    }
}
