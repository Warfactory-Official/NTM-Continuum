package com.hbm.blocks.bomb;

import com.hbm.Constants;
import com.hbm.creativetabs.HbmTab;
import com.hbm.explosion.BlastInfo;
import com.hbm.registration.Presets;
import com.hbm.registration.Reg;
import dev.golem.core.dejson.Models;
import dev.golem.core.dejson.Slots;
import dev.golem.core.dejson.Variants;
import dev.golem.core.registry.BlockTag;
import dev.golem.core.registry.DeferredRegister;
import dev.golem.core.registry.Loot;
import dev.golem.core.registry.Preset;
import dev.golem.core.registry.RegistryObject;
import dev.golem.core.world.Compat;
import net.minecraft.world.level.block.SoundType;

/**
 * Registry for HBM's six classic MK5/Torex nuclear bombs plus balefire flame residue.
 */
public final class ModBombBlocks {

    private ModBombBlocks() {}

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Constants.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Constants.MOD_ID);
    private static final Reg REG = Reg.of(BLOCKS, ITEMS);

    private static final Preset RENDERED_BOMB = Presets.rendered(Variants.uniformRange("facing", 2, 5))
            .and(handle -> handle.loot(Loot.self()));

    /** Balefire: light 15, hardness 0, spreads violently and irradiates anything standing in it. */
    public static final RegistryObject<BlockBalefire> balefire = REG.block("balefire",
                    BlockBalefire::new, p -> p.strength(0.0F).lightLevel(s -> 15).noCollision()
                            .noLootTable().replaceable().instabreak())
            .model(d -> d.models(Models.group()
                            .and("_floor", Models.renderType("minecraft:cutout", Models.parented(
                                    "minecraft:block/template_fire_floor",
                                    Slots.of("fire", "hbm:blocks/balefire", "particle", "hbm:blocks/balefire")))))
                    .states(Variants.select("age", "0", "_floor", "1", "_floor", "2", "_floor", "3", "_floor",
                            "4", "_floor", "5", "_floor", "6", "_floor", "7", "_floor", "8", "_floor", "9", "_floor",
                            "10", "_floor", "11", "_floor", "12", "_floor", "13", "_floor", "14", "_floor",
                            "15", "_floor"))
                    .item(Models.generated("hbm:blocks/balefire")));

    public static final RegistryObject<NukeMan> nuke_man = REG.block(
                    "nuke_man", NukeMan::new,
                    p -> p.strength(5.0F, 120.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion())
            .transform(RENDERED_BOMB)
            .tag(BlockTag.PICKAXE);

    public static final RegistryObject<NukeN2> nuke_n2 = REG.block(
                    "nuke_n2", NukeN2::new,
                    p -> p.strength(5.0F, 120.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion())
            .transform(RENDERED_BOMB)
            .tag(BlockTag.PICKAXE);

    public static final RegistryObject<NukeBoy> nuke_boy = REG.block(
                    "nuke_boy", NukeBoy::new,
                    p -> p.strength(5.0F, 120.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion())
            .transform(RENDERED_BOMB)
            .tag(BlockTag.PICKAXE);

    public static final RegistryObject<NukeGadget> nuke_gadget = REG.block(
                    "nuke_gadget", NukeGadget::new,
                    p -> p.strength(5.0F, 120.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion())
            .transform(RENDERED_BOMB)
            .tag(BlockTag.PICKAXE);

    public static final RegistryObject<NukeTsar> nuke_tsar = REG.block(
                    "nuke_tsar", NukeTsar::new,
                    p -> p.strength(5.0F, 120.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion())
            .transform(RENDERED_BOMB)
            .tag(BlockTag.PICKAXE);

    public static final RegistryObject<NukeMike> nuke_mike = REG.block(
                    "nuke_mike", NukeMike::new,
                    p -> p.strength(5.0F, 120.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion())
            .transform(RENDERED_BOMB)
            .tag(BlockTag.PICKAXE);

    static {
        REG.blockItem(balefire, Compat::blockDescription);
        REG.blockItem(nuke_man, (b, p) -> new ItemNukeBlock(b, p, BlastInfo.FAT_MAN),
                Compat::blockDescription).tab(HbmTab.BOMBS);
        REG.blockItem(nuke_n2, (b, p) -> new ItemNukeBlock(b, p, BlastInfo.N2),
                Compat::blockDescription).tab(HbmTab.BOMBS);
        REG.blockItem(nuke_boy, (b, p) -> new ItemNukeBlock(b, p, BlastInfo.LITTLE_BOY),
                Compat::blockDescription).tab(HbmTab.BOMBS);
        REG.blockItem(nuke_gadget, (b, p) -> new ItemNukeBlock(b, p, BlastInfo.GADGET),
                Compat::blockDescription).tab(HbmTab.BOMBS);
        REG.blockItem(nuke_tsar, (b, p) -> new ItemNukeBlock(b, p, BlastInfo.TSAR),
                Compat::blockDescription).tab(HbmTab.BOMBS);
        REG.blockItem(nuke_mike, (b, p) -> new ItemNukeBlock(b, p, BlastInfo.IVY_MIKE),
                Compat::blockDescription).tab(HbmTab.BOMBS);
    }

    public static void init() {}
}
