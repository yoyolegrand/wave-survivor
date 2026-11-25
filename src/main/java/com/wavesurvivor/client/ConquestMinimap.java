package com.wavesurvivor.client;

import com.mojang.math.Axis;
import com.wavesurvivor.horde.conquest.gen.FortressGen;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.ConquestMinimapPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

import java.util.Locale;

import static com.wavesurvivor.client.ConquestHudKit.*;

/**
 * 2.2 — CARTE DE L'ÉTAGE (HUD de la Conquête, à gauche sous le fil d'événements), même panneau que l'encart d'objectif.
 * Salles en tuiles avec icône selon le type : salle actuelle (turquoise + halo), nettoyée (vert d'eau), vue (gris), trésor (or),
 * élite (rouge + halo), inconnue (contour en pointillés + « ? »). Couloirs pleins une fois ouverts, en pointillés sinon.
 * Joueur : flèche tournée selon le regard (nord en haut) ; alliés : points turquoise.
 */
@OnlyIn(Dist.CLIENT)
public final class ConquestMinimap implements IGuiOverlay {

    public static final ConquestMinimap INSTANCE = new ConquestMinimap();
    private static ConquestMinimapPacket data;
    private static long at;
    private static float smoothY = -1;
    /** Position du joueur (cellules) dans le dernier paquet, et sa position monde à la réception : la flèche suit en continu. */
    private static float selfX, selfZ;
    private static double recvX, recvZ;
    private static boolean hasSelf;

    /** Ordre de FortressGen.Kind : texture room_<type>. */
    private static final String[] ROOMS = {"entrance", "stairs", "combat", "gallery", "chest", "secret", "altar", "prisoner", "elite", "trap",
            "chapel_grace", "chapel_taint", "enchant", "warforge"};
    private static final int CHEST = 4, ELITE = 8, W = 130, MAP_W = 118;

    private ConquestMinimap() {}

    public static void receive(ConquestMinimapPacket p) {
        data = p.show ? p : null;
        at = System.currentTimeMillis();
        hasSelf = false;
        Minecraft mc = Minecraft.getInstance();
        if (data == null || mc.player == null) return;
        for (ConquestMinimapPacket.Dot d : data.dots) if (d.self()) {
            selfX = d.x();
            selfZ = d.z();
            recvX = mc.player.getX();
            recvZ = mc.player.getZ();
            hasSelf = true;
        }
    }

    @Override
    public void render(ForgeGui gui, GuiGraphics g, float pt, int screenW, int screenH) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || data == null || System.currentTimeMillis() - at > 3000) { smoothY = -1; return; }
        Font font = mc.font;
        ConquestMinimapPacket d = data;
        int gw = Math.max(1, d.w), gh = Math.max(1, d.h);
        float cell = Math.min(22f, Math.min((MAP_W - 18f) / gw, 110f / gh));
        int mapH = Math.max(40, Math.round(cell * gh) + 18);
        int ph = 24 + mapH;
        // Sous le fil d'événements (et l'encart), en glissant doucement quand le fil change de hauteur
        int target = Math.max(Math.max(ConquestHud.bottom(), EventFeedOverlay.bottom()) + 6, 28);
        if (target + ph > screenH - 60) target = Math.max(4, screenH - 60 - ph);
        smoothY = smoothY < 0 ? target : smoothY + (target - smoothY) * 0.15f;
        int x = 4, y = Math.round(smoothY);

        panel(g, x, y, W, ph);
        icon(g, "icon_stairs", x + 7, y + 5, GOLD);
        String title = WSLang.t("conquest.minimap.title", d.floor + 1, d.floors).toUpperCase(Locale.ROOT);
        drawMid(g, font, title, CINZEL, x + 20, y + 10, GOLD, true, Math.min(1.35f, 80f / Math.max(1, width(font, title, CINZEL))));
        drawMid(g, font, "N", INTER_BOLD, x + W - 25, y + 9, TEAL, false, 1f);
        icon(g, "icon_compass", x + W - 16, y + 4, TEAL);

        // Fond de carte quadrillé
        int mx = x + 6, my = y + 18;
        g.fill(mx, my, mx + MAP_W, my + mapH, argb(0x080A12, 0.78f));
        for (int gx = 8; gx < MAP_W; gx += 8) g.fill(mx + gx, my, mx + gx + 1, my + mapH, argb(0xFFFFFF, 0.04f));
        for (int gy = 8; gy < mapH; gy += 8) g.fill(mx, my + gy, mx + MAP_W, my + gy + 1, argb(0xFFFFFF, 0.04f));
        float ox = mx + (MAP_W - cell * gw) / 2f, oy = my + (mapH - cell * gh) / 2f;

        // Position du joueur (suivie en continu entre deux paquets)
        float sx = Float.NaN, sz = Float.NaN;
        if (hasSelf) {
            sx = selfX + (float) ((mc.player.getX() - recvX) / FortressGen.CELL);
            sz = selfZ + (float) ((mc.player.getZ() - recvZ) / FortressGen.CELL);
        }

        // Couloirs (sous les salles)
        for (ConquestMinimapPacket.Link l : d.links) {
            if (l.a() >= d.rooms.size() || l.b() >= d.rooms.size()) continue;
            ConquestMinimapPacket.Room a = d.rooms.get(l.a()), b = d.rooms.get(l.b());
            float ax = ox + a.x() * cell, az = oy + a.z() * cell, bx = ox + b.x() * cell, bz = oy + b.z() * cell;
            // Le couloir s'arrête au bord des tuiles (rien sous le « ? » d'une salle inconnue)
            if (Math.abs(bx - ax) >= Math.abs(bz - az)) {
                float s = Math.signum(bx - ax);
                ax += s * tile(a.sx(), cell) / 2;
                bx -= s * tile(b.sx(), cell) / 2;
            } else {
                float s = Math.signum(bz - az);
                az += s * tile(a.sz(), cell) / 2;
                bz -= s * tile(b.sz(), cell) / 2;
            }
            corridor(g, ax, az, bx, bz, l.open());
        }

        // Salles
        for (ConquestMinimapPacket.Room r : d.rooms) {
            float cx = ox + r.x() * cell, cz = oy + r.z() * cell;
            float tw = tile(r.sx(), cell), th = tile(r.sz(), cell);
            float x1 = cx - tw / 2, z1 = cz - th / 2;
            if (r.kind() < 0) {
                dashedBox(g, x1, z1, tw, th, 0xFF6E7488);
                icon(g, "room_unknown", cx - 5, cz - 5, 0x828AA0);
                continue;
            }
            boolean here = !Float.isNaN(sx) && Math.abs(sx - r.x()) <= r.sx() / 2 && Math.abs(sz - r.z()) <= r.sz() / 2;
            int bg, edge, ic;
            int glow = -1;
            if (r.kind() == ELITE && !r.cleared()) { bg = 0x3A161A; edge = RED; ic = RED; glow = RED; }
            else if (here) { bg = 0x183C3E; edge = TEAL; ic = TEAL; glow = TEAL; }
            else if (r.kind() == CHEST) { bg = 0x28220F; edge = GOLD; ic = GOLD; }
            else if (r.cleared()) { bg = 0x1E3432; edge = 0x5A8C82; ic = 0x96BEB4; }
            else { bg = 0x262B34; edge = 0x8A93A6; ic = 0x8A93A6; }
            if (glow >= 0) {
                float gwid = tw * 32f / 14f, ghei = th * 32f / 14f;
                blit(g, tex("tile_glow"), cx - gwid / 2, cz - ghei / 2, gwid, ghei, 32, 32, glow, 0.6f);
            }
            nine(g, tex("tile_fill"), x1, z1, tw, th, 16, 6, bg, 0.96f);
            nine(g, tex("tile_frame"), x1, z1, tw, th, 16, 6, edge, 1f);
            if (r.kind() < ROOMS.length) icon(g, "room_" + ROOMS[r.kind()], cx - 5, cz - 5, ic);
        }

        // Joueurs, au-dessus de tout : alliés en points, soi en flèche orientée
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        for (ConquestMinimapPacket.Dot p : d.dots) {
            if (p.self()) continue;
            float px = ox + p.x() * cell, pz = oy + p.z() * cell;
            ConquestHudKit.fill(g, px - 2.25f, pz - 2.25f, px + 2.25f, pz + 2.25f, 0xFF000000);
            ConquestHudKit.fill(g, px - 1.75f, pz - 1.75f, px + 1.75f, pz + 1.75f, 0xFF000000 | TEAL);
        }
        if (!Float.isNaN(sx)) {
            float px = Mth.clamp(ox + sx * cell, mx + 2, mx + MAP_W - 2), pz = Mth.clamp(oy + sz * cell, my + 2, my + mapH - 2);
            float yaw = Mth.rotLerp(pt, mc.player.yRotO, mc.player.getYRot());
            g.pose().pushPose();
            g.pose().translate(px, pz, 0);
            g.pose().mulPose(Axis.ZP.rotationDegrees(yaw + 180f));   // lacet 0 = sud = bas de la carte
            blit(g, tex("player_arrow"), -4, -4, 8, 8, 16, 16, 0xFFFFFF, 1f);
            g.pose().popPose();
        }
        g.pose().popPose();
    }

    /** Côté d'une tuile de salle (15 px au moins). */
    private static float tile(float cells, float cell) { return Math.max(15f, cells * cell - 6f); }

    /** Couloir de 1,5 px : plein (ouvert) ou en pointillés 2 px sur 2 (inexploré). */
    private static void corridor(GuiGraphics g, float ax, float az, float bx, float bz, boolean open) {
        int col = open ? 0xFFAAB2C4 : 0xFF5A6070;
        boolean horiz = Math.abs(bx - ax) >= Math.abs(bz - az);
        if (open) {
            if (horiz) ConquestHudKit.fill(g, Math.min(ax, bx), az - 0.75f, Math.max(ax, bx), az + 0.75f, col);
            else ConquestHudKit.fill(g, ax - 0.75f, Math.min(az, bz), ax + 0.75f, Math.max(az, bz), col);
            return;
        }
        float from = horiz ? Math.min(ax, bx) : Math.min(az, bz), to = horiz ? Math.max(ax, bx) : Math.max(az, bz);
        for (float t = from; t < to; t += 4f) {
            float e = Math.min(t + 2f, to);
            if (horiz) ConquestHudKit.fill(g, t, az - 0.75f, e, az + 0.75f, col);
            else ConquestHudKit.fill(g, ax - 0.75f, t, ax + 0.75f, e, col);
        }
    }

    /** Contour en pointillés (traits de 1,5 px tous les 3 px) d'une salle inconnue. */
    private static void dashedBox(GuiGraphics g, float x, float y, float w, float h, int col) {
        for (float t = 0; t < w; t += 3f) {
            float e = Math.min(t + 1.5f, w);
            ConquestHudKit.fill(g, x + t, y, x + e, y + 0.5f, col);
            ConquestHudKit.fill(g, x + t, y + h - 0.5f, x + e, y + h, col);
        }
        for (float t = 0; t < h; t += 3f) {
            float e = Math.min(t + 1.5f, h);
            ConquestHudKit.fill(g, x, y + t, x + 0.5f, y + e, col);
            ConquestHudKit.fill(g, x + w - 0.5f, y + t, x + w, y + e, col);
        }
    }
}
