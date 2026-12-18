package com.wavesurvivor.horde.info;

import com.wavesurvivor.config.ModConfig;
import com.wavesurvivor.config.model.CustomEntityData;
import com.wavesurvivor.config.model.HordeConfigMultiData;
import com.wavesurvivor.horde.difficulty.Difficulty;
import com.wavesurvivor.horde.model.BossWave;
import com.wavesurvivor.horde.model.HordeEntity;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/**
 * 2.3 — CALCUL DE LA FICHE « LE MODE » depuis la config d'une horde (livrée, éditée dans l'éditeur ou importée) : aucun texte figé
 * par horde. Utilisé côté client (écran de l'autel, Codex, alerte d'invasion) et par l'éditeur (bouton « Générer depuis la config »).
 * Le bloc facultatif {@code info} de la horde remplace les champs qu'il renseigne.
 */
public final class ModeInfoBuilder {

    private ModeInfoBuilder() {}

    /** Mode de la horde : « waves », « kingdom », « rift », « conquest », « invasion ». */
    public static String mode(HordeConfigMultiData h) {
        var cd = h == null ? null : h.configData;
        if (cd == null) return "waves";
        if (cd.isConquest()) return "conquest";
        if (cd.isRift()) return "rift";
        if (cd.isInvasion()) return "invasion";
        if (cd.isKingdom()) return "kingdom";
        return "waves";
    }

    static CustomEntityData custom(String name, ModConfig cfg) {
        if (name == null || cfg == null) return null;
        return cfg.findCustomEntity(name);
    }

    /** Nom lisible d'un monstre de la horde. */
    static String mobName(HordeEntity e, ModConfig cfg) {
        if (e.customName != null && !e.customName.isBlank()) return WSLang.t(e.customName);
        CustomEntityData ce = custom(e.entityType, cfg);
        if (ce != null) return WSLang.t(ce.displayName != null && !ce.displayName.isBlank() ? ce.displayName : ce.entityName);
        ResourceLocation rl = ResourceLocation.tryParse(e.entityType == null ? "" : e.entityType);
        if (rl != null && BuiltInRegistries.ENTITY_TYPE.containsKey(rl)) return BuiltInRegistries.ENTITY_TYPE.get(rl).getDescription().getString();
        return e.entityType == null ? "?" : e.entityType;
    }

    private static String mmss(long s) { return (s / 60) + ":" + String.format(Locale.ROOT, "%02d", s % 60); }

    /** Fiche complète. */
    public static ModeInfo build(HordeConfigMultiData h, ModConfig cfg, Difficulty diff, ModeInfo.Record rec, List<String[]> mods) {
        ModeInfo i = new ModeInfo();
        ModeInfoConfig mc = ModeInfoConfig.get();
        var cd = h.configData != null ? h.configData : new HordeConfigMultiData.ConfigDataInner();
        var info = cd.info;
        String mode = mode(h);
        i.mode = mode;
        i.title = WSLang.t(h.hordeName);
        i.subtitle = WSLang.t("info.mode." + mode);
        i.stars = Math.max(0, Math.min(5, cd.stars));
        if (diff == null) diff = Difficulty.NORMAL;
        if (mods != null) i.mods.addAll(mods);

        int waves = Math.max(1, cd.totalWaves);
        List<Integer> bossWaves = new ArrayList<>();
        if (cd.useBossWaves && cd.bossWaves != null) for (BossWave b : cd.bossWaves) if (b != null) bossWaves.add(b.waveNumber);
        bossWaves.sort(Integer::compare);

        // ── Équipement conseillé : coup le plus fort des monstres et des boss, difficulté comprise ──
        double hit = 0;
        boolean flyers = false;
        List<HordeEntity> mobs = new ArrayList<>();
        if (cd.hordeEntities != null) mobs.addAll(cd.hordeEntities);
        if (cd.siegeEntities != null) mobs.addAll(cd.siegeEntities);
        if (cd.counterEntities != null) mobs.addAll(cd.counterEntities);
        for (HordeEntity e : mobs) {
            if (e == null) continue;
            CustomEntityData ce = custom(e.entityType, cfg);
            double d = e.attackDamage;
            if (ce != null && ce.stats != null && !e.overrideStats) d = Math.max(d, ce.stats.attackDamage);
            hit = Math.max(hit, d * diff.monsterDamage);
            String base = ce != null ? ce.baseEntityType : e.entityType;
            if (base != null && (base.endsWith(":phantom") || base.endsWith(":ghast") || base.endsWith(":blaze") || base.endsWith(":vex"))) flyers = true;
        }
        List<BossWave> allBosses = new ArrayList<>();
        if (cd.bossWaves != null) allBosses.addAll(cd.bossWaves);
        if (cd.siegeBossWaves != null) allBosses.addAll(cd.siegeBossWaves);
        if (cd.titanBossWaves != null) allBosses.addAll(cd.titanBossWaves);
        for (BossWave b : allBosses) if (b != null) hit = Math.max(hit, b.attackDamage * diff.bossDamage);
        int tier = hit < mc.ironBelow ? 0 : hit < mc.diamondBelow ? 1 : 2;
        String[] tiers = {"iron", "diamond", "netherite"};

        // ── Difficulté ──
        i.difficulty.add(diff.color + WSLang.t("difficulty." + diff.id));
        i.difficulty.add("§7" + WSLang.t("info.gear_phrase." + tiers[tier]));

        // ── Joueurs ──
        String players = info != null && info.recommendedPlayers != null && !info.recommendedPlayers.isBlank()
                ? WSLang.t(info.recommendedPlayers) : mc.players.getOrDefault(mode, "1-3");
        i.players.add("§f" + WSLang.t("info.players", players));
        double scale = cd.playerScaling != null ? Math.max(cd.playerScaling.countMultiplier, cd.playerScaling.healthMultiplier) : 0;
        i.players.add("§7" + (scale > 0 ? WSLang.t("info.scaling_on") : WSLang.t("info.scaling_off")));
        if (scale > 0) i.players.add("§7" + WSLang.t("info.scaling_pct", Math.round(scale * 100)));

        // ── Durée ──
        long est = estimateSeconds(mode, cd, waves, bossWaves.size(), mc);
        boolean manualMin = info != null && info.durationMinutes > 0;
        if (manualMin) i.duration.add("§f~" + info.durationMinutes + " min");
        else if (rec != null && rec.avgSeconds() > 0) i.duration.add("§f~" + Math.max(1, Math.round(rec.avgSeconds() / 60.0)) + " min §8" + WSLang.t("info.duration_real"));
        else if ("conquest".equals(mode)) i.duration.add("§f" + mc.conquestMinutesMin + "-" + mc.conquestMinutesMax + " min");
        else i.duration.add("§f~" + Math.max(1, Math.round(est / 60.0)) + " min");
        switch (mode) {
            case "kingdom" -> i.duration.add("§7" + WSLang.t("info.dur.kingdom", kingdomAssaults(cd)));
            case "rift" -> i.duration.add("§7" + WSLang.t("info.dur.rift", cd.rift().hordeWaves, cd.rift().siegeAssaults));
            case "conquest" -> i.duration.add("§7" + WSLang.t("info.dur.conquest"));
            case "invasion" -> i.duration.add("§7" + WSLang.t("info.dur.invasion", waves));
            default -> i.duration.add("§7" + WSLang.t("info.dur.waves", waves, bossWaves.size()));
        }
        i.duration.add("§7" + WSLang.t("conquest".equals(mode) || "rift".equals(mode) || "waves".equals(mode) || "kingdom".equals(mode)
                ? "info.resumable" : "info.not_resumable"));

        // ── Équipement ──
        if (info != null && info.recommendedGear != null && !info.recommendedGear.isBlank()) i.gear.add("§f" + WSLang.t(info.recommendedGear));
        else i.gear.add("§f" + WSLang.t("info.armor", mc.armor[Math.min(tier, mc.armor.length - 1)]) + (flyers ? " · " + WSLang.t("info.bow") : ""));
        if (i.mods.isEmpty()) i.gear.add("§a" + WSLang.t("info.mods_none"));
        else {
            boolean all = true;
            List<String> names = new ArrayList<>();
            for (String[] m : i.mods) { names.add(m[0]); if (!"1".equals(m[1])) all = false; }
            i.gear.add((all ? "§a" : "§c") + WSLang.t("info.mods_required") + (all ? " ✔" : " ✘"));
            i.gear.add("§7(" + String.join(", ", names) + ")");
        }

        // ── Record ──
        if (rec == null || (rec.wins() == 0 && rec.bestWave() == 0 && rec.avgSeconds() == 0)) i.record.add("§8" + WSLang.t("info.record_none"));
        else {
            i.record.add(rec.wins() > 0 ? "§e" + WSLang.t("info.record_wins", rec.wins()) : "§7" + WSLang.t("info.record_nowin"));
            if (rec.bestTime() > 0) i.record.add("§7" + WSLang.t("info.record_time", mmss(rec.bestTime())));
            if (rec.bestWave() > 0) i.record.add("§7" + WSLang.t("info.record_wave." + mode, rec.bestWave()));
        }

        // ── Principe ──
        if (info != null && info.summary != null && !info.summary.isBlank()) i.principle = WSLang.t(info.summary);
        else i.principle = switch (mode) {
            case "kingdom" -> WSLang.t("info.principle.kingdom", kingdomAssaults(cd));
            case "rift" -> WSLang.t("info.principle.rift");
            case "conquest" -> WSLang.t("info.principle.conquest");
            case "invasion" -> WSLang.t("info.principle.invasion", waves);
            default -> WSLang.t("info.principle.waves", waves);
        };

        // ── Frise ──
        steps(i, mode, cd, waves, bossWaves);

        // ── Gains ──
        gains(i, h, cfg, mode, cd, waves, bossWaves.size(), diff, rec);

        // ── Conseils ──
        List<String> manual = new ArrayList<>();
        if (info != null && info.tips != null) for (String t : info.tips) if (t != null && !t.isBlank()) manual.add(WSLang.t(t));
        boolean replace = info == null || !"append".equalsIgnoreCase(info.tipsMode);
        if (!manual.isEmpty() && replace) i.tips.addAll(manual);
        else {
            i.tips.addAll(manual);
            int room = Math.max(0, (manual.isEmpty() ? 3 : 4) - manual.size());
            i.tips.addAll(ModeTips.generate(h, cfg, mode, diff.id, room));
        }
        return i;
    }

    /** Nombre d'Assauts d'un Kingdom : la vague du boss final (sinon 10, comme le jeu). */
    static int kingdomAssaults(HordeConfigMultiData.ConfigDataInner cd) {
        int n = 0;
        if (cd.bossWaves != null) for (BossWave b : cd.bossWaves) if (b != null) n = Math.max(n, b.waveNumber);
        return n > 0 ? n : 10;
    }

    static long estimateSeconds(String mode, HordeConfigMultiData.ConfigDataInner cd, int waves, int bosses, ModeInfoConfig mc) {
        return switch (mode) {
            case "kingdom" -> (long) kingdomAssaults(cd) * (mc.assaultSeconds + cd.kingdom().calmSeconds);
            case "rift" -> {
                var r = cd.rift();
                long s = (long) r.hordeWaves * (mc.waveSeconds + cd.delayBetweenWaves);
                if (r.siegeEnabled) s += (long) r.siegeAssaults * (mc.assaultSeconds + cd.kingdom().calmSeconds) + mc.counterSeconds;
                if (r.titanEnabled) s += mc.titanSeconds;
                yield s;
            }
            case "invasion" -> cd.invasion().prepSeconds + (long) waves * mc.invasionWaveSeconds;
            case "conquest" -> mc.conquestMinutesMin * 60L;
            default -> (long) waves * mc.waveSeconds + (long) Math.max(0, waves - 1) * cd.delayBetweenWaves + (long) bosses * mc.bossSeconds;
        };
    }

    private static void steps(ModeInfo i, String mode, HordeConfigMultiData.ConfigDataInner cd, int waves, List<Integer> bossWaves) {
        switch (mode) {
            case "kingdom" -> {
                int n = kingdomAssaults(cd);
                i.steps.add(new ModeInfo.Step(WSLang.t("info.step.calm"), WSLang.t("info.step.calm.sub"), 0, false, false));
                i.steps.add(new ModeInfo.Step(WSLang.t("info.step.assault", 1), WSLang.t("info.step.assault.sub"), bossWaves.contains(1) ? 1 : 0, false, false));
                if (n > 2) {
                    i.steps.add(new ModeInfo.Step(WSLang.t("info.step.calm"), WSLang.t("info.step.calm2.sub"), 0, false, false));
                    i.steps.add(new ModeInfo.Step(WSLang.t("info.step.assault", 2), "", bossWaves.contains(2) ? 1 : 0, false, false));
                }
                if (n > 3) i.steps.add(new ModeInfo.Step("…", "", 0, false, false));
                if (n > 1) i.steps.add(new ModeInfo.Step(WSLang.t("info.step.assault", n), "", bossWaves.contains(n) ? 1 : 0, false, false));
                if (cd.kingdom().finalBoss) i.steps.add(new ModeInfo.Step(WSLang.t("info.step.king_gate"), WSLang.t("info.step.king_gate.sub"), 2, false, false));
                i.legend = WSLang.t("info.legend.kingdom", cd.kingdom().calmSeconds);
            }
            case "rift" -> {
                var r = cd.rift();
                i.steps.add(new ModeInfo.Step(WSLang.t("info.step.horde"), WSLang.t("info.step.horde.sub", r.hordeWaves), 0, false, false));
                if (r.siegeEnabled) {
                    i.steps.add(new ModeInfo.Step(WSLang.t("info.step.siege"), WSLang.t("info.step.siege.sub", r.siegeAssaults), 0, false, false));
                    i.steps.add(new ModeInfo.Step(WSLang.t("info.step.counter"), WSLang.t("info.step.counter.sub"), 0, false, false));
                }
                if (r.titanEnabled) i.steps.add(new ModeInfo.Step(WSLang.t("info.step.titan"), WSLang.t("info.step.titan.sub"), 2, false, false));
                i.legend = WSLang.t("info.legend.rift");
            }
            case "conquest" -> {
                for (String s : new String[]{"banner", "island", "fortress", "guardian", "warlord"})
                    i.steps.add(new ModeInfo.Step(WSLang.t("info.step." + s), WSLang.t("info.step." + s + ".sub"), 0, false, false));
                i.steps.add(new ModeInfo.Step(WSLang.t("info.step.cashout"), WSLang.t("info.step.cashout.sub"), 2, false, false));
                i.legend = WSLang.t("info.legend.conquest");
            }
            case "invasion" -> {
                i.steps.add(new ModeInfo.Step(WSLang.t("info.step.alert"), WSLang.t("info.step.alert.sub"), 0, false, false));
                i.steps.add(new ModeInfo.Step(WSLang.t("info.step.prep"), WSLang.t("info.step.prep.sub", cd.invasion().prepSeconds), 0, false, false));
                boolean vanilla = "vanilla".equalsIgnoreCase(cd.invasion().composition);
                i.steps.add(new ModeInfo.Step(WSLang.t("info.step.waves"), vanilla ? WSLang.t("info.step.waves.vanilla") : String.valueOf(waves), 0, false, false));
                i.steps.add(new ModeInfo.Step(WSLang.t("info.step.victory"), WSLang.t("info.step.victory.sub"), 2, false, false));
                i.legend = WSLang.t("info.legend.invasion");
            }
            default -> {
                // Pauses (vague après laquelle une pause a lieu)
                java.util.Set<Integer> pauses = new java.util.HashSet<>();
                if (cd.useWavePauses && cd.wavePauses != null)
                    for (var p : cd.wavePauses) if (p != null && p.interval > 0) for (int w = p.interval; w < waves; w += p.interval) pauses.add(w);
                // Événements du chaos : positions indicatives (toutes les ~intervalle moyen, rapporté à la durée d'une vague)
                java.util.Set<Integer> chaos = new java.util.HashSet<>();
                ModeInfoConfig mc = ModeInfoConfig.get();
                if (cd.chaosEnabled && cd.chaosEvents != null && !cd.chaosEvents.isEmpty()) {
                    double every = Math.max(1, (cd.chaosMinInterval + cd.chaosMaxInterval) / 2.0 / Math.max(30, mc.waveSeconds + cd.delayBetweenWaves));
                    int step = Math.max(2, (int) Math.round(every * 2.5));
                    for (int w = Math.min(3, waves); w <= waves; w += step) chaos.add(w);
                }
                for (int w = 1; w <= waves; w++)
                    i.steps.add(new ModeInfo.Step(String.valueOf(w), "", bossWaves.contains(w) ? 1 : 3, chaos.contains(w), pauses.contains(w)));
                StringBuilder lg = new StringBuilder();
                if (!bossWaves.isEmpty()) lg.append("§e● §7").append(WSLang.t("info.legend.boss", join(bossWaves)));
                if (!chaos.isEmpty()) lg.append(lg.length() > 0 ? "   " : "").append("§d◆ §7").append(WSLang.t("info.legend.chaos", join(new ArrayList<>(new TreeSet<>(chaos)))));
                lg.append(lg.length() > 0 ? "   " : "").append("§8").append(WSLang.t("info.legend.pauses"));
                i.legend = lg.toString();
            }
        }
    }

    private static String join(List<Integer> l) {
        StringBuilder sb = new StringBuilder();
        for (int x : l) sb.append(sb.length() > 0 ? ", " : "").append(x);
        return sb.toString();
    }

    private static void gains(ModeInfo i, HordeConfigMultiData h, ModConfig cfg, String mode, HordeConfigMultiData.ConfigDataInner cd,
                              int waves, int bosses, Difficulty diff, ModeInfo.Record rec) {
        double mult = diff.rewards;
        switch (mode) {
            case "conquest" -> {
                i.gains.add(new ModeInfo.Gain("wavesurvivor:conquest_seal", WSLang.t("info.gain.conquest_loot")));
                i.gains.add(new ModeInfo.Gain("minecraft:white_banner", WSLang.t("info.gain.conquest_banner")));
                i.gains.add(new ModeInfo.Gain("minecraft:writable_book", WSLang.t("info.gain.conquest_chronicle")));
            }
            case "rift" -> {
                i.gains.add(new ModeInfo.Gain("minecraft:experience_bottle", WSLang.t("info.gain.pr_rift")));
                i.gains.add(new ModeInfo.Gain("wavesurvivor:rift_shard", WSLang.t("info.gain.rift_legacy")));
            }
            case "invasion" -> {
                var s = cd.invasion();
                i.gains.add(new ModeInfo.Gain("minecraft:emerald", WSLang.t("info.gain.invasion", s.rewardEmeralds, s.rewardKeys, s.rewardPr)));
                i.gains.add(new ModeInfo.Gain("minecraft:bell", WSLang.t("info.gain.hero")));
            }
            default -> {
                boolean k = "kingdom".equals(mode);
                int perWave = k ? 2 : 1;
                int n = k ? kingdomAssaults(cd) : waves;
                long win = Math.round((n * perWave + bosses + 5) * mult);
                i.gains.add(new ModeInfo.Gain("minecraft:experience_bottle", WSLang.t(k ? "info.gain.pr_kingdom" : "info.gain.pr", win, Math.round(perWave * mult))));
                if (rec == null || rec.wins() == 0) i.gains.add(new ModeInfo.Gain("minecraft:nether_star", WSLang.t("info.gain.first_win", 15)));
            }
        }
        int bossLoot = 0;
        if (cd.bossWaves != null) for (BossWave b : cd.bossWaves) if (b != null && b.lootTable != null && !b.lootTable.isEmpty()) bossLoot++;
        if (bossLoot > 0) i.gains.add(new ModeInfo.Gain("minecraft:chest", WSLang.t("info.gain.boss_loot", bossLoot)));
        if (h.rewards != null && h.rewards.enabled) i.gains.add(new ModeInfo.Gain("minecraft:gold_ingot", WSLang.t("info.gain.ranking")));
        // Hordes débloquées par celle-ci
        List<String> unlocks = new ArrayList<>();
        if (cfg != null && cfg.hordeConfigMulti != null)
            for (HordeConfigMultiData o : cfg.hordeConfigMulti)
                if (o != null && o.configData != null && o.configData.unlockRequires != null)
                    for (var r : o.configData.unlockRequires)
                        if (r != null && h.hordeName.equals(r.horde)) { unlocks.add(WSLang.t(o.hordeName)); break; }
        if (!unlocks.isEmpty()) i.gains.add(new ModeInfo.Gain("minecraft:tripwire_hook", WSLang.t("info.gain.unlocks", String.join(", ", unlocks))));
        if (i.gains.size() > 4) i.gains.subList(4, i.gains.size()).clear();
    }
}
