package com.wavesurvivor.horde.hearth;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.config.model.HordeConfigMultiData;
import com.wavesurvivor.horde.hearth.HearthData.Hearth;
import com.wavesurvivor.horde.invasion.InvasionBiomes;
import com.wavesurvivor.horde.invasion.InvasionGlobal;
import com.wavesurvivor.horde.invasion.InvasionManager;
import com.wavesurvivor.horde.kingdom.KingdomDefenses;
import com.wavesurvivor.horde.kingdom.KingdomTreasury.Res;
import com.wavesurvivor.horde.threat.ThreatData;
import com.wavesurvivor.horde.threat.ThreatService;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * 2.3 — ASSAUTS DES FOYERS (Lot 5b) : départ (menace, rumeur, Lettre), entrées en bord de zone, coups portés au Cœur et aux
 * défenses, victoire (PR, XP, Monnaie), pillage, report quand personne n'est là, foyer léger (le lit). Le combat lui-même passe
 * par le moteur des invasions ({@link InvasionManager#startHearth} / {@link InvasionManager#startLight}).
 */
public final class HearthAssault {

    private HearthAssault() {}

    private static final Random RNG = new Random();
    /** Connexion de chaque joueur (ticks serveur) : délai de grâce du foyer léger. */
    private static final Map<UUID, Long> LOGIN = new HashMap<>();

    private static HearthConfig cfg() { return HearthConfig.get(); }

    /** Dégâts au Cœur venus des unités de siège (béliers, sapeurs), comptés au prochain passage de {@link #hits}. */
    private static float pendingCore = 0;

    public static void addCoreDamage(float d) { pendingCore += Math.max(0, d); }

    /** 6c — Soin du Cœur par un Sanctuaire pendant l'assaut. */
    public static void addCoreHeal(float h) { pendingCore -= Math.max(0, h); }

    public static void onLogin(ServerPlayer p) { LOGIN.put(p.getUUID(), (long) p.getServer().getTickCount()); }

    public static void clear() { LOGIN.clear(); }

    // ─── Départ ───

    /** Assaut dû sur un lieu de foyer : lancé si les conditions sont réunies. Vrai s'il est parti. */
    public static boolean tryLaunch(MinecraftServer srv, ThreatData.Site s, ServerLevel level) {
        if (!cfg().enabled || ThreatService.blocked(level) != null) return false;
        if ("hearth_light".equals(s.type)) return tryLight(srv, s, level);
        Hearth h = HearthService.byId(srv, idOf(s));
        if (h == null) return false;
        boolean night = level.isNight() || level.dimensionType().hasFixedTime();
        if (h.nightOnly && !night && !s.pendingNow) return false;
        int pr = InvasionGlobal.get().threat.playerRadius + HearthService.radius(h);
        boolean member = false;
        for (ServerPlayer p : level.players())
            if (h.isMember(p.getUUID()) && !p.isSpectator() && p.blockPosition().distSqr(h.core) <= (double) pr * pr) { member = true; break; }
        if (!member) return false;
        HordeConfigMultiData horde = pick(s, level, h.core);
        if (horde == null) return false;
        List<BlockPos> entries = new ArrayList<>();
        for (long v : h.plannedEntries) entries.add(BlockPos.of(v));   // 6b : entrées annoncées par la Tour de guet
        if (entries.isEmpty()) entries = entries(level, h);
        String err = InvasionManager.startHearth(level, h, horde, Math.max(1, InvasionGlobal.get().omenLevel), cfg().wavesFor(h.level),
                cfg().diffMult(h.difficulty), entries, s.id);
        if (err != null) return false;
        launched(s);
        h.plannedEntries.clear();
        HearthService.portcullis(srv, h, false);   // 6b : herses fermées à l'alerte
        HearthService.onAssaultStart(level, h);    // 6c : Cloche d'alarme, Autel de bénédiction
        return true;
    }

    private static boolean tryLight(MinecraftServer srv, ThreatData.Site s, ServerLevel level) {
        UUID pid = idOf(s);
        ServerPlayer p = pid == null ? null : srv.getPlayerList().getPlayer(pid);
        if (p == null || p.level() != level || p.isSpectator() || p.isSleeping()) return false;
        Long in = LOGIN.get(pid);
        if (in != null && srv.getTickCount() - in < cfg().lightGraceSeconds * 20L) return false;
        boolean night = level.isNight() || level.dimensionType().hasFixedTime();
        if (InvasionGlobal.get().threat.nightOnly && !night && !s.pendingNow) return false;
        int r = InvasionGlobal.get().threat.playerRadius;
        if (p.blockPosition().distSqr(s.pos) > (double) r * r) return false;
        HordeConfigMultiData horde = pick(s, level, s.pos);
        if (horde == null) return false;
        int lo = Math.max(1, cfg().lightMin), hi = Math.max(lo, cfg().lightMax);
        String err = InvasionManager.startLight(level, s.pos, p, horde, lo + RNG.nextInt(hi - lo + 1), s.id);
        if (err != null) return false;
        launched(s);
        return true;
    }

    private static HordeConfigMultiData pick(ThreatData.Site s, ServerLevel level, BlockPos at) {
        if (!s.pendingHorde.isEmpty()) for (HordeConfigMultiData h : InvasionManager.pool()) if (s.pendingHorde.equals(h.hordeName)) return h;
        return InvasionBiomes.pick(level, at);
    }

    private static void launched(ThreatData.Site s) {
        s.pending = false;
        s.pendingHorde = "";
        s.pendingNow = false;
        s.rumorDay = -1;
        s.windowEnd = -1;
    }

    static UUID idOf(ThreatData.Site s) {
        try { return UUID.fromString(s.id.substring(s.id.indexOf(':') + 1)); } catch (Exception e) { return null; }
    }

    /**
     * Entrées de l'assaut : 2 ou 3 points sur le bord de la zone (+4 blocs), sur un sol solide hors de l'eau, aussi éloignés que
     * possible les uns des autres, en évitant les murs (pas de bloc posé juste au-dessus du sol).
     */
    static List<BlockPos> entries(ServerLevel l, Hearth h) {
        int r = HearthService.radius(h) + 4;
        List<BlockPos> ok = new ArrayList<>();
        List<Double> angles = new ArrayList<>();
        double a0 = RNG.nextDouble() * Math.PI * 2;
        for (int i = 0; i < 24; i++) {
            double a = a0 + Math.PI * 2 * i / 24;
            int x = h.core.getX() + (int) Math.round(Math.cos(a) * r), z = h.core.getZ() + (int) Math.round(Math.sin(a) * r);
            BlockPos top = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            BlockState below = l.getBlockState(top.below());
            if (!below.getFluidState().isEmpty() || !l.getFluidState(top).isEmpty()) continue;
            if (below.getCollisionShape(l, top.below()).isEmpty()) continue;
            if (Math.abs(top.getY() - h.core.getY()) > 24) continue;
            ok.add(top);
            angles.add(a);
        }
        List<BlockPos> out = new ArrayList<>();
        if (ok.isEmpty()) return out;
        int n = Math.min(ok.size(), 3);
        // Premier point au hasard, puis à chaque fois celui le plus éloigné (en angle) des points déjà pris
        List<Double> taken = new ArrayList<>();
        int first = RNG.nextInt(ok.size());
        out.add(ok.get(first));
        taken.add(angles.get(first));
        while (out.size() < n) {
            int best = -1;
            double bd = -1;
            for (int i = 0; i < ok.size(); i++) {
                double md = Double.MAX_VALUE;
                for (double t : taken) {
                    double d = Math.abs(Math.atan2(Math.sin(angles.get(i) - t), Math.cos(angles.get(i) - t)));
                    md = Math.min(md, d);
                }
                if (md > bd) { bd = md; best = i; }
            }
            if (best < 0 || bd < 0.5) break;
            out.add(ok.get(best));
            taken.add(angles.get(best));
        }
        return out;
    }

    // ─── Pendant l'assaut ───

    /** Toutes les secondes : les monstres au contact frappent le Cœur ; ceux qui frôlent une défense l'abîment. Renvoie les PV du Cœur. */
    public static float hits(ServerLevel l, UUID hearthId, List<Mob> mobs, float coreHp) {
        Hearth h = HearthService.byId(l.getServer(), hearthId);
        if (h == null) return coreHp;
        coreHp = Math.min(HearthService.coreMaxHp(h), coreHp - pendingCore);
        pendingCore = 0;
        double reach = cfg().coreReach;
        double cx = h.core.getX() + 0.5, cz = h.core.getZ() + 0.5;
        List<KingdomDefenses.HearthDef> defs = KingdomDefenses.hearthDefs(h.buildingOwner());
        for (Mob m : mobs) {
            float dmg = m.getAttribute(Attributes.ATTACK_DAMAGE) != null ? (float) m.getAttributeValue(Attributes.ATTACK_DAMAGE) : 2f;
            dmg = Math.max(1f, dmg);
            double dx = m.getX() - cx, dz = m.getZ() - cz;
            if (dx * dx + dz * dz <= reach * reach && Math.abs(m.getY() - h.core.getY()) <= 3) {
                coreHp -= dmg;
                m.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                com.wavesurvivor.horde.watchdog.StuckTracker.busy(m);   // 2.3 : elle frappe le Cœur, elle n'est pas bloquée
                l.sendParticles(ParticleTypes.LAVA, cx, h.core.getY() + 1, cz, 3, 0.3, 0.3, 0.3, 0);
                l.playSound(null, h.core, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.4f, 1.6f);
                continue;
            }
            for (KingdomDefenses.HearthDef d : defs) {
                double ddx = m.getX() - (d.pos().getX() + 0.5), ddz = m.getZ() - (d.pos().getZ() + 0.5);
                if (ddx * ddx + ddz * ddz > 2.2 * 2.2 || Math.abs(m.getY() - d.pos().getY()) > 4) continue;
                float hp = HearthService.defenseHp(h, d.pos(), d.kind(), d.level());
                if (hp <= 0) continue;
                float nhp = Math.max(0, hp - dmg * (float) cfg().defenseHitMult);
                h.defHp.put(d.pos().asLong(), nhp);
                m.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                com.wavesurvivor.horde.watchdog.StuckTracker.busy(m);   // 2.3 : elle casse une défense, elle n'est pas bloquée
                if (nhp <= 0) {
                    l.sendParticles(ParticleTypes.LARGE_SMOKE, d.pos().getX() + 0.5, d.pos().getY() + 1.5, d.pos().getZ() + 0.5, 20, 0.5, 0.6, 0.5, 0.02);
                    l.playSound(null, d.pos(), SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.BLOCKS, 1f, 0.7f);
                    for (ServerPlayer p : l.players()) if (h.isMember(p.getUUID())) p.displayClientMessage(Component.literal(WSLang.t("hearth.defense_broken")), true);
                }
                break;
            }
        }
        h.coreHp = Math.max(0, coreHp);
        HearthService.data(l.getServer()).setDirty();
        return coreHp;
    }

    // ─── Fin ───

    private static List<ServerPlayer> present(ServerLevel l, Hearth h) {
        List<ServerPlayer> out = new ArrayList<>();
        int r = HearthService.radius(h) + 64;
        for (ServerPlayer p : l.players()) if (h.isMember(p.getUUID()) && !p.isSpectator() && p.blockPosition().distSqr(h.core) <= (double) r * r) out.add(p);
        return out;
    }

    /** Fin d'un assaut de foyer établi : victoire (récompenses) ou pillage. */
    public static void end(ServerLevel l, UUID hearthId, String siteId, boolean won, int waves, String horde, float coreHp, double diffMult) {
        MinecraftServer srv = l.getServer();
        pendingCore = 0;
        HearthRestore.endAssault();   // la restauration des blocs démarre d'elle-même
        Hearth h = HearthService.byId(srv, hearthId);
        if (h == null) return;
        HearthConfig c = cfg();
        ThreatData.Site s = ThreatService.site(srv, siteId);
        long day = ThreatService.day(srv);
        String result;
        if (won) {
            int pr = (int) Math.round(c.prPerWave * waves * (1 + c.prLevelBonus * h.level) * diffMult);
            int xp = c.xpPerWave * waves, money = c.moneyPerWave * waves;
            h.xp += xp;
            h.reserve.add(Res.MONEY, money);
            for (ServerPlayer p : present(l, h)) {
                if (pr > 0) com.wavesurvivor.horde.renaissance.RenaissanceStore.addPoints(p, pr);
                p.sendSystemMessage(Component.literal(WSLang.t("hearth.assault.won", h.name, pr, xp, money)));
                com.wavesurvivor.horde.stats.PlayerStats.add(p, "hearth_assaults_won", 1);
                if (coreHp >= HearthService.coreMaxHp(h) - 0.5f) com.wavesurvivor.horde.stats.PlayerStats.add(p, "hearth_assaults_flawless", 1);
            }
            if (s != null) s.threat = 0;
            if (s != null) s.won++;
            result = WSLang.t("hearth.result.won", pr);
            l.playSound(null, h.core, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1f, 1f);
        } else {
            for (Res r : Res.values()) {
                int lose = (int) Math.floor(h.reserve.get(r) * HearthService.pillagePct(h) / 100.0);
                if (lose > 0) h.reserve.spend(r, lose);
            }
            for (KingdomDefenses.HearthDef d : KingdomDefenses.hearthDefs(h.buildingOwner())) {
                float max = HearthService.defenseMaxHp(d.kind(), d.level());
                float hp = HearthService.defenseHp(h, d.pos(), d.kind(), d.level());
                h.defHp.put(d.pos().asLong(), Math.min(hp, max * (float) (c.pillageDefensePct / 100.0)));
            }
            h.coreHp = HearthService.coreMaxHp(h) * (float) (c.coreAfterDefeatPct / 100.0);
            h.pillaged = true;
            if (s != null) { s.threat = InvasionGlobal.get().threat.afterLossReset; s.lost++; }
            for (ServerPlayer p : l.getServer().getPlayerList().getPlayers())
                if (h.isMember(p.getUUID())) p.sendSystemMessage(Component.literal(WSLang.t("hearth.assault.lost", h.name, (int) Math.round(HearthService.pillagePct(h)))));
            result = WSLang.t("hearth.result.lost", (int) Math.round(HearthService.pillagePct(h)));
        }
        if (won) h.coreHp = Math.max(h.coreHp, coreHp);
        h.history.add(new HearthData.Assault(day, won, horde, waves, result));
        while (h.history.size() > 10) h.history.remove(0);
        if (s != null) { launched(s); ThreatService.data(srv).setDirty(); }
        if (h.autoRearm) HearthService.rearm(srv, h, null);
        HearthService.portcullis(srv, h, true);   // 6b : herses rouvertes
        HearthService.onAssaultEnd(srv);           // 6c : bénédiction de l'Autel retirée   // 6a : pièges réarmés automatiquement (si la réserve suffit)
        HearthService.changed(srv, h);
        WaveSurvivorMod.LOGGER.info("[Foyers] Assaut sur « {} » : {} ({} vague(s)).", h.name, won ? "repoussé" : "pillé", waves);
    }

    /** Fin d'un assaut de foyer léger : tous tués (PR par monstre) ou dispersés. */
    public static void endLight(MinecraftServer srv, UUID player, String siteId, boolean won, int killed) {
        ThreatData.Site s = ThreatService.site(srv, siteId);
        ServerPlayer p = player == null ? null : srv.getPlayerList().getPlayer(player);
        if (won) {
            int pr = Math.min(cfg().lightPrMax, cfg().lightPrPerKill * killed);
            if (p != null) {
                if (pr > 0) com.wavesurvivor.horde.renaissance.RenaissanceStore.addPoints(p, pr);
                p.sendSystemMessage(Component.literal(WSLang.t("hearth.light.won", pr)));
                com.wavesurvivor.horde.stats.PlayerStats.add(p, "hearth_light_won", 1);
            }
            if (s != null) { s.threat = 0; s.won++; }
        } else {
            if (p != null) p.sendSystemMessage(Component.literal(WSLang.t("hearth.light.gone")));
            if (s != null) s.threat = InvasionGlobal.get().threat.afterLossReset;
        }
        if (s != null) { launched(s); ThreatService.data(srv).setDirty(); }
    }

    /** Plus personne : l'assaut est suspendu, la menace reste pleine et l'attaque reviendra. */
    public static void suspend(MinecraftServer srv, String siteId) {
        HearthService.onAssaultEnd(srv);
        ThreatData.Site s = ThreatService.site(srv, siteId);
        if (s == null) return;
        s.threat = Math.max(s.threat, InvasionGlobal.get().threat.triggerAt);
        s.pending = true;
        s.pendingNow = false;
        s.pendingSince = ThreatService.day(srv);
        ThreatService.data(srv).setDirty();
        for (ServerPlayer p : HearthService.membersOnline(srv, s)) p.sendSystemMessage(Component.literal(WSLang.t("hearth.assault.suspended", ThreatService.name(s))));
    }
}
