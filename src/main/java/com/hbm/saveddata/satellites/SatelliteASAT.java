package com.hbm.saveddata.satellites;

import com.hbm.items.ModSatelliteItems;
import com.hbm.items.machine.ItemSatellite.EnumSatType;
import com.hbm.particle.helper.ASATCreator;
import com.hbm.saveddata.SatelliteSavedData;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 1.7 {@code SatelliteASAT}, the orbital anti-satellite platform: holds up to four missiles, loaded two at a time, and
 * fires one at a tracking radar's target id. A shot hits half the time, and always when aimed at itself.
 */
public class SatelliteASAT extends Satellite {

    public static final MapCodec<SatelliteASAT> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.INT.optionalFieldOf("missilesLoaded", 0).forGetter(sat -> sat.missilesLoaded)
    ).apply(i, SatelliteASAT::new));

    public static final String CMD_GETMISSILECOUNT = "getmissilecount";
    public static final String CMD_FIRE = "fire";

    public int missilesLoaded = 0;

    public SatelliteASAT() {
        this(0);
    }

    protected SatelliteASAT(int missilesLoaded) {
        this.missilesLoaded = missilesLoaded;
    }

    @Override
    public SatelliteType type() {
        return SatelliteType.ASAT;
    }

    @Override public String getType() { return "ORBITAL_MISSILE_PLATFORM"; }

    @Override
    public Component[] getInfo(Level level) {
        return new Component[] {
                nameOf(EnumSatType.ASAT),
                Component.translatable("satellite.missilesLoaded", missilesLoaded),
        };
    }

    @Override
    public void onPartDelivered(ServerLevel level, ItemStack part) {
        EnumSatType chip = ModSatelliteItems.satellite.typeOf(part);

        if (chip != null) {
            if (chip == EnumSatType.ASAT_AMMO) this.missilesLoaded = Mth.clamp(this.missilesLoaded + 2, 0, 4);
            this.markDirty();
        }
    }

    @Override
    public void onCommandImpl(Level level, String... cmd) {
        if (cmd.length <= 0) return;

        if (cmd[0].equals(CMD_GETMISSILECOUNT)) {
            this.tx = "" + this.missilesLoaded;
            return;
        }

        if (cmd[0].equals(CMD_FIRE) && cmd.length == 2 && level instanceof ServerLevel server) {

            if (this.missilesLoaded <= 0) {
                this.tx = "NO AMMO";
                return;
            }

            String target = cmd[1];
            SatelliteSavedData data = owner() != null ? owner() : SatelliteSavedData.get(server);
            int freq = XSatelliteRegistry.getFreqFromTargetId(data, target);

            if (data.isFreqTaken(freq) && (rand.nextBoolean() || target.equals(this.getPositionData()))) {
                data.descend(freq);
                ASATCreator.composeEffect(server);
                this.tx = "TARGET DESTROYED";
            } else {
                this.tx = "TARGET MISSED";
            }

            this.missilesLoaded--;
            this.markDirty();
        }
    }
}
