package com.hbm.items.weapon.sedna;

import com.hbm.items.ModDataComponents;
import com.hbm.items.weapon.sedna.impl.ItemGunNI4NI;
import dev.golem.core.world.StackScratch;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * A gun's per-tick counters, held as Core {@link StackScratch} instead of {@link ModDataComponents#GUN_STATE}: writing
 * them every tick resynced the slot and bumped every open menu's state id. Saves store their projection
 * ({@link #forSave}). Mutation follows the stack's owning thread.
 */
public final class GunTimers {

    private static final StackScratch.Key<GunTimers> KEY = StackScratch.key(GunTimers::copy, GunTimers::forSave);

    private int timer;
    private int animTimer;
    private final int @Nullable [] extra;
    private int coinCharge;
    private boolean held;

    private GunTimers(int configs) {
        extra = configs > 1 ? new int[(configs - 1) * 2] : null;
    }

    private GunTimers(GunTimers source) {
        timer = source.timer;
        animTimer = source.animTimer;
        extra = source.extra == null ? null : source.extra.clone();
        coinCharge = source.coinCharge;
        held = source.held;
    }

    public GunTimers copy() {
        return new GunTimers(this);
    }

    /** A copy of {@code stack} whose components carry {@code timers}. */
    private static ItemStack forSave(ItemStack stack, GunTimers timers) {
        ItemStack copy = stack.copy();
        CompoundTag state = ModDataComponents.GUN_STATE.getOr(stack, new CompoundTag()).copy();
        for (int i = 0; i < timers.configurations(); i++) {
            state.putInt(ItemGunBaseNT.KEY_TIMER + i, ItemGunBaseNT.getTimer(stack, i));
            state.putInt(ItemGunBaseNT.KEY_ANIMTIMER + i, timers.animTimer(i));
        }
        ModDataComponents.GUN_STATE.set(copy, state);
        if (stack.getItem() instanceof ItemGunNI4NI) {
            CompoundTag data = ModDataComponents.GUN_DATA.getOr(stack, new CompoundTag()).copy();
            data.putInt(ItemGunNI4NI.KEY_COIN_CHARGE, timers.coinCharge);
            ModDataComponents.GUN_DATA.set(copy, data);
        }
        return copy;
    }

    private int configurations() {
        return extra == null ? 1 : 1 + extra.length / 2;
    }

    public static @Nullable GunTimers of(ItemStack stack) {
        return StackScratch.get(stack, KEY);
    }

    /** The stack's counters, seeded from its components the first time. */
    public static GunTimers entry(ItemStack stack) {
        GunTimers open = of(stack);
        if (open != null) return open;

        ItemGunBaseNT gun = (ItemGunBaseNT) stack.getItem();
        open = new GunTimers(gun.getConfigCount());
        for (int i = 0; i < open.configurations(); i++) {
            open.setAnimTimer(i, ItemGunBaseNT.getValueInt(stack, ItemGunBaseNT.KEY_ANIMTIMER + i));
        }
        if (gun instanceof ItemGunNI4NI) open.coinCharge = ItemGunBaseNT.getValueInt(stack, ItemGunNI4NI.KEY_COIN_CHARGE);
        StackScratch.set(stack, KEY, open);
        return open;
    }

    /** A held gun's state timer moves here, seeded from its component. */
    public static GunTimers open(ItemStack stack) {
        GunTimers open = entry(stack);
        if (open.held) return open;

        for (int i = 0; i < open.configurations(); i++) {
            open.setTimer(i, ItemGunBaseNT.getValueInt(stack, ItemGunBaseNT.KEY_TIMER + i));
        }
        open.held = true;
        return open;
    }

    /** Put away, the state timer returns to its component; the parked branch then overwrites it unless jammed. */
    public static void close(ItemStack stack) {
        GunTimers open = of(stack);
        if (open == null || !open.held) return;

        open.held = false;
        for (int i = 0; i < open.configurations(); i++) {
            ItemGunBaseNT.setValueInt(stack, ItemGunBaseNT.KEY_TIMER + i, open.timer(i));
        }
    }

    public boolean owns() {
        return held;
    }

    public int timer(int index) {
        return index == 0 ? timer : extra[(index - 1) * 2];
    }

    public void setTimer(int index, int value) {
        if (index == 0) timer = value;
        else extra[(index - 1) * 2] = value;
    }

    public int animTimer(int index) {
        return index == 0 ? animTimer : extra[(index - 1) * 2 + 1];
    }

    public void setAnimTimer(int index, int value) {
        if (index == 0) animTimer = value;
        else extra[(index - 1) * 2 + 1] = value;
    }

    public int coinCharge() {
        return coinCharge;
    }

    public void setCoinCharge(int value) {
        coinCharge = value;
    }
}
