package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 2.2 — Grenade d'acide (savoir-faire de l'Alchimiste, parfois donnée par la Distillation) : une potion jetable sans effet, dont l'impact
 * inflige 8 dégâts d'acide et Lenteur II 3 s aux monstres à 4 blocs (voir ConquestStandards.onAcidImpact). Comme une potion lancée,
 * elle profite des traits de l'Alchimiste (Mixture explosive, Économe, Grenadier).
 */
public class AcidGrenadeItem extends ThrowablePotionItem {

    public AcidGrenadeItem() { super(new Item.Properties().stacksTo(8)); }

    @Override
    public ItemStack getDefaultInstance() {
        ItemStack st = super.getDefaultInstance();
        st.getOrCreateTag().putInt("CustomPotionColor", 0x7BD14A);
        return st;
    }

    @Override
    public String getDescriptionId(ItemStack st) { return getDescriptionId(); }

    @Override
    public void appendHoverText(ItemStack st, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(WSLang.c("conquest.item.acid_grenade.tip").copy().withStyle(ChatFormatting.GRAY));
    }
}
