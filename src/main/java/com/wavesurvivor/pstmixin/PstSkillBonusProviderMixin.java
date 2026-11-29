package com.wavesurvivor.pstmixin;

import com.wavesurvivor.compat.PstCompat;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * 2.2 — Passive Skill Tree (facultatif) : agrégateur central des bonus de PST. Pendant la Conquête (sceau actif, voir {@link PstCompat}),
 * les compétences des arbres scellés n'y figurent plus, et les bonus d'objets non plus si demandé. Appliqué seulement si PST est installé
 * (PstMixinPlugin) ; require = 0 : une autre version de PST sans ces méthodes ne fait pas planter le jeu.
 */
@Pseudo
@Mixin(targets = "daripher.skilltree.skill.SkillBonusProvider", remap = false)
public abstract class PstSkillBonusProviderMixin {

    @Inject(method = "getSkillTreeBonuses", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void wavesurvivor$sealTrees(Player player, Class<?> type, CallbackInfoReturnable<List<?>> cir) {
        List<Object> l = PstCompat.treeBonuses(player, type);
        if (l != null) cir.setReturnValue(l);
    }

    @Inject(method = "getEquipmentBonuses", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void wavesurvivor$sealItems(Player player, Class<?> type, CallbackInfoReturnable<List<?>> cir) {
        if (PstCompat.itemsSealed(player)) cir.setReturnValue(List.of());
    }
}
