package com.wavesurvivor.client;

import com.wavesurvivor.horde.conquest.ConquestNookMenu;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import static com.wavesurvivor.horde.conquest.ConquestNookMenu.*;

/**
 * 2.2 — Écran des offrandes au Colporteur des ombres : panneau sombre à liseré violet, niveau, jauge (remplissage actuel + aperçu de ce
 * qui est déposé), nombre de récompenses que donnera le dépôt, récompenses possibles, cases de dépôt et inventaire.
 */
@OnlyIn(Dist.CLIENT)
public class ConquestNookScreen extends AbstractContainerScreen<ConquestNookMenu> {

    private static final int BG = 0xF0120E1A, EDGE = 0xFF6A3FA0, EDGE2 = 0xFF2A1A40, SLOT = 0xFF221A2E, SLOT_EDGE = 0xFF3A2C4E,
            GOLD = 0xFFE8C34A, TEXT = 0xFFE6E6EE, MUTED = 0xFF9A90B0, TEAL = 0xFF46E6DC, TEAL_DIM = 0x8846E6DC, BAR_BG = 0xFF0A0810;

    public ConquestNookScreen(ConquestNookMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = 218;
        inventoryLabelY = INV_Y - 11;
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        int x = leftPos, y = topPos;
        g.fill(x - 1, y - 1, x + imageWidth + 1, y + imageHeight + 1, EDGE);
        g.fill(x, y, x + imageWidth, y + imageHeight, EDGE2);
        g.fillGradient(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, BG, 0xF01A1426);
        // Jauge : remplissage actuel (turquoise) + aperçu du dépôt (turquoise pâle), graduée tous les quarts
        int size = Math.max(1, menu.data.get(D_SIZE)), gauge = menu.data.get(D_GAUGE), pend = menu.pending();
        int bx = x + 8, by = y + 28, bw = imageWidth - 16, bh = 9;
        g.fill(bx - 1, by - 1, bx + bw + 1, by + bh + 1, SLOT_EDGE);
        g.fill(bx, by, bx + bw, by + bh, BAR_BG);
        int cur = Math.min(bw, gauge * bw / size), after = Math.min(bw, (gauge + pend) * bw / size);
        if (after > cur) g.fill(bx + cur, by, bx + after, by + bh, TEAL_DIM);
        g.fill(bx, by, bx + cur, by + bh, TEAL);
        for (int q = 1; q < 4; q++) g.fill(bx + bw * q / 4, by, bx + bw * q / 4 + 1, by + bh, 0x55000000);
        // Cases
        for (Slot s : menu.slots) {
            int sx = x + s.x - 1, sy = y + s.y - 1;
            g.fill(sx, sy, sx + 18, sy + 18, SLOT_EDGE);
            g.fill(sx + 1, sy + 1, sx + 17, sy + 17, s.index < SLOTS ? 0xFF2C1F3E : SLOT);
        }
        // Séparation dépôt / inventaire
        g.fill(x + 8, y + INV_Y - 14, x + imageWidth - 8, y + INV_Y - 13, 0x556A3FA0);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        int size = Math.max(1, menu.data.get(D_SIZE)), gauge = menu.data.get(D_GAUGE), lv = Math.max(1, menu.data.get(D_LEVEL)),
                pend = menu.pending(), next = menu.data.get(D_NEXT), total = menu.data.get(D_TOTAL);
        String title = WSLang.t("conquest.nook.name");
        g.drawString(font, title, (imageWidth - font.width(title)) / 2, 6, GOLD, true);
        // Ligne 1 : niveau à gauche, progression vers le niveau suivant à droite
        String lvl = WSLang.t("conquest.nook.ui.level", lv);
        g.drawString(font, lvl, 8, 17, TEXT, false);
        String nx = next > 0 ? WSLang.t("conquest.nook.ui.next", Math.max(0, next - total - pend)) : WSLang.t("conquest.nook.ui.max");
        fit(g, nx, imageWidth - 8, 17, imageWidth - 24 - font.width(lvl), MUTED, true);
        // Compteur de la jauge, centré dans la barre
        String gl = (gauge + pend) + " / " + size;
        g.drawString(font, gl, (imageWidth - font.width(gl)) / 2, 29, TEXT, true);
        int draws = (gauge + pend) / size;
        String info = pend <= 0 ? WSLang.t("conquest.nook.ui.drop") : draws > 0 ? WSLang.t("conquest.nook.ui.draws", pend, draws) : WSLang.t("conquest.nook.ui.pending", pend);
        fit(g, info, 8, 40, imageWidth - 16, draws > 0 ? TEAL : MUTED, false);
        fit(g, WSLang.t("conquest.nook.ui.hint"), 8, GRID_Y + 3 * 18 + 3, imageWidth - 16, MUTED, false);
        g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, MUTED, false);
    }

    /** Texte sur une ligne : réduit (jusqu'à 70 %) s'il dépasse {@code maxW} au lieu d'être coupé ; {@code right} = aligné à droite sur x. */
    private void fit(GuiGraphics g, String s, int x, int y, int maxW, int color, boolean right) {
        int w = font.width(s);
        float k = w <= maxW ? 1f : Math.max(0.7f, maxW / (float) w);
        if (k < 1f && w * k > maxW) s = font.plainSubstrByWidth(s, (int) (maxW / k));
        g.pose().pushPose();
        float px = right ? x - font.width(s) * k : x;
        g.pose().translate(px, y + (1 - k) * 4, 0);
        g.pose().scale(k, k, 1);
        g.drawString(font, s, 0, 0, color, false);
        g.pose().popPose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        super.render(g, mx, my, pt);
        renderTooltip(g, mx, my);
        // Survol de la jauge : récompenses possibles
        int bx = leftPos + 8, by = topPos + 28;
        if (mx >= bx && mx < bx + imageWidth - 16 && my >= by && my < by + 11)
            g.renderTooltip(font, font.split(Component.literal(WSLang.t("conquest.nook.ui.rewards")), 200), mx, my);
    }
}
