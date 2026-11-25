package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.RotationSegment;

import java.util.List;

/**
 * 2.2 — ÉTENDARD DU CROISÉ : la bannière rouge du Croisé, comme une compétence. Clic droit sur le sol : il la plante (l'ancienne
 * disparaît), puis peut la replanter toutes les 30 s. Elle n'est jamais consommée et ne dépend pas des étages nettoyés (au contraire
 * de la Bannière de ralliement). Sert de point d'appui à ses effets : résistance du passif autour d'elle, Régénération de
 * l'« Étendard renforcé ». Donnée au Croisé au début de la partie, inutilisable par les autres étendards.
 */
public class CrusaderStandardItem extends Item {

    public static final int COOLDOWN = 600;

    public CrusaderStandardItem(Properties props) { super(props.stacksTo(1).rarity(Rarity.RARE)); }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(ctx.getPlayer() instanceof ServerPlayer p)) return InteractionResult.PASS;
        if (!ConquestManager.inDim(p) || ConquestStandards.bannerOf(p) != ConquestBanner.CRUSADER) {
            p.displayClientMessage(WSLang.c("conquest.crusader_standard.only"), true);
            return InteractionResult.FAIL;
        }
        if (ctx.getClickedFace() != Direction.UP) return InteractionResult.PASS;
        BlockPos at = ctx.getClickedPos().above();
        if (!level.getBlockState(at).isAir() || !level.getBlockState(at.above()).isAir()) {
            p.displayClientMessage(WSLang.c("conquest.crusader_standard.no_room"), true);
            return InteractionResult.FAIL;
        }
        ServerLevel sl = (ServerLevel) level;
        ConquestStandards.plantCrusaderBanner(sl, p, at);
        StandardBannerBlockEntity.place(sl, at, p);   // 2.2 : aux couleurs de l'étendard personnalisé
        sl.playSound(null, at, SoundEvents.ARMOR_EQUIP_IRON, SoundSource.PLAYERS, 1f, 0.8f);
        sl.playSound(null, at, SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 0.6f, 1.4f);
        sl.sendParticles(ParticleTypes.END_ROD, at.getX() + 0.5, at.getY() + 1.2, at.getZ() + 0.5, 20, 0.3, 0.6, 0.3, 0.03);
        p.getCooldowns().addCooldown(this, COOLDOWN);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack st, Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal(WSLang.t("conquest.crusader_standard.tip")).withStyle(ChatFormatting.GRAY));
    }
}
