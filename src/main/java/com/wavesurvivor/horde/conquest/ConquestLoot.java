package com.wavesurvivor.horde.conquest;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 2.2 — Butin de la Conquête (§7, §7 bis) : tables par palier (selon N) dans {@code config/wavesurvivor/conquest_loot.json}
 * (créé au premier lancement), remplissage des coffres des forteresses, et valeur en PR de ce qu'un joueur rapporte.
 * À la sortie, tout ce qui a été trouvé dedans est sacrifié : encaisser = 100 %, game over = 50 % (réglable). Le kit d'étendard ne rapporte rien.
 */
public final class ConquestLoot {

    private ConquestLoot() {}

    /** Coffre ordinaire, salle secrète, coffre bonus (chrono), coffre du gardien (sommet), récompense du prisonnier. */
    public enum Chest { NORMAL, SECRET, BONUS, GUARDIAN, PRISONER, BARREL }

    private record Entry(String item, int min, int max, int weight, double value, int enchant) {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static List<List<Entry>> tiers;
    private static int[] tierFrom;
    /** Valeur en PR par identifiant d'objet (tables + « values » du fichier). */
    private static Map<String, Double> values;
    private static long loadedAt = -1;

    private static Path file() { return FMLPaths.CONFIGDIR.get().resolve("wavesurvivor").resolve("conquest_loot.json"); }

    /** Palier de butin de la forteresse n (0 = bois / pierre … 3 = netherite). */
    public static int tier(int n) {
        load();
        int t = 0;
        for (int i = 0; i < tierFrom.length; i++) if (n >= tierFrom[i]) t = i;
        return Math.min(t, tiers.size() - 1);
    }

    // ─── Coffres ───

    /** Remplit un coffre (contenu remplacé) selon le palier de la forteresse n. */
    public static void fill(Container c, int n, Chest kind, Random rng) {
        load();
        c.clearContent();
        int t = tier(n);
        if (kind == Chest.BARREL) { barrel(c, t, rng); return; }
        int rolls = switch (kind) {
            case NORMAL -> 3 + t / 2 + rng.nextInt(2);
            case SECRET -> 5 + t / 2;
            case BONUS -> 4 + t / 2;
            case GUARDIAN -> 6 + t;
            case PRISONER, BARREL -> 1;
        };
        int tt = kind == Chest.NORMAL ? t : Math.min(tiers.size() - 1, t + 1);   // coffres spéciaux : palier au-dessus
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < rolls; i++) {
            ItemStack st = roll(tt, rng);
            if (!st.isEmpty()) out.add(st);
        }
        // Reliquaire scellé (relique au hasard) : petite chance dans les coffres, plus forte dans les coffres spéciaux
        // Reliquaire, fragments du Séraphin (grâce ou souillure au hasard), Plume du Phénix, Fiole de vie : % par sorte de coffre (éditeur)
        String camp = rng.nextBoolean() ? "grace" : "taint";
        if (rng.nextInt(100) < chance(kind, "reliquary")) out.add(stack("wavesurvivor:reliquaire_scelle", 1));
        if (rng.nextInt(100) < chance(kind, "shards")) out.add(stack("wavesurvivor:" + camp + "_shard", 1 + rng.nextInt(Math.max(1, chance(kind, "shardsMax")))));
        if (rng.nextInt(100) < chance(kind, "fragment")) out.add(stack("wavesurvivor:" + camp + "_fragment", 1));
        if (rng.nextInt(100) < chance(kind, "heart")) out.add(stack("wavesurvivor:" + camp + "_heart", 1));
        if (rng.nextInt(100) < chance(kind, "ankh")) out.add(stack("wavesurvivor:conquest_ankh", 1));
        if (rng.nextInt(100) < chance(kind, "vial")) out.add(stack("wavesurvivor:conquest_vial", 1));
        if (rng.nextInt(100) < chance(kind, "depths")) out.add(stack("wavesurvivor:depths_compass", 1));
        int size = c.getContainerSize();
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < size; i++) slots.add(i);
        java.util.Collections.shuffle(slots, rng);
        for (int i = 0; i < out.size() && i < size; i++) c.setItem(slots.get(i), out.get(i));
        c.setChanged();
    }

    // ─── Tonneaux du décor ───

    /** Vivres et consommables des tonneaux, par palier : {id, min, max, poids}. */
    private static final Object[][][] BARREL_FOOD = {
            {{"minecraft:bread", 1, 3, 8}, {"minecraft:apple", 1, 3, 6}, {"minecraft:baked_potato", 2, 4, 6}, {"minecraft:cooked_cod", 1, 3, 4},
                    {"minecraft:cooked_chicken", 1, 2, 4}, {"minecraft:arrow", 4, 10, 5}, {"minecraft:torch", 2, 6, 3}, {ConquestLoot.HEAL, 1, 1, 1},
                    {"minecraft:paper", 2, 5, 4}, {ConquestLoot.INK_BY_TIER, 1, 1, 3}},
            {{"minecraft:bread", 2, 4, 6}, {"minecraft:cooked_beef", 1, 3, 6}, {"minecraft:cooked_porkchop", 1, 3, 5}, {"minecraft:baked_potato", 2, 5, 4},
                    {"minecraft:arrow", 8, 16, 5}, {ConquestLoot.HEAL, 1, 1, 2}, {ConquestLoot.SWIFT, 1, 1, 1}, {"minecraft:golden_carrot", 1, 2, 2},
                    {"minecraft:paper", 2, 5, 4}, {ConquestLoot.INK_BY_TIER, 1, 1, 3}},
            {{"minecraft:cooked_beef", 2, 4, 6}, {"minecraft:golden_carrot", 1, 3, 5}, {"minecraft:pumpkin_pie", 1, 2, 4}, {"minecraft:arrow", 12, 24, 4},
                    {ConquestLoot.HEAL2, 1, 1, 2}, {ConquestLoot.STRENGTH, 1, 1, 1}, {"minecraft:golden_apple", 1, 1, 1},
                    {"minecraft:paper", 2, 5, 4}, {ConquestLoot.INK_BY_TIER, 1, 1, 3}},
            {{"minecraft:golden_carrot", 2, 4, 6}, {"minecraft:cooked_beef", 3, 6, 5}, {"minecraft:arrow", 16, 32, 4}, {ConquestLoot.HEAL2, 1, 2, 3},
                    {ConquestLoot.STRENGTH, 1, 1, 2}, {"minecraft:golden_apple", 1, 1, 2},
                    {"minecraft:paper", 2, 5, 4}, {ConquestLoot.INK_BY_TIER, 1, 1, 3}}};

    /** Encres d'Iron's, de la commune à la légendaire. */
    public static final String[] INKS = {"irons_spellbooks:common_ink", "irons_spellbooks:uncommon_ink", "irons_spellbooks:rare_ink",
            "irons_spellbooks:epic_ink", "irons_spellbooks:legendary_ink"};

    /** Ligne de table « encre selon le palier » : sa rareté est tirée dans {@link #INK_ODDS} (poche d'encre sans Iron's). */
    public static final String INK_BY_TIER = "wavesurvivor:ink_by_tier";

    /** Chances (%) commune / peu commune / rare / épique / légendaire, par palier (chaque ligne fait 100). */
    public static final int[][] INK_ODDS = {{65, 25, 8, 2, 0}, {50, 27, 15, 6, 2}, {35, 30, 20, 11, 4}, {20, 28, 28, 16, 8}};

    /** Une encre d'Iron's tirée selon le palier t (poche d'encre si le mod est absent). */
    public static ItemStack inkFor(int t, Random rng, int n) {
        int[] odds = INK_ODDS[Math.max(0, Math.min(t, INK_ODDS.length - 1))];
        int r = rng.nextInt(100), k = 0;
        for (int i = 0; i < odds.length; i++) { r -= odds[i]; if (r < 0) { k = i; break; } }
        ItemStack ink = stack(INKS[k], n);
        return ink.isEmpty() ? stack("minecraft:ink_sac", n) : ink;
    }

    /** Chance (%) qu'un tonneau contienne une pièce d'équipement de la table du palier. */
    private static final int BARREL_GEAR = 8;

    /** Un tonneau : 1 à 2 vivres ou consommables, rarement une arme ou une pièce d'armure. */
    private static void barrel(Container c, int t, Random rng) {
        Object[][] table = barrelTable(t);
        List<ItemStack> out = new ArrayList<>();
        int n = 1 + (rng.nextInt(100) < barrelInt("secondChance", 50) ? 1 : 0);
        int total = 0;
        for (Object[] e : table) total += Math.max(0, (int) e[3]);
        for (int i = 0; i < n && total > 0; i++) {
            int r = rng.nextInt(total);
            for (Object[] e : table) {
                r -= Math.max(0, (int) e[3]);
                if (r >= 0) continue;
                int min = Math.max(1, (int) e[1]), max = Math.max(min, (int) e[2]);
                int qty = min + rng.nextInt(max - min + 1);
                ItemStack st = INK_BY_TIER.equals(e[0]) ? inkFor(t, rng, qty) : stack((String) e[0], qty);
                if (!st.isEmpty()) out.add(st);
                break;
            }
        }
        // 2.2 — Pas de nourriture tirée ? Chance d'en ajouter une (tirée parmi les vivres de la table), pour ne jamais finir affamé
        boolean fed = false;
        for (ItemStack s : out) if (s.isEdible()) { fed = true; break; }
        if (!fed && rng.nextInt(100) < barrelInt("foodChance", 70)) {
            List<Object[]> food = new ArrayList<>();
            int ft = 0;
            for (Object[] e : table) {
                if (INK_BY_TIER.equals(e[0])) continue;
                ItemStack probe = stack((String) e[0], 1);
                if (probe.isEmpty() || !probe.isEdible()) continue;
                food.add(e);
                ft += Math.max(1, (int) e[3]);
            }
            if (food.isEmpty()) out.add(stack("minecraft:bread", 2 + rng.nextInt(2)));
            else {
                int r = rng.nextInt(ft);
                for (Object[] e : food) {
                    r -= Math.max(1, (int) e[3]);
                    if (r >= 0) continue;
                    int min = Math.max(1, (int) e[1]), max = Math.max(min, (int) e[2]);
                    out.add(stack((String) e[0], min + rng.nextInt(max - min + 1)));
                    break;
                }
            }
        }
        if (rng.nextInt(100) < barrelInt("shardChance", 8)) out.add(stack("wavesurvivor:" + (rng.nextBoolean() ? "grace" : "taint") + "_shard", 1));   // éclat du Séraphin
        if (!out.isEmpty() && rng.nextInt(100) < barrelInt("breachChance", 5)) out.add(stack("wavesurvivor:conquest_breach_charge", 1));   // 2.2 : Charge de brèche (passages secrets)
        // (papier et encre : désormais des lignes de la table de chaque palier ; ancien réglage « writingChance » encore lu)
        if (rng.nextInt(100) < barrelInt("writingChance", 0)) {
            out.add(stack("minecraft:paper", 2 + rng.nextInt(4)));
            out.add(inkFor(t, rng, 1));
        }
        if (rng.nextInt(100) < barrelInt("gearChance", BARREL_GEAR)) {   // équipement : tiré dans la table du palier, armes et armures seulement
            List<Entry> gear = new ArrayList<>();
            for (Entry e : tiers.get(Math.max(0, Math.min(t, tiers.size() - 1))))
                if (e.item.matches(".*(sword|axe|bow|crossbow|shield|helmet|chestplate|leggings|boots)$")) gear.add(e);
            if (!gear.isEmpty()) {
                Entry e = gear.get(rng.nextInt(gear.size()));
                ItemStack st = stack(e.item, 1);   // stack() : fiole d'alchimie complète
                if (!st.isEmpty()) out.add(st);   // sans enchantement : moins bon qu'en coffre
            }
        }
        int size = c.getContainerSize();
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < size; i++) slots.add(i);
        java.util.Collections.shuffle(slots, rng);
        for (int i = 0; i < out.size() && i < size; i++) c.setItem(slots.get(i), out.get(i));
        c.setChanged();
    }

    // ─── Réglages de l'éditeur (Conquête › Butin) : tonneaux, chances des coffres ───

    /** Table des tonneaux du palier t : celle de l'éditeur si elle existe, sinon celle d'origine. {id, min, max, poids}. */
    private static Object[][] barrelTable(int t) {
        JsonObject b = ConquestRules.cfg().barrels;
        if (b != null && b.has("tiers") && b.get("tiers").isJsonArray() && b.getAsJsonArray("tiers").size() > 0) {
            JsonArray ts = b.getAsJsonArray("tiers");
            JsonObject tier = ts.get(Math.max(0, Math.min(t, ts.size() - 1))).getAsJsonObject();
            List<Object[]> rows = new ArrayList<>();
            for (JsonElement el : tier.has("items") ? tier.getAsJsonArray("items") : new JsonArray()) {
                JsonObject o = el.getAsJsonObject();
                if (!o.has("item")) continue;
                rows.add(new Object[]{o.get("item").getAsString(), o.has("min") ? o.get("min").getAsInt() : 1,
                        o.has("max") ? o.get("max").getAsInt() : 1, o.has("weight") ? o.get("weight").getAsInt() : 1});
            }
            return rows.toArray(new Object[0][]);
        }
        return BARREL_FOOD[Math.max(0, Math.min(t, BARREL_FOOD.length - 1))];
    }

    private static int barrelInt(String key, int def) {
        JsonObject b = ConquestRules.cfg().barrels;
        return b != null && b.has(key) ? b.get(key).getAsInt() : def;
    }

    /** Sortes de coffre réglables et leurs chances d'origine : reliquary, shards, shardsMax, fragment, heart, ankh, vial, depths (Boussole des profondeurs). */
    public static final String[] CHEST_KINDS = {"normal", "bonus", "secret", "guardian"};
    public static final String[] CHANCE_KEYS = {"reliquary", "shards", "shardsMax", "fragment", "heart", "ankh", "vial", "depths"};
    private static final int[][] CHANCE_DEFAULTS = {
            {3, 30, 2, 4, 0, 0, 0, 3},      // normal
            {5, 50, 3, 15, 0, 0, 0, 6},     // bonus
            {10, 50, 3, 15, 0, 0, 0, 6},    // secret
            {13, 80, 4, 35, 5, 50, 35, 15}}; // gardien

    public static int chanceDefault(String kind, String key) {
        int k = java.util.Arrays.asList(CHEST_KINDS).indexOf(kind), c = java.util.Arrays.asList(CHANCE_KEYS).indexOf(key);
        return k < 0 || c < 0 ? 0 : CHANCE_DEFAULTS[k][c];
    }

    private static int chance(Chest kind, String key) {
        String k = switch (kind) {
            case NORMAL -> "normal";
            case BONUS -> "bonus";
            case SECRET -> "secret";
            case GUARDIAN -> "guardian";
            default -> null;
        };
        if (k == null) return 0;
        JsonObject all = ConquestRules.cfg().chestChances;
        JsonObject o = all != null && all.has(k) && all.get(k).isJsonObject() ? all.getAsJsonObject(k) : null;
        return o != null && o.has(key) ? o.get(key).getAsInt() : chanceDefault(k, key);
    }

    /** Tonneaux d'origine, écrits comme dans l'éditeur (bouton « Personnaliser »). */
    public static JsonObject barrelDefaults() {
        JsonObject b = new JsonObject();
        JsonArray ts = new JsonArray();
        for (Object[][] table : BARREL_FOOD) {
            JsonObject t = new JsonObject();
            JsonArray items = new JsonArray();
            for (Object[] e : table) {
                JsonObject o = new JsonObject();
                o.addProperty("item", (String) e[0]);
                o.addProperty("min", (int) e[1]);
                o.addProperty("max", (int) e[2]);
                o.addProperty("weight", (int) e[3]);
                items.add(o);
            }
            t.add("items", items);
            ts.add(t);
        }
        b.add("tiers", ts);
        b.addProperty("secondChance", 50);
        b.addProperty("foodChance", 70);
        b.addProperty("shardChance", 8);
        b.addProperty("breachChance", 5);
        b.addProperty("writingChance", 0);
        b.addProperty("gearChance", BARREL_GEAR);
        return b;
    }

    // ─── Boutiques des marchands ───

    /** Article d'origine : {rôle, objet, quantité, prix, palier min (1 = dès le départ), palier max (0 = sans limite)}. */
    private static final Object[][] SHOP_DEFAULTS = {
            {"quartermaster", "minecraft:bread", 6, 2, 1, 0}, {"quartermaster", "minecraft:cooked_beef", 6, 3, 1, 0},
            {"quartermaster", "wavesurvivor:fusion_catalyst", 1, 18, 1, 0},   // 2.2 : Astrolabe de fusion
            {"quartermaster", "minecraft:golden_carrot", 4, 4, 1, 0}, {"quartermaster", "minecraft:arrow", 24, 2, 1, 0},
            {"quartermaster", "minecraft:potion{Potion:\"minecraft:healing\"}", 1, 3, 1, 2},
            {"quartermaster", "minecraft:potion{Potion:\"minecraft:strong_healing\"}", 1, 5, 3, 0},
            {"quartermaster", "minecraft:potion{Potion:\"minecraft:swiftness\"}", 1, 3, 1, 0},
            {"quartermaster", "minecraft:potion{Potion:\"minecraft:strength\"}", 1, 5, 1, 0},
            {"quartermaster", "minecraft:potion{Potion:\"minecraft:fire_resistance\"}", 1, 4, 1, 0},
            {"quartermaster", "minecraft:golden_apple", 1, 8, 1, 0}, {"quartermaster", "minecraft:ender_pearl", 2, 6, 1, 0},
            {"quartermaster", "minecraft:lapis_lazuli", 8, 3, 1, 0}, {"quartermaster", "wavesurvivor:bandage", 3, 4, 1, 0},
            {"quartermaster", "minecraft:paper", 6, 2, 1, 0},
            {"armorer", "minecraft:shield", 1, 4, 1, 0},
            {"mystic", "wavesurvivor:conquest_ankh", 1, 15, 1, 0}, {"mystic", "wavesurvivor:conquest_vial", 1, 12, 1, 0},
            {"mystic", "wavesurvivor:conquest_breach_charge", 1, 5, 1, 0}, {"mystic", "wavesurvivor:loot_compass", 1, 6, 1, 0}, {"mystic", "wavesurvivor:depths_compass", 1, 10, 1, 0}, {"mystic", "wavesurvivor:conquest_rally_banner", 1, 6, 1, 0},
            {"mystic", "wavesurvivor:relance_benediction", 1, 10, 1, 0}, {"mystic", "wavesurvivor:reliquaire_scelle", 1, 35, 1, 0},
            {"mystic", "wavesurvivor:grace_shard", 3, 8, 1, 0}, {"mystic", "wavesurvivor:taint_shard", 3, 8, 1, 0},
            {"mystic", "wavesurvivor:grace_fragment", 1, 18, 3, 0}, {"mystic", "wavesurvivor:taint_fragment", 1, 18, 3, 0}};

    public static final String[] SHOP_ROLES = {"quartermaster", "armorer", "mystic"};

    /** Boutique d'origine d'un marchand, écrite comme dans l'éditeur. */
    public static JsonObject shopDefaults(String role) {
        JsonObject s = new JsonObject();
        JsonArray items = new JsonArray();
        for (Object[] e : SHOP_DEFAULTS) {
            if (!role.equals(e[0])) continue;
            JsonObject o = new JsonObject();
            o.addProperty("item", (String) e[1]);
            o.addProperty("count", (int) e[2]);
            o.addProperty("price", (int) e[3]);
            o.addProperty("minTier", (int) e[4]);
            o.addProperty("maxTier", (int) e[5]);
            items.add(o);
        }
        s.add("items", items);
        if ("armorer".equals(role)) { s.addProperty("autoGear", true); s.addProperty("gearPrice", 2.5); }
        if ("mystic".equals(role)) s.addProperty("scrolls", 3);
        return s;
    }

    /** Boutique d'un marchand pour ce palier (0 = premier) : celle de l'éditeur, sinon d'origine. */
    public static JsonObject shop(String role) {
        JsonObject all = ConquestRules.cfg().shops;
        if (all != null && all.has(role) && all.get(role).isJsonObject()) return all.getAsJsonObject(role);
        return shopDefaults(role);
    }

    /** Pièce d'un type précis (« helmet », « leggings », « sword »…) de la table du palier t (ou d'un palier en dessous), ou vide. */
    public static ItemStack gearOf(int t, String suffix, Random rng) {
        load();
        for (int tt = Math.max(0, Math.min(t, tiers.size() - 1)); tt >= 0; tt--) {
            List<Entry> ok = new ArrayList<>();
            for (Entry e : tiers.get(tt)) if (e.item.endsWith("_" + suffix) || e.item.endsWith(":" + suffix)) ok.add(e);
            if (ok.isEmpty()) continue;
            Entry e = ok.get(rng.nextInt(ok.size()));
            ItemStack st = stack(e.item, 1);   // stack() : fiole d'alchimie complète
            if (st.isEmpty()) continue;
            if (e.enchant > 0 && st.isEnchantable()) st = EnchantmentHelper.enchantItem(net.minecraft.util.RandomSource.create(rng.nextLong()), st, e.enchant, false);
            return st;
        }
        return ItemStack.EMPTY;
    }

    /** Une arme ou une pièce d'armure de la table du palier t (enchantement de la table compris), ou vide. */
    public static ItemStack gear(int t, Random rng) {
        load();
        List<Entry> gear = new ArrayList<>();
        for (Entry e : tiers.get(Math.max(0, Math.min(t, tiers.size() - 1))))
            if (e.item.matches(".*(sword|axe|bow|crossbow|helmet|chestplate|leggings|boots)$")) gear.add(e);
        if (gear.isEmpty()) return ItemStack.EMPTY;
        Entry e = gear.get(rng.nextInt(gear.size()));
        ItemStack st = stack(e.item, 1);   // stack() : fiole d'alchimie complète
        if (!st.isEmpty() && e.enchant > 0 && st.isEnchantable()) st = EnchantmentHelper.enchantItem(net.minecraft.util.RandomSource.create(rng.nextLong()), st, e.enchant, false);
        return st;
    }

    /** Un objet tiré au poids dans le palier t (vide si la table est vide ou l'objet introuvable : mod absent). */
    public static ItemStack roll(int t, Random rng) {
        load();
        List<Entry> l = tiers.get(Math.max(0, Math.min(t, tiers.size() - 1)));
        int total = 0;
        for (Entry e : l) total += Math.max(0, e.weight);
        if (total <= 0) return ItemStack.EMPTY;
        int r = rng.nextInt(total), acc = 0;
        for (Entry e : l) {
            acc += Math.max(0, e.weight);
            if (r >= acc) continue;
            int n = e.min + (e.max > e.min ? rng.nextInt(e.max - e.min + 1) : 0);
            ItemStack st = stack(e.item, Math.max(1, n));
            if (st.isEmpty()) return st;
            if (e.enchant > 0 && st.isEnchantable() && !st.isEnchanted()) st = EnchantmentHelper.enchantItem(net.minecraft.util.RandomSource.create(rng.nextLong()), st, e.enchant, false);
            return st;
        }
        return ItemStack.EMPTY;
    }

    public static ItemStack stack(String id, int n) {
        // Fiole d'alchimie : sans ses données (effet, niveau), elle n'a ni nom ni effet → une fiole du Kingdom au hasard
        if ("wavesurvivor:alchemy_flask".equals(id)) {
            ItemStack f = com.wavesurvivor.horde.kingdom.KingdomAlchemy.conquestFlask(java.util.concurrent.ThreadLocalRandom.current().nextInt(5));
            f.setCount(Math.max(1, Math.min(n, f.getMaxStackSize())));
            return f;
        }
        return com.wavesurvivor.horde.loot.LootItems.resolve(id, n);
    }

    // ─── Valeur en PR ───

    /** Valeur en PR d'une pile (0 pour le kit d'étendard). */
    public static double value(ItemStack st) {
        if (st == null || st.isEmpty()) return 0;
        if (st.hasTag() && st.getTag().getBoolean(ConquestBanner.KIT_TAG)) return 0;
        load();
        String id = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
        Double v = values.get(id);
        double each = v != null ? v : auto(st);
        int lv = 0;
        for (var e : EnchantmentHelper.getEnchantments(st).values()) lv += e;
        each += lv * 0.5;
        return each * st.getCount();
    }

    /** Valeur par défaut d'un objet absent des tables : outils, armes et armures selon le matériau, reliques. */
    private static double auto(ItemStack st) {
        var it = st.getItem();
        if (it instanceof NemesisItem ni && ni.kind() == NemesisItem.Kind.SCRAP) return Math.max(0, ConquestRules.cfg().nemesisScrapPr);   // 2.2
        if (it instanceof com.wavesurvivor.item.LegendaryRelicItem) return 60;
        if (it instanceof com.wavesurvivor.item.RelicItem) return 20;
        if (it instanceof TieredItem ti && ti.getTier() instanceof Tiers tr) {
            return switch (tr) {
                case WOOD, STONE, GOLD -> 1;
                case IRON -> 3;
                case DIAMOND -> 8;
                case NETHERITE -> 20;
                default -> 0;
            };
        }
        if (it instanceof ArmorItem ai && ai.getMaterial() instanceof ArmorMaterials m) {
            return switch (m) {
                case LEATHER, TURTLE -> 1;
                case CHAIN, GOLD -> 2;
                case IRON -> 3;
                case DIAMOND -> 8;
                case NETHERITE -> 20;
                default -> 0;
            };
        }
        return 0;
    }

    /** Tout ce que le joueur rapporte : inventaire, curseur, Curios, reliques équipées sans Curios. */
    public static List<ItemStack> carried(ServerPlayer p) {
        List<ItemStack> out = new ArrayList<>();
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (!inv.getItem(i).isEmpty()) out.add(inv.getItem(i));
        if (!p.containerMenu.getCarried().isEmpty()) out.add(p.containerMenu.getCarried());
        out.addAll(ConquestStash.curiosStacks(p));
        out.addAll(com.wavesurvivor.item.RelicEquip.list(p));
        out.addAll(ConquestCampChest.contents(p));   // coffre du camp : compte dans le butin
        return out;
    }

    /** Valeur actuelle du butin d'un joueur, en PR (HUD, carte, joueur de dés). */
    public static int worth(ServerPlayer p) {
        double v = 0;
        for (ItemStack st : carried(p)) v += value(st);
        return (int) Math.floor(v * prRatio());
    }

    /** 2.2 — Part de la valeur du butin convertie en PR (1/3 par défaut : on en gagnait beaucoup trop). */
    static double prRatio() { return Math.max(0, ConquestRules.cfg().lootPrRatio); }

    /**
     * Sacrifice à la sortie : la valeur du butin × {@code percent} % devient des PR (avant que l'inventaire d'origine soit rendu).
     * @return les PR gagnés.
     */
    public static int payout(ServerPlayer p, int percent) {
        int items = 0;
        double v = 0, ratio = prRatio();
        for (ItemStack st : carried(p)) {
            double x = value(st) * ratio;
            if (x <= 0) continue;
            v += x;
            items += st.getCount();
        }
        // Bonus de fin (trophées, événements) : payés au même taux que le butin
        // Reliques : Fortune 3 (+10 %), Trophée du Titan (PR par boss vaincu = forteresses conquises)
        double mult = ConquestBonus.prMult() * com.wavesurvivor.item.RelicSets.prMultiplier(p)
                * com.wavesurvivor.horde.difficulty.HordeDifficulty.rewardMultiplier(),   // Difficile / Cauchemar : plus de PR
                flat = ConquestBonus.flat(p.getUUID()) + com.wavesurvivor.item.RiftRelics.trophyPrFor(p, ConquestManager.conquered());
        int pr = (int) Math.max(0, Math.floor((v * mult + flat) * Math.max(0, percent) / 100.0));
        if (pr > 0) {
            com.wavesurvivor.horde.renaissance.RenaissanceStore.addPoints(p, pr);
            p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 0.8f);
        }
        if (mult != 1.0 || flat != 0) p.sendSystemMessage(WSLang.c("conquest.payout_bonus", String.format(java.util.Locale.ROOT, "%.2f", mult), (int) Math.round(flat)));
        p.sendSystemMessage(WSLang.c("conquest.payout", items, (int) Math.floor(v), percent, pr));
        WaveSurvivorMod.LOGGER.info("[Conquête] {} : butin {} PR × {} % = {} PR.", p.getGameProfile().getName(), (int) v, percent, pr);
        return pr;
    }

    // ─── Fichier ───

    private static JsonObject lastOverride;

    private static void load() {
        // Tables propres à la horde (onglet Conquête › Butin de l'éditeur) : elles remplacent le fichier
        JsonObject ov = ConquestRules.cfg().loot;
        if (ov != null && ov.has("tiers") && ov.get("tiers").isJsonArray() && ov.getAsJsonArray("tiers").size() > 0) {
            if (ov != lastOverride || tiers == null) {
                parse(ov);
                lastOverride = ov;
            }
            return;
        }
        if (lastOverride != null) {
            lastOverride = null;
            tiers = null;
        }
        long now = System.currentTimeMillis();
        if (tiers != null && now - loadedAt < 10_000) return;   // relu au plus toutes les 10 s (modifications prises en compte en cours de partie)
        loadedAt = now;
        Path f = file();
        JsonObject root;
        try {
            if (!Files.exists(f)) {
                Files.createDirectories(f.getParent());
                Files.writeString(f, GSON.toJson(defaults()), StandardCharsets.UTF_8);
            }
            root = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            WaveSurvivorMod.LOGGER.error("[Conquête] conquest_loot.json illisible ({}) : tables par défaut.", e.toString());
            root = defaults();
        }
        parse(root);
    }

    private static void parse(JsonObject root) {
        List<List<Entry>> ts = new ArrayList<>();
        Map<String, Double> vals = new HashMap<>();
        JsonArray arr = root.has("tiers") ? root.getAsJsonArray("tiers") : new JsonArray();
        List<Integer> from = new ArrayList<>();
        for (JsonElement te : arr) {
            JsonObject t = te.getAsJsonObject();
            from.add(t.has("from") ? t.get("from").getAsInt() : 1);
            List<Entry> l = new ArrayList<>();
            for (JsonElement ee : t.has("items") ? t.getAsJsonArray("items") : new JsonArray()) {
                JsonObject e = ee.getAsJsonObject();
                String item = e.get("item").getAsString();
                Entry en = new Entry(item, e.has("min") ? e.get("min").getAsInt() : 1, e.has("max") ? e.get("max").getAsInt() : 1,
                        e.has("weight") ? e.get("weight").getAsInt() : 1, e.has("value") ? e.get("value").getAsDouble() : 0,
                        e.has("enchant") ? e.get("enchant").getAsInt() : 0);
                l.add(en);
                String base = item.contains("{") ? item.substring(0, item.indexOf('{')) : item;
                vals.putIfAbsent(base, en.value);
            }
            ts.add(l);
        }
        if (ts.isEmpty()) {   // fichier vide ou cassé : tables par défaut
            if (root.has("tiers")) WaveSurvivorMod.LOGGER.warn("[Conquête] conquest_loot.json : aucun palier, tables par défaut.");
            parse(defaults());
            return;
        }
        if (root.has("values")) for (var e : root.getAsJsonObject("values").entrySet()) vals.put(e.getKey(), e.getValue().getAsDouble());
        tiers = ts;
        tierFrom = from.stream().mapToInt(Integer::intValue).toArray();
        values = vals;
    }

    // ─── Tables par défaut ───

    private static JsonObject e(String item, int min, int max, int weight, double value, int enchant) {
        JsonObject o = new JsonObject();
        o.addProperty("item", item);
        if (min != 1) o.addProperty("min", min);
        if (max != 1) o.addProperty("max", max);
        o.addProperty("weight", weight);
        o.addProperty("value", value);
        if (enchant > 0) o.addProperty("enchant", enchant);
        return o;
    }

    private static JsonObject tierObj(int from, JsonObject... items) {
        JsonObject t = new JsonObject();
        t.addProperty("from", from);
        JsonArray a = new JsonArray();
        for (JsonObject o : items) a.add(o);
        t.add("items", a);
        return t;
    }

    private static final String HEAL = "minecraft:potion{Potion:\"minecraft:healing\"}";
    private static final String HEAL2 = "minecraft:potion{Potion:\"minecraft:strong_healing\"}";
    private static final String STRENGTH = "minecraft:potion{Potion:\"minecraft:strength\"}";
    private static final String SWIFT = "minecraft:potion{Potion:\"minecraft:swiftness\"}";

    /** Tables par défaut (aussi le point de départ de l'onglet Butin de l'éditeur). */
    public static JsonObject defaultsJson() { return defaults(); }

    private static JsonObject defaults() {
        JsonObject root = new JsonObject();
        root.addProperty("_comment", "Conquest loot: one table per tier (from = first fortress number). value = PR per item when sacrificed at exit. "
                + "enchant = enchanting level (0 = none). Items from missing mods are skipped. 'values' = PR of items found outside the tables.");
        JsonArray tiers = new JsonArray();
        tiers.add(tierObj(1,
                e("minecraft:stone_sword", 1, 1, 10, 1, 0), e("minecraft:stone_axe", 1, 1, 6, 1, 0), e("minecraft:bow", 1, 1, 5, 2, 0),
                e("minecraft:arrow", 8, 16, 8, 0.1, 0), e("minecraft:shield", 1, 1, 4, 1, 0),
                e("minecraft:leather_helmet", 1, 1, 4, 1, 0), e("minecraft:leather_chestplate", 1, 1, 4, 1, 0),
                e("minecraft:leather_leggings", 1, 1, 4, 1, 0), e("minecraft:leather_boots", 1, 1, 4, 1, 0),
                e("minecraft:chainmail_helmet", 1, 1, 2, 2, 0), e("minecraft:chainmail_chestplate", 1, 1, 2, 2, 0),
                e("minecraft:bread", 2, 4, 8, 0.2, 0), e("minecraft:cooked_beef", 2, 4, 6, 0.3, 0), e("minecraft:golden_apple", 1, 1, 1, 4, 0),
                e(HEAL, 1, 1, 3, 1, 0), e("wavesurvivor:blessed_bread", 1, 2, 2, 1, 0),
                e("wavesurvivor:conquest_seal", 2, 5, 8, 1, 0), e("wavesurvivor:conquest_breach_charge", 1, 1, 6, 2, 0),
                e("wavesurvivor:conquest_rally_banner", 1, 1, 2, 2, 0), e("wavesurvivor:conquest_ankh", 1, 1, 1, 6, 0),
                e("wavesurvivor:elixir_force", 1, 1, 1, 3, 0)));
        tiers.add(tierObj(4,
                e("minecraft:iron_sword", 1, 1, 8, 3, 0), e("minecraft:iron_axe", 1, 1, 5, 3, 0), e("minecraft:crossbow", 1, 1, 3, 3, 0),
                e("minecraft:bow", 1, 1, 4, 2, 0), e("minecraft:arrow", 16, 24, 6, 0.1, 0), e("minecraft:shield", 1, 1, 3, 1, 0),
                e("minecraft:iron_helmet", 1, 1, 4, 3, 0), e("minecraft:iron_chestplate", 1, 1, 3, 3, 0),
                e("minecraft:iron_leggings", 1, 1, 3, 3, 0), e("minecraft:iron_boots", 1, 1, 4, 3, 0),
                e("minecraft:cooked_beef", 3, 6, 6, 0.3, 0), e("minecraft:golden_apple", 1, 2, 2, 4, 0), e("minecraft:ender_pearl", 1, 2, 1, 2, 0),
                e(HEAL, 1, 2, 4, 1, 0), e(STRENGTH, 1, 1, 2, 2, 0), e(SWIFT, 1, 1, 2, 1, 0),
                e("wavesurvivor:conquest_seal", 3, 8, 8, 1, 0), e("wavesurvivor:conquest_breach_charge", 1, 1, 6, 2, 0),
                e("wavesurvivor:conquest_rally_banner", 1, 1, 2, 2, 0), e("wavesurvivor:conquest_ankh", 1, 1, 2, 6, 0),
                e("wavesurvivor:elixir_force", 1, 1, 2, 3, 0), e("wavesurvivor:elixir_resistance", 1, 1, 2, 3, 0),
                e("wavesurvivor:pierre_rappel", 1, 1, 2, 2, 0), e("wavesurvivor:lanterne_vigie", 1, 1, 2, 2, 0),
                e("wavesurvivor:relance_benediction", 1, 1, 2, 4, 0), e("wavesurvivor:alchemy_flask", 1, 2, 2, 2, 0)));
        tiers.add(tierObj(9,
                e("minecraft:diamond_sword", 1, 1, 6, 8, 10), e("minecraft:diamond_axe", 1, 1, 3, 8, 10),
                e("minecraft:diamond_helmet", 1, 1, 3, 8, 10), e("minecraft:diamond_chestplate", 1, 1, 2, 8, 10),
                e("minecraft:diamond_leggings", 1, 1, 2, 8, 10), e("minecraft:diamond_boots", 1, 1, 3, 8, 10),
                e("minecraft:iron_sword", 1, 1, 4, 3, 20), e("minecraft:bow", 1, 1, 3, 2, 20), e("minecraft:crossbow", 1, 1, 2, 3, 20),
                e("minecraft:arrow", 16, 32, 4, 0.1, 0), e("minecraft:golden_apple", 1, 2, 3, 4, 0), e("minecraft:ender_pearl", 1, 3, 2, 2, 0),
                e(HEAL2, 1, 2, 4, 2, 0), e(STRENGTH, 1, 2, 2, 2, 0),
                e("wavesurvivor:conquest_seal", 5, 12, 8, 1, 0), e("wavesurvivor:conquest_breach_charge", 1, 2, 6, 2, 0),
                e("wavesurvivor:conquest_rally_banner", 1, 1, 2, 2, 0), e("wavesurvivor:conquest_ankh", 1, 1, 3, 6, 0),
                e("wavesurvivor:relance_benediction", 1, 1, 3, 4, 0), e("wavesurvivor:reliquaire_scelle", 1, 1, 2, 15, 0),
                e("wavesurvivor:elixir_force", 1, 1, 2, 3, 0), e("wavesurvivor:elixir_resistance", 1, 1, 2, 3, 0)));
        tiers.add(tierObj(16,
                e("minecraft:netherite_sword", 1, 1, 4, 20, 25), e("minecraft:netherite_axe", 1, 1, 2, 20, 25),
                e("minecraft:netherite_helmet", 1, 1, 2, 20, 25), e("minecraft:netherite_chestplate", 1, 1, 1, 20, 25),
                e("minecraft:netherite_leggings", 1, 1, 1, 20, 25), e("minecraft:netherite_boots", 1, 1, 2, 20, 25),
                e("minecraft:diamond_sword", 1, 1, 4, 8, 30), e("minecraft:diamond_chestplate", 1, 1, 3, 8, 30), e("minecraft:bow", 1, 1, 3, 2, 30),
                e("minecraft:enchanted_golden_apple", 1, 1, 1, 15, 0), e("minecraft:golden_apple", 2, 3, 3, 4, 0), e("minecraft:totem_of_undying", 1, 1, 1, 10, 0),
                e(HEAL2, 2, 3, 4, 2, 0),
                e("wavesurvivor:conquest_seal", 8, 16, 8, 1, 0), e("wavesurvivor:conquest_breach_charge", 1, 2, 6, 2, 0),
                e("wavesurvivor:conquest_ankh", 1, 1, 3, 6, 0), e("wavesurvivor:relance_benediction", 1, 2, 3, 4, 0),
                e("wavesurvivor:reliquaire_scelle", 1, 1, 3, 15, 0)));
        root.add("tiers", tiers);
        JsonObject vals = new JsonObject();
        vals.addProperty("wavesurvivor:conquest_vial", 10);
        vals.addProperty("wavesurvivor:conquest_guardian_key", 0);
        vals.addProperty("minecraft:diamond", 6);
        vals.addProperty("minecraft:emerald", 2);
        vals.addProperty("minecraft:gold_ingot", 1);
        vals.addProperty("minecraft:iron_ingot", 0.5);
        root.add("values", vals);
        return root;
    }
}
