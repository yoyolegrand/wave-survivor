package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 2.2 — Bonus et effets de la partie (étape 4) : trophées par type de forteresse conquise, bonus de conquête immédiats (relance,
 * remise, vie) et de fin (multiplicateur de PR), et effets laissés par les événements de la carte (malus ou bonus « jusqu'à la
 * forteresse suivante », forteresses maudites imposées, menace réduite, prophétie, alliés, îles révélées).
 * Les bonus de fin sont payés avec le butin : 100 % en encaissant, 50 % au game over (même taux).
 */
public final class ConquestBonus {

    private ConquestBonus() {}

    /** Multiplicateur des PR de fin (Trésor, Maudite, Autel brisé, prophétie…). */
    static double prMult = 1.0;
    /** PR en plus (ou en moins) par joueur : Joueur de dés. */
    static final Map<UUID, Double> FLAT = new HashMap<>();
    /** Remise chez les marchands (%). */
    static int discount;
    /** Trophées : forteresses conquises par type. */
    static final int[] TROPHIES = new int[ConquestMap.Type.values().length];
    /** Prochaines forteresses maudites imposées (Autel corrompu accepté). */
    static int curseLeft;
    /** Menace de la prochaine forteresse (Pont coupé : ×0,85). */
    static double threatNext = 1.0;
    /** Prophétie de l'oracle en cours, et morts dans la forteresse actuelle. */
    static boolean prophecy;
    static int deathsHere;
    /** Rangées de la carte révélées par l'oracle (index de rangée, −1 = rien). */
    static int revealUntilRow = -1;
    /** Effets temporaires (« frail » −4 cœurs, « blood » −50 % PV max, « blessed » +10 % dégâts) et la conquête qui les retire. */
    static final Set<String> TEMP = new HashSet<>();
    static int tempUntil;
    /** Alliés (Soldat blessé, Mercenaire) : forteresses restantes. */
    record Ally(boolean elite, String name, int left) {}
    static final List<Ally> ALLIES = new ArrayList<>();

    private static final UUID FRAIL = UUID.fromString("6d1f3c0e-2b8a-4f7e-9e51-0c3a1b7d2201");
    private static final UUID BLOOD = UUID.fromString("6d1f3c0e-2b8a-4f7e-9e51-0c3a1b7d2202");
    private static final UUID BLESSED = UUID.fromString("6d1f3c0e-2b8a-4f7e-9e51-0c3a1b7d2203");

    public static void reset() {
        prMult = 1.0;
        FLAT.clear();
        discount = 0;
        java.util.Arrays.fill(TROPHIES, 0);
        curseLeft = 0;
        threatNext = 1.0;
        prophecy = false;
        deathsHere = 0;
        revealUntilRow = -1;
        TEMP.clear();
        tempUntil = 0;
        ALLIES.clear();
    }

    public static double prMult() { return prMult; }

    public static double flat(UUID id) { return FLAT.getOrDefault(id, 0.0); }

    public static int discount() { return discount; }

    public static int[] trophies() { return TROPHIES.clone(); }

    // ─── Effets temporaires ───

    /** Pose un effet jusqu'à la conquête de la forteresse suivante (sur toute l'équipe). */
    static void addTemp(MinecraftServer server, String id) {
        TEMP.add(id);
        tempUntil = ConquestManager.conquered() + 1;
        for (ServerPlayer p : ConquestEvents.team(server)) apply(p);
    }

    /** (Re)pose les effets temporaires sur un joueur (modificateurs d'attribut). */
    static void apply(ServerPlayer p) {
        strip(p);
        if (TEMP.contains("frail")) add(p, Attributes.MAX_HEALTH, FRAIL, -8, AttributeModifier.Operation.ADDITION);
        if (TEMP.contains("blood")) add(p, Attributes.MAX_HEALTH, BLOOD, -0.5, AttributeModifier.Operation.MULTIPLY_TOTAL);
        if (TEMP.contains("blessed")) add(p, Attributes.ATTACK_DAMAGE, BLESSED, 0.10, AttributeModifier.Operation.MULTIPLY_TOTAL);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    private static void add(ServerPlayer p, net.minecraft.world.entity.ai.attributes.Attribute a, UUID id, double v, AttributeModifier.Operation op) {
        AttributeInstance i = p.getAttribute(a);
        if (i != null && i.getModifier(id) == null) i.addTransientModifier(new AttributeModifier(id, "ws_conquest_" + id.toString().substring(34), v, op));
    }

    /** Retire les effets temporaires d'un joueur (sortie, expiration). */
    public static void strip(ServerPlayer p) {
        for (UUID id : new UUID[]{FRAIL, BLOOD}) {
            AttributeInstance i = p.getAttribute(Attributes.MAX_HEALTH);
            if (i != null) i.removeModifier(id);
        }
        AttributeInstance d = p.getAttribute(Attributes.ATTACK_DAMAGE);
        if (d != null) d.removeModifier(BLESSED);
    }

    // ─── Conquête d'une forteresse ───

    /** Boss du sommet vaincu : trophée, bonus de conquête du type, fin des effets temporaires, prophétie, alliés. */
    static void onConquered(MinecraftServer server, ConquestFortress f) {
        var c = ConquestRules.cfg();
        TROPHIES[f.type.ordinal()]++;
        List<ServerPlayer> team = ConquestEvents.team(server);
        String bonus = switch (f.type) {
            case COMBAT -> {
                prMult += c.bonusCombatPr;
                yield WSLang.t("conquest.bonus.combat", Math.round(c.bonusCombatPr * 100));
            }
            case TREASURE -> {
                prMult += c.bonusTreasurePr;
                yield WSLang.t("conquest.bonus.treasure", Math.round(c.bonusTreasurePr * 100));
            }
            case CURSED -> {
                prMult += c.bonusCursedPr;
                yield WSLang.t("conquest.bonus.cursed", Math.round(c.bonusCursedPr * 100));
            }
            case SANCTUARY -> {
                for (ServerPlayer p : team) com.wavesurvivor.horde.benediction.RogueUpgradeManager.addRerolls(p, c.bonusSanctuaryRerolls);
                yield WSLang.t("conquest.bonus.sanctuary", c.bonusSanctuaryRerolls);
            }
            case MERCHANT -> {
                discount = Math.min(60, discount + c.bonusMerchantDiscount);
                yield WSLang.t("conquest.bonus.merchant", discount);
            }
            case BOSS -> {
                for (ServerPlayer p : team) for (int i = 0; i < c.bonusBossLives; i++) ConquestLives.addLife(p.getUUID());
                yield WSLang.t("conquest.bonus.boss", c.bonusBossLives);
            }
            default -> "";
        };
        if (!bonus.isEmpty()) for (ServerPlayer p : team) p.sendSystemMessage(WSLang.c("conquest.bonus.got", bonus));
        // Prophétie de l'oracle
        if (prophecy) {
            prophecy = false;
            boolean ok = deathsHere == 0;
            prMult *= ok ? 1.25 : 0.9;
            for (ServerPlayer p : team) p.sendSystemMessage(WSLang.c(ok ? "conquest.prophecy_ok" : "conquest.prophecy_ko"));
        }
        // Effets temporaires : ils s'arrêtent avec cette conquête
        if (!TEMP.isEmpty() && ConquestManager.conquered() >= tempUntil) {
            TEMP.clear();
            for (ServerPlayer p : team) {
                strip(p);
                p.sendSystemMessage(WSLang.c("conquest.temp_end"));
            }
        }
        // Alliés : une forteresse de moins
        List<Ally> keep = new ArrayList<>();
        for (Ally a : ALLIES) if (a.left() > 1) keep.add(new Ally(a.elite(), a.name(), a.left() - 1));
        ALLIES.clear();
        ALLIES.addAll(keep);
        WaveSurvivorMod.LOGGER.info("[Conquête] Bonus de conquête ({}) : PR ×{}, remise {} %.", f.type, String.format(java.util.Locale.ROOT, "%.2f", prMult), discount);
    }

    /**
     * Bonus de fin en objets (§8), payés après le retour de l'inventaire : un Reliquaire scellé par Seigneur de guerre, un Éclat de Faille
     * par Maudite, une Clé de coffre par Trésor (réglables). Au game over, la moitié (arrondi au hasard).
     */
    static List<net.minecraft.world.item.ItemStack> endItems(int percent) {
        var c = ConquestRules.cfg();
        List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
        int[][] spec = {{Type_BOSS, c.endRelicPerWarlord}, {Type_CURSED, c.endShardPerCursed}, {Type_TREASURE, c.endKeyPerTreasure}};
        String[] ids = {"wavesurvivor:reliquaire_scelle", "wavesurvivor:rift_shard", "wavesurvivor:roulette_key"};
        java.util.Random rng = new java.util.Random();
        for (int i = 0; i < spec.length; i++) {
            double n = TROPHIES[spec[i][0]] * Math.max(0, spec[i][1]) * Math.max(0, percent) / 100.0;
            int k = (int) n + (rng.nextDouble() < n - (int) n ? 1 : 0);
            if (k > 0) out.add(ConquestLoot.stack(ids[i], k));
        }
        out.removeIf(net.minecraft.world.item.ItemStack::isEmpty);
        return out;
    }

    private static final int Type_BOSS = ConquestMap.Type.BOSS.ordinal(), Type_CURSED = ConquestMap.Type.CURSED.ordinal(), Type_TREASURE = ConquestMap.Type.TREASURE.ordinal();

    /** Récapitulatif des trophées (message de sortie). */
    static String trophyLine() {
        StringBuilder sb = new StringBuilder();
        for (ConquestMap.Type t : ConquestMap.Type.values())
            if (TROPHIES[t.ordinal()] > 0) sb.append(sb.length() > 0 ? ", " : "").append(com.wavesurvivor.i18n.WSLang.t("conquest.type." + t.key())).append(" ×").append(TROPHIES[t.ordinal()]);
        return sb.length() == 0 ? "-" : sb.toString();
    }

    // ─── Sauvegarde (reprise après redémarrage) ───

    static net.minecraft.nbt.CompoundTag save() {
        net.minecraft.nbt.CompoundTag t = new net.minecraft.nbt.CompoundTag();
        t.putDouble("prMult", prMult);
        net.minecraft.nbt.CompoundTag fl = new net.minecraft.nbt.CompoundTag();
        for (var e : FLAT.entrySet()) fl.putDouble(e.getKey().toString(), e.getValue());
        t.put("flat", fl);
        t.putInt("discount", discount);
        t.putIntArray("trophies", TROPHIES);
        t.putInt("curseLeft", curseLeft);
        t.putDouble("threatNext", threatNext);
        t.putBoolean("prophecy", prophecy);
        t.putInt("reveal", revealUntilRow);
        t.putString("temp", String.join(",", TEMP));
        t.putInt("tempUntil", tempUntil);
        net.minecraft.nbt.ListTag al = new net.minecraft.nbt.ListTag();
        for (Ally a : ALLIES) {
            net.minecraft.nbt.CompoundTag c = new net.minecraft.nbt.CompoundTag();
            c.putBoolean("elite", a.elite());
            c.putString("name", a.name());
            c.putInt("left", a.left());
            al.add(c);
        }
        t.put("allies", al);
        return t;
    }

    static void load(net.minecraft.nbt.CompoundTag t) {
        reset();
        if (t.isEmpty()) return;
        prMult = t.getDouble("prMult");
        net.minecraft.nbt.CompoundTag fl = t.getCompound("flat");
        for (String k : fl.getAllKeys()) {
            try { FLAT.put(UUID.fromString(k), fl.getDouble(k)); } catch (IllegalArgumentException ignored) { }
        }
        discount = t.getInt("discount");
        int[] tr = t.getIntArray("trophies");
        for (int i = 0; i < Math.min(tr.length, TROPHIES.length); i++) TROPHIES[i] = tr[i];
        curseLeft = t.getInt("curseLeft");
        threatNext = t.contains("threatNext") ? t.getDouble("threatNext") : 1.0;
        prophecy = t.getBoolean("prophecy");
        revealUntilRow = t.getInt("reveal");
        for (String s : t.getString("temp").split(",")) if (!s.isBlank()) TEMP.add(s);
        tempUntil = t.getInt("tempUntil");
        net.minecraft.nbt.ListTag al = t.getList("allies", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < al.size(); i++) {
            net.minecraft.nbt.CompoundTag c = al.getCompound(i);
            ALLIES.add(new Ally(c.getBoolean("elite"), c.getString("name"), c.getInt("left")));
        }
        if (prMult <= 0) prMult = 1.0;
    }

    /** Nouvelle forteresse : menace « pont coupé » consommée, compteur de morts remis à zéro. */
    static double takeThreat() {
        double t = threatNext;
        threatNext = 1.0;
        deathsHere = 0;
        return t;
    }

    /** Forteresse maudite imposée par l'Autel corrompu ? (consomme une charge) */
    static boolean takeCurse() {
        if (curseLeft <= 0) return false;
        curseLeft--;
        return true;
    }
}
