package com.wavesurvivor.horde.info;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.3 — FICHE « LE MODE » calculée par {@link ModeInfoBuilder} : tout est déjà traduit (textes prêts à afficher).
 * Bandeau (difficulté, joueurs, durée, équipement, record), principe, frise du déroulement, gains et conseils.
 */
public final class ModeInfo {

    /** « waves », « kingdom », « rift », « conquest », « invasion ». */
    public String mode = "waves";
    public String title = "", subtitle = "";
    public int stars;
    /** Lignes de chaque case du bandeau (codes § inclus). */
    public final List<String> difficulty = new ArrayList<>(), players = new ArrayList<>(), duration = new ArrayList<>(),
            gear = new ArrayList<>(), record = new ArrayList<>();
    public String principle = "";
    /** Frise du déroulement. */
    public final List<Step> steps = new ArrayList<>();
    /** Légende sous la frise. */
    public String legend = "";
    /** Gains : icône (identifiant d'objet) + texte. */
    public final List<Gain> gains = new ArrayList<>();
    /** Conseils (3 ou 4 au plus). */
    public final List<String> tips = new ArrayList<>();
    /** Mods requis : identifiant + installé. */
    public final List<String[]> mods = new ArrayList<>();

    /**
     * Étape de la frise.
     * @param label   texte au-dessus
     * @param sub     texte en dessous
     * @param kind    0 étape, 1 boss, 2 étape finale, 3 vague simple (horde)
     * @param chaos   marqueur « événement du chaos possible »
     * @param pause   pause après cette étape (horde)
     */
    public record Step(String label, String sub, int kind, boolean chaos, boolean pause) {}

    public record Gain(String icon, String text) {}

    /** Record du joueur, tel qu'envoyé par le serveur. */
    public record Record(long wins, long bestTime, long bestWave, long avgSeconds) {
        public static Record parse(String s) {
            if (s == null || s.isBlank()) return null;
            String[] p = s.split(";");
            try {
                return new Record(Long.parseLong(p[0]), p.length > 1 ? Long.parseLong(p[1]) : 0, p.length > 2 ? Long.parseLong(p[2]) : 0,
                        p.length > 3 ? Long.parseLong(p[3]) : 0);
            } catch (Exception e) {
                return null;
            }
        }
    }
}
