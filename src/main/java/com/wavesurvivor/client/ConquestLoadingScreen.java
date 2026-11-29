package com.wavesurvivor.client;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.Locale;

import static com.wavesurvivor.client.ConquestHudKit.*;

/**
 * 2.2 — ÉCRAN DE CHARGEMENT entre deux îles de la Conquête, dans le style du HUD (panneau encre, liseré turquoise, losanges dorés) :
 * « PRÉPARATION DE L'ÎLE », jauge segmentée et décompte de 5 s. Pendant ce temps le serveur pose la forteresse suivante, y envoie
 * l'équipe et efface l'ancienne : à la fermeture, plus rien à charger. Ne se ferme pas avec Échap (fermé par le serveur).
 */
@OnlyIn(Dist.CLIENT)
public class ConquestLoadingScreen extends Screen {

    private static float progress, shown;
    private static int seconds;
    private static final String[] TIPS = {"conquest.loading.tip1", "conquest.loading.tip2", "conquest.loading.tip3", "conquest.loading.tip4", "conquest.loading.tip5"};
    private final String tip;

    private ConquestLoadingScreen() {
        super(Component.literal(WSLang.t("conquest.loading.title")));
        tip = TIPS[(int) (Math.random() * TIPS.length)];
    }

    public static void receive(boolean show, float p, int s) {
        Minecraft mc = Minecraft.getInstance();
        if (!show) {
            if (mc.screen instanceof ConquestLoadingScreen) mc.setScreen(null);
            return;
        }
        progress = Math.max(0f, Math.min(1f, p));
        seconds = s;
        if (!(mc.screen instanceof ConquestLoadingScreen)) {
            shown = progress;
            mc.setScreen(new ConquestLoadingScreen());
        }
    }

    /** Graine de l'île dessinée (une forme par écran). */
    private final long seed = (long) (Math.random() * 1e9);
    private final long openedAt = net.minecraft.Util.getMillis();

    private double noise(int i) {
        long h = (seed + i * 0x9E3779B97F4A7C15L) * 0xBF58476D1CE4E5B9L;
        h ^= h >>> 31;
        return (h & 0xFFFF) / 65535.0;
    }

    /**
     * Île en pixels vue de côté, qui se construit avec la jauge : d'abord le dessous rocheux, de la pointe vers le haut, puis la couche
     * d'herbe, puis la forteresse étage par étage et son drapeau. Elle flotte doucement, des nuages passent derrière.
     */
    private void drawIsland(GuiGraphics g, int cx, int base, float pt) {
        int px = 3, R = 22;
        float k = Math.max(0f, Math.min(1f, shown));
        long t = net.minecraft.Util.getMillis() - openedAt;
        int bob = (int) Math.round(Math.sin(t / 600.0) * 2);
        int topY = base - 34 + bob;   // ligne du sol de l'île
        // Nuages qui défilent derrière
        for (int c = 0; c < 4; c++) {
            int cw = 18 + (int) (noise(100 + c) * 22);
            int x = (int) ((noise(110 + c) * width + t / (30.0 + c * 8)) % (width + 60)) - 30;
            int y = topY - 10 + (int) (noise(120 + c) * 50);
            g.fill(x, y, x + cw, y + 4, 0x30FFFFFF);
            g.fill(x + 4, y - 3, x + cw - 6, y, 0x22FFFFFF);
        }
        // Profondeur de chaque colonne (pointe au centre, bords fins)
        int[] depth = new int[2 * R + 1];
        int maxD = 0;
        for (int i = -R; i <= R; i++) {
            double e = 1 - Math.pow(Math.abs(i) / (double) R, 1.6);
            depth[i + R] = Math.max(1, (int) Math.round(e * 9 + noise(i) * 2.2 - 0.6));
            maxD = Math.max(maxD, depth[i + R]);
        }
        // Phase 1 (0 → 55 %) : le dessous, de la rangée la plus profonde vers le sol
        float under = Math.min(1f, k / 0.55f);
        int rowsShown = (int) Math.ceil(under * maxD);
        for (int i = -R; i <= R; i++)
            for (int d = 1; d <= depth[i + R]; d++) {
                if (d > maxD - (maxD - rowsShown) && maxD - d >= rowsShown) continue;
                if (maxD - d + 1 > rowsShown) continue;
                int col = d <= 1 ? 0xFF6B4A2E : d <= 3 ? 0xFF7A7F88 : (d + i) % 5 == 0 ? 0xFF5A5E66 : 0xFF676C75;
                g.fill(cx + i * px, topY + d * px, cx + i * px + px, topY + d * px + px, col);
            }
        // Phase 2 (55 → 65 %) : l'herbe, de gauche à droite
        if (k > 0.55f) {
            float gk = Math.min(1f, (k - 0.55f) / 0.10f);
            int last = -R + (int) (gk * (2 * R + 1));
            for (int i = -R; i < last && i <= R; i++) g.fill(cx + i * px, topY, cx + i * px + px, topY + px, 0xFF5FA845);
        }
        // Phase 3 (65 → 100 %) : la forteresse, rangée par rangée, puis le drapeau
        if (k > 0.65f) {
            float fk = Math.min(1f, (k - 0.65f) / 0.32f);
            int[][] shape = {   // {x0, x1, hauteur} en pixels de grille
                    {-9, 9, 5}, {-12, -9, 8}, {9, 12, 8}, {-5, 5, 9}, {-2, 2, 13}};
            int maxH = 13, built = (int) Math.ceil(fk * maxH);
            for (int[] s : shape)
                for (int hgt = 1; hgt <= Math.min(s[2], built); hgt++)
                    for (int i = s[0]; i <= s[1]; i++) {
                        boolean crenel = hgt == s[2] && (i - s[0]) % 2 == 1;
                        if (crenel) continue;
                        boolean win = hgt == s[2] - 2 && (i - s[0]) % 3 == 1 && s[1] - s[0] > 4;
                        int col = win ? 0xFF2A1E14 : ((i + hgt) % 4 == 0 ? 0xFF8C8F96 : 0xFF9EA1A8);
                        g.fill(cx + i * px, topY - hgt * px, cx + i * px + px, topY - hgt * px + px, col);
                    }
            if (k >= 0.97f) {   // drapeau qui ondule
                int fx = cx, fy = topY - 13 * px;
                g.fill(fx, fy - 7 * px, fx + 1, fy, 0xFF6B5638);
                for (int j = 0; j < 4; j++) {
                    int wave = (int) Math.round(Math.sin(t / 150.0 + j * 0.9));
                    g.fill(fx + 1 + j * px, fy - 7 * px + wave, fx + 1 + (j + 1) * px, fy - 4 * px + wave, 0xFF000000 | GOLD);
                }
            }
        }
    }

    @Override
    public boolean shouldCloseOnEsc() { return false; }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0xB0080A12);
        shown += (progress - shown) * 0.15f;
        int w = Math.min(300, width - 40), h = 78, x = (width - w) / 2, y = (height - h) / 2 + 40;
        drawIsland(g, width / 2, y - 18, pt);
        panel(g, x, y, w, h);
        String title = WSLang.t("conquest.loading.title").toUpperCase(Locale.ROOT);
        float ts = 1.6f;
        float tw = width(font, title, CINZEL) * ts;
        drawMid(g, font, title, CINZEL, x + (w - tw) / 2f, y + 16, GOLD, true, ts);
        blit(g, tex("separator"), x + 10, y + 28, w - 20, 1, 128, 2, TEAL, 0.6f);
        // Jauge segmentée (20 segments)
        float bx = x + 14, by = y + 38, bw = w - 28, seg = (bw - 19) / 20f;
        for (int k = 0; k < 20; k++) {
            float sx = bx + k * (seg + 1);
            ConquestHudKit.fill(g, sx, by, sx + seg, by + 5, k / 20f < shown ? 0xFF000000 | TEAL : 0xFF282C38);
        }
        String sub = seconds > 0 ? WSLang.t("conquest.loading.seconds", seconds) : WSLang.t("conquest.loading.final");
        float sw = width(font, sub, INTER);
        drawMid(g, font, sub, INTER, x + (w - sw) / 2f, y + 53, GREY, false, 1f);
        String t = WSLang.t(tip);
        float tw2 = width(font, t, INTER);
        drawMid(g, font, t, INTER, x + (w - Math.min(tw2, w - 20)) / 2f, y + 66, TEXT, false, Math.min(1f, (w - 20) / Math.max(1f, tw2)));
    }
}
