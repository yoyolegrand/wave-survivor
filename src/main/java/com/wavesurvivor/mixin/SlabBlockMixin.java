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
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * 2.2 — Dalles (simples) : on peut y verser de la lave comme de l'eau (voir {@link LavaLogging}). Une dalle double ne prend rien.
 * Cibles en noms SRG, remap = false (voir StairBlockMixin).
 */
@Mixin(value = SlabBlock.class, remap = false)
public abstract class SlabBlockMixin extends Block implements SimpleWaterloggedBlock {

    protected SlabBlockMixin(Properties p) { super(p); }

    private static boolean ws$full(BlockState st) {
        return st.hasProperty(SlabBlock.TYPE) && st.getValue(SlabBlock.TYPE) == SlabType.DOUBLE;
    }

    /** createBlockStateDefinition */
    @Inject(method = "m_7926_", at = @At("TAIL"))
    private void ws$addLava(StateDefinition.Builder<Block, BlockState> b, CallbackInfo ci) {
        b.add(LavaLogging.LAVALOGGED);
    }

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

    /** getStateForPlacement : garde la lave d'une source ; en dalle double, la lave disparaît (comme l'eau). */
    @Inject(method = "m_5573_", at = @At("RETURN"), cancellable = true)
    private void ws$place(BlockPlaceContext ctx, CallbackInfoReturnable<BlockState> cir) {
        BlockState r = cir.getReturnValue();
        if (r != null) cir.setReturnValue(LavaLogging.onPlacement(r, ctx.getLevel(), ctx.getClickedPos(), ws$full(r)));
    }

    /** updateShape */
    @Inject(method = "m_7417_", at = @At("RETURN"), cancellable = true)
    private void ws$update(BlockState st, Direction dir, BlockState nb, LevelAccessor level, BlockPos pos, BlockPos npos,
                           CallbackInfoReturnable<BlockState> cir) {
        cir.setReturnValue(LavaLogging.onUpdate(cir.getReturnValue(), nb, level, pos));
    }

    /** canPlaceLiquid (SlabBlock a déjà sa version : on la remplace par la nôtre, eau comprise). */
    @Inject(method = "m_6044_", at = @At("HEAD"), cancellable = true)
    private void ws$canPlace(BlockGetter level, BlockPos pos, BlockState st, Fluid fluid, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(LavaLogging.canPlace(st, fluid, ws$full(st)));
    }

    /** placeLiquid */
    @Inject(method = "m_7361_", at = @At("HEAD"), cancellable = true)
    private void ws$placeLiquid(LevelAccessor level, BlockPos pos, BlockState st, FluidState fs, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(LavaLogging.place(level, pos, st, fs, ws$full(st)));
    }

    // ─── Méthodes ajoutées à SlabBlock ───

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
