package com.wavesurvivor.client;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

/**
 * 2.3 — BARRE DE MENACE D'UN VILLAGE : « Menace de <village> : 62 % », en haut de l'écran, quelques secondes en entrant dans
 * un village connu (en continu au-dessus du seuil de rumeur). Vert → orange → rouge selon la menace ; « attaque due » clignote.
 */
@OnlyIn(Dist.CLIENT)
public final class ThreatBarOverlay implements IGuiOverlay {

    public static final ThreatBarOverlay INSTANCE = new ThreatBarOverlay();

    private static String name = "";
    private static int pct;
    private static boolean rumor, pending;
    /** Fin d'affichage (millisecondes). */
    private static long until;

    private ThreatBarOverlay() {}

    public static void show(String n, int p, boolean r, boolean pend, int seconds) {
        name = n;
        pct = Mth.clamp(p, 0, 100);
        rumor = r;
        pending = pend;
        until = Math.max(until, System.currentTimeMillis() + seconds * 1000L);
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics g, float partialTick, int screenW, int screenH) {
        long now = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        if (now > until || mc.options.hideGui || mc.player == null) return;
        float a = Math.min(1f, (until - now) / 600f);
        int alpha = (int) (a * 255) << 24;
        Font font = mc.font;
        int w = 160, x = (screenW - w) / 2, y = 22;
        String label = WSLang.t("threat.bar", name, pct);
        String tag = pending ? WSLang.t("threat.bar.pending") : rumor ? WSLang.t("threat.bar.rumor") : "";
        g.drawString(font, label, (screenW - font.width(label)) / 2, y, 0xFFFFFF | alpha, true);
        int by = y + 11;
        g.fill(x - 1, by - 1, x + w + 1, by + 5, 0x80000000 & (alpha | 0xFFFFFF));
        int col = pct >= 75 ? 0xD03A2A : pct >= 40 ? 0xE0A030 : 0x58C048;
        g.fill(x, by, x + w * pct / 100, by + 4, col | alpha);
        // repère du seuil de rumeur (75 %)
        g.fill(x + w * 3 / 4, by - 1, x + w * 3 / 4 + 1, by + 5, 0xFFFFFF | alpha);
        if (!tag.isEmpty() && (!pending || (now / 400) % 2 == 0))
            g.drawString(font, tag, (screenW - font.width(tag)) / 2, by + 7, (pending ? 0xFF5544 : 0xFFAA33) | alpha, true);
    }
}
