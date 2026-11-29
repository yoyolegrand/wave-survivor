package com.wavesurvivor.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.HashMap;
import java.util.Map;

/**
 * 2.2 — Petits outils de dessin des écrans refaits (Codex « Atlas sombre », Carnet, Autel de Renaissance) : cadre à double liseré et
 * losanges aux coins, ornement de séparation, texte en Cinzel à l'échelle, icônes d'objets réduites, boutons dessinés.
 */
@OnlyIn(Dist.CLIENT)
public final class UiKit {

    private UiKit() {}

    public static final ResourceLocation CINZEL = new ResourceLocation("wavesurvivor", "cinzel");
    public static final int GOLD = 0xFFE9C25A, GOLD_D = 0xFF967028, INK = 0xFFECE8DC, MUTED = 0xFF969CAF;

    public static int dim(int argb, float k) {
        int a = argb >>> 24, r = (int) (((argb >> 16) & 255) * k), g = (int) (((argb >> 8) & 255) * k), b = (int) ((argb & 255) * k);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /** Cadre : fond, bord sombre, liseré à 1 px, second liseré atténué à 3 px, losanges clairs aux coins. */
    public static void frame(GuiGraphics g, int x0, int y0, int x1, int y1, int edge, int fill, int corner) {
        g.fill(x0, y0, x1, y1, fill);
        g.renderOutline(x0, y0, x1 - x0, y1 - y0, 0xFF06070C);
        g.renderOutline(x0 + 1, y0 + 1, x1 - x0 - 2, y1 - y0 - 2, edge);
        g.renderOutline(x0 + 3, y0 + 3, x1 - x0 - 6, y1 - y0 - 6, dim(edge, 0.45f));
        for (int[] c : new int[][]{{x0 + 1, y0 + 1}, {x1 - 2, y0 + 1}, {x0 + 1, y1 - 2}, {x1 - 2, y1 - 2}}) {
            g.fill(c[0] - 1, c[1], c[0] + 2, c[1] + 1, corner);
            g.fill(c[0], c[1] - 1, c[0] + 1, c[1] + 2, corner);
        }
    }

    /** Séparateur : ligne de part et d'autre d'un losange central. */
    public static void ornament(GuiGraphics g, int x0, int x1, int y, int line, int gem) {
        int m = (x0 + x1) / 2;
        g.fill(x0, y, m - 6, y + 1, line);
        g.fill(m + 6, y, x1, y + 1, line);
        for (int k = 0; k < 4; k++) g.fill(m - 3 + k, y - k, m + 4 - k, y + k + 1, gem);
    }

    /** Losange plein de rayon r. */
    public static void diamond(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int k = 0; k <= r; k++) g.fill(cx - (r - k), cy - k, cx + (r - k) + 1, cy - k + 1, color);
        for (int k = 1; k <= r; k++) g.fill(cx - (r - k), cy + k, cx + (r - k) + 1, cy + k + 1, color);
    }

    public static Component cinzel(String s) { return Component.literal(s).withStyle(st -> st.withFont(CINZEL)); }

    /** Texte en Cinzel à la hauteur visuelle {@code px} (≈ px d'interface) ; renvoie la largeur dessinée. */
    public static int cz(GuiGraphics g, Font f, String s, float x, float y, float px, int argb, boolean shadow) {
        float k = px / 11f;
        Component c = cinzel(s);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(k, k, 1f);
        g.drawString(f, c, 0, 0, argb, shadow);
        g.pose().popPose();
        return Math.round(f.width(c) * k);
    }

    public static int czWidth(Font f, String s, float px) { return Math.round(f.width(cinzel(s)) * px / 11f); }

    /** Cinzel centré sur {@code cx}. */
    public static void czCenter(GuiGraphics g, Font f, String s, float cx, float y, float px, int argb, boolean shadow) {
        cz(g, f, s, cx - czWidth(f, s, px) / 2f, y, px, argb, shadow);
    }

    private static final Map<String, ItemStack> ICONS = new HashMap<>();

    /** Objet par identifiant (papier si inconnu), mis en cache. */
    public static ItemStack stack(String id) {
        return ICONS.computeIfAbsent(id, k -> {
            ResourceLocation rl = ResourceLocation.tryParse(k);
            Item it = rl == null ? null : BuiltInRegistries.ITEM.get(rl);
            return new ItemStack(it == null || it == Items.AIR ? Items.PAPER : it);
        });
    }

    /** Icône d'objet à la taille {@code size} (16 = taille normale). */
    public static void item(GuiGraphics g, ItemStack st, float x, float y, float size) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(size / 16f, size / 16f, 1f);
        g.renderItem(st, 0, 0);
        g.pose().popPose();
    }

    public static void item(GuiGraphics g, String id, float x, float y, float size) { item(g, stack(id), x, y, size); }

    /** Bouton dessiné (fond, bord, texte centré). */
    public static void button(GuiGraphics g, Font f, int x, int y, int w, int h, String label, int fill, int border, boolean hover) {
        g.fill(x, y, x + w, y + h, hover ? brighten(fill) : fill);
        g.renderOutline(x, y, w, h, border);
        g.drawString(f, label, x + (w - f.width(label)) / 2, y + (h - 8) / 2, 0xFFFFFFFF, false);
    }

    private static int brighten(int argb) {
        int a = argb >>> 24, r = Math.min(255, ((argb >> 16) & 255) + 20), g = Math.min(255, ((argb >> 8) & 255) + 20), b = Math.min(255, (argb & 255) + 20);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static boolean in(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
}
