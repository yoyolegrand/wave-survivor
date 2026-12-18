package com.wavesurvivor.client;

import com.wavesurvivor.config.ModConfig;
import com.wavesurvivor.config.model.HordeConfigMultiData;
import com.wavesurvivor.horde.difficulty.Difficulty;
import com.wavesurvivor.horde.info.ModeInfo;
import com.wavesurvivor.horde.info.ModeInfoBuilder;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.3 — DESSIN DE LA FICHE « LE MODE » (maquette docs/interface/modes/1_onglet_mode_horde.png) dans un rectangle donné :
 * bandeau de 5 cases (difficulté, joueurs, durée, équipement, record), principe, frise du déroulement, gains et conseils.
 * Réutilisé par l'onglet de l'autel ({@link AltarConfirmScreen}) et par {@link ModeInfoScreen} (Codex, alerte d'invasion).
 */
@OnlyIn(Dist.CLIENT)
public final class ModeInfoPanel {

    private ModeInfoPanel() {}

    /** Couleur d'accent par mode. */
    public static int accent(String mode) {
        return switch (mode) {
            case "kingdom" -> 0xFFD9A440;
            case "rift" -> 0xFFA66CE0;
            case "conquest" -> 0xFF34B3A6;
            case "invasion" -> 0xFF6DBA55;
            default -> 0xFFD0484A;
        };
    }

    /** Fiche d'une horde, calculée depuis la config reçue du serveur (null si la horde est inconnue). */
    public static ModeInfo build(String hordeName, Difficulty diff, String record, List<String[]> mods) {
        ModConfig cfg = ClientConfigCache.get();
        HordeConfigMultiData h = cfg == null ? null : cfg.findHorde(hordeName);
        if (h == null) return null;
        if (mods == null) {
            mods = new ArrayList<>();
            for (var r : com.wavesurvivor.altar.HordeModRequirements.of(h, cfg)) mods.add(new String[]{r.modId(), r.installed() ? "1" : "0"});
        }
        return ModeInfoBuilder.build(h, cfg, diff, ModeInfo.Record.parse(record), mods);
    }

    private static final String[] CARD_ICON = {"minecraft:golden_helmet", "minecraft:emerald", "minecraft:clock", "minecraft:diamond_chestplate", "minecraft:nether_star"};
    private static final String[] CARD_TITLE = {"info.card.difficulty", "info.card.players", "info.card.duration", "info.card.gear", "info.card.record"};

    /** Dessine la fiche dans (x, y, w, h). */
    public static void draw(GuiGraphics g, Font font, ModeInfo i, int x, int y, int w, int h) {
        if (i == null) {
            g.drawCenteredString(font, Component.literal("§7" + WSLang.t("info.unavailable")), x + w / 2, y + h / 2, 0xFFFFFFFF);
            return;
        }
        int acc = accent(i.mode);
        int cy = y;
        // ── Bandeau : 5 cases ──
        int gap = 5, cw = (w - gap * 4) / 5, ch = 58;
        List<List<String>> cards = List.of(i.difficulty, i.players, i.duration, i.gear, i.record);
        for (int k = 0; k < 5; k++) {
            int cx = x + k * (cw + gap);
            g.fill(cx, cy, cx + cw, cy + ch, 0xCC140F14);
            g.renderOutline(cx, cy, cw, ch, k == 0 ? acc : UiKit.dim(acc, 0.45f));
            UiKit.item(g, CARD_ICON[k], cx + 4, cy + 3, 12);
            UiKit.cz(g, font, WSLang.t(CARD_TITLE[k]).toUpperCase(java.util.Locale.ROOT), cx + 19, cy + 5, 7.5f, k == 0 ? acc : UiKit.GOLD, false);
            int ly = cy + 18;
            if (k == 0 && i.stars > 0) {
                StringBuilder st = new StringBuilder();
                for (int s = 1; s <= 5; s++) st.append(s <= i.stars ? "§6★" : "§8☆");
                g.drawString(font, st.toString(), cx + 5, ly, 0xFFFFFFFF, false);
                ly += 10;
            }
            for (String line : cards.get(k)) {
                if (ly > cy + ch - 9) break;
                g.drawString(font, fit(font, line, cw - 8), cx + 5, ly, 0xFFFFFFFF, false);
                ly += 10;
            }
        }
        cy += ch + 8;

        // ── Le principe ──
        cy = section(g, font, WSLang.t("info.sec.principle"), x, cy, w, acc);
        for (FormattedCharSequence l : font.split(Component.literal("§f" + i.principle), w)) {
            g.drawString(font, l, x, cy, 0xFFFFFFFF, false);
            cy += 10;
        }
        cy += 4;

        // ── Le déroulement ──
        cy = section(g, font, WSLang.t("info.sec.timeline"), x, cy, w, acc);
        cy = timeline(g, font, i, x + 6, cy + 2, w - 12, acc) + 2;
        if (!i.legend.isBlank()) {
            g.drawString(font, fit(font, i.legend, w), x, cy, 0xFFAAAAAA, false);
            cy += 12;
        }
        cy += 2;

        // ── Gains (gauche) et conseils (droite) ──
        int half = (w - 12) / 2;
        int gy = section(g, font, WSLang.t("info.sec.gains"), x, cy, half, acc);
        for (ModeInfo.Gain gain : i.gains) {
            UiKit.item(g, gain.icon(), x, gy - 2, 12);
            List<FormattedCharSequence> ls = font.split(Component.literal("§f" + gain.text()), half - 18);
            for (FormattedCharSequence l : ls) {
                g.drawString(font, l, x + 16, gy, 0xFFFFFFFF, false);
                gy += 10;
            }
            gy += 3;
        }
        int tx = x + half + 12;
        int ty = section(g, font, WSLang.t("info.sec.tips"), tx, cy, half, acc);
        for (String tip : i.tips) {
            boolean first = true;
            for (FormattedCharSequence l : font.split(Component.literal("§f" + tip), half - 12)) {
                if (first) g.drawString(font, "§6»", tx, ty, 0xFFFFFFFF, false);
                g.drawString(font, l, tx + 10, ty, 0xFFFFFFFF, false);
                ty += 10;
                first = false;
            }
            ty += 3;
        }
    }

    private static int section(GuiGraphics g, Font font, String title, int x, int y, int w, int acc) {
        int tw = UiKit.cz(g, font, title.toUpperCase(java.util.Locale.ROOT), x, y, 8.5f, acc, false);
        g.fill(x + tw + 8, y + 5, x + w, y + 6, UiKit.dim(acc, 0.35f));
        return y + 14;
    }

    private static String fit(Font font, String s, int w) {
        if (font.width(s) <= w) return s;
        return font.plainSubstrByWidth(s, Math.max(4, w - font.width("…"))) + "…";
    }

    /** Frise : ligne, nœuds, libellés au-dessus et en dessous. @return y sous la frise */
    private static int timeline(GuiGraphics g, Font font, ModeInfo i, int x, int y, int w, int acc) {
        List<ModeInfo.Step> st = i.steps;
        if (st.isEmpty()) return y;
        boolean waves = "waves".equals(i.mode);
        int n = st.size();
        int lineY = y + (waves ? 16 : 14);
        float step = n > 1 ? (w - 8) / (float) (n - 1) : 0;
        float x0 = n > 1 ? x + 4 : x + w / 2f;
        g.fill((int) x0, lineY, (int) (x0 + step * (n - 1)), lineY + 1, UiKit.dim(acc, 0.7f));
        // Libellés des vagues : tous si la place le permet, sinon les boss, la première et la dernière
        boolean allLabels = !waves || step >= 14;
        for (int k = 0; k < n; k++) {
            ModeInfo.Step s = st.get(k);
            int cx = Math.round(x0 + step * k);
            boolean boss = s.kind() == 1, fin = s.kind() == 2;
            int r = boss || fin ? 4 : (waves ? 2 : 3);
            int col = fin ? UiKit.GOLD : boss ? 0xFFF0C040 : acc;
            g.fill(cx - r - 1, lineY - r - 1, cx + r + 2, lineY + r + 2, 0xFF000000);
            g.fill(cx - r, lineY - r, cx + r + 1, lineY + r + 1, col);
            if (s.chaos()) UiKit.diamond(g, cx, lineY - 9, 3, 0xFFC060F0);
            if (s.pause() && k + 1 < n) {
                int px = Math.round(x0 + step * (k + 0.5f));
                g.drawCenteredString(font, Component.literal("§8" + WSLang.t("info.pause")), px, lineY - 16, 0xFF888888);
            }
            if (waves) {
                if (allLabels || boss || k == 0 || k == n - 1)
                    g.drawCenteredString(font, Component.literal((boss ? "§e" : "§7") + s.label()), cx, lineY + 7, 0xFFFFFFFF);
            } else {
                g.drawCenteredString(font, Component.literal((fin ? "§e" : "§f") + s.label()), cx, lineY - 14, 0xFFFFFFFF);
                if (!s.sub().isBlank()) g.drawCenteredString(font, Component.literal("§7" + fit(font, s.sub(), (int) Math.max(40, step - 4))), cx, lineY + 7, 0xFFFFFFFF);
            }
        }
        return lineY + 19;
    }
}
