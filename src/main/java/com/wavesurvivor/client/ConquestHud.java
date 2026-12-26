package com.wavesurvivor.client;

import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.ConquestHudPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

import java.util.List;
import java.util.Locale;

import static com.wavesurvivor.client.ConquestHudKit.*;

/**
 * 2.2 — ENCART DE LA CONQUÊTE (HUD) : en haut à gauche, au-dessus du fil d'événements (qui se décale en dessous).
 * Titre (forteresse, étage), objectif avec sa jauge segmentée et son compteur, vies en cœurs, butin. Disparaît 3 s sans mise à jour.
 */
@OnlyIn(Dist.CLIENT)
public final class ConquestHud implements IGuiOverlay {

    public static final ConquestHud INSTANCE = new ConquestHud();
    private static final int WIDTH = 178;
    private static ConquestHudPacket data;
    private static long at;
    /** Bas de l'encart au dernier rendu (0 = pas d'encart) : le fil d'événements commence en dessous. */
    private static int bottom;

    private ConquestHud() {}

    public static void receive(ConquestHudPacket p) {
        data = p.show ? p : null;
        at = System.currentTimeMillis();
    }

    public static int bottom() { return bottom; }

    private static boolean visible() {
        return data != null && System.currentTimeMillis() - at < 3000;
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics g, float partialTick, int screenW, int screenH) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || !visible()) { bottom = 0; return; }
        Font font = mc.font;
        ConquestHudPacket d = data;
        int x = 4, y = 4;
        List<FormattedCharSequence> obj = font.split(text(d.objective, INTER_BOLD), 150);
        if (obj.isEmpty()) obj = List.of(FormattedCharSequence.EMPTY);
        if (obj.size() > 3) obj = obj.subList(0, 3);
        int extra = (obj.size() - 1) * 10;
        boolean quest = !d.quest.isEmpty();   // 2.4 : quête de l'ermite, sur sa propre ligne en bas
        int h = 70 + extra + (quest ? 14 : 0);
        panel(g, x, y, WIDTH, h);

        // En-tête : bannière + titre en capitales
        icon(g, "icon_banner", x + 7, y + 6, GOLD);
        // Titre centré sur la bannière, agrandi (réduit s'il est trop long)
        String title = d.title.toUpperCase(Locale.ROOT);
        float ts = Math.min(1.35f, 150f / Math.max(1, width(font, title, CINZEL)));
        drawMid(g, font, title, CINZEL, x + 20, y + 11, GOLD, true, ts);
        blit(g, tex("separator"), x + 7, y + 17, 164, 1, 128, 2, TEAL, 0.6f);

        // Objectif
        int col = d.state == 1 ? GREEN : d.state == 2 ? RED : GOLD;
        icon(g, "icon_target", x + 7, y + 22, col);
        int ty = y + 25;   // 1re ligne centrée sur la cible (milieu y + 27)
        for (FormattedCharSequence s : obj) { g.drawString(font, s, x + 20, ty, 0xFF000000 | TEXT, true); ty += 10; }

        // Jauge segmentée (10 segments) + compteur
        float bx = x + 20, by = y + 35 + extra, bw = 128, seg = (bw - 9) / 10f, prog = d.progress();
        for (int k = 0; k < 10; k++) {
            float sx = bx + k * (seg + 1);
            ConquestHudKit.fill(g, sx, by, sx + seg, by + 4, k / 10f < prog ? 0xFF000000 | col : 0xFF282C38);
        }
        if (d.max > 0) drawMid(g, font, d.cur + " / " + d.max, INTER, x + 152, by + 2, GREY, false, 1f);

        // Vies : un cœur par vie (plein / perdu), au-delà de 6 un seul cœur + le nombre
        int ly = y + 47 + extra;
        float lx = x + 7, mid = ly + 7;   // icônes et textes centrés sur cette ligne
        if (d.down) {
            icon(g, "icon_heart_o", lx, ly + 3, GREY);
            lx += 13;
            lx += drawMid(g, font, WSLang.t("conquest.hud.down"), INTER_BOLD, lx, mid, 0xFF9696, true, 1f);
        } else {
            int max = Math.max(d.maxLives, d.lives);
            if (max <= 6) {
                for (int k = 0; k < max; k++) icon(g, k < d.lives ? "icon_heart" : "icon_heart_o", lx + k * 11, ly + 3, k < d.lives ? RED : GREY);
                lx += max * 11 + 2;
            } else {
                icon(g, "icon_heart", lx, ly + 3, RED);
                lx += 13;
            }
            lx += drawMid(g, font, d.lives + " / " + d.maxLives, INTER_BOLD, lx, mid, 0xFF9696, true, 1f);
            if (d.relief > 0) lx += 3 + drawMid(g, font, WSLang.t("conquest.hud3.relief", d.relief), INTER_BOLD, lx + 3, mid, TEAL, true, 1f);
        }
        float lootX = Math.max(x + 98, lx + 8);
        if (lx + 5 + width(font, WSLang.t("conquest.hud3.lives"), INTER) <= x + 98 - 4) drawMid(g, font, WSLang.t("conquest.hud3.lives"), INTER, lx + 5, mid, GREY, false, 1f);

        // Butin
        icon(g, "icon_seal", lootX, ly + 2, GOLD);
        float px = lootX + 13;
        px += drawMid(g, font, d.loot + " PR", INTER_BOLD, px, mid, GOLD, true, 1f);
        if (px + 5 + width(font, WSLang.t("conquest.hud3.loot"), INTER) <= x + WIDTH - 3) drawMid(g, font, WSLang.t("conquest.hud3.loot"), INTER, px + 5, mid, GREY, false, 1f);
        if (quest) {
            int qc = d.questState == 1 ? GREEN : d.questState == 2 ? GREY : TEAL;
            blit(g, tex("separator"), x + 7, y + 65 + extra, 164, 1, 128, 2, TEAL, 0.35f);
            icon(g, "icon_compass", x + 7, y + 69 + extra, qc);
            drawMid(g, font, d.quest, INTER_BOLD, x + 20, y + 74 + extra, d.questState == 0 ? TEXT : qc, true, Math.min(1f, 152f / Math.max(1, width(font, d.quest, INTER_BOLD))));
        }
        bottom = y + h;
    }
}
