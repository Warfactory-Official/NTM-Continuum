package com.hbm.blocks;

import com.hbm.Constants;
import com.hbm.registration.Presets;
import com.hbm.registration.Reg;
import dev.golem.core.registry.BlockTag;
import dev.golem.core.registry.DeferredRegister;
import dev.golem.core.registry.Loot;
import dev.golem.core.registry.RegistryObject;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;

/**
 * Aftermath wood block created by nuclear blast transformation.
 */
public final class ModBlocks {

    private ModBlocks() {}

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Constants.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Constants.MOD_ID);
    private static final Reg REG = Reg.of(BLOCKS, ITEMS);

    public static final RegistryObject<Block> waste_planks = REG.<Block>block("waste_planks", Block::new,
                    p -> p.strength(0.5F, 1.5F).sound(SoundType.WOOD).instrument(NoteBlockInstrument.BASS).ignitedByLava())
            .transform(Presets.cubeAll())
            .loot(Loot.self())
            .tag(BlockTag.AXE);

    static {
        REG.blockItem(waste_planks);
    }

    public static void init() {}
}
