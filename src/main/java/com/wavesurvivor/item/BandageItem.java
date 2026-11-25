package com.wavesurvivor.item;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 2.2 — BANDAGE (papier + ficelle) : on le serre 1,5 s, puis +6 PV (3 cœurs) et Régénération I pendant 4 s.
 * Utile surtout en Cauchemar (pas de régénération naturelle dans la Conquête).
 */
public class BandageItem extends Item {

    public BandageItem(Properties props) { super(props.stacksTo(16)); }

    @Override public int getUseDuration(ItemStack st) { return 30; }

    @Override public UseAnim getUseAnimation(ItemStack st) { return UseAnim.BOW; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        if (player.getHealth() >= player.getMaxHealth()) return InteractionResultHolder.fail(st);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(st);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack st, Level level, LivingEntity e) {
        if (!level.isClientSide) {
            e.heal(6f);
            e.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 80, 0));
            level.playSound(null, e.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.PLAYERS, 1f, 1.3f);
        }
        if (!(e instanceof Player p) || !p.getAbilities().instabuild) st.shrink(1);
        return st;
    }

    @Override
    public void appendHoverText(ItemStack st, @Nullable Level lvl, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal(WSLang.t("item.bandage.tip")).withStyle(ChatFormatting.GRAY));
    }
}
