package com.wavesurvivor.horde.kingdom;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * COÛTS DU ROYAUME (partagés serveur + écran de la boutique), payés avec le TRÉSOR COMMUN ({@link KingdomTreasury}) :
 *  - Améliorations des défenses (niv. 2) et SPÉCIALISATIONS au niveau 3 (2 à 3 variantes par défense) ;
 *  - Niveaux de la MAIRIE (le Monolithe) : 1 → 5, chaque niveau agrandit le claim et débloque la suite.
 * Cinq ressources : Monnaie (« ◆ »), Pierre, Bois, Fer et Essence de brèche (niveau 3, variantes, Mairie 4-5).
 */
public final class KingdomCosts {

    private KingdomCosts() {}

    /** Une ligne de coût : ressource du trésor + quantité. */
    public record Cost(KingdomTreasury.Res res, int count) implements com.wavesurvivor.horde.economy.Treasury.Line {
        /** Monnaie de la horde. */
        public boolean isCurrency() { return res == KingdomTreasury.Res.MONEY; }

        /** Objet affiché en icône. */
        public Item icon() {
            return switch (res) {
                case MONEY -> Items.EMERALD;
                case STONE -> Items.COBBLESTONE;
                case WOOD -> Items.OAK_LOG;
                case IRON -> Items.IRON_INGOT;
                case ESSENCE -> Items.AMETHYST_SHARD;
            };
        }

        /** Nom affiché. */
        public Component label() {
            return com.wavesurvivor.i18n.WSLang.c("kingdom.res." + res.key);
        }
    }

    // ─── 2.3 : prix lus dans le catalogue des bâtiments (buildings.json), multiplicateur du Kingdom appliqué ───

    /** Identifiant du catalogue de chaque défense. */
    public static String id(DefenseBlock.Kind k) {
        return switch (k) {
            case ARCHER -> "archer_tower";
            case MAGE -> "mage_tower";
            case SHRINE -> "repair_shrine";
            case BARRACKS -> "barracks";
            case COLLECTOR -> "gleaner";
            case WORKSHOP -> "workshop";
            case BALLISTA -> "ballista";
            case MORTAR -> "mortar";
            case FLAME -> "flame_tower";
            case WATCHTOWER -> "watchtower";
            case ARCANE -> "arcane_tower";
            case INFIRMARY -> "infirmary";
            case ALARM_BELL -> "alarm_bell";
            case GARRISON_BANNER -> "garrison_banner";
            case SAWMILL -> "sawmill";
            case QUARRY -> "quarry";
            case MINE -> "mine";
            case WAREHOUSE -> "warehouse";
            case MARKET -> "market";
            case RECALL_BEACON -> "recall_beacon";
            case BLESSING_ALTAR -> "blessing_altar";
        };
    }

    /** Pièges, dans l'ordre de {@code TrapBlock.Kind} (PICS, FEU, GIVRE, EXPLOSIF, COLLET). */
    public static final String[] TRAP_IDS = {"trap_spikes", "trap_fire", "trap_frost", "trap_explosive", "trap_snare"};
    /** Engins de siège de la Faille : catapulte, baliste céleste. */
    public static final String[] ENGINE_IDS = {"siege_catapult", "siege_ballista"};

    private static List<Cost> list(java.util.Map<KingdomTreasury.Res, Integer> m) {
        return list(m, com.wavesurvivor.horde.build.BuildingCatalog.kingdomMultiplier());
    }

    private static List<Cost> list(java.util.Map<KingdomTreasury.Res, Integer> m, double mult) {
        List<Cost> out = new ArrayList<>();
        m.forEach((r, n) -> { int v = com.wavesurvivor.horde.build.BuildingCatalog.scale(n, mult); if (v > 0) out.add(new Cost(r, v)); });
        return out;
    }

    private static com.wavesurvivor.horde.build.BuildingDef def(String id) {
        return com.wavesurvivor.horde.build.BuildingCatalog.get(id);
    }

    /** Prix d'achat d'un bâtiment du catalogue (vide s'il n'existe pas). */
    public static List<Cost> cost(String id) {
        var d = def(id);
        return d == null ? List.of() : list(d.cost);
    }

    /** 2.3 — Prix avec un multiplicateur donné (Foyers : hearthCostMultiplier). */
    public static List<Cost> cost(String id, double mult) {
        var d = def(id);
        return d == null ? List.of() : list(d.cost, mult);
    }

    public static List<Cost> upgrade(String id, int i, double mult) {
        var d = def(id);
        return d == null ? List.of() : list(d.upgrade(i), mult);
    }

    public static List<Cost> variantCost(DefenseBlock.Kind k, String v, double mult) {
        var d = def(id(k));
        if (d == null) return List.of();
        var own = v == null ? null : d.variantCosts.get(v);
        return list(own != null ? own : d.upgrade(1), mult);
    }

    /** Montant d'une ressource dans le prix d'achat (0 si absente). */
    public static int amount(String id, KingdomTreasury.Res r) {
        for (Cost c : cost(id)) if (c.res() == r) return c.count();
        return 0;
    }

    /** Prix d'achat en Monnaie. */
    public static int price(String id) {
        return amount(id, KingdomTreasury.Res.MONEY);
    }

    /** Prix d'achat d'une défense (Monnaie). */
    public static int buyPrice(DefenseBlock.Kind k) {
        return price(id(k));
    }

    /** Amélioration {@code i} d'un bâtiment (0 = niveau 2…). */
    public static List<Cost> upgrade(String id, int i) {
        var d = def(id);
        return d == null ? List.of() : list(d.upgrade(i));
    }

    /** Nombre d'objets donnés à l'achat (rempart : 8). */
    public static int count(String id) {
        var d = def(id);
        return d == null ? 1 : d.count;
    }

    // ─── Défenses ───

    /** Spécialisations proposées au niveau 3, par défense. */
    public static String[] variants(DefenseBlock.Kind k) {
        return switch (k) {
            case ARCHER -> new String[]{"fire", "frost", "explosive"};
            case MAGE -> new String[]{"glacier", "storm", "curse"};
            case SHRINE -> new String[]{"life", "bulwark", "blessing"};
            case BARRACKS -> new String[]{"guards", "berserkers", "paladins"};
            case COLLECTOR -> new String[]{"magnet", "smelter", "treasury"};
            case WORKSHOP -> new String[]{"forge", "armory", "enchant"}; // le creuset (ex-Fonderie) est commun à toutes
            case BALLISTA -> new String[]{"flaming", "chain", "pierce"};
            case MORTAR -> new String[]{"incendiary", "shrapnel", "seismic"};
            case FLAME -> new String[]{"blue", "napalm", "lance"};
            case WATCHTOWER -> new String[]{"beacon", "signal", "hawkeye"};
            case ARCANE -> new String[]{"fireball", "lightning", "icicle"};   // le sort lancé (Iron's Spells, sinon projectile)
            // 6c — trois spécialisations par bâtiment (l'ancienne « master » des sauvegardes reste un simple niveau 3)
            case INFIRMARY -> new String[]{"hospital", "apothecary", "triage"};
            case ALARM_BELL -> new String[]{"tocsin", "rally", "quick_recall"};
            case GARRISON_BANNER -> new String[]{"bastion", "fury", "healing_banner"};
            case SAWMILL -> new String[]{"yield", "carpentry", "sap"};
            case QUARRY -> new String[]{"yield", "masonry", "geode"};
            case MINE -> new String[]{"vein", "deep", "smeltery"};
            case WAREHOUSE -> new String[]{"silo", "vault", "logistics"};
            case MARKET -> new String[]{"counter", "caravan", "broker"};
            case RECALL_BEACON -> new String[]{"swift", "portal", "escort"};
            case BLESSING_ALTAR -> new String[]{"fervor", "double_grace", "persistence"};
        };
    }

    /** Passage au niveau 2 (catalogue : upgrades[0]). */
    public static List<Cost> upgradeToLevel2(DefenseBlock.Kind k) {
        return upgrade(id(k), 0);
    }

    /** Passage au niveau 3 avec une spécialisation (catalogue : variantCosts.<v>, sinon upgrades[1]). */
    public static List<Cost> variantCost(DefenseBlock.Kind k, String v) {
        var d = def(id(k));
        if (d == null) return List.of();
        var own = v == null ? null : d.variantCosts.get(v);
        return list(own != null ? own : d.upgrade(1));
    }

    // ─── Mairie (Monolithe) ───

    public static final int TOWN_MAX = 5;

    /** Coût pour passer la Mairie au niveau {@code to} (2 à 5 ; catalogue : town_hall.upgrades[to − 2]). */
    public static List<Cost> townHall(int to) {
        return to < 2 || to > TOWN_MAX ? List.of() : upgrade("town_hall", to - 2);
    }

    /** Agrandissement du claim par niveau de Mairie (au-delà du niveau 1). */
    public static final int CLAIM_PER_TIER = 4;

    // ─── Trésor ───
    // (le paramètre « currency » est conservé pour la compatibilité des appels ; il n'est plus utilisé)

    /** Quantité disponible dans le trésor (copie client côté écran, trésor réel côté serveur). */
    public static int have(Player p, Cost cost, Item currency) {
        int i = cost.res().ordinal();
        return p != null && p.level().isClientSide ? KingdomTreasury.CLIENT[i] : KingdomTreasury.get(cost.res());
    }

    /** Vrai si le trésor couvre tout (créatif : toujours). */
    public static boolean canAfford(Player p, List<Cost> costs, Item currency) {
        if (p != null && p.isCreative()) return true;
        for (Cost c : costs) if (have(p, c, currency) < c.count()) return false;
        return true;
    }

    /** Retire les ressources du trésor (à appeler après canAfford). */
    public static void take(Player p, List<Cost> costs, Item currency) {
        if (p != null && p.isCreative()) return;
        for (Cost c : costs) KingdomTreasury.spend(c.res(), c.count());
        if (p != null) KingdomTreasury.sync(p.getServer());
    }

    /** Liste lisible des ressources manquantes : « 12× Bois, 4× Fer ». */
    public static Component missing(Player p, List<Cost> costs, Item currency) {
        net.minecraft.network.chat.MutableComponent out = Component.empty();
        boolean first = true;
        for (Cost c : costs) {
            int miss = c.count() - have(p, c, currency);
            if (miss <= 0) continue;
            if (!first) out.append(Component.literal("§7, "));
            out.append(Component.literal("§c" + miss + "× §f")).append(c.label());
            first = false;
        }
        return out;
    }
}
