package com.wavesurvivor.horde.build;

import com.google.gson.JsonParser;
import com.wavesurvivor.horde.kingdom.DefenseBlock;
import com.wavesurvivor.horde.kingdom.KingdomCosts;
import org.junit.After;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;

/**
 * 2.3 — NON-RÉGRESSION DES PRIX : le catalogue livré ({@code defaults/wavesurvivor/buildings.json}) doit redonner exactement
 * les prix codés en dur jusqu'à la 2.2 (mêmes ressources, mêmes quantités, même ordre d'affichage), et une valeur invalide
 * du joueur doit reprendre la valeur livrée.
 */
public class BuildingCatalogTest {

    @After
    public void reset() {
        BuildingCatalog.loadBuiltinOnly();
    }

    /** « money:48 logs:24 iron:8 » : forme lisible d'une liste de coûts, dans l'ordre. */
    private static String fmt(List<KingdomCosts.Cost> l) {
        StringBuilder b = new StringBuilder();
        for (KingdomCosts.Cost c : l) b.append(b.length() == 0 ? "" : " ").append(c.res().key).append(':').append(c.count());
        return b.toString();
    }

    @Test
    public void shippedPricesMatchLegacy() {
        BuildingCatalog.loadBuiltinOnly();
        assertEquals(1.0, BuildingCatalog.kingdomMultiplier(), 0);
        assertEquals(1.0, BuildingCatalog.hearthMultiplier(), 0);
        // Achat des défenses (ancien KingdomDefenses.BUY, ordre de DefenseBlock.Kind)
        int[] buy = {32, 40, 48, 56, 36, 44};
        String[] l2 = {
                "money:48 logs:24 iron:8",   // ARCHER
                "money:48 stone:24 iron:8",  // MAGE
                "money:48 stone:16 iron:8",  // SHRINE
                "money:48 logs:32 iron:8",   // BARRACKS
                "money:48 logs:24 iron:8",   // COLLECTOR
                "money:48 stone:24 iron:10", // WORKSHOP
        };
        for (DefenseBlock.Kind k : java.util.Arrays.copyOf(DefenseBlock.Kind.values(), 6)) {   // les 6 défenses d'origine
            assertEquals(k.name(), buy[k.ordinal()], KingdomCosts.buyPrice(k));
            assertEquals(k.name(), "money:" + buy[k.ordinal()], fmt(KingdomCosts.cost(KingdomCosts.id(k))));
            assertEquals(k.name(), l2[k.ordinal()], fmt(KingdomCosts.upgradeToLevel2(k)));
            for (String v : KingdomCosts.variants(k)) assertEquals(k + "/" + v, "money:64 stone:32 essence:10", fmt(KingdomCosts.variantCost(k, v)));
        }
        // 6b : chaque nouvelle défense a un prix et ses deux niveaux dans le catalogue
        for (DefenseBlock.Kind k : DefenseBlock.Kind.values()) {
            org.junit.Assert.assertFalse(k.name(), KingdomCosts.cost(KingdomCosts.id(k)).isEmpty());
            org.junit.Assert.assertFalse(k.name(), KingdomCosts.upgradeToLevel2(k).isEmpty());
            for (String v : KingdomCosts.variants(k)) org.junit.Assert.assertFalse(k + "/" + v, KingdomCosts.variantCost(k, v).isEmpty());
        }
        // Mairie
        assertEquals("money:24 logs:64 stone:64", fmt(KingdomCosts.townHall(2)));
        assertEquals("money:40 logs:96 stone:128 iron:24", fmt(KingdomCosts.townHall(3)));
        assertEquals("money:56 logs:128 iron:48 essence:20", fmt(KingdomCosts.townHall(4)));
        assertEquals("money:80 stone:192 iron:48 essence:40", fmt(KingdomCosts.townHall(5)));
        assertEquals("", fmt(KingdomCosts.townHall(1)));
        assertEquals("", fmt(KingdomCosts.townHall(6)));
        // Le reste de la boutique
        assertEquals(10, KingdomCosts.price("rampart"));
        assertEquals(8, KingdomCosts.count("rampart"));
        assertEquals("money:4", fmt(KingdomCosts.upgrade("rampart", 0)));
        assertEquals(30, KingdomCosts.price("gate"));
        assertEquals("money:40 logs:20 stone:20", fmt(KingdomCosts.cost("offering_brazier")));
        assertEquals(20, KingdomCosts.price("demolition_charge"));
        assertEquals(64, KingdomCosts.price("kingdom_compass"));
        int[] traps = {10, 12, 14, 16, 12};
        for (int i = 0; i < traps.length; i++) assertEquals(KingdomCosts.TRAP_IDS[i], traps[i], KingdomCosts.price(KingdomCosts.TRAP_IDS[i]));
        assertEquals(90, KingdomCosts.price(KingdomCosts.ENGINE_IDS[0]));
        assertEquals(70, KingdomCosts.price(KingdomCosts.ENGINE_IDS[1]));
        assertEquals(4, KingdomCosts.price("repair"));
    }

    @Test
    public void invalidPlayerValuesFallBackToShipped() {
        BuildingCatalog.loadWith(JsonParser.parseString("""
                {
                  "kingdomCostMultiplier": -3,
                  "buildings": {
                    "archer_tower": { "cost": { "money": -5 }, "upgrades": [ { "logs": "beaucoup", "iron": 12 } ] },
                    "gate": { "cost": "gratuit" },
                    "rampart": { "count": 0 },
                    "mage_tower": { "cost": { "money": 41, "plutonium": 3 } }
                  }
                }
                """).getAsJsonObject());
        assertEquals(1.0, BuildingCatalog.kingdomMultiplier(), 0);
        assertEquals(32, KingdomCosts.buyPrice(DefenseBlock.Kind.ARCHER));
        assertEquals("money:48 logs:24 iron:12", fmt(KingdomCosts.upgradeToLevel2(DefenseBlock.Kind.ARCHER)));
        assertEquals("money:64 stone:32 essence:10", fmt(KingdomCosts.variantCost(DefenseBlock.Kind.ARCHER, "fire"))); // niveau 3 non fourni : livré
        assertEquals(30, KingdomCosts.price("gate"));
        assertEquals(8, KingdomCosts.count("rampart"));
        assertEquals(41, KingdomCosts.buyPrice(DefenseBlock.Kind.MAGE));
    }

    @Test
    public void multiplierAndVariantOverride() {
        BuildingCatalog.loadWith(JsonParser.parseString("""
                { "kingdomCostMultiplier": 1.5,
                  "buildings": { "archer_tower": { "variantCosts": { "fire": { "essence": 20 } } } } }
                """).getAsJsonObject());
        assertEquals(48, KingdomCosts.buyPrice(DefenseBlock.Kind.ARCHER));
        assertEquals("money:96 stone:48 essence:30", fmt(KingdomCosts.variantCost(DefenseBlock.Kind.ARCHER, "fire")));
        assertEquals("money:96 stone:48 essence:15", fmt(KingdomCosts.variantCost(DefenseBlock.Kind.ARCHER, "frost")));
    }
}
