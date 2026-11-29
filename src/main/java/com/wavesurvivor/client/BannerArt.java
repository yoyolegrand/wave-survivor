package com.wavesurvivor.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.horde.conquest.BannerDesign;
import com.wavesurvivor.horde.conquest.ConquestBanner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import static com.wavesurvivor.horde.conquest.BannerDesign.*;

/**
 * 2.2 — Rendu d'un étendard de la Conquête à partir des masques (docs/conquete/etendards/perso, reference/compose.py) : toile commune de
 * 54 × 80, calques en niveaux de gris teintés avec setShaderColor (×1,25, sauf étoffe, contour et fils de frange), dans l'ordre de la fiche,
 * puis l'emblème en (19, 39). Couleurs irisée / braise et Éclat animés avec le temps du client.
 */
@OnlyIn(Dist.CLIENT)
public final class BannerArt {

    private BannerArt() {}

    public static final int W = 54, H = 80;
    private static final int SILVER = 0xC3CBD9, GOLD = 0xE9C25A;

    private static ResourceLocation tex(String path) {
        return new ResourceLocation(WaveSurvivorMod.MODID, "textures/gui/conquest/banner/" + path + ".png");
    }

    /** Temps du client en secondes (animations). */
    public static float time(float pt) {
        var lvl = Minecraft.getInstance().level;
        return lvl == null ? 0 : (lvl.getGameTime() + pt) / 20f;
    }

    public static void draw(GuiGraphics g, ConquestBanner b, BannerDesign d, int level, float x, float y, float scale, float t, boolean locked) {
        draw(g, b, d, level, x, y, scale, t, locked, 1f, -1);
    }

    /**
     * @param alpha opacité de l'ensemble (35 % : vote ailleurs)
     * @param pulse zone dont le calque clignote (survol dans l'éditeur), −1 = aucune
     */
    public static void draw(GuiGraphics g, ConquestBanner b, BannerDesign d, int level, float x, float y, float scale, float t, boolean locked, float alpha, int pulse) {
        if (d == null) d = BannerDesign.defaults();
        int cloth = b.cloth & 0xFFFFFF, trim = b.trim & 0xFFFFFF;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        int tail = d.motif()[TAIL];
        String tailId = MOTIFS[TAIL][Math.max(0, Math.min(MOTIFS[TAIL].length - 1, tail))];
        layer(g, "cloth/" + tailId, cloth, 1.0f, alpha);
        layer(g, "fixed/bottom_band", trim, 1.25f, alpha);
        float pa = (float) (0.45 + 0.55 * (0.5 + 0.5 * Math.sin(t * 2 * Math.PI * 1.5)));   // clignotement d'une zone survolée
        for (int z : new int[]{HALO, BORDER, CHEF, CORNERS, FLANKS}) {
            int m = d.motif()[z];
            if (m <= 0 || m >= MOTIFS[z].length || MOTIFS[z][m] == null) continue;
            String path = ZONE_IDS[z] + "/" +("signature".equals(MOTIFS[z][m]) ? "signature_" + b.id : MOTIFS[z][m]);
            int c = d.color()[z];
            float a = alpha * (z == pulse ? pa : 1f);
            layer(g, path, BannerDesign.rgb(c, trim, t), 1.25f, a);
            if (d.shine() && metal(c)) {   // Éclat : un reflet passe sur les décors en métal toutes les 3 s
                double s = Math.pow(Math.max(0, Math.sin(t * 2 * Math.PI / 3.0)), 8);
                if (s > 0.01) layer(g, path, 0xFFFFF0, 1.25f, (float) (0.45 * s) * alpha);
            }
        }
        if ("fringe".equals(tailId))
            layer(g, "tail/fringe_threads", BannerDesign.rgb(d.color()[TAIL], trim, t), 1.0f, alpha * (pulse == TAIL ? pa : 1f));
        // Contour : étoffe × 0,85 mêlée à la couleur du niveau (blanc 55 %, argent ou or 85 %)
        int fr = level < 7 ? 0xFFFFFF : level < 10 ? SILVER : GOLD;
        float k = level < 7 ? 0.55f : 0.85f;
        int fc = 0;
        for (int sh = 16; sh >= 0; sh -= 8) {
            float a0 = ((cloth >> sh) & 255) * 0.85f, b0 = (fr >> sh) & 255;
            fc |= Math.min(255, Math.round(a0 + (b0 - a0) * k)) << sh;
        }
        layer(g, "frame/" + tailId, fc, 1.0f, alpha);
        // 2.2 — Hampe dorée à la 5e étoile de Renommée (rang 15)
        if (level >= 15) layer(g, "pole/bar", GOLD, 1.1f, alpha);
        else {
            RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
            g.blit(tex("pole/bar"), 0, 0, 0, 0, W, H, W, H);
        }
        int pole = d.motif()[POLE];
        if (pole > 0 && pole < MOTIFS[POLE].length)
            layer(g, "pole/" + MOTIFS[POLE][pole], BannerDesign.rgb(d.color()[POLE], trim, t), 1.25f, alpha * (pulse == POLE ? pa : 1f));
        // 2.2 — Étoiles de Renommée brodées au-dessus de la hampe (rang 11 à 15)
        if (level > 10) layer(g, "fixed/renown" + Math.min(5, level - 10), GOLD, 1.2f, alpha);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        if (locked) g.fill(9, 18, 45, 80, 0x960A0C14);
        // Emblème
        ItemStack em = new ItemStack(BuiltInRegistries.ITEM.get(new ResourceLocation(b.emblem)));
        g.pose().pushPose();
        g.pose().translate(0, 0, 50);
        g.renderItem(em, 19, 39);
        g.pose().popPose();
        if (locked) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 250);
            g.fill(19, 39, 35, 55, 0x99000000);
            g.pose().popPose();
        }
        g.pose().popPose();
    }

    /** 2.2 — « Niv. 7 », « Niv. 10 ★★★ » (rang 13). */
    public static String levelText(int rank) {
        if (rank <= 10) return com.wavesurvivor.i18n.WSLang.t("conquest.banner.level", rank);
        return com.wavesurvivor.i18n.WSLang.t("conquest.banner.level", 10) + " §e" + "★".repeat(Math.min(5, rank - 10));
    }

    // ─── 2.2 — Mini-étendards des votes ───

    /** Mini-étendard d'un votant (fond sombre arrondi) et sa tête dessous ; rend la zone occupée {x0, y0, x1, y1}. */
    public static int[] voter(GuiGraphics g, com.wavesurvivor.network.ConquestPackets.VoteView v, float x, float y, float s, float t, float alpha) {
        ConquestBanner[] all = ConquestBanner.values();
        ConquestBanner b = all[Math.max(0, Math.min(all.length - 1, v.banner()))];
        float w = W * s, h = H * s;
        int bg = ((int) (0xB0 * alpha) << 24) | 0x0E1220;
        g.fill((int) x - 1, (int) y, (int) (x + w) + 1, (int) (y + h), bg);
        g.fill((int) x, (int) y - 1, (int) (x + w), (int) (y + h) + 1, bg);
        draw(g, b, v.design(), v.level(), x, y, s, t, false, alpha, -1);
        int face = Math.max(8, Math.round(Math.min(w, 14 * s * 4)));
        face(g, v.uuid(), (int) (x + (w - face) / 2), (int) (y + h + 2), face, alpha);
        return new int[]{(int) x, (int) y, (int) (x + w), (int) (y + h + 2 + face)};
    }

    /** Tête du joueur (skin du serveur, sinon skin par défaut). */
    public static void face(GuiGraphics g, java.util.UUID id, int x, int y, int size, float alpha) {
        var con = Minecraft.getInstance().getConnection();
        var info = con == null || id == null ? null : con.getPlayerInfo(id);
        ResourceLocation skin = info != null ? info.getSkinLocation() : net.minecraft.client.resources.DefaultPlayerSkin.getDefaultSkin(id == null ? java.util.UUID.randomUUID() : id);
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
        net.minecraft.client.gui.components.PlayerFaceRenderer.draw(g, skin, x, y, size);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    private static void layer(GuiGraphics g, String path, int rgb, float boost, float alpha) {
        if (alpha <= 0.003f) return;
        float r = Math.min(1f, ((rgb >> 16) & 255) / 255f * boost), gr = Math.min(1f, ((rgb >> 8) & 255) / 255f * boost), bl = Math.min(1f, (rgb & 255) / 255f * boost);
        RenderSystem.setShaderColor(r, gr, bl, alpha);
        g.blit(tex(path), 0, 0, 0, 0, W, H, W, H);
    }
}
