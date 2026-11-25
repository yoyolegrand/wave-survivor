package com.wavesurvivor.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 2.2 — Boîte à outils du HUD de la Conquête (encart d'objectif + carte d'étage) : textures blanches teintées, cadres 9-slice
 * (2 texels par pixel d'interface), remplissages au demi-pixel, polices Cinzel / Inter. Les cadres et halos sont en filtrage LINEAR
 * (fichiers .mcmeta « blur »), les icônes en NEAREST.
 */
@OnlyIn(Dist.CLIENT)
public final class ConquestHudKit {

    public static final int INK = 0x0C0E1A, TEAL = 0x3FC8C0, GOLD = 0xE8BE60, TEXT = 0xEEE8DE, GREY = 0x969CAC, RED = 0xEB5A5A, GREEN = 0x6ED26E;

    public static final ResourceLocation CINZEL = new ResourceLocation("wavesurvivor", "cinzel_hud");
    public static final ResourceLocation INTER = new ResourceLocation("wavesurvivor", "inter_hud");
    public static final ResourceLocation INTER_BOLD = new ResourceLocation("wavesurvivor", "inter_hud_bold");

    private ConquestHudKit() {}

    public static ResourceLocation tex(String name) {
        return new ResourceLocation("wavesurvivor", "textures/gui/conquest/hud/" + name + ".png");
    }

    public static Component text(String s, ResourceLocation font) {
        return Component.literal(s).withStyle(st -> st.withFont(font));
    }

    /** Texte dans une police du HUD ; renvoie sa largeur. */
    public static int draw(GuiGraphics g, Font f, String s, ResourceLocation font, float x, float y, int rgb, boolean shadow) {
        Component c = text(s, font);
        g.pose().pushPose();
        g.pose().translate(x - (int) x, y - (int) y, 0);
        g.drawString(f, c, (int) x, (int) y, 0xFF000000 | rgb, shadow);
        g.pose().popPose();
        return f.width(c);
    }

    /**
     * Texte centré verticalement sur {@code midY} (milieu des capitales), à l'échelle {@code scale} ; renvoie sa largeur à l'écran.
     * Les polices TTF se dessinent plus haut que la police de Minecraft : milieu des capitales ≈ 2 px (Inter) / 1,65 px (Cinzel) sous le y.
     */
    public static float drawMid(GuiGraphics g, Font f, String s, ResourceLocation font, float x, float midY, int rgb, boolean shadow, float scale) {
        Component c = text(s, font);
        float cap = font == CINZEL ? 1.65f : 2f;
        g.pose().pushPose();
        g.pose().translate(x, midY - cap * scale, 0);
        g.pose().scale(scale, scale, 1f);
        g.drawString(f, c, 0, 0, 0xFF000000 | rgb, shadow);
        g.pose().popPose();
        return f.width(c) * scale;
    }

    /** Milieu des capitales d'une ligne d'Inter dessinée en {@code y} (pour aligner un texte découpé en lignes). */
    public static float interTop(float midY) { return midY - 2f; }

    public static int width(Font f, String s, ResourceLocation font) { return f.width(text(s, font)); }

    private static void tint(int rgb, float alpha) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, alpha);
    }

    private static void untint() {
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    /** Morceau (u, v, uw, vh) d'une texture texW×texH étiré sur le rectangle (x, y, w, h) — coordonnées flottantes. */
    private static void part(GuiGraphics g, ResourceLocation t, float x, float y, float w, float h, int u, int v, int uw, int vh, int texW, int texH) {
        if (w <= 0 || h <= 0) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(w / uw, h / vh, 1f);
        g.blit(t, 0, 0, u, v, uw, vh, texW, texH);
        g.pose().popPose();
    }

    /** Texture entière teintée sur (x, y, w, h). */
    public static void blit(GuiGraphics g, ResourceLocation t, float x, float y, float w, float h, int texW, int texH, int rgb, float alpha) {
        tint(rgb, alpha);
        part(g, t, x, y, w, h, 0, 0, texW, texH, texW, texH);
        untint();
    }

    /** Icône blanche 10×10 teintée (10 px d'interface). */
    public static void icon(GuiGraphics g, String name, float x, float y, int rgb) {
        blit(g, tex(name), x, y, 10, 10, 10, 10, rgb, 1f);
    }

    /** Cadre 9-slice : texture carrée {@code size} texels, bord {@code border} texels, 2 texels par pixel d'interface. */
    public static void nine(GuiGraphics g, ResourceLocation t, float x, float y, float w, float h, int size, int border, int rgb, float alpha) {
        tint(rgb, alpha);
        float b = border / 2f;
        int m = size - 2 * border;
        float cw = w - 2 * b, ch = h - 2 * b;
        part(g, t, x, y, b, b, 0, 0, border, border, size, size);
        part(g, t, x + b, y, cw, b, border, 0, m, border, size, size);
        part(g, t, x + w - b, y, b, b, size - border, 0, border, border, size, size);
        part(g, t, x, y + b, b, ch, 0, border, border, m, size, size);
        part(g, t, x + b, y + b, cw, ch, border, border, m, m, size, size);
        part(g, t, x + w - b, y + b, b, ch, size - border, border, border, m, size, size);
        part(g, t, x, y + h - b, b, b, 0, size - border, border, border, size, size);
        part(g, t, x + b, y + h - b, cw, b, border, size - border, m, border, size, size);
        part(g, t, x + w - b, y + h - b, b, b, size - border, size - border, border, border, size, size);
        untint();
    }

    /** Rectangle plein au demi-pixel près (ARGB). */
    public static void fill(GuiGraphics g, float x1, float y1, float x2, float y2, int argb) {
        g.pose().pushPose();
        g.pose().scale(0.5f, 0.5f, 1f);
        g.fill(Math.round(x1 * 2), Math.round(y1 * 2), Math.round(x2 * 2), Math.round(y2 * 2), argb);
        g.pose().popPose();
    }

    public static int argb(int rgb, float alpha) {
        return (Math.round(Math.max(0f, Math.min(1f, alpha)) * 255) << 24) | (rgb & 0xFFFFFF);
    }

    /**
     * Panneau du HUD (style du fil d'événements, en plus riche) : fond encre 80 %, liseré turquoise, barre d'accent à gauche, losanges
     * dorés aux quatre coins.
     */
    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        nine(g, tex("panel_fill"), x, y, w, h, 24, 8, INK, 0.8f);
        nine(g, tex("panel_frame"), x, y, w, h, 24, 8, TEAL, 1f);
        g.fill(x, y + 3, x + 1, y + h - 3, 0xFF000000 | TEAL);
        for (int cx : new int[]{x, x + w}) for (int cy : new int[]{y, y + h})
            blit(g, tex("diamond"), cx - 1.5f, cy - 1.5f, 3, 3, 6, 6, GOLD, 1f);
    }
}
