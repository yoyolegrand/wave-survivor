package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.config.model.HordeConfigMultiData;
import com.wavesurvivor.horde.conquest.gen.FortressGen;
import com.wavesurvivor.horde.model.BossWave;
import com.wavesurvivor.horde.model.HordeEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 2.2 — Règles chiffrées de la Conquête (§3.3, §3.4) : réglages de la horde « conquest » (ou valeurs par défaut), budget de menace,
 * multiplicateur d'équipe, coût des monstres, pool de monstres et de boss, montée des PV et dégâts avec N.
 */
public final class ConquestRules {

    private ConquestRules() {}

    /** Horde « conquest » qui a ouvert la partie (null avec /ws conquest start sans autel). */
    static HordeConfigMultiData horde;

    public static HordeConfigMultiData.ConquestSettings cfg() {
        return horde != null && horde.configData != null ? horde.configData.conquest() : new HordeConfigMultiData.ConquestSettings();
    }

    // ─── Budget ───

    /** Multiplicateur d'équipe : ×1 seul, ×1,6 à deux, ×2,1 à trois, puis + 0,4 par joueur. */
    public static double teamMult(int players) {
        var c = cfg();
        if (players <= 1) return 1.0;
        if (players == 2) return c.teamDuo;
        return c.teamTrio + Math.max(0, players - 3) * c.teamExtra;
    }

    /** Budget de menace de l'étage k (0 = premier) de la forteresse n. */
    public static double budget(int n, int k, int players) {
        var c = cfg();
        return c.budgetBase * Math.pow(1 + c.budgetGrowth, Math.max(0, n - 1)) * (1 + k * c.floorGrowth) * teamMult(players);
    }

    /** « Vague » équivalente (tirage des bénédictions, minWave / maxWave des monstres de la horde). */
    public static int virtualWave(int n, int k) { return Math.min(60, 3 * n + k); }

    /** Coût d'un monstre : d'après ses PV et ses dégâts (un zombie ordinaire = 1). */
    public static int cost(HordeEntity t) {
        if (t.conquestCost > 0) return t.conquestCost;   // coût réglé dans l'éditeur (onglet Conquête › Monstres)
        double c = Math.max(1, t.maxHealth) / 20.0 * (1 + Math.max(0, t.attackDamage) / 6.0);
        return Math.max(1, (int) Math.round(c));
    }

    // ─── Objectifs ───

    /** Objectifs tirés au poids pour chaque étage (réglages de la horde). */
    public static List<FortressGen.Objective> objectives(int floors, Random rng) {
        var c = cfg();
        FortressGen.Objective[] o = {FortressGen.Objective.CLEAR, FortressGen.Objective.ALTAR, FortressGen.Objective.PRISONER,
                FortressGen.Objective.ELITE, FortressGen.Objective.TRAP, FortressGen.Objective.TIMED};
        int[] w = {c.weightClear, c.weightAltar, c.weightPrisoner, c.weightElite, c.weightTrap, c.weightTimed};
        int total = 0;
        for (int x : w) total += Math.max(0, x);
        List<FortressGen.Objective> out = new ArrayList<>();
        for (int k = 0; k < floors; k++) {
            if (total <= 0) { out.add(FortressGen.Objective.CLEAR); continue; }
            int r = rng.nextInt(total), acc = 0;
            FortressGen.Objective pick = FortressGen.Objective.CLEAR;
            for (int i = 0; i < o.length; i++) {
                acc += Math.max(0, w[i]);
                if (r < acc) { pick = o[i]; break; }
            }
            out.add(pick);
        }
        return out;
    }

    // ─── Monstres ───

    /** Monstres possibles pour la « vague » donnée : ceux de la horde, sinon une liste vanilla par défaut. */
    public static List<HordeEntity> pool(int vwave) {
        List<HordeEntity> src = horde != null && horde.configData != null && horde.configData.hordeEntities != null
                && !horde.configData.hordeEntities.isEmpty() ? horde.configData.hordeEntities : DEFAULTS;
        List<HordeEntity> out = new ArrayList<>();
        String theme = currentTheme();
        for (HordeEntity t : src) {
            if (t == null || t.entityType == null || !installed(t.entityType)) continue;
            if (!inTheme(t.conquestThemes, theme)) continue;
            if (t.minWave > 0 && vwave < t.minWave) continue;
            if (t.maxWave > 0 && vwave > t.maxWave) continue;
            out.add(t);
        }
        if (out.isEmpty()) for (HordeEntity t : src) if (t != null && t.entityType != null && installed(t.entityType)) out.add(t);
        return out.isEmpty() ? DEFAULTS : out;
    }

    /** 2.2 — Modèle de monstre (type + nom) parmi ceux de la horde, quel que soit le thème (Némésis) ; à défaut un modèle neuf de ce type. */
    public static HordeEntity findEntity(String type, String name) {
        List<HordeEntity> src = horde != null && horde.configData != null && horde.configData.hordeEntities != null
                && !horde.configData.hordeEntities.isEmpty() ? horde.configData.hordeEntities : DEFAULTS;
        HordeEntity byType = null;
        for (HordeEntity t : src) {
            if (t == null || t.entityType == null || !t.entityType.equals(type)) continue;
            String cn = t.customName == null ? "" : t.customName;
            if (cn.equals(name == null ? "" : name)) return t;
            if (byType == null) byType = t;
        }
        if (byType != null) return byType;
        HordeEntity h = new HordeEntity();
        h.entityType = type == null || type.isEmpty() ? "minecraft:zombie" : type;
        return h;
    }

    /** Boss de la horde (onglet Boss), ou vide : un monstre « promu boss » sera utilisé. */
    public static List<BossWave> bosses() { return bosses(0, false); }

    /**
     * Gardiens possibles pour la forteresse {@code n} (Seigneur de guerre si {@code warlord}) : rôle, forteresses et thème qui
     * correspondent ; à défaut le rôle seul, puis tous les boss (comme avant).
     */
    public static List<BossWave> bosses(int n, boolean warlord) {
        if (horde == null || horde.configData == null || horde.configData.bossWaves == null) return List.of();
        String theme = currentTheme();
        List<BossWave> out = new ArrayList<>(), roleOnly = new ArrayList<>(), all = new ArrayList<>();
        for (BossWave b : horde.configData.bossWaves) {
            if (b == null) continue;
            all.add(b);
            String role = b.conquestRole == null ? "both" : b.conquestRole;
            boolean roleOk = role.equals("both") || role.equals(warlord ? "warlord" : "guardian");
            if (!roleOk) continue;
            roleOnly.add(b);
            boolean range = n <= 0 || ((b.conquestFrom <= 0 || n >= b.conquestFrom) && (b.conquestTo <= 0 || n <= b.conquestTo));
            if (range && inTheme(b.conquestThemes, theme)) out.add(b);
        }
        return !out.isEmpty() ? out : !roleOnly.isEmpty() ? roleOnly : all;
    }

    /** Tirage pondéré (poids « conquestWeight », 1 par défaut). */
    public static BossWave pickBoss(List<BossWave> list, java.util.Random rng) {
        if (list.isEmpty()) return null;
        int total = 0;
        for (BossWave b : list) total += Math.max(0, b.conquestWeight);
        if (total <= 0) return list.get(rng.nextInt(list.size()));
        int r = rng.nextInt(total);
        for (BossWave b : list) {
            r -= Math.max(0, b.conquestWeight);
            if (r < 0) return b;
        }
        return list.get(list.size() - 1);
    }

    /** Thème de la forteresse en cours (filtres de l'éditeur). */
    private static String currentTheme() {
        ConquestFortress f = ConquestRun.fortress();
        if (f == null) f = ConquestManager.current();
        return f == null ? null : f.gen.theme.id;
    }

    private static boolean inTheme(List<String> themes, String theme) {
        return themes == null || themes.isEmpty() || theme == null || themes.contains(theme);
    }

    // ─── Étendards et événements (onglet Conquête de l'éditeur) ───

    private static com.google.gson.JsonObject sub(com.google.gson.JsonObject o, String key) {
        return o != null && o.has(key) && o.get(key).isJsonObject() ? o.getAsJsonObject(key) : null;
    }

    /** Étendard proposé par la horde ? */
    public static boolean bannerEnabled(ConquestBanner b) {
        var o = sub(cfg().banners, b.id);
        return o == null || !o.has("enabled") || o.get("enabled").getAsBoolean();
    }

    /** Condition de déblocage de l'étendard (réglage de la horde, sinon celle de la fiche) ; "none" = dès le départ. */
    public static String bannerUnlock(ConquestBanner b) {
        var o = sub(cfg().banners, b.id);
        if (o != null && o.has("unlock")) {
            String u = o.get("unlock").getAsString();
            return u.isBlank() || u.equals("none") ? null : u;
        }
        return b.unlock;
    }

    // ─── Bénédictions en Conquête (éditeur : Conquête › Bénédictions) ───

    /** Catégorie de bénédiction interdite dans la Conquête de cette horde ? */
    public static boolean blessingBanned(String category) {
        var b = cfg().blessings;
        return b != null && b.has("banned") && b.get("banned").isJsonArray() && b.getAsJsonArray("banned").contains(new com.google.gson.JsonPrimitive(category));
    }

    public static int blessInt(String key, int def) {
        var b = cfg().blessings;
        return b != null && b.has(key) ? b.get(key).getAsInt() : def;
    }

    public static boolean blessBool(String key, boolean def) {
        var b = cfg().blessings;
        return b != null && b.has(key) ? b.get(key).getAsBoolean() : def;
    }

    // ─── Kits par niveau (éditeur : Conquête › Étendards › Kit) ───

    /** Plus haut niveau de maîtrise d'un étendard. */
    public static final int MAX_LEVEL = 10;

    /**
     * Kit défini dans l'éditeur pour ce niveau : la fiche du plus haut niveau ≤ {@code level} (une fiche vaut à partir de son niveau
     * jusqu'à la suivante), ou null → kit d'origine. Format :
     * {@code banners.<id>.levels."<n>" = {head, chest, legs, feet, off : "objet", items : [{item, count}], spellbook : 0|1|2,
     * attributes : [{attr, amount, op : add|multiply_base|multiply_total}]}}.
     */
    public static com.google.gson.JsonObject levelKit(ConquestBanner b, int level) {
        return mergedKit(sub(sub(cfg().banners, b.id), "levels"), level, false);
    }

    private static final String[] KIT_SLOT_KEYS = {"head", "chest", "legs", "feet", "off"};

    /**
     * 2.2 — Kit d'un niveau = fusion des fiches des niveaux ≤ {@code level}, de la plus basse à la plus haute : une fiche AMÉLIORE les
     * précédentes au lieu de les remplacer. Équipement porté et livre : la fiche la plus haute qui en définit un gagne (« minecraft:air »
     * = rien). Objets : un même objet, ou une arme de la même famille (épée, hache, arc…), remplace l'ancien ; quantité 0 = retiré.
     * Attributs : même attribut + même opération = remplacé ; montant 0 = retiré. null si aucune fiche ≤ level (kit d'origine).
     * @param tag garder le niveau d'origine de chaque élément (« _lv », « _lv_<emplacement> ») pour l'éditeur
     */
    public static com.google.gson.JsonObject mergedKit(com.google.gson.JsonObject levels, int level, boolean tag) {
        if (levels == null) return null;
        java.util.TreeMap<Integer, com.google.gson.JsonObject> sheets = new java.util.TreeMap<>();
        for (var e : levels.entrySet()) {
            int k;
            try { k = Integer.parseInt(e.getKey().trim()); } catch (NumberFormatException ex) { continue; }
            if (k <= level && e.getValue().isJsonObject()) sheets.put(k, e.getValue().getAsJsonObject());
        }
        if (sheets.isEmpty()) return null;
        com.google.gson.JsonObject out = new com.google.gson.JsonObject();
        com.google.gson.JsonArray items = new com.google.gson.JsonArray(), attrs = new com.google.gson.JsonArray();
        for (var en : sheets.entrySet()) {
            int lv = en.getKey();
            com.google.gson.JsonObject s = en.getValue();
            for (String k : KIT_SLOT_KEYS) {
                if (!s.has(k) || !s.get(k).isJsonPrimitive()) continue;
                String v = s.get(k).getAsString().trim();
                if (v.isEmpty() || v.equals("minecraft:air")) { out.remove(k); out.remove("_lv_" + k); }
                else { out.addProperty(k, v); out.addProperty("_lv_" + k, lv); }
            }
            if (s.has("spellbook")) out.add("spellbook", s.get("spellbook"));
            if (s.has("items") && s.get("items").isJsonArray()) for (var el : s.getAsJsonArray("items")) {
                if (!el.isJsonObject()) continue;
                com.google.gson.JsonObject o = el.getAsJsonObject();
                String id = o.has("item") ? o.get("item").getAsString() : "";
                if (id.isBlank()) continue;
                String g = weaponGroup(id);
                for (int i = items.size() - 1; i >= 0; i--) {   // un niveau au-dessus remplace le même objet / la même famille d'arme
                    com.google.gson.JsonObject p = items.get(i).getAsJsonObject();
                    if (p.get("_lv").getAsInt() >= lv) continue;
                    String pid = p.get("item").getAsString();
                    if (pid.equals(id) || (g != null && g.equals(weaponGroup(pid)))) items.remove(i);
                }
                int n = o.has("count") ? o.get("count").getAsInt() : 1;
                if (n > 0) {
                    com.google.gson.JsonObject c = o.deepCopy();
                    c.addProperty("_lv", lv);
                    items.add(c);
                }
            }
            if (s.has("attributes") && s.get("attributes").isJsonArray()) for (var el : s.getAsJsonArray("attributes")) {
                if (!el.isJsonObject()) continue;
                com.google.gson.JsonObject o = el.getAsJsonObject();
                String key = (o.has("attr") ? o.get("attr").getAsString().trim() : "") + "|" + (o.has("op") ? o.get("op").getAsString() : "add");
                for (int i = attrs.size() - 1; i >= 0; i--) {
                    com.google.gson.JsonObject p = attrs.get(i).getAsJsonObject();
                    String pk = (p.has("attr") ? p.get("attr").getAsString().trim() : "") + "|" + (p.has("op") ? p.get("op").getAsString() : "add");
                    if (pk.equals(key)) attrs.remove(i);
                }
                if (o.has("amount") && o.get("amount").getAsDouble() != 0) {
                    com.google.gson.JsonObject c = o.deepCopy();
                    c.addProperty("_lv", lv);
                    attrs.add(c);
                }
            }
        }
        if (!tag) {
            for (String k : KIT_SLOT_KEYS) out.remove("_lv_" + k);
            for (var el : items) el.getAsJsonObject().remove("_lv");
            for (var el : attrs) el.getAsJsonObject().remove("_lv");
        }
        out.add("items", items);
        out.add("attributes", attrs);
        return out;
    }

    /** Famille d'arme ou d'outil d'un objet (une seule par kit : la plus récente remplace l'ancienne), null sinon. */
    public static String weaponGroup(String id) {
        if (id == null) return null;
        String s = id.trim();
        int cut = s.indexOf('{');
        if (cut < 0) cut = s.indexOf('#');
        if (cut > 0) s = s.substring(0, cut);
        net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(s);
        if (rl == null || !net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(rl)) return null;
        net.minecraft.world.item.Item it = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(rl);
        if (it instanceof net.minecraft.world.item.SwordItem) return "sword";
        if (it instanceof net.minecraft.world.item.AxeItem) return "axe";
        if (it instanceof net.minecraft.world.item.CrossbowItem) return "crossbow";
        if (it instanceof net.minecraft.world.item.BowItem) return "bow";
        if (it instanceof net.minecraft.world.item.TridentItem) return "trident";
        if (it instanceof net.minecraft.world.item.ShieldItem) return "shield";
        if (it instanceof net.minecraft.world.item.PickaxeItem) return "pickaxe";
        if (it instanceof net.minecraft.world.item.ShovelItem) return "shovel";
        if (it instanceof net.minecraft.world.item.HoeItem) return "hoe";
        return null;
    }

    // ─── Passifs des étendards (éditeur : Étendards › Kit) ───

    /**
     * Valeurs d'origine du passif par palier (niveaux 1-3, 4-7, 8-10). Mage : {@code idx} 0 = régénération de mana (%), 1 = mana max.
     * Guerrier : armure ; Vétéran : cœurs ; Archer : % dégâts à distance ; Croisé : % résistance ; Pillard : % Sceaux ; Alchimiste : % durée.
     */
    public static double[] passiveDefaults(ConquestBanner b, int idx) {
        return switch (b) {
            case WARRIOR -> idx == 0 ? new double[]{1, 2, 3} : new double[]{5, 8, 12};   // 2.2 : armure, % de dégâts en mêlée
            case VETERAN -> new double[]{3, 4, 5};   // 2.2 : Aguerri, armure au plus
            case HERALD -> idx == 0 ? new double[]{10, 20, 30} : new double[]{16, 20, 24};   // 2.2 : recharge du cor −%, rayon des sonneries (portées doublées)
            case ARCHER, CRUSADER -> new double[]{10, 15, 20};
            case MAGE -> idx == 0 ? new double[]{15, 25, 35} : new double[]{50, 75, 100};
            case RAIDER -> new double[]{20, 30, 40};
            case ALCHEMIST -> new double[]{50, 75, 100};
        };
    }

    /** Valeur du passif au palier {@code tier} : celle de l'éditeur (« passive » / « passive2 »), sinon celle d'origine. */
    public static double passive(ConquestBanner b, int tier, int idx) {
        int t = Math.max(0, Math.min(2, tier));
        var o = sub(cfg().banners, b.id);
        String key = idx == 0 ? "passive" : "passive2";
        if (o != null && o.has(key) && o.get(key).isJsonArray() && o.getAsJsonArray(key).size() > t) {
            try { return o.getAsJsonArray(key).get(t).getAsDouble(); } catch (Exception ignored) { }
        }
        return passiveDefaults(b, idx)[t];
    }

    /** Jeton de kit : fiole d'acide. */
    public static final String ACID_VIAL = "wavesurvivor:acid_vial";
    /** Jeton de kit : fiole de Conquête, suivi de « #<type 0-4> ». */
    public static final String CONQUEST_FLASK_PREFIX = "wavesurvivor:conquest_flask#";

    /**
     * 2.3 — Tous les jetons spéciaux de la Conquête : ils s'écrivent comme des identifiants d'objets dans la config mais ne sont pas
     * des objets enregistrés (interprétés par {@link #kitStack} et {@link ConquestLoot}). {@code /ws doctor} les ignore.
     * Tout nouveau jeton doit être ajouté ici.
     */
    public static final java.util.Set<String> SPECIAL_ITEM_TOKENS = java.util.Set.of(ACID_VIAL, ConquestLoot.INK_BY_TIER);
    public static final java.util.List<String> SPECIAL_ITEM_PREFIXES = java.util.List.of(CONQUEST_FLASK_PREFIX);

    public static boolean isSpecialItemToken(String id) {
        if (id == null) return false;
        String s = id.trim();
        if (SPECIAL_ITEM_TOKENS.contains(s)) return true;
        for (String p : SPECIAL_ITEM_PREFIXES) if (s.startsWith(p)) return true;
        return false;
    }

    /** Objet d'une fiche de kit (même écriture que les tables de butin : « id », « id{nbt} », « minecraft:potion#minecraft:healing »). */
    public static net.minecraft.world.item.ItemStack kitStack(String id, int n) {
        if (id == null || id.isBlank()) return net.minecraft.world.item.ItemStack.EMPTY;
        String s = id.trim();
        // 2.2 — jetons propres aux kits : fiole d'acide et fiole de Conquête (voir SPECIAL_ITEM_TOKENS)
        if (s.equals(ACID_VIAL)) return ConquestBanner.acidVial(Math.max(1, n));
        if (s.startsWith(CONQUEST_FLASK_PREFIX)) {
            int t = 0;
            try { t = Integer.parseInt(s.substring(s.indexOf('#') + 1).trim()); } catch (NumberFormatException ignored) { }
            var st = com.wavesurvivor.horde.kingdom.KingdomAlchemy.conquestFlask(t);
            st.setCount(Math.max(1, n));
            return st;
        }
        return com.wavesurvivor.horde.loot.LootItems.resolve(s, Math.max(1, n));
    }

    /** Objets ajoutés au kit (« minecraft:torch*8, minecraft:apple*2 »). */
    public static List<net.minecraft.world.item.ItemStack> kitExtra(ConquestBanner b) {
        List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
        var o = sub(cfg().banners, b.id);
        if (o == null || !o.has("kitExtra")) return out;
        for (String part : o.get("kitExtra").getAsString().split(",")) {
            String s = part.trim();
            if (s.isEmpty()) continue;
            int n = 1, star = s.lastIndexOf('*');
            if (star > 0 && !s.endsWith("}")) {
                try { n = Math.max(1, Integer.parseInt(s.substring(star + 1).trim())); } catch (NumberFormatException ignored) { }
                s = s.substring(0, star).trim();
            }
            var st = com.wavesurvivor.horde.loot.LootItems.resolve(s, n);
            if (!st.isEmpty()) out.add(st);
        }
        return out;
    }

    /** Sort de départ d'une école du Mage (réglage de la horde, sinon celui par défaut). */
    public static String mageSpell(String school) {
        var o = cfg().mageSpells;
        if (o != null && o.has(school) && !o.get(school).getAsString().isBlank()) return o.get(school).getAsString().trim();
        return ConquestIrons.SCHOOLS.getOrDefault(school, "firebolt");
    }

    /** Réglage d'un événement : enabled, weight, minFortress, cost, cost2 (défaut si absent). */
    public static int eventInt(String id, String key, int def) {
        var o = sub(cfg().events, id);
        return o != null && o.has(key) ? o.get(key).getAsInt() : def;
    }

    public static boolean eventEnabled(String id) {
        var o = sub(cfg().events, id);
        return o == null || !o.has("enabled") || o.get("enabled").getAsBoolean();
    }

    private static final List<HordeEntity> DEFAULTS = new ArrayList<>();

    /**
     * Monstres par défaut de la Conquête écrits comme des monstres de horde (bouton « Importer » de l'éditeur) : une fois dans la horde,
     * leurs stats, compétences, thèmes et vague minimale se règlent comme ceux de n'importe quel monstre.
     */
    public static com.google.gson.JsonArray defaultsJson() {
        com.google.gson.JsonArray a = new com.google.gson.JsonArray();
        for (HordeEntity t : DEFAULTS) {
            com.google.gson.JsonObject o = new com.google.gson.JsonObject();
            o.addProperty("entity_type", t.entityType);
            o.addProperty("max_health", t.maxHealth);
            o.addProperty("attack_damage", t.attackDamage);
            o.addProperty("movement_speed", t.movementSpeed);
            o.addProperty("follow_range", t.followRange);
            if (t.minWave > 0) o.addProperty("min_wave", t.minWave);
            if (t.conquestThemes != null && !t.conquestThemes.isEmpty()) {
                com.google.gson.JsonArray th = new com.google.gson.JsonArray();
                for (String s : t.conquestThemes) th.add(s);
                o.add("conquestThemes", th);
            }
            if (t.lootTable != null && !t.lootTable.isEmpty()) {
                com.google.gson.JsonArray lt = new com.google.gson.JsonArray();
                for (var e : t.lootTable) {
                    com.google.gson.JsonObject le = new com.google.gson.JsonObject();
                    le.addProperty("item", e.item);
                    le.addProperty("minQty", e.minQty);
                    le.addProperty("maxQty", e.maxQty);
                    le.addProperty("chance", e.chance);
                    lt.add(le);
                }
                o.add("loot_table", lt);
            }
            a.add(o);
        }
        return a;
    }

    /** Monstre par défaut, réservé aux thèmes donnés (séparés par des virgules ; vide = partout), à partir de la vague virtuelle minWave. */
    private static void def(String id, double hp, double dmg, double speed, String themes, int minWave) {
        HordeEntity t = new HordeEntity();
        t.entityType = id;
        t.maxHealth = hp;
        t.attackDamage = dmg;
        t.movementSpeed = speed;
        t.followRange = 32;
        t.minWave = minWave;
        if (!themes.isEmpty()) t.conquestThemes = new ArrayList<>(List.of(themes.split(",")));
        DEFAULTS.add(t);
    }

    /*
     * Monstres par défaut selon le thème de la forteresse (vague virtuelle = 3 × N + étage : 9 ≈ forteresse 3, 15 ≈ forteresse 5).
     * Les monstres d'autres mods (Cataclysm) ne sont gardés que si le mod est installé.
     */
    static {
        // Bastion de pierre / Ruines moussues : morts-vivants, araignées, illageois
        def("minecraft:zombie", 20, 3, 0.23, "stone,ruins", 0);
        def("minecraft:skeleton", 20, 2, 0.25, "stone,ruins,desert,frost", 0);
        def("minecraft:spider", 16, 2, 0.3, "stone,ruins,desert", 0);
        def("minecraft:cave_spider", 12, 2, 0.3, "ruins,stone", 0);
        def("minecraft:zombie_villager", 20, 3, 0.23, "ruins", 0);
        def("minecraft:vindicator", 24, 6, 0.33, "stone,ruins", 6);
        def("minecraft:pillager", 24, 4, 0.33, "stone", 3);
        def("minecraft:witch", 26, 2, 0.25, "ruins,stone", 9);
        def("minecraft:evoker", 24, 2, 0.3, "stone", 15);
        // Forteresse infernale : Nether (pas de ghast : trop gros pour les salles)
        def("minecraft:zombified_piglin", 20, 5, 0.23, "nether", 0);
        def("minecraft:piglin", 16, 5, 0.33, "nether", 0);
        def("minecraft:magma_cube", 16, 3, 0.3, "nether", 0);
        def("minecraft:blaze", 20, 6, 0.23, "nether", 3);
        def("minecraft:wither_skeleton", 30, 7, 0.25, "nether", 6);
        def("minecraft:hoglin", 40, 6, 0.3, "nether", 9);
        def("minecraft:piglin_brute", 50, 7, 0.35, "nether", 12);
        def("cataclysm:ignited_berserker", 40, 8, 0.3, "nether", 15);
        def("cataclysm:ignited_revenant", 60, 6, 0.25, "nether", 21);
        // Citadelle de givre
        def("minecraft:stray", 20, 2, 0.25, "frost", 0);
        def("minecraft:zombie", 20, 3, 0.23, "frost", 0);
        def("minecraft:polar_bear", 30, 6, 0.27, "frost", 3);
        def("cataclysm:draugr", 24, 5, 0.25, "frost", 6);
        def("wavesurvivor:snow_sorcerer", 30, 2, 0.3, "frost", 9);
        def("cataclysm:elite_draugr", 40, 7, 0.25, "frost", 15);
        def("wavesurvivor:frost_golem", 80, 10, 0.25, "frost", 15);
        def("wavesurvivor:frost_ravager", 70, 9, 0.3, "frost", 12);
        // Temple des sables
        def("minecraft:husk", 20, 3, 0.23, "desert", 0);
        def("minecraft:cave_spider", 12, 2, 0.3, "desert", 3);
        def("cataclysm:koboleton", 22, 4, 0.28, "desert", 3);
        def("wavesurvivor:djinn", 30, 3, 0.3, "desert", 12);
        def("wavesurvivor:scarab", 8, 3, 0.36, "desert", 0);
        def("wavesurvivor:jackal", 16, 4, 0.38, "desert", 0);
        def("wavesurvivor:scorpion", 34, 5, 0.3, "desert", 6);
        def("wavesurvivor:royal_guard", 40, 8, 0.27, "desert", 9);
        def("wavesurvivor:sandstone_golem", 120, 14, 0.22, "desert", 18);
        // Bastion de la Faille : créatures de l'End
        def("minecraft:enderman", 40, 7, 0.3, "rift", 0);
        def("minecraft:endermite", 8, 2, 0.25, "rift", 0);
        def("cataclysm:endermaptera", 20, 4, 0.3, "rift", 0);
        def("minecraft:shulker", 30, 4, 0, "rift", 6);
        def("minecraft:skeleton", 20, 2, 0.25, "rift", 0);
        def("cataclysm:ender_golem", 90, 12, 0.25, "rift", 18);
        // Corrompus de la Faille (pas de Bolide : il arrive en météore)
        def("wavesurvivor:rootling", 10, 3, 0.36, "rift", 0);
        def("wavesurvivor:eclat_neant", 14, 4, 0.32, "rift", 0);
        def("wavesurvivor:neantide", 34, 7, 0.3, "rift", 6);
        def("wavesurvivor:geodon", 60, 6, 0.22, "rift", 9);
        def("wavesurvivor:ancreur", 80, 9, 0.2, "rift", 12);
        def("wavesurvivor:stone_brute", 120, 12, 0.25, "rift", 18);
        // 2.2 — Ingrédients du savoir-faire des étendards (glowstone, poudre à canon, fioles vides) : butin de certains monstres
        drop("minecraft:witch", "minecraft:glowstone_dust", 1, 2, 40);
        drop("minecraft:witch", "minecraft:glass_bottle", 1, 1, 35);
        drop("minecraft:witch", "minecraft:gunpowder", 1, 1, 20);
        drop("minecraft:blaze", "minecraft:glowstone_dust", 1, 2, 30);
        drop("minecraft:evoker", "minecraft:glowstone_dust", 1, 2, 30);
        drop("minecraft:evoker", "minecraft:glass_bottle", 1, 1, 20);
        drop("wavesurvivor:snow_sorcerer", "minecraft:glowstone_dust", 1, 1, 25);
        drop("wavesurvivor:snow_sorcerer", "minecraft:glass_bottle", 1, 1, 15);
        drop("wavesurvivor:djinn", "minecraft:glowstone_dust", 1, 1, 25);
        drop("wavesurvivor:djinn", "minecraft:glass_bottle", 1, 1, 15);
        drop("minecraft:magma_cube", "minecraft:glowstone_dust", 1, 1, 15);
        drop("minecraft:enderman", "minecraft:glowstone_dust", 1, 1, 15);
        drop("wavesurvivor:neantide", "minecraft:glowstone_dust", 1, 1, 15);
        drop("minecraft:skeleton", "minecraft:gunpowder", 1, 1, 15);
        drop("minecraft:stray", "minecraft:gunpowder", 1, 1, 15);
        drop("minecraft:husk", "minecraft:gunpowder", 1, 1, 10);
        drop("minecraft:husk", "minecraft:glass_bottle", 1, 1, 8);
        drop("minecraft:zombie", "minecraft:gunpowder", 1, 1, 8);
        drop("minecraft:pillager", "minecraft:gunpowder", 1, 2, 25);
        drop("minecraft:piglin", "minecraft:gunpowder", 1, 1, 20);
        drop("cataclysm:koboleton", "minecraft:gunpowder", 1, 1, 20);
        drop("wavesurvivor:scarab", "minecraft:gunpowder", 1, 1, 10);
        drop("cataclysm:draugr", "minecraft:gunpowder", 1, 1, 12);
        drop("minecraft:zombie_villager", "minecraft:glass_bottle", 1, 1, 20);
    }

    /** Ajoute une ligne de butin à tous les monstres par défaut de ce type. */
    private static void drop(String type, String item, int min, int max, int chance) {
        for (HordeEntity t : DEFAULTS) {
            if (!type.equals(t.entityType)) continue;
            if (t.lootTable == null) t.lootTable = new ArrayList<>();
            com.wavesurvivor.horde.model.LootEntry e = new com.wavesurvivor.horde.model.LootEntry();
            e.item = item;
            e.minQty = min;
            e.maxQty = max;
            e.chance = chance;
            t.lootTable.add(e);
        }
    }

    /** Type d'entité installé ? (monstre d'un mod absent : ignoré) */
    private static boolean installed(String id) {
        net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(id);
        return rl != null && net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.containsKey(rl);
    }

    // ─── Montée en puissance ───

    /** PV et dégâts × (1 + a·(N − 1)), puis × {@code extraHp} / × {@code extraDmg} (élites, cible de chasse, boss promu). */
    public static void scale(LivingEntity e, int n, double extraHp, double extraDmg) {
        var c = cfg();
        double hp = (1 + c.hpPerFortress * Math.max(0, n - 1)) * extraHp;
        double dmg = (1 + c.damagePerFortress * Math.max(0, n - 1)) * extraDmg;
        AttributeInstance h = e.getAttribute(Attributes.MAX_HEALTH);
        if (h != null && hp != 1.0) {
            h.setBaseValue(Math.min(4096, h.getBaseValue() * hp));
            e.setHealth(e.getMaxHealth());
        }
        AttributeInstance d = e.getAttribute(Attributes.ATTACK_DAMAGE);
        if (d != null && dmg != 1.0) d.setBaseValue(d.getBaseValue() * dmg);
    }

    /** Chance (0..1) qu'un monstre ordinaire soit une élite dans la forteresse n. */
    public static double eliteChance(int n) {
        var c = cfg();
        if (n < c.eliteFrom) return 0;
        return Math.min(c.eliteChanceMax, c.eliteChance + c.eliteChancePerFortress * (n - c.eliteFrom)) / 100.0;
    }
}
