package com.hbm.blocks;

import com.hbm.Constants;
import com.hbm.blocks.bomb.ItemNukeBlock;
import com.hbm.blocks.bomb.NukeBalefire;
import com.hbm.blocks.bomb.NukeCustom;
import com.hbm.blocks.bomb.NukeFleija;
import com.hbm.blocks.bomb.NukePrototype;
import com.hbm.blocks.bomb.NukeSolinium;
import com.hbm.creativetabs.HbmTab;
import com.hbm.explosion.BlastInfo;
import com.hbm.items.bomb.ItemPrototypeBlock;
import com.hbm.registration.Presets;
import com.hbm.registration.Reg;
import dev.golem.core.dejson.Variants;
import dev.golem.core.registry.BlockTag;
import dev.golem.core.registry.DeferredRegister;
import dev.golem.core.registry.Loot;
import dev.golem.core.registry.Preset;
import dev.golem.core.registry.RegistryObject;
import dev.golem.core.world.Compat;
import java.util.function.UnaryOperator;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * The five exotic nuclear bombs: Custom Nuke, F.L.E.I.J.A., Solinium (Blue Rinse), Prototype, and Balefire Bomb.
 */
public final class ModBombs2Blocks {

    private ModBombs2Blocks() {}

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Constants.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Constants.MOD_ID);
    private static final Reg REG = Reg.of(BLOCKS, ITEMS);

    private static final UnaryOperator<BlockBehaviour.Properties> RENDERED_BOMB =
            p -> p.strength(5.0F, 120.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion();

    private static final Preset BOMB_DROP = handle -> handle.loot(Loot.self()).tag(BlockTag.PICKAXE);
    private static final Preset RENDERED = Presets.rendered(Variants.uniformRange("facing", 2, 5)).and(BOMB_DROP);

    public static final RegistryObject<NukeCustom> nuke_custom = REG.block("nuke_custom", NukeCustom::new, RENDERED_BOMB)
            .transform(RENDERED);
    public static final RegistryObject<NukeFleija> nuke_fleija = REG.block("nuke_fleija", NukeFleija::new, RENDERED_BOMB)
            .transform(RENDERED);
    public static final RegistryObject<NukeSolinium> nuke_solinium = REG.block("nuke_solinium", NukeSolinium::new, RENDERED_BOMB)
            .transform(RENDERED);
    public static final RegistryObject<NukePrototype> nuke_prototype = REG.block("nuke_prototype", NukePrototype::new, RENDERED_BOMB)
            .transform(RENDERED);
    public static final RegistryObject<NukeBalefire> nuke_fstbmb = REG.block("nuke_fstbmb", NukeBalefire::new, RENDERED_BOMB)
            .transform(RENDERED);

    static {
        REG.blockItem(nuke_custom).tab(HbmTab.BOMBS);
        REG.blockItem(nuke_fleija, (b, p) -> new ItemNukeBlock(b, p, BlastInfo.FLEIJA), Compat::blockDescription)
                .tab(HbmTab.BOMBS);
        REG.blockItem(nuke_solinium, (b, p) -> new ItemNukeBlock(b, p, BlastInfo.SOLINIUM), Compat::blockDescription)
                .tab(HbmTab.BOMBS);
        REG.blockItem(nuke_prototype, ItemPrototypeBlock::new, Compat::blockDescription).tab(HbmTab.BOMBS);
        REG.blockItem(nuke_fstbmb, (b, p) -> new ItemNukeBlock(b, p, BlastInfo.BALEFIRE), Compat::blockDescription)
                .tab(HbmTab.BOMBS);
    }

    public static void init() {}
}
