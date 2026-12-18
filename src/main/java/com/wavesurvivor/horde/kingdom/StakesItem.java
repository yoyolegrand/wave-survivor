package com.wavesurvivor.horde.kingdom;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** 2.3 — Pieux : un objet pose une zone de 3×3 pieux autour du bloc visé (là où le sol le permet). */
public class StakesItem extends BlockItem {

    public StakesItem(Block block, Properties props) { super(block, props); }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos clicked = ctx.getClickedPos();
        BlockPos center = level.getBlockState(clicked).canBeReplaced() ? clicked : clicked.relative(ctx.getClickedFace());
        if (level.isClientSide) return InteractionResult.SUCCESS;
        BlockState st = getBlock().defaultBlockState();
        int placed = 0;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            BlockPos p = center.offset(dx, 0, dz);
            if (!level.getBlockState(p).canBeReplaced() || !st.canSurvive(level, p)) continue;
            if (ctx.getPlayer() instanceof net.minecraft.server.level.ServerPlayer sp && !KingdomClaim.canBuild(sp, p)) continue;
            level.setBlock(p, st, 3);
            com.wavesurvivor.horde.hearth.HearthRestore.onPlace(level, p);
            placed++;
        }
        if (placed == 0) return InteractionResult.FAIL;
        level.playSound(null, center, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1f, 0.8f);
        if (ctx.getPlayer() == null || !ctx.getPlayer().getAbilities().instabuild) ctx.getItemInHand().shrink(1);
        return InteractionResult.CONSUME;
    }
}
