package com.wavesurvivor.client.ui;

import com.mojang.blaze3d.platform.Window;
import com.wavesurvivor.WaveSurvivorMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 2.2 — ÉCHELLE D'INTERFACE IMPOSÉE. Tous nos écrans sont dessinés pour l'échelle 2 (« Taille de l'interface » = 2). Avec « Auto »,
 * Minecraft passe à 3 ou 4 en 1080p et nos écrans débordent. Ici : quand un écran de Wave Survivor s'ouvre, on passe l'interface à 2
 * (ou moins si la fenêtre est trop petite) ; à la fermeture, on remet l'échelle du joueur. Les écrans des autres mods ne sont pas touchés.
 * Un redimensionnement de la fenêtre pendant qu'un de nos écrans est ouvert garde l'échelle 2 (voir MinecraftGuiScaleMixin).
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID, value = Dist.CLIENT)
public final class GuiScaleLock {

    private GuiScaleLock() {}

    /** Échelle de conception de nos écrans. */
    public static final int TARGET = 2;

    private static boolean active;

    /** Un écran de Wave Survivor ? */
    public static boolean ours(Screen s) {
        return s != null && s.getClass().getName().startsWith("com.wavesurvivor.");
    }

    private static boolean unicode(Minecraft mc) { return mc.options.forceUnicodeFont().get(); }

    /** Échelle imposée (2, ou le maximum possible si la fenêtre est trop petite). */
    private static int forced(Minecraft mc) { return mc.getWindow().calculateScale(TARGET, unicode(mc)); }

    /** Échelle choisie par le joueur (Auto compris). */
    private static int user(Minecraft mc) { return mc.getWindow().calculateScale(mc.options.guiScale().get(), unicode(mc)); }

    /** Appelé par MinecraftGuiScaleMixin dans resizeDisplay : échelle finale de l'interface. */
    public static double adjust(double scale) {
        Minecraft mc = Minecraft.getInstance();
        return ours(mc.screen) ? forced(mc) : scale;
    }

    /** Avant l'init du nouvel écran : on règle l'échelle tout de suite (pas d'image à la mauvaise taille). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onOpen(ScreenEvent.Opening e) {
        if (e.isCanceled()) return;
        Minecraft mc = Minecraft.getInstance();
        Window w = mc.getWindow();
        if (ours(e.getNewScreen())) {
            int f = forced(mc);
            if (w.getGuiScale() != f) w.setGuiScale(f);
            active = true;
        } else if (active) {
            int u = user(mc);
            if (w.getGuiScale() != u) w.setGuiScale(u);
            active = false;
        }
    }

    /** Fermeture vers le jeu (pas d'écran : pas d'événement d'ouverture) et rattrapage : on remet l'échelle du joueur. */
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        boolean want = ours(mc.screen);
        double expected = want ? forced(mc) : user(mc);
        if (active != want || mc.getWindow().getGuiScale() != expected) {
            active = want;
            mc.resizeDisplay();   // recalcule l'échelle (corrigée par le mixin si un de nos écrans est ouvert) et réajuste l'écran
        }
    }
}
