package com.wavesurvivor.mixin;

import com.wavesurvivor.lavalog.LavaLogging;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * 2.2 — Escaliers : on peut y verser de la lave comme de l'eau (voir {@link LavaLogging}).
 * Pas de MixinGradle (build hors ligne) : les cibles sont écrites en noms SRG avec remap = false ;
 * le corps des méthodes, lui, est renommé normalement au reobf du jar.
 */
@Mixin(value = StairBlock.class, remap = false)
public abstract class StairBlockMixin extends Block implements SimpleWaterloggedBlock {

    protected StairBlockMixin(Properties p) { super(p); }

    /** createBlockStateDefinition : ajoute « lavalogged ». */
    @Inject(method = "m_7926_", at = @At("TAIL"))
    private void ws$addLava(StateDefinition.Builder<Block, BlockState> b, CallbackInfo ci) {
        b.add(LavaLogging.LAVALOGGED);
    }

    /** Constructeurs : état par défaut sans lave. */
    @Inject(method = "<init>*", at = @At("RETURN"))
    private void ws$defaultNoLava(CallbackInfo ci) {
        BlockState d = this.defaultBlockState();
        if (d.hasProperty(LavaLogging.LAVALOGGED)) this.registerDefaultState(d.setValue(LavaLogging.LAVALOGGED, LavaLogging.Lava.FALSE));
    }

    /** getFluidState */
    @Inject(method = "m_5888_", at = @At("HEAD"), cancellable = true)
    private void ws$fluid(BlockState st, CallbackInfoReturnable<FluidState> cir) {
        FluidState f = LavaLogging.fluid(st);
        if (f != null) cir.setReturnValue(f);
    }

    /** getStateForPlacement : posé dans une source de lave, il la garde. */
    @Inject(method = "m_5573_", at = @At("RETURN"), cancellable = true)
    private void ws$place(BlockPlaceContext ctx, CallbackInfoReturnable<BlockState> cir) {
        cir.setReturnValue(LavaLogging.onPlacement(cir.getReturnValue(), ctx.getLevel(), ctx.getClickedPos(), false));
    }

    /** updateShape : la lave coule, l'eau voisine l'éteint. */
    @Inject(method = "m_7417_", at = @At("RETURN"), cancellable = true)
    private void ws$update(BlockState st, Direction dir, BlockState nb, LevelAccessor level, BlockPos pos, BlockPos npos,
                           CallbackInfoReturnable<BlockState> cir) {
        cir.setReturnValue(LavaLogging.onUpdate(cir.getReturnValue(), nb, level, pos));
    }

    // ─── Méthodes ajoutées à StairBlock (il garde sinon celles, par défaut, de SimpleWaterloggedBlock) ───

    @Override
    public boolean canPlaceLiquid(BlockGetter level, BlockPos pos, BlockState st, Fluid fluid) {
        return LavaLogging.canPlace(st, fluid, false);
    }

    @Override
    public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState st, FluidState fs) {
        return LavaLogging.place(level, pos, st, fs, false);
    }

    @Override
    public ItemStack pickupBlock(LevelAccessor level, BlockPos pos, BlockState st) {
        return LavaLogging.pickup(level, pos, st);
    }

    @Override
    public Optional<SoundEvent> getPickupSound(BlockState st) {
        return LavaLogging.pickupSound(st);
    }

    @Override
    public int getLightEmission(BlockState st, BlockGetter level, BlockPos pos) {
        return LavaLogging.light(st, st.getLightEmission());
    }
}
