package com.hbm.tileentity;

import com.hbm.Constants;
import com.hbm.blocks.bomb.ModBombBlocks;
import com.hbm.registration.Reg;
import com.hbm.tileentity.bomb.TileEntityNukeBoy;
import com.hbm.tileentity.bomb.TileEntityNukeGadget;
import com.hbm.tileentity.bomb.TileEntityNukeMan;
import com.hbm.tileentity.bomb.TileEntityNukeMike;
import com.hbm.tileentity.bomb.TileEntityNukeN2;
import com.hbm.tileentity.bomb.TileEntityNukeTsar;
import dev.golem.core.registry.BlockEntities;
import dev.golem.core.registry.DeferredRegister;
import dev.golem.core.registry.RegistryObject;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ModBlockEntities {

    private ModBlockEntities() {}

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Constants.MOD_ID);
    private static final Reg REG = Reg.of(BLOCK_ENTITIES);

    public static final RegistryObject<BlockEntityType<TileEntityNukeMan>> NUKE_MAN =
            REG.blockEntity("nuke_man",
                    () -> BlockEntities.type(TileEntityNukeMan::new, ModBombBlocks.nuke_man.get()));

    public static final RegistryObject<BlockEntityType<TileEntityNukeN2>> NUKE_N2 =
            REG.blockEntity("nuke_n2",
                    () -> BlockEntities.type(TileEntityNukeN2::new, ModBombBlocks.nuke_n2.get()));

    public static final RegistryObject<BlockEntityType<TileEntityNukeBoy>> NUKE_BOY =
            REG.blockEntity("nuke_boy",
                    () -> BlockEntities.type(TileEntityNukeBoy::new, ModBombBlocks.nuke_boy.get()));

    public static final RegistryObject<BlockEntityType<TileEntityNukeGadget>> NUKE_GADGET =
            REG.blockEntity("nuke_gadget",
                    () -> BlockEntities.type(TileEntityNukeGadget::new, ModBombBlocks.nuke_gadget.get()));

    public static final RegistryObject<BlockEntityType<TileEntityNukeTsar>> NUKE_TSAR =
            REG.blockEntity("nuke_tsar",
                    () -> BlockEntities.type(TileEntityNukeTsar::new, ModBombBlocks.nuke_tsar.get()));

    public static final RegistryObject<BlockEntityType<TileEntityNukeMike>> NUKE_MIKE =
            REG.blockEntity("nuke_mike",
                    () -> BlockEntities.type(TileEntityNukeMike::new, ModBombBlocks.nuke_mike.get()));

    public static void init() {}
}
