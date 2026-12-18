package com.wavesurvivor.mixin;

import com.wavesurvivor.horde.conquest.ConquestManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 2.3 — Pas de gravité dans la dimension de la Conquête : le sable, le gravier, la poudre de béton… des montagnes et des
 * forteresses restent en place (sinon une île de désert s'effondre en pluie de blocs à la pose ou au moindre voisin modifié).
 * Cibles en noms SRG, remap = false (voir StairBlockMixin).
 */
@Mixin(value = FallingBlock.class, remap = false)
public abstract class FallingBlockMixin {

    /** tick : la chute est déclenchée ici (tick programmé à la pose et à chaque mise à jour d'un voisin). */
    @Inject(method = "m_213897_", at = @At("HEAD"), cancellable = true)
    private void ws$noFallInConquest(BlockState st, ServerLevel level, BlockPos pos, RandomSource rnd, CallbackInfo ci) {
        if (level.dimension() == ConquestManager.DIM) ci.cancel();
    }
}
