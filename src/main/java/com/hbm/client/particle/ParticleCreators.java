package com.hbm.client.particle;

import java.util.HashMap;
import java.util.Map;

public final class ParticleCreators {

    private ParticleCreators() {}

    public static final IParticleCreator EXPLOSION_SMALL = new ExplosionSmallCreator();
    public static final IParticleCreator EXPLOSION_LARGE = new ExplosionLargeCreator();

    public static final Map<String, IParticleCreator> particleCreators = new HashMap<>();

    static {
        particleCreators.put("explosionSmall", EXPLOSION_SMALL);
        particleCreators.put("explosionLarge", EXPLOSION_LARGE);
    }
}
