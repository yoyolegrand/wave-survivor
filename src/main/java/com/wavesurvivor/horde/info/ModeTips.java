package com.wavesurvivor.horde.info;

import com.wavesurvivor.config.ModConfig;
import com.wavesurvivor.config.model.CustomEntityData;
import com.wavesurvivor.config.model.CustomSkillData;
import com.wavesurvivor.config.model.HordeConfigMultiData;
import com.wavesurvivor.horde.model.BossWave;
import com.wavesurvivor.horde.model.ChaosEvent;
import com.wavesurvivor.horde.model.HordeEntity;
import com.wavesurvivor.i18n.WSLang;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 2.3 — CONSEILS GÉNÉRÉS pour la fiche « Le mode », à partir de la config de la horde (livrée, éditée ou importée).
 * Chaque règle a une importance ; score = importance × nombre de monstres concernés ; on garde les 3 meilleurs, sans doublon
 * (une même clé de conseil n'apparaît qu'une fois). Repli : conseils génériques du mode.
 */
final class ModeTips {

    private ModeTips() {}

    /** Type de compétence → famille de conseil ({@code info.tip.skill.<famille>}). */
    private static final Map<String, String> SKILL_FAMILY = new HashMap<>();
    static {
        for (String t : new String[]{"minions", "resurrection", "illusions"}) SKILL_FAMILY.put(t, "summon");
        for (String t : new String[]{"force_field", "totem_protection"}) SKILL_FAMILY.put(t, "shield");
        for (String t : new String[]{"dash_charge", "blink", "uppercut"}) SKILL_FAMILY.put(t, "charge");
        for (String t : new String[]{"eruption", "quicksand", "web_trap", "shadow_trap", "grave_grip", "burial", "earthquake", "tremor"}) SKILL_FAMILY.put(t, "ground");
        for (String t : new String[]{"ice_spikes", "frost_nova", "glacier_pillars", "chill", "blizzard_storm", "shatter"}) SKILL_FAMILY.put(t, "frost");
        for (String t : new String[]{"venom", "potion_rain", "projectile_potion", "wither_curse"}) SKILL_FAMILY.put(t, "poison");
        for (String t : new String[]{"burning_touch", "solar", "supernova"}) SKILL_FAMILY.put(t, "fire");
        for (String t : new String[]{"death_mark", "doom_mark", "execution"}) SKILL_FAMILY.put(t, "mark");
        for (String t : new String[]{"gatling", "homing_orbs", "mortar", "irons_spell"}) SKILL_FAMILY.put(t, "barrage");
        SKILL_FAMILY.put("gravity_well", "pull");
        SKILL_FAMILY.put("life_drain", "drain");
        SKILL_FAMILY.put("void_scream", "scream");
        SKILL_FAMILY.put("sandstorm", "storm");
        SKILL_FAMILY.put("dust_devil", "storm");
        SKILL_FAMILY.put("spectral_vanish", "vanish");
        SKILL_FAMILY.put("telegraph", "telegraph");
        SKILL_FAMILY.put("war_banner", "buff");
    }

    private static final Set<String> FLYERS = Set.of("minecraft:phantom", "minecraft:ghast", "minecraft:blaze", "minecraft:vex", "minecraft:bee",
            "minecraft:bat", "minecraft:wither", "minecraft:allay", "minecraft:parrot", "minecraft:ender_dragon");
    private static final Set<String> RANGED = Set.of("minecraft:skeleton", "minecraft:stray", "minecraft:pillager", "minecraft:piglin", "minecraft:drowned");
    private static final Set<String> CHAOS_TIPS = Set.of("tempete", "totem", "nuee", "malediction", "seisme", "sables_mouvants", "crue", "soleil",
            "lightning", "mirage", "spawn", "soin", "merchant");

    private record Tip(String key, String text, double score) {}

    private static final class Acc {
        final Map<String, Tip> best = new LinkedHashMap<>();

        void add(String key, double importance, double weight, Object... args) {
            double s = importance * Math.max(1, weight);
            Tip old = best.get(key);
            if (old == null || old.score < s) best.put(key, new Tip(key, WSLang.t(key, args), s));
        }

        List<String> top(int n) {
            List<Tip> l = new ArrayList<>(best.values());
            l.sort((a, b) -> Double.compare(b.score, a.score));
            List<String> out = new ArrayList<>();
            for (Tip t : l) {
                if (out.size() >= n) break;
                out.add(t.text);
            }
            return out;
        }
    }

    /** Les {@code n} conseils les plus importants pour cette horde. */
    static List<String> generate(HordeConfigMultiData h, ModConfig cfg, String mode, String difficulty, int n) {
        Acc a = new Acc();
        var cd = h.configData;
        if (cd == null) return generic(mode, n);
        // Monstres de la horde (et des phases de la Faille)
        List<HordeEntity> mobs = new ArrayList<>();
        if (cd.hordeEntities != null) mobs.addAll(cd.hordeEntities);
        if ("rift".equals(mode)) {
            if (cd.siegeEntities != null) mobs.addAll(cd.siegeEntities);
            if (cd.counterEntities != null) mobs.addAll(cd.counterEntities);
            if (cd.titanEntities != null) mobs.addAll(cd.titanEntities);
        }
        for (HordeEntity e : mobs) {
            if (e == null) continue;
            String name = ModeInfoBuilder.mobName(e, cfg);
            CustomEntityData ce = ModeInfoBuilder.custom(e.entityType, cfg);
            String base = ce != null ? ce.baseEntityType : e.entityType;
            double w = Math.max(1, e.baseCount + e.countIncrement);
            if (e.targetsAltar || (ce != null && ce.targetsAltar)) a.add("info.tip.profaner", 9, w, name);
            if (base != null && FLYERS.contains(base)) a.add("info.tip.flying", 6, w, name);
            if ("minecraft:creeper".equals(base)) a.add("info.tip.explosive", 7, w, name);
            if ("minecraft:witch".equals(base)) a.add("info.tip.healer", 5, w, name);
            if ("minecraft:evoker".equals(base)) a.add("info.tip.summoner", 6, w, name);
            if (base != null && RANGED.contains(base)) a.add("info.tip.ranged", 3, w, name);
            if (e.siegeRole != null && !e.siegeRole.isBlank()) a.add("info.tip.sapper", 7, w, name);
            List<String> skills = new ArrayList<>();
            if (e.skills != null) skills.addAll(e.skills);
            if (ce != null && ce.skills != null) skills.addAll(ce.skills);
            for (String fam : families(skills, cfg)) a.add("info.tip.skill." + fam, 5, w, name);
        }
        // Boss : leurs compétences comptent beaucoup (le nom du boss est inséré)
        List<BossWave> bosses = new ArrayList<>();
        if (cd.bossWaves != null) bosses.addAll(cd.bossWaves);
        if ("rift".equals(mode)) {
            if (cd.siegeBossWaves != null) bosses.addAll(cd.siegeBossWaves);
            if (cd.counterBossWaves != null) bosses.addAll(cd.counterBossWaves);
            if (cd.titanBossWaves != null) bosses.addAll(cd.titanBossWaves);
        }
        for (BossWave b : bosses) {
            if (b == null) continue;
            String name = WSLang.t(b.bossName);
            List<String> skills = new ArrayList<>();
            if (b.useCustomEntity) {
                CustomEntityData ce = ModeInfoBuilder.custom(b.customEntityName, cfg);
                if (ce != null && ce.skills != null) skills.addAll(ce.skills);
            }
            if (b.conquestSkills != null) skills.addAll(b.conquestSkills);
            for (String fam : families(skills, cfg)) a.add("info.tip.skill." + fam, 8, 1, name);
            if (b.useMinionSummon) a.add("info.tip.skill.summon", 7, 1, name);
        }
        // Événements du chaos
        if (cd.chaosEnabled && cd.chaosEvents != null)
            for (ChaosEvent ev : cd.chaosEvents) {
                String t = ev == null || ev.type == null ? "" : ev.type.toLowerCase(Locale.ROOT);
                if (CHAOS_TIPS.contains(t)) a.add("info.tip.chaos." + t, 4, 1);
            }
        // Difficulté
        if ("hard".equals(difficulty) || "nightmare".equals(difficulty)) a.add("info.tip.difficulty." + difficulty, 3, 1);
        // Mode (conseils de base, toujours là en repli)
        a.add("info.tip.mode." + mode + ".1", 2, 1);
        a.add("info.tip.mode." + mode + ".2", 1.5, 1);
        return a.top(n);
    }

    private static List<String> generic(String mode, int n) {
        List<String> l = new ArrayList<>();
        l.add(WSLang.t("info.tip.mode." + mode + ".1"));
        l.add(WSLang.t("info.tip.mode." + mode + ".2"));
        return l.subList(0, Math.min(n, l.size()));
    }

    /** Familles de conseil des compétences citées (par leur nom de compétence custom ou leur type). */
    private static List<String> families(List<String> skills, ModConfig cfg) {
        List<String> out = new ArrayList<>();
        for (String s : skills) {
            if (s == null) continue;
            String type = s.toLowerCase(Locale.ROOT);
            if (cfg != null && cfg.customSkill != null)
                for (CustomSkillData sk : cfg.customSkill)
                    if (sk != null && sk.skillName != null && sk.skillName.equalsIgnoreCase(s) && sk.skillType != null) { type = sk.skillType.toLowerCase(Locale.ROOT); break; }
            String fam = SKILL_FAMILY.get(type);
            if (fam != null && !out.contains(fam)) out.add(fam);
        }
        return out;
    }
}
