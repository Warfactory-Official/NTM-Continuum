package com.hbm.client.render.entity;

import com.hbm.Constants;
import com.hbm.client.model.WavefrontObj;
import dev.golem.core.Ids;

/**
 * OBJ meshes used by nuclear cloud and falling bomb entity renderers.
 */
public final class NtmEntityModels {

    private NtmEntityModels() {}

    private static WavefrontObj load(String path) {
        return WavefrontObj.load(Ids.of(Constants.MOD_ID, "models/" + path));
    }

    public static final WavefrontObj SPHERE = load("sphere.obj");
    public static final WavefrontObj SPHERE_NEW = load("sphere_new.obj");
    public static final WavefrontObj LIL_BOY = load("lil_boy.obj");
}
