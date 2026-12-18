package com.wavesurvivor.client;

import com.wavesurvivor.horde.kingdom.KingdomTreasury;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 2.3 — STYLE DES RESSOURCES DU ROYAUME, partagé par tous les écrans (Kingdom, Foyers, Construire) : toujours les 5 ressources de
 * {@link KingdomTreasury.Res}, dans cet ordre, avec les mêmes icônes, couleurs et noms. Aucune autre monnaie.
 */
@OnlyIn(Dist.CLIENT)
public final class ResourceStyle {

    private ResourceStyle() {}

    private static final String[] ICON = {"minecraft:emerald", "minecraft:cobblestone", "minecraft:oak_log", "minecraft:iron_ingot", "minecraft:amethyst_shard"};
    private static final int[] COLOR = {0xFF55FF55, 0xFFBBBBBB, 0xFFD9A066, 0xFFE8E8E8, 0xFFD58CFF};

    public static String icon(int res) { return ICON[Math.floorMod(res, ICON.length)]; }

    public static int color(int res) { return COLOR[Math.floorMod(res, COLOR.length)]; }

    public static String shortName(int res) { return WSLang.t("kingdom.res.short." + KingdomTreasury.Res.values()[Math.floorMod(res, ICON.length)].key); }

    /** Une quantité avec son icône ; renvoie la largeur dessinée. {@code ok} faux = en rouge (manque). */
    public static int amount(GuiGraphics g, Font f, int res, int n, int x, int y, boolean ok) {
        UiKit.item(g, icon(res), x, y - 2, 11);
        String s = String.valueOf(n);
        g.drawString(f, s, x + 13, y, ok ? color(res) : 0xFFFF5555, true);
        return 13 + f.width(s) + 6;
    }

    /** Une ligne de coût : {res, n, have}… ; renvoie la largeur dessinée. */
    public static int costLine(GuiGraphics g, Font f, int[][] cost, int x, int y) {
        int cx = x;
        for (int[] c : cost) cx += amount(g, f, c[0], c[1], cx, y, c.length < 3 || c[2] >= c[1]);
        return cx - x;
    }
}
