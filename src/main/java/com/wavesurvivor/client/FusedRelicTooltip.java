package com.wavesurvivor.client;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.fusion.FusedRelic;
import net.minecraft.ChatFormatting;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 2.2 — Infobulle de la relique fusionnée : Curios liste tous les slots où l'objet est « taggé » (« Slot: Feet, Charm, Ring… ») ;
 * on remplace cette ligne par le seul slot d'origine, le seul où elle s'équipe.
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class FusedRelicTooltip {

    private FusedRelicTooltip() {}

    /**
     * Infobulle d'une relique d'origine, sans son nom, sans les lignes techniques (identifiant, NBT), sans le nom de son mod ni les
     * sections de Curios (« Slot: », « When worn as … ») : il reste sa description et ses passifs.
     */
    public static java.util.List<Component> componentLines(net.minecraft.world.item.ItemStack c, net.minecraft.world.item.TooltipFlag flag) {
        java.util.List<Component> out = new java.util.ArrayList<>();
        var mc = net.minecraft.client.Minecraft.getInstance();
        java.util.List<Component> all;
        try { all = c.getTooltipLines(mc.player, net.minecraft.world.item.TooltipFlag.NORMAL); } catch (Exception e) { return out; }
        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(c.getItem()).toString();
        String modName = net.minecraftforge.fml.ModList.get().getModContainerById(id.substring(0, id.indexOf(':')))
                .map(m -> m.getModInfo().getDisplayName()).orElse("");
        String slotHead = I18n.exists("curios.tooltip.slot") ? I18n.get("curios.tooltip.slot") : null;
        java.util.Set<String> heads = new java.util.HashSet<>();
        if (com.wavesurvivor.fusion.FusionRules.curios())
            for (String k : com.wavesurvivor.fusion.FusionCurios.modifierHeaders()) if (I18n.exists(k)) heads.add(I18n.get(k));
        boolean inMods = false;
        for (int i = 1; i < all.size(); i++) {
            String s = all.get(i).getString().trim();
            if (heads.contains(s)) { inMods = true; continue; }   // section « When worn as … » de Curios
            // dans cette section, les bonus chiffrés sont déjà affichés (nos lignes) ; on garde le reste (« Grants poison immunity »…)
            if (inMods && isBonus(s)) continue;
            if (s.isEmpty() || s.equals(id) || s.equals(modName) || s.startsWith("NBT:")) continue;
            if (slotHead != null && s.startsWith(slotHead)) continue;
            out.add(all.get(i));
        }
        while (!out.isEmpty() && out.get(out.size() - 1).getString().isBlank()) out.remove(out.size() - 1);
        return out;
    }

    /** Ligne de bonus chiffré (« +25% … », « -2 … ») : commence par un signe et/ou un chiffre. */
    private static boolean isBonus(String s) {
        int i = 0;
        if (i < s.length() && (s.charAt(i) == '+' || s.charAt(i) == '-' || s.charAt(i) == '−')) i++;
        return i < s.length() && Character.isDigit(s.charAt(i));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTooltip(ItemTooltipEvent e) {
        if (!FusedRelic.isFused(e.getItemStack()) || !I18n.exists("curios.tooltip.slot")) return;
        String head = I18n.get("curios.tooltip.slot");
        var lines = e.getToolTip();
        for (int i = 0; i < lines.size(); i++) {
            if (!lines.get(i).getString().startsWith(head)) continue;
            lines.set(i, Component.literal(head + " ").withStyle(ChatFormatting.GOLD)
                    .append(Component.literal(FusedRelic.slotName(FusedRelic.slot(e.getItemStack()))).withStyle(ChatFormatting.YELLOW)));
            break;
        }
    }
}
