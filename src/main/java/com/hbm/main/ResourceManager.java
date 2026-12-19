package com.hbm.main;

import com.hbm.lib.Library;
import net.minecraft.resources.Identifier;

/**
 * Shared textures referenced by nuclear cloud and falling bomb renderers.
 */
public final class ResourceManager {

    private ResourceManager() {}

    public static final Identifier custom_nuke_tex = Library.id("textures/models/custom_nuke.png");
    public static final Identifier white_tex = Library.id("textures/models/misc/white.png");
}
