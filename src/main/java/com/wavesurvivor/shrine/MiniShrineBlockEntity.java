package com.wavesurvivor.shrine;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 2.2 — Statue miniature du Séraphin : aucune donnée, sert seulement au rendu 3D (MiniShrineRenderer). */
public class MiniShrineBlockEntity extends BlockEntity {

    public MiniShrineBlockEntity(BlockPos pos, BlockState state) {
        super(com.wavesurvivor.registry.ModBlockEntities.MINI_SHRINE.get(), pos, state);
    }

    /** 1 = bénie, 2 = corrompue. */
    public int camp() {
        return getBlockState().getBlock() instanceof MiniShrineBlock b ? b.camp : 1;
    }
}
