package com.wavesurvivor.horde.threat;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BellBlock;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 2.3 — LETTRE DE DÉFI : clic droit sur la cloche d'un village → fiche « Le mode » de l'invasion choisie selon le biome,
 * puis Confirmer → l'invasion arrive à la tombée de la nuit (ou tout de suite, selon invasions.json). Consommée à la confirmation.
 * Passe AVANT la cloche (onItemUseFirst) : la cloche ne sonne pas.
 */
public class ChallengeLetterItem extends Item {

    public ChallengeLetterItem(Properties props) { super(props); }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext ctx) {
        Level level = ctx.getLevel();
        if (level.getBlockState(ctx.getClickedPos()).getBlock() instanceof com.wavesurvivor.horde.hearth.HearthCoreBlock) {   // 2.3 : sur le Cœur
            if (!level.isClientSide && ctx.getPlayer() instanceof ServerPlayer sp) com.wavesurvivor.horde.hearth.HearthService.offerLetter(sp, ctx.getClickedPos());
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!(level.getBlockState(ctx.getClickedPos()).getBlock() instanceof BellBlock)) return InteractionResult.PASS;
        if (!level.isClientSide && ctx.getPlayer() instanceof ServerPlayer sp) ThreatService.offerLetter(sp, ctx.getClickedPos());
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        for (String line : WSLang.t("threat.letter.tip").split("\n")) tip.add(Component.literal("§7" + line));
    }
}
