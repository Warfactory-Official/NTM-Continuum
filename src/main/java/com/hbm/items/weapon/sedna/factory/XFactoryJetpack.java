package com.hbm.items.weapon.sedna.factory;

import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.mags.IMagazine;
import com.hbm.items.weapon.sedna.mags.MagazineBelt;
import com.hbm.items.weapon.sedna.mags.MagazineFullReload;

/** The modular jetpack's wing guns: belt-fed from the inventory, or loaded on the ground (rockets, bombs). */
public final class XFactoryJetpack {

    public static IMagazine<BulletConfig> MAG_LMG;
    public static IMagazine<BulletConfig> MAG_HMG;
    public static IMagazine<BulletConfig> MAG_LASER;
    public static IMagazine<BulletConfig> MAG_ROCKET;
    public static IMagazine<BulletConfig> MAG_BOMB;

    private XFactoryJetpack() {}

    public static void init() {
        MAG_LMG = new MagazineBelt().addConfigs(XFactory556mm.r556_sp, XFactory556mm.r556_fmj, XFactory556mm.r556_jhp,
                XFactory556mm.r556_ap);
        MAG_HMG = new MagazineBelt().addConfigs(XFactory50.bmg50_sp, XFactory50.bmg50_fmj, XFactory50.bmg50_jhp,
                XFactory50.bmg50_ap, XFactory50.bmg50_du, XFactory50.bmg50_he);
        MAG_LASER = new MagazineBelt().addConfigs(XFactoryEnergy.energy_las, XFactoryEnergy.energy_las_overcharge,
                XFactoryEnergy.energy_las_ir);
        MAG_ROCKET = new MagazineFullReload(0, 24).addConfigs(XFactoryRocket.rocket_ml);
        MAG_BOMB = new MagazineFullReload(1, 2).addConfigs(XFactoryCatapult.nuke_standard, XFactoryCatapult.nuke_demo,
                XFactoryCatapult.nuke_high, XFactoryCatapult.nuke_tots, XFactoryCatapult.nuke_hive,
                XFactoryCatapult.nuke_balefire);
    }
}
