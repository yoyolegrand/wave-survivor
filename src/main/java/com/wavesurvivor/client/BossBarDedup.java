package com.wavesurvivor.client;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.network.BossBarMetaPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 2.2 — UNE SEULE BARRE PAR BOSS. Quand un boss d'un autre mod affiche sa propre barre (même nom que l'entité), notre barre est masquée
 * et nos traits (« ❄ Glacial »…) s'affichent en petite ligne juste sous la sienne. Sans barre correspondante, la nôtre reste.
 * Réglage par boss : auto (par défaut) / notre barre / sa barre. Le Titan de la Faille suit la même règle.
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID, value = Dist.CLIENT)
public final class BossBarDedup {

    private BossBarDedup() {}

    private record Meta(String match, String affix, int mode) {}

    private static final Map<UUID, Meta> META = new ConcurrentHashMap<>();

    public static void put(BossBarMetaPacket p) {
        META.put(p.bar, new Meta(norm(p.match), p.affix, p.mode));
    }

    private static String norm(String s) {
        String t = ChatFormatting.stripFormatting(s == null ? "" : s);
        return (t == null ? "" : t).replace("⚔", "").trim().toLowerCase(Locale.ROOT);
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, LerpingBossEvent> events() {
        try {
            BossHealthOverlay o = Minecraft.getInstance().gui.getBossOverlay();
            Object m = ObfuscationReflectionHelper.getPrivateValue(BossHealthOverlay.class, o, "f_93699_");
            return m instanceof Map<?, ?> map ? (Map<UUID, LerpingBossEvent>) map : Map.of();
        } catch (Exception e) {
            return Map.of();
        }
    }

    /** La barre d'un autre mod qui correspond à notre barre {@code own} (même nom que l'entité), ou null. */
    private static UUID matchFor(Meta m, UUID own, Map<UUID, LerpingBossEvent> all) {
        if (m.match().isEmpty()) return null;
        for (Map.Entry<UUID, LerpingBossEvent> e : all.entrySet()) {
            if (e.getKey().equals(own) || META.containsKey(e.getKey())) continue;
            if (norm(e.getValue().getName().getString()).equals(m.match())) return e.getKey();
        }
        return null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onBar(CustomizeGuiOverlayEvent.BossEventProgress e) {
        if (META.isEmpty()) return;
        LerpingBossEvent ev = e.getBossEvent();
        Map<UUID, LerpingBossEvent> all = events();
        Meta m = META.get(ev.getId());
        if (m != null) {   // une de nos barres
            if (m.mode() == 1) return;
            if (matchFor(m, ev.getId(), all) != null) {   // le boss a déjà sa barre : la nôtre disparaît (traits sous la sienne)
                e.setCanceled(true);
                e.setIncrement(0);
            } else if (m.mode() == 2) {   // « sa barre » sans barre trouvée : notre nom et nos traits, en une ligne, sans barre
                e.setCanceled(true);
                var f = Minecraft.getInstance().font;
                e.getGuiGraphics().drawCenteredString(f, ev.getName(), e.getWindow().getGuiScaledWidth() / 2, e.getY() - 9, 0xFFFFFF);
                e.setIncrement(12);
            }
            return;
        }
        // Barre d'un autre mod : nos traits, sous elle, si une de nos barres y est rattachée
        for (Map.Entry<UUID, Meta> en : META.entrySet()) {
            Meta mm = en.getValue();
            if (mm.mode() == 1 || mm.affix().isEmpty() || !all.containsKey(en.getKey())) continue;
            if (!ev.getId().equals(matchFor(mm, en.getKey(), all))) continue;
            var f = Minecraft.getInstance().font;
            e.getGuiGraphics().drawCenteredString(f, mm.affix(), e.getWindow().getGuiScaledWidth() / 2, e.getY() + e.getIncrement() - 8, 0xFFFFFF);
            e.setIncrement(e.getIncrement() + 10);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) { META.clear(); }
}
