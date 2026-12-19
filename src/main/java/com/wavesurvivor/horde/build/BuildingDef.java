package com.wavesurvivor.horde.build;

import com.google.gson.JsonObject;
import com.wavesurvivor.horde.kingdom.KingdomTreasury.Res;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 2.3 — FICHE D'UN BÂTIMENT du catalogue ({@code buildings.json}) : prix d'achat, prix de chaque niveau, prix par
 * spécialisation (facultatif), nombre d'objets donnés à l'achat, statistiques.
 * Les montants sont BRUTS (avant le multiplicateur du mode). L'ordre des ressources est celui du fichier (ordre d'affichage).
 * Pour les bâtiments déjà existants, {@link #stats} sert seulement à l'affichage : leurs effets restent dans le code.
 */
public final class BuildingDef {

    public final String id;
    /** defense, town_hall, wall, gate, trap, engine, item, service… (classement, affichage). */
    public final String category;
    /** Prix d'achat. */
    public final Map<Res, Integer> cost;
    /** Prix des niveaux suivants : [0] = passage au niveau 2, [1] = niveau 3… (rempart : [0] = renfort). */
    public final List<Map<Res, Integer>> upgrades;
    /** Prix du dernier niveau propre à une spécialisation (sinon le dernier de {@link #upgrades}). */
    public final Map<String, Map<Res, Integer>> variantCosts;
    /** Nombre d'objets donnés à l'achat (rempart : 8 segments). */
    public final int count;
    /** Statistiques (affichage) ; vide si non renseignées. */
    public final JsonObject stats;

    BuildingDef(String id, String category, Map<Res, Integer> cost, List<Map<Res, Integer>> upgrades,
                Map<String, Map<Res, Integer>> variantCosts, int count, JsonObject stats) {
        this.id = id;
        this.category = category == null ? "" : category;
        this.cost = cost == null ? new LinkedHashMap<>() : cost;
        this.upgrades = upgrades == null ? List.of() : upgrades;
        this.variantCosts = variantCosts == null ? Map.of() : variantCosts;
        this.count = Math.max(1, count);
        this.stats = stats == null ? new JsonObject() : stats;
    }

    /** Prix du niveau {@code i} des améliorations (map vide s'il n'existe pas). */
    public Map<Res, Integer> upgrade(int i) {
        return i >= 0 && i < upgrades.size() ? upgrades.get(i) : Map.of();
    }
}
