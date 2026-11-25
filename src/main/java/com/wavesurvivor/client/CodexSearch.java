package com.wavesurvivor.client;

import com.wavesurvivor.i18n.WSLang;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 2.2 — Recherche plein texte dans le Codex (partagée par le Codex et le Carnet du Survivant) : titre et contenu de chaque page,
 * sans accents ni codes de couleur. Les titres passent avant le contenu.
 */
@OnlyIn(Dist.CLIENT)
public final class CodexSearch {

    private CodexSearch() {}

    /** Résultat : page du Codex (index dans CodexScreen.PAGES), titre et extrait. */
    public record Hit(int page, String title, String snippet) {}

    private record PageIndex(String title, String normTitle, List<String> plain, List<String> norm) {}

    private static List<PageIndex> index = null;
    private static String indexLang = null;

    public static String normalize(String s) {
        String t = Normalizer.normalize(s.replaceAll("§.", "").replaceAll("\\[[a-z]+(:[^\\]]*)?\\]", " "), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return t.toLowerCase(Locale.ROOT);
    }

    private static List<PageIndex> index() {
        String lang = WSLang.t("codex.title");
        if (index != null && lang.equals(indexLang)) return index;
        List<PageIndex> out = new ArrayList<>();
        for (String id : CodexScreen.PAGES) {
            String title = WSLang.t("codex." + id);
            List<String> plain = new ArrayList<>(), norm = new ArrayList<>();
            try {
                for (String l : CodexScreen.content(id)) {
                    String p = l.replaceAll("§.", "").replaceAll("\\[(row|tip|warn)\\]", "").replaceAll("\\[(key|cmd):([^\\]]*)\\]", "$2")
                            .replaceAll("\\[[a-z]+(:[^\\]]*)?\\]", "").replace("|", " · ").trim();
                    if (p.isEmpty()) continue;
                    plain.add(p);
                    norm.add(normalize(p));
                }
            } catch (Exception ignored) { /* page dépendant d'un état indisponible : titre seul */ }
            out.add(new PageIndex(title, normalize(title), plain, norm));
        }
        index = out;
        indexLang = lang;
        return out;
    }

    /** Résultats pour {@code query} (au moins 2 lettres, sinon liste vide). */
    public static List<Hit> run(String query) {
        List<Hit> hits = new ArrayList<>();
        String q = normalize(query == null ? "" : query.trim());
        if (q.length() < 2) return hits;
        List<PageIndex> idx = index();
        List<Hit> titleHits = new ArrayList<>(), bodyHits = new ArrayList<>();
        for (int i = 0; i < idx.size(); i++) {
            PageIndex pg = idx.get(i);
            String snippet = null;
            for (int j = 0; j < pg.norm().size(); j++) {
                if (pg.norm().get(j).contains(q)) { snippet = pg.plain().get(j); break; }
            }
            if (pg.normTitle().contains(q)) titleHits.add(new Hit(i, pg.title(), snippet == null ? "" : snippet));
            else if (snippet != null) bodyHits.add(new Hit(i, pg.title(), snippet));
        }
        hits.addAll(titleHits);
        hits.addAll(bodyHits);
        return hits;
    }
}
