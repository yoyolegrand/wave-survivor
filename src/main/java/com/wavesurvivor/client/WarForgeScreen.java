package com.wavesurvivor.client;

import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.warforge.WarForge;
import com.wavesurvivor.warforge.WarForgeMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.List;
import java.util.Locale;

/**
 * 2.2 — Écran de la FORGE DE GUERRE (fond : textures/gui/war_forge.png, 176 × 178 dans une texture 256 × 256) : titre dans le bandeau,
 * l'objet dans la case à cadre de braise, le prix en Sceaux sur la plaque, le bouton « Forger » sur son socle. À droite, le RÉCAPITULATIF
 * des bonus de l'objet (totaux et historique des forges, couleur de la rareté). Cliquer « Forger » ferme l'écran : l'animation se joue
 * sur l'enclume, on rouvre pour reprendre l'objet.
 */
@OnlyIn(Dist.CLIENT)
public class WarForgeScreen extends AbstractContainerScreen<WarForgeMenu> {

    private static final ResourceLocation BG = new ResourceLocation("wavesurvivor", "textures/gui/war_forge.png");
    private static final int PANEL_W = 136, GAP = 4;
    private static final int[] RARITY_RGB = {0xFFE8E8E8, 0xFF5AA0FF, 0xFFC86BFF, 0xFFFFC040};
    private Button forge;

    public WarForgeScreen(WarForgeMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = 178;
        inventoryLabelY = 1000;
        titleLabelY = 1000;
    }

    @Override
    protected void init() {
        super.init();
        // L'ensemble forge + récapitulatif est centré
        leftPos = Math.max(4, (width - imageWidth - GAP - PANEL_W) / 2);
        forge = addRenderableWidget(Button.builder(Component.literal(WSLang.t("warforge.btn")), b -> {
            if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0);
        }).bounds(leftPos + 104, topPos + 34, 64, 20).build());
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        g.blit(BG, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
        renderRecap(g);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, (imageWidth - font.width(title)) / 2, 9, 0xFFF2D7A8, false);   // bandeau (7,7)-(168,18)
        ItemStack st = menu.item();
        int w = imageWidth - 16;
        if (st.isEmpty() || WarForge.kind(st) == null) {
            centered(g, WSLang.t("warforge.hint"), 79, 0xFFB8A088, w);
            return;
        }
        String cost = String.valueOf(WarForge.cost(st));   // plaque du prix (70,58)-(106,68)
        g.drawString(font, cost, 88 - font.width(cost) / 2, 59, 0xFFFFD36A, false);
        // Ligne 1 : sorte d'objet à gauche, nombre de forges à droite
        String kind = WSLang.t("warforge.kind." + WarForge.kind(st).name().toLowerCase(Locale.ROOT));
        String n = WSLang.t("warforge.count_short", WarForge.count(st));
        g.drawString(font, kind, 8, 74, 0xFFB8A088, false);
        g.drawString(font, n, imageWidth - 8 - font.width(n), 74, 0xFFD8B890, false);
        // Ligne 2 : état, centré
        String status = menu.forging() ? WSLang.t("warforge.forging") : WSLang.t("warforge.ready_hint");
        centered(g, status, 85, menu.forging() ? 0xFFFF9A3C : 0xFF8F7A64, w);
    }

    private void centered(GuiGraphics g, String s, int y, int color, int w) {
        if (font.width(s) > w) s = font.plainSubstrByWidth(s, w - 6) + "…";
        g.drawString(font, s, (imageWidth - font.width(s)) / 2, y, color, false);
    }

    /** Panneau de droite : bonus cumulés de l'objet puis historique de ses forges (plus récentes en haut). */
    private void renderRecap(GuiGraphics g) {
        ItemStack st = menu.item();
        int x = leftPos + imageWidth + GAP, y = topPos, h = imageHeight;
        g.fill(x, y, x + PANEL_W, y + h, 0xF0201510);
        g.fill(x, y, x + PANEL_W, y + 1, 0xFFC07A3A);
        g.fill(x, y + h - 1, x + PANEL_W, y + h, 0xFFC07A3A);
        g.fill(x, y, x + 1, y + h, 0xFFC07A3A);
        g.fill(x + PANEL_W - 1, y, x + PANEL_W, y + h, 0xFFC07A3A);
        int tx = x + 7, ty = y + 8, tw = PANEL_W - 14;
        String head = WSLang.t("warforge.recap_title");
        g.drawString(font, head, x + (PANEL_W - font.width(head)) / 2, ty, 0xFFF2D7A8, false);
        ty += 13;
        if (st.isEmpty() || WarForge.kind(st) == null) {
            ty = wrap(g, WSLang.t("warforge.recap_empty"), tx, ty, tw, 0xFF8F7A64);
            return;
        }
        List<String> totals = WarForge.totals(st);
        if (totals.isEmpty()) {
            wrap(g, WSLang.t("warforge.recap_none"), tx, ty, tw, 0xFF8F7A64);
            return;
        }
        g.drawString(font, WSLang.t("warforge.recap_total"), tx, ty, 0xFFFFD36A, false);
        ty += 11;
        for (String s : totals) ty = wrap(g, "§a" + s, tx + 4, ty, tw - 4, 0xFFFFFFFF);
        ty += 4;
        List<Object[]> hist = WarForge.history(st);
        if (!hist.isEmpty() && ty < y + h - 20) {
            g.drawString(font, WSLang.t("warforge.recap_history"), tx, ty, 0xFFFFD36A, false);
            ty += 11;
            int shown = 0;
            for (int i = hist.size() - 1; i >= 0 && ty < y + h - 12; i--, shown++) {
                Object[] e = hist.get(i);
                int r = Math.max(0, Math.min(3, (int) e[0]));
                ty = wrap(g, "#" + (i + 1) + " " + e[1], tx + 4, ty, tw - 4, RARITY_RGB[r]);
            }
            int older = WarForge.count(st) - hist.size();
            if (older > 0 && ty < y + h - 10) g.drawString(font, WSLang.t("warforge.recap_older", older), tx + 4, ty, 0xFF6F5F4F, false);
        }
    }

    private int wrap(GuiGraphics g, String s, int x, int y, int w, int color) {
        List<FormattedCharSequence> lines = font.split(Component.literal(s), w);
        for (FormattedCharSequence l : lines) {
            g.drawString(font, l, x, y, color, false);
            y += 10;
        }
        return y;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        if (forge != null) forge.active = !menu.item().isEmpty() && !menu.forging();
        super.render(g, mx, my, pt);
        renderTooltip(g, mx, my);
    }
}
