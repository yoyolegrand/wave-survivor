package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 2.2 — Objets propres à la Conquête (§7 bis) : Plume du Phénix (ressuscite un coéquipier sur sa stèle), Fiole de vie (+1 vie), Bannière de
 * ralliement (point de réapparition), Sceaux (monnaie de la partie), Charge de brèche (murs fissurés), Clé du gardien (coffre du sommet).
 * Ils n'agissent que dans la Conquête et sont sacrifiés en PR à la sortie comme le reste du butin.
 */
public class ConquestItem extends Item {

    public enum Kind { ANKH, VIAL, RALLY, SEAL, BREACH, KEY }

    public final Kind kind;

    public ConquestItem(Kind kind) {
        super(new Item.Properties().stacksTo(kind == Kind.SEAL ? 64 : kind == Kind.BREACH ? 16 : kind == Kind.KEY || kind == Kind.RALLY ? 1 : 8)
                .rarity(kind == Kind.ANKH || kind == Kind.VIAL ? Rarity.EPIC : kind == Kind.KEY ? Rarity.RARE : kind == Kind.SEAL ? Rarity.COMMON : Rarity.UNCOMMON));
        this.kind = kind;
    }

    public String id() {
        return switch (kind) {
            case ANKH -> "conquest_ankh";
            case VIAL -> "conquest_vial";
            case RALLY -> "conquest_rally_banner";
            case SEAL -> "conquest_seal";
            case BREACH -> "conquest_breach_charge";
            case KEY -> "conquest_guardian_key";
        };
    }

    @Override
    public boolean isFoil(ItemStack st) { return kind == Kind.ANKH || kind == Kind.VIAL; }

    /** Clic sur un bloc : stèle (Plume du Phénix), sol d'un étage terminé (Bannière), mur fissuré (Charge de brèche). */
    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getLevel().isClientSide) return kind == Kind.ANKH || kind == Kind.RALLY || kind == Kind.BREACH ? InteractionResult.SUCCESS : InteractionResult.PASS;
        if (!(ctx.getPlayer() instanceof ServerPlayer p)) return InteractionResult.PASS;
        boolean used = switch (kind) {
            case ANKH -> ConquestLives.ankh(p, ctx.getClickedPos());
            case RALLY -> ConquestLives.rally(p, ctx.getClickedPos(), ctx.getClickedFace());
            case BREACH -> ConquestRun.breach(p, ctx.getClickedPos());
            default -> false;
        };
        if (!used) return kind == Kind.VIAL ? InteractionResult.PASS : InteractionResult.FAIL;
        if (!p.isCreative()) ctx.getItemInHand().shrink(1);
        return InteractionResult.CONSUME;
    }

    /** Fiole de vie dans le vide : +1 vie pour soi. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        if (kind != Kind.VIAL) return InteractionResultHolder.pass(st);
        if (level.isClientSide) return InteractionResultHolder.success(st);
        if (!(player instanceof ServerPlayer p) || !ConquestLives.vial(p, p)) return InteractionResultHolder.fail(st);
        if (!p.isCreative()) st.shrink(1);
        return InteractionResultHolder.consume(st);
    }

    /** Fiole de vie sur un coéquipier : +1 vie pour lui. */
    @Override
    public InteractionResult interactLivingEntity(ItemStack st, Player player, LivingEntity target, InteractionHand hand) {
        if (kind != Kind.VIAL || !(target instanceof ServerPlayer mate)) return InteractionResult.PASS;
        if (player.level().isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer p) || !ConquestLives.vial(p, mate)) return InteractionResult.FAIL;
        if (!p.isCreative()) st.shrink(1);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack st, @Nullable Level lvl, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal(WSLang.t("item." + id() + ".tip")).withStyle(ChatFormatting.GRAY));
        tip.add(Component.literal(WSLang.t("item.conquest.only")).withStyle(ChatFormatting.DARK_PURPLE));
    }
}
