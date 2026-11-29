package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 2.2 — Cor du Héraut (objet de kit de l'étendard Héraut) : clic droit = sonner la sonnerie choisie (Charge, Rempart, Élan),
 * accroupi + clic droit = sonnerie suivante. Effets et recharges : {@link ConquestStandards#horn}.
 */
public class HeraldHornItem extends Item {

    public static final String CALL = "ws_herald_call";

    public HeraldHornItem() { super(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)); }

    public static int call(ItemStack st) { return st.hasTag() ? Math.floorMod(st.getTag().getInt(CALL), 3) : 0; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer sp) ConquestStandards.horn(sp, st, player.isShiftKeyDown());
        return InteractionResultHolder.sidedSuccess(st, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack st, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(WSLang.c("herald.horn.call", WSLang.t("herald.call." + call(st))).copy().withStyle(ChatFormatting.GOLD));
        tip.add(WSLang.c("herald.horn.tooltip").copy().withStyle(ChatFormatting.GRAY));
    }
}
