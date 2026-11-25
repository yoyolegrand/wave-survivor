package com.wavesurvivor.horde.renaissance;

import com.wavesurvivor.horde.conquest.ConquestBanner;
import com.wavesurvivor.horde.conquest.ConquestProfile;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.2 — Titres du joueur, toutes sources confondues : Renaissance (rangs 1-5), Faille (Brise-Titan…), Conquête (Maître …, … illustre).
 * Le joueur choisit celui qui s'affiche devant son pseudo (chat et liste des joueurs). Choix stocké dans les données d'Héritage :
 * « » = automatique (comportement d'avant : rang de Renaissance + titre de la Faille), « none » = aucun, sinon l'identifiant du titre
 * (« heritage.3 », « rift.2 », « master.crusader », « renown.crusader »).
 */
public final class PlayerTitles {

    private PlayerTitles() {}

    public static final String AUTO = "", NONE = "none";
    private static final String KEY = "title_choice";

    /** Titres débloqués, dans l'ordre : Renaissance, Faille, Conquête. */
    public static List<String> unlocked(ServerPlayer p) {
        List<String> l = new ArrayList<>();
        for (int r = 1; r <= Heritage.rank(p); r++) l.add("heritage." + r);
        for (int b = 1; b <= RiftLegacy.best(p); b++) l.add("rift." + b);
        for (ConquestBanner b : ConquestBanner.values()) {
            int xp = ConquestProfile.xp(p, b);
            if (ConquestProfile.levelFor(xp) >= 10) l.add("master." + b.id);
            if (ConquestProfile.starsFor(xp) >= 4) l.add("renown." + b.id);
        }
        return l;
    }

    public static String chosen(ServerPlayer p) { return Heritage.data(p).getString(KEY); }

    public static void choose(ServerPlayer p, String id) {
        if (id == null) id = AUTO;
        if (!id.equals(AUTO) && !id.equals(NONE) && !unlocked(p).contains(id)) return;
        Heritage.data(p).putString(KEY, id);
        p.refreshDisplayName();
        p.refreshTabListName();
    }

    /** Texte d'un titre (sans couleur), utilisable des deux côtés. */
    public static String text(String id) {
        if (id == null || id.isEmpty()) return WSLang.t("title.auto");
        if (id.equals(NONE)) return WSLang.t("title.none");
        int dot = id.indexOf('.');
        if (dot < 0) return id;
        String src = id.substring(0, dot), arg = id.substring(dot + 1);
        int n;
        switch (src) {
            case "heritage":
                n = parse(arg);
                return WSLang.t(Heritage.titleKey(Math.max(1, n)));
            case "rift":
                n = parse(arg);
                return WSLang.t(RiftLegacy.titleKey(n));
            case "master":
            case "renown":
                return WSLang.t("conquest.title." + src, WSLang.t("conquest.banner." + ConquestBanner.byId(arg).id));
            default:
                return id;
        }
    }

    /** Couleur (code §) d'un titre. */
    public static String color(String id) {
        if (id == null || id.startsWith("master")) return "§6";
        if (id.startsWith("renown")) return "§e";
        if (id.startsWith("heritage")) return switch (Math.min(Heritage.MAX_RANK, parse(id.substring(id.indexOf('.') + 1)))) {
            case 1 -> "§e"; case 2 -> "§6"; case 3 -> "§c"; case 4 -> "§d"; default -> "§b"; };
        if (id.startsWith("rift")) { int b = parse(id.substring(id.indexOf('.') + 1)); return b >= 3 ? "§c" : b == 2 ? "§d" : "§5"; }
        return "§f";
    }

    private static int parse(String s) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 1; }
    }

    /** Préfixe devant le pseudo selon le choix du joueur. */
    public static String prefix(Player pl) {
        if (!(pl instanceof ServerPlayer p)) return "";
        String c = chosen(p);
        if (c.equals(NONE)) return "";
        if (c.equals(AUTO)) {   // comportement d'avant : rang de Renaissance + titre de la Faille
            int r = Heritage.rank(p);
            return (r > 0 ? color("heritage." + r) + "[" + text("heritage." + r) + "] §r" : "") + RiftLegacy.titlePrefix(p);
        }
        if (!unlocked(p).contains(c)) return "";
        return color(c) + "[" + text(c) + "] §r";
    }
}
