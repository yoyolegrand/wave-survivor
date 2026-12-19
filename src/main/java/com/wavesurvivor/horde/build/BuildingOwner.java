package com.wavesurvivor.horde.build;

import java.util.UUID;

/**
 * 2.3 — PROPRIÉTAIRE D'UN BÂTIMENT : le royaume (mode Kingdom) ou un Foyer (identifiant). Sert à ce que la fin d'une partie
 * Kingdom ne retire que ses propres bâtiments, et que chaque bâtiment suive les niveaux de son propriétaire.
 * Forme texte (sauvegardes) : « kingdom » ou « hearth:&lt;uuid&gt; ».
 */
public record BuildingOwner(String id) {

    public static final BuildingOwner KINGDOM = new BuildingOwner("kingdom");

    public static BuildingOwner hearth(UUID hearthId) {
        return new BuildingOwner("hearth:" + hearthId);
    }

    public boolean isKingdom() {
        return "kingdom".equals(id);
    }

    /** Identifiant du Foyer propriétaire (null pour le royaume ou une valeur illisible). */
    public UUID hearthId() {
        if (id == null || !id.startsWith("hearth:")) return null;
        try { return UUID.fromString(id.substring(7)); } catch (IllegalArgumentException e) { return null; }
    }

    /** Lecture d'une sauvegarde (vide ou absent = royaume : sauvegardes d'avant la 2.3). */
    public static BuildingOwner parse(String s) {
        return s == null || s.isEmpty() || "kingdom".equals(s) ? KINGDOM : new BuildingOwner(s);
    }
}
