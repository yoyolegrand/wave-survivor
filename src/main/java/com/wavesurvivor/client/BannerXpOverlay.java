package com.wavesurvivor.client;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.horde.conquest.ConquestBanner;
import com.wavesurvivor.horde.conquest.ConquestProfile;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;

import static com.wavesurvivor.client.ConquestHudKit.*;

/**
 * 2.2 — FIN DE PARTIE : l'étendard joué flotte en haut de l'écran, sa barre d'expérience se remplit ; à chaque niveau franchi,
 * éclair doré, bannière qui brille, « NIVEAU N ! » et la récompense débloquée (kit, trait, passif, maîtrise).
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class BannerXpOverlay {

    private BannerXpOverlay() {}

    private static final long IN = 400, FILL = 3200, TOTAL = 9000;
    private static int banner = -1, from, to, lastLevel, lastStars;
    private static long start, flashAt;
    private static com.wavesurvivor.horde.conquest.BannerDesign design;

    public static void show(int b, int f, int t, com.wavesurvivor.horde.conquest.BannerDesign d) {
        design = d;
        if (b < 0 || b >= ConquestBanner.values().length || t <= f) return;
        banner = b; from = f; to = t;
        start = Util.getMillis();
        lastLevel = ConquestProfile.levelFor(f);
        lastStars = ConquestProfile.starsFor(f);
        flashAt = 0;
    }

    private static float smooth(float k) { k = Math.max(0, Math.min(1, k)); return k * k * (3 - 2 * k); }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post ev) {
        if (banner < 0) return;
        Minecraft mc = Minecraft.getInstance();
        long t = Util.getMillis() - start;
        if (t > TOTAL || mc.options.hideGui) { if (t > TOTAL) banner = -1; return; }
        GuiGraphics g = ev.getGuiGraphics();
        var font = mc.font;
        ConquestBanner b = ConquestBanner.values()[banner];
        int sw = ev.getWindow().getGuiScaledWidth();
        float slide = smooth(t / (float) IN) * (1 - smooth((t - (TOTAL - 500)) / 500f));
        int w = 236, h = 62, x = (sw - w) / 2, y = (int) (-h + (h + 24) * slide);
        // Expérience affichée : elle monte doucement de « from » à « to »
        float k = smooth((t - IN) / (float) FILL);
        int xp = (int) (from + (to - from) * k);
        int lv = ConquestProfile.levelFor(xp);
        if (lv > lastLevel) {   // niveau franchi
            lastLevel = lv;
            flashAt = Util.getMillis();
            mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 0.8f));
        }
        long sinceFlash = flashAt == 0 ? 99999 : Util.getMillis() - flashAt;
        panel(g, x, y, w, h);
        // Bannière qui flotte (et brille après un niveau)
        // 2.2 : l'étendard personnalisé du joueur (même rendu que l'écran des étendards), 54 × 80 réduit à 0,6
        float sc = 0.6f;
        int bx = x + 8, byy = y + 6 + (int) Math.round(Math.sin(t / 380.0) * 2), bw = Math.round(BannerArt.W * sc), bh = Math.round(BannerArt.H * sc);
        if (sinceFlash < 1500) {
            int a = (int) ((1 - sinceFlash / 1500f) * 200);
            g.fill(bx - 3, byy - 3, bx + bw + 3, byy + bh + 1, (a << 24) | GOLD);
        }
        BannerArt.draw(g, b, design, ConquestProfile.rankFor(xp), bx, byy, sc, BannerArt.time(0), false);
        // Nom, niveau, barre
        int tx = x + 46;
        String name = WSLang.t("conquest.banner." + b.id).toUpperCase(Locale.ROOT);
        drawMid(g, font, name, CINZEL, tx, y + 12, GOLD, true, 1.1f);
        String lvTxt = WSLang.t("conquest.banner.level", lv);
        if (ConquestProfile.starsFor(xp) > lastStars) {   // 2.2 : nouvelle étoile de Renommée
            lastStars = ConquestProfile.starsFor(xp);
            flashAt = Util.getMillis();
            mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1.3f));
        }
        drawMid(g, font, lvTxt, INTER_BOLD, x + w - 10 - width(font, lvTxt, INTER_BOLD), y + 12, TEXT, true, 1f);
        int cur = ConquestProfile.XP[lv - 1], next = lv >= 10 ? cur : ConquestProfile.XP[lv];
        float prog = lv >= 10 ? 1f : (xp - cur) / (float) Math.max(1, next - cur);
        int stars = ConquestProfile.starsFor(xp);
        if (lv >= 10 && stars < 5) {   // 2.2 : après le niveau 10, la barre remplit l'étoile de Renommée suivante
            cur = stars == 0 ? ConquestProfile.XP[9] : ConquestProfile.STAR_XP[stars - 1];
            next = ConquestProfile.STAR_XP[stars];
            prog = (xp - cur) / (float) Math.max(1, next - cur);
        }
        float px = tx, py = y + 22, pw = w - 56;
        ConquestHudKit.fill(g, px, py, px + pw, py + 5, 0xFF282C38);
        ConquestHudKit.fill(g, px, py, px + pw * prog, py + 5, 0xFF000000 | (sinceFlash < 400 ? 0xFFFFFF : TEAL));
        String gain = "+" + (to - from) + " XP" + (lv >= 10 && stars >= 5 ? "" : "   " + xp + " / " + next) + (lv >= 10 ? "   §e" + "★".repeat(stars) : "");
        drawMid(g, font, gain, INTER, tx, y + 34, GREY, false, 1f);
        // Niveau franchi : annonce et récompense débloquée
        if (flashAt != 0) {
            float a = Math.min(1f, sinceFlash / 250f);
            String up = WSLang.t("conquest.banner.levelup", lastLevel);
            drawMid(g, font, up, CINZEL, tx, y + 46, GOLD, true, 1f + 0.25f * (1 - a));
            String rw = ConquestBannerScreen.rewardAt(lastLevel);
            if (rw != null) drawMid(g, font, rw, INTER, tx + width(font, up, CINZEL) + 8, y + 46, TEXT, false, Math.min(1f, (x + w - 10 - tx - width(font, up, CINZEL) - 8) / Math.max(1f, width(font, rw, INTER))));
        }
        if (sinceFlash < 300) {   // éclair doré bref sur tout le panneau
            int a = (int) ((1 - sinceFlash / 300f) * 120);
            g.fill(x, y, x + w, y + h, (a << 24) | 0xFFE9A0);
        }
    }
}
