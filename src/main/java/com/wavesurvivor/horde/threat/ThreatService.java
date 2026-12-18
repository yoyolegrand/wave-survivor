package com.wavesurvivor.horde.threat;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.config.model.HordeConfigMultiData;
import com.wavesurvivor.horde.invasion.InvasionBiomes;
import com.wavesurvivor.horde.invasion.InvasionGlobal;
import com.wavesurvivor.horde.invasion.InvasionManager;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * 2.3 — JAUGE DE MENACE DES VILLAGES (Invasions 2, {@code docs/DESIGN_INVASIONS_2.md}).
 *  - Village CONNU : un joueur reste {@code knownVillageSeconds} à moins de {@code knownVillageRadius} blocs d'une cloche ;
 *  - chaque jour de jeu : +perDay % × (1 + rang de Renaissance le plus haut × rankBonusPct %) × frequencyMultiplier ;
 *  - patrouilles, capitaines, avant-postes, défaites et Autel souillé font monter ou baisser la jauge (représailles) ;
 *  - au seuil de rumeur : « attaque probable dans 1 à 3 jours » ; au seuil d'invasion ou en fin de fenêtre : invasion DUE,
 *    lancée à la tombée de la nuit si un joueur est assez proche, sinon REPORTÉE (rien n'est perdu) ;
 *  - invasion repoussée : 0 % ; perdue : afterLossReset.
 * Garde-fous : jamais en Paisible ni avec la règle disableRaids, jamais pendant une horde / Kingdom / Faille / Conquête / autre
 * invasion, une seule à la fois ; aucun calcul quand personne n'est connecté.
 */
public final class ThreatService {

    private ThreatService() {}

    /** Nombre de noms de village (clés {@code threat.vname.0 … 31}). */
    public static final int NAMES = 32;
    private static final Random RNG = new Random();

    /** Présence d'un joueur près d'une cloche pas encore connue : cloche, secondes. */
    private record Dwell(String dim, BlockPos bell, int seconds) {}
    private static final Map<UUID, Dwell> DWELL = new HashMap<>();
    /** Village où se trouve chaque joueur (pour la barre « Menace de … » à l'entrée). */
    private static final Map<UUID, String> INSIDE = new HashMap<>();
    /** Dernier bonus « patrouille » par village (ticks serveur) : une patrouille ne compte qu'une fois. */
    private static final Map<String, Long> PATROL_AT = new HashMap<>();

    private static InvasionGlobal g() { return InvasionGlobal.get(); }

    public static boolean enabled() {
        InvasionGlobal g = g();
        return g.enabled && g.threat != null && g.threat.enabled;
    }

    public static ThreatData data(MinecraftServer srv) { return ThreatData.get(srv); }

    public static long day(MinecraftServer srv) { return srv.overworld().getDayTime() / 24000L; }

    public static String name(ThreatData.Site s) {
        if ("hearth".equals(s.type)) return s.label;
        if ("hearth_light".equals(s.type)) return WSLang.t("hearth.light_name", s.label);
        return WSLang.t("threat.vname." + Math.floorMod(s.name, NAMES));
    }

    public static boolean isVillage(ThreatData.Site s) { return "village".equals(s.type); }

    // ─── Boucle (1 fois par seconde) ───

    public static void tick(MinecraftServer srv) {
        if (srv.getTickCount() % 20 != 0 || srv.getPlayerList().getPlayerCount() == 0 || !enabled()) return;
        ThreatData d = data(srv);
        long day = day(srv);
        if (d.lastDay < 0 || day < d.lastDay) {
            d.lastDay = day;
            d.setDirty();
        } else if (day > d.lastDay) {
            int n = (int) Math.min(3, day - d.lastDay);   // nuit sautée / /time : au plus 3 jours d'un coup
            d.lastDay = day;
            for (int i = 0; i < n; i++) daily(srv, d, day);
            d.setDirty();
        }
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            if (p.isSpectator()) continue;
            watchPlayer(p, d);
        }
        launchPending(srv, d, day);
    }

    /** Multiplicateur des gains : rang de Renaissance du joueur connecté le plus haut, fréquence globale. */
    private static double gainMult(MinecraftServer srv) {
        int rank = 0;
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) rank = Math.max(rank, com.wavesurvivor.horde.renaissance.Heritage.rank(p));
        return (1.0 + g().threat.rankBonusPct / 100.0 * rank) * Math.max(0, g().frequencyMultiplier);
    }

    /** Niveau de zone (option modpack) : non lisible pour l'instant → 0 (réglage gardé pour plus tard). */
    private static int zoneLevel(ServerLevel level, BlockPos pos) {
        return 0;
    }

    private static void daily(MinecraftServer srv, ThreatData d, long day) {
        InvasionGlobal.Threat t = g().threat;
        double mult = gainMult(srv);
        for (ThreatData.Site s : new ArrayList<>(d.sites.values())) {
            if (s.pending) {
                // Report trop long : la menace redescend au seuil de rumeur, sans invasion
                if (t.maxPostponeDays > 0 && s.pendingSince >= 0 && day - s.pendingSince > t.maxPostponeDays) {
                    s.pending = false;
                    s.pendingHorde = "";
                    s.pendingNow = false;
                    s.threat = t.warnAt;
                    s.rumorDay = -1;
                    s.windowEnd = -1;
                }
                continue;
            }
            ServerLevel lvl = level(srv, s);
            double gain = t.perDay * mult + (lvl != null ? t.zoneLevelPerDay * zoneLevel(lvl, s.pos) : 0);
            gain = com.wavesurvivor.horde.hearth.HearthService.adjustDailyGain(srv, s, gain, day);   // 2.3 : foyers (défenses, trêve, foyer léger)
            change(srv, d, s, gain, day);
        }
    }

    /** Applique une variation de menace et gère la rumeur / l'invasion due. */
    static void change(MinecraftServer srv, ThreatData d, ThreatData.Site s, double delta, long day) {
        InvasionGlobal.Threat t = g().threat;
        s.threat = Math.max(0, Math.min(100, s.threat + delta));
        d.setDirty();
        if (s.pending) return;
        double warnAt = t.warnAt - com.wavesurvivor.horde.hearth.HearthService.rumorEarly(srv, s);   // 6b : Tour de guet
        if (s.threat < warnAt) {   // la menace est retombée : la rumeur se dissipe
            s.rumorDay = -1;
            s.windowEnd = -1;
            return;
        }
        if (s.rumorDay < 0) {
            int lo = Math.max(0, t.rumorMinDays), hi = Math.max(lo, t.rumorMaxDays);
            s.rumorDay = day;
            s.windowEnd = day + lo + RNG.nextInt(hi - lo + 1);
            rumor(srv, s, (int) (s.windowEnd - day));
            com.wavesurvivor.horde.hearth.HearthService.onRumor(srv, s);   // 6b : Tour de guet (composition, entrées)
        }
        if (s.threat >= t.triggerAt || day >= s.windowEnd) {
            s.pending = true;
            s.pendingSince = day;
        }
    }

    private static void rumor(MinecraftServer srv, ThreatData.Site s, int days) {
        Component msg = Component.literal(WSLang.t("threat.rumor", name(s), Math.max(1, days)));
        for (ServerPlayer p : playersIn(srv, s)) {
            p.sendSystemMessage(msg);
            p.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 0.5f, 1.1f);
        }
        WaveSurvivorMod.LOGGER.info("[Menace] Rumeur sur {} ({}) : attaque dans {} jour(s).", name(s), s.pos.toShortString(), days);
    }

    // ─── Villages connus, barre de menace ───

    private static void watchPlayer(ServerPlayer p, ThreatData d) {
        InvasionGlobal.Threat t = g().threat;
        ServerLevel level = p.serverLevel();
        String dim = level.dimension().location().toString();
        BlockPos bell = level.getPoiManager().findClosest(h -> h.is(PoiTypes.MEETING), p.blockPosition(),
                Math.max(8, t.knownVillageRadius), PoiManager.Occupancy.ANY).orElse(null);
        UUID id = p.getUUID();
        if (bell == null) {
            DWELL.remove(id);
            INSIDE.remove(id);
            return;
        }
        ThreatData.Site s = villageNear(d, dim, bell, 64);
        if (s == null) {
            INSIDE.remove(id);
            Dwell dw = DWELL.get(id);
            int sec = dw != null && dw.dim.equals(dim) && dw.bell.distSqr(bell) <= 32 * 32 ? dw.seconds + 1 : 1;
            if (sec >= Math.max(1, t.knownVillageSeconds)) {
                DWELL.remove(id);
                s = register(d, dim, bell);
                p.sendSystemMessage(Component.literal(WSLang.t("threat.known", name(s))));
                sendBar(p, s, t.barSeconds);
                INSIDE.put(id, s.id);
            } else {
                DWELL.put(id, new Dwell(dim, bell, sec));
            }
            return;
        }
        DWELL.remove(id);
        if (InvasionManager.active()) return;   // la barre de l'invasion a la place
        if (!s.id.equals(INSIDE.get(id))) {
            INSIDE.put(id, s.id);
            sendBar(p, s, t.barSeconds);
        } else if (s.threat >= t.warnAt || s.pending) {
            sendBar(p, s, 2);   // au-dessus du seuil de rumeur : en continu
        }
    }

    private static void sendBar(ServerPlayer p, ThreatData.Site s, int seconds) {
        if (com.wavesurvivor.network.NetworkHandler.CHANNEL == null) return;
        com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                new com.wavesurvivor.network.ThreatBarPacket(name(s), (int) Math.round(s.threat), s.rumorDay >= 0, s.pending, Math.max(1, seconds)));
    }

    /** Nouveau lieu suivi (village) ; nom choisi selon la position, sans doublon tant qu'il en reste. */
    static ThreatData.Site register(ThreatData d, String dim, BlockPos bell) {
        ThreatData.Site s = new ThreatData.Site();
        s.dim = dim;
        s.pos = bell.immutable();
        s.id = dim + "|" + bell.getX() + "," + bell.getY() + "," + bell.getZ();
        java.util.Set<Integer> used = new java.util.HashSet<>();
        for (ThreatData.Site o : d.sites.values()) used.add(o.name);
        int n = Math.floorMod(Long.hashCode(bell.asLong() * 0x9E3779B97F4A7C15L), NAMES);
        for (int k = 0; k < NAMES && used.contains(n); k++) n = (n + 1) % NAMES;
        s.name = n;
        d.sites.put(s.id, s);
        d.setDirty();
        WaveSurvivorMod.LOGGER.info("[Menace] Village connu : {} en {} ({}).", name(s), bell.toShortString(), dim);
        return s;
    }

    /** Village connu le plus proche (les foyers ne comptent pas). */
    public static ThreatData.Site villageNear(ThreatData d, String dim, BlockPos pos, int radius) {
        ThreatData.Site best = null;
        double bd = (double) radius * radius;
        for (ThreatData.Site s : d.sites.values()) {
            if (!isVillage(s) || !s.dim.equals(dim)) continue;
            double dd = s.pos.distSqr(pos);
            if (dd <= bd) { bd = dd; best = s; }
        }
        return best;
    }

    /** Lieu suivi le plus proche de {@code pos} dans cette dimension, à moins de {@code radius} blocs (null sinon). */
    static ThreatData.Site siteNear(ThreatData d, String dim, BlockPos pos, int radius) {
        ThreatData.Site best = null;
        double bd = (double) radius * radius;
        for (ThreatData.Site s : d.sites.values()) {
            if (!s.dim.equals(dim)) continue;
            double dd = s.pos.distSqr(pos);
            if (dd <= bd) { bd = dd; best = s; }
        }
        return best;
    }

    private static ServerLevel level(MinecraftServer srv, ThreatData.Site s) {
        try {
            return srv.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(s.dim)));
        } catch (Exception e) {
            return null;
        }
    }

    /** Joueurs concernés par un lieu : ceux de sa dimension (foyer : ses membres connectés). */
    private static List<ServerPlayer> playersIn(MinecraftServer srv, ThreatData.Site s) {
        if (!isVillage(s)) return com.wavesurvivor.horde.hearth.HearthService.membersOnline(srv, s);
        ServerLevel l = level(srv, s);
        return l == null ? List.of() : l.players();
    }

    // ─── Invasion due → lancement ───

    /** Pourquoi on ne peut pas lancer d'invasion maintenant (null = possible). */
    public static String blocked(ServerLevel level) {
        MinecraftServer srv = level.getServer();
        if (level.getDifficulty() == Difficulty.PEACEFUL) return "threat.blocked.peaceful";
        if (level.getGameRules().getBoolean(GameRules.RULE_DISABLE_RAIDS)) return "threat.blocked.raids";
        if (InvasionManager.active()) return "invasion.err.busy";
        if (com.wavesurvivor.horde.HordeManager.get().isRunning() || com.wavesurvivor.horde.kingdom.KingdomManager.isActive()
                || com.wavesurvivor.horde.rift.RiftManager.isActive() || com.wavesurvivor.horde.conquest.ConquestManager.active()) return "invasion.err.horde";
        if (InvasionManager.inCooldown(srv)) return "threat.blocked.cooldown";
        return null;
    }

    private static void launchPending(MinecraftServer srv, ThreatData d, long day) {
        InvasionGlobal.Threat t = g().threat;
        for (ThreatData.Site s : d.sites.values()) {
            if (!s.pending) continue;
            ServerLevel level = level(srv, s);
            if (level == null) continue;
            if (!isVillage(s)) {   // 2.3 — assauts des foyers (établi ou léger)
                if (com.wavesurvivor.horde.hearth.HearthAssault.tryLaunch(srv, s, level)) { d.setDirty(); return; }
                continue;
            }
            boolean night = level.isNight() || level.dimensionType().hasFixedTime();
            if (t.nightOnly && !night && !s.pendingNow) continue;
            boolean someone = false;
            double r2 = (double) t.playerRadius * t.playerRadius;
            for (ServerPlayer p : level.players()) if (!p.isSpectator() && p.blockPosition().distSqr(s.pos) <= r2) { someone = true; break; }
            if (!someone || blocked(level) != null) continue;
            launch(srv, d, s, level);
            return;   // une seule à la fois
        }
    }

    private static void launch(MinecraftServer srv, ThreatData d, ThreatData.Site s, ServerLevel level) {
        HordeConfigMultiData horde = null;
        if (!s.pendingHorde.isEmpty()) for (HordeConfigMultiData h : InvasionManager.pool()) if (s.pendingHorde.equals(h.hordeName)) horde = h;
        if (horde == null) horde = InvasionBiomes.pick(level, s.pos);
        if (horde == null) return;   // aucune invasion tirable : on attend (config à corriger)
        String err = InvasionManager.start(level, s.pos, horde, Math.max(1, Math.min(5, g().omenLevel)));
        if (err == null) {
            for (ServerPlayer p : level.players())
                if (p.blockPosition().distSqr(s.pos) <= 160 * 160) p.sendSystemMessage(Component.literal(WSLang.t("threat.launch", name(s), WSLang.t(horde.hordeName))));
            s.pending = false;
            s.pendingHorde = "";
            s.pendingNow = false;
            s.rumorDay = -1;
            s.windowEnd = -1;
            d.setDirty();
            WaveSurvivorMod.LOGGER.info("[Menace] Invasion '{}' lancée sur {} ({}).", horde.hordeName, name(s), s.pos.toShortString());
        } else if ("invasion.err.no_villagers".equals(err)) {
            // Village vide : plus personne à attaquer
            s.pending = false;
            s.pendingHorde = "";
            s.pendingNow = false;
            s.threat = g().threat.afterLossReset;
            s.rumorDay = -1;
            s.windowEnd = -1;
            d.setDirty();
            for (ServerPlayer p : level.players())
                if (p.blockPosition().distSqr(s.pos) <= 160 * 160) p.sendSystemMessage(Component.literal(WSLang.t("threat.empty", name(s))));
        }
    }

    // ─── Événements (appelés par ThreatEvents, InvasionManager, HordeManager, TaintedAltarWave) ───

    private static String dimOf(Level l) { return l.dimension().location().toString(); }

    /** Patrouille de pillards apparue : +patrolNearby % au village connu le plus proche (128 blocs). */
    public static void onPatrol(ServerLevel level, BlockPos pos) {
        if (!enabled()) return;
        MinecraftServer srv = level.getServer();
        ThreatData d = data(srv);
        ThreatData.Site s = siteNear(d, dimOf(level), pos, 128);
        if (s == null) return;
        long now = srv.getTickCount();
        Long last = PATROL_AT.get(s.id);
        if (last != null && now - last < 6000) return;
        PATROL_AT.put(s.id, now);
        change(srv, d, s, g().threat.patrolNearby * gainMult(srv), day(srv));
    }

    /** Capitaine de patrouille tué par un joueur près d'un village connu (128 blocs). */
    public static void onCaptainKilled(ServerPlayer killer, BlockPos pos) {
        if (!enabled()) return;
        MinecraftServer srv = killer.getServer();
        ThreatData d = data(srv);
        ThreatData.Site s = siteNear(d, dimOf(killer.level()), pos, 128);
        if (s == null) return;
        change(srv, d, s, g().threat.captainKill, day(srv));
        killer.sendSystemMessage(Component.literal(WSLang.t("threat.captain", name(s), (int) Math.round(s.threat))));
    }

    /** Avant-poste nettoyé : représailles sur le village le plus proche, menace en baisse pour les autres (rayon des représailles). */
    public static void onOutpostCleared(ServerPlayer p, BlockPos pos) {
        if (!enabled()) return;
        MinecraftServer srv = p.getServer();
        ThreatData d = data(srv);
        InvasionGlobal.Retaliation r = g().retaliation;
        String dim = dimOf(p.level());
        ThreatData.Site near = siteNear(d, dim, pos, r.radius);
        long day = day(srv);
        double r2 = (double) r.radius * r.radius;
        for (ThreatData.Site s : new ArrayList<>(d.sites.values())) {
            if (!s.dim.equals(dim) || s.pos.distSqr(pos) > r2) continue;
            if (s == near && r.enabled) continue;
            change(srv, d, s, g().threat.outpostCleared, day);
        }
        p.sendSystemMessage(Component.literal(WSLang.t("threat.outpost_cleared")));
        if (near != null && r.enabled) retaliate(srv, d, near, r.outpostRazed, "threat.ret.outpost");
    }

    /** Horde ou Kingdom perdu : représailles sur le village connu le plus proche de l'autel. */
    public static void onHordeLost(MinecraftServer srv, String dim, BlockPos pos) {
        if (!enabled() || srv == null || dim == null || pos == null || !g().retaliation.enabled) return;
        ThreatData d = data(srv);
        ThreatData.Site s = siteNear(d, dim, pos, g().retaliation.radius);
        if (s != null) retaliate(srv, d, s, g().retaliation.hordeLost, "threat.ret.horde");
    }

    /** Rituel de l'Autel souillé accompli : représailles. */
    public static void onTaintedAltar(ServerLevel level, BlockPos pos) {
        if (!enabled() || !g().retaliation.enabled) return;
        MinecraftServer srv = level.getServer();
        ThreatData d = data(srv);
        ThreatData.Site s = siteNear(d, dimOf(level), pos, g().retaliation.radius);
        if (s != null) retaliate(srv, d, s, g().retaliation.taintedAltar, "threat.ret.altar");
    }

    private static void retaliate(MinecraftServer srv, ThreatData d, ThreatData.Site s, double jump, String key) {
        Component msg = Component.literal(WSLang.t(key, name(s)));
        for (ServerPlayer p : playersIn(srv, s)) p.sendSystemMessage(msg);
        change(srv, d, s, jump, day(srv));
        WaveSurvivorMod.LOGGER.info("[Menace] Représailles ({}) sur {} : +{} % → {} %.", key, name(s), jump, Math.round(s.threat));
    }

    /** Fin d'une invasion (quelle qu'en soit l'origine) près d'un village connu : repoussée → 0 %, perdue → afterLossReset. */
    public static void onInvasionEnd(ServerLevel level, BlockPos center, boolean won) {
        MinecraftServer srv = level.getServer();
        ThreatData d = data(srv);
        ThreatData.Site s = villageNear(d, dimOf(level), center, 96);
        if (s == null) return;
        if (won) s.won++;
        else s.lost++;
        s.threat = won ? 0 : g().threat.afterLossReset;
        s.pending = false;
        s.pendingHorde = "";
        s.pendingNow = false;
        s.rumorDay = -1;
        s.windowEnd = -1;
        d.setDirty();
    }

    // ─── Lettre de défi ───

    /** Clic droit sur une cloche avec la Lettre : propose l'invasion (fiche « Le mode » + Confirmer). */
    public static void offerLetter(ServerPlayer p, BlockPos bell) {
        InvasionGlobal gl = g();
        if (!gl.enabled || !gl.challengeLetter.enabled) { p.displayClientMessage(Component.literal(WSLang.t("threat.letter.off")), true); return; }
        ServerLevel level = p.serverLevel();
        if (level.getDifficulty() == Difficulty.PEACEFUL) { p.displayClientMessage(Component.literal(WSLang.t("threat.blocked.peaceful")), true); return; }
        ThreatData d = data(p.getServer());
        String dim = dimOf(level);
        ThreatData.Site s = villageNear(d, dim, bell, 64);
        if (s == null) {
            s = register(d, dim, bell);
            p.sendSystemMessage(Component.literal(WSLang.t("threat.known", name(s))));
        }
        long day = day(p.getServer());
        if (s.pending) { p.displayClientMessage(Component.literal(WSLang.t("threat.letter.pending", name(s))), true); return; }
        if (day - s.lastLetterDay < Math.max(0, gl.challengeLetter.villageCooldownDays)) {
            p.displayClientMessage(Component.literal(WSLang.t("threat.letter.cooldown", name(s))), true);
            return;
        }
        HordeConfigMultiData h = InvasionBiomes.pick(level, s.pos);
        if (h == null) { p.displayClientMessage(Component.literal(WSLang.t("invasion.err.no_horde")), true); return; }
        com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                new com.wavesurvivor.network.ChallengePackets.Offer(s.id, h.hordeName, com.wavesurvivor.horde.stats.ModeRecords.encode(p, h.hordeName)));
    }

    /** Confirmation de la Lettre (revalidée ici) : la Lettre est consommée, l'invasion devient due. */
    public static void confirmLetter(ServerPlayer p, String siteId, String hordeName) {
        InvasionGlobal gl = g();
        if (!gl.enabled || !gl.challengeLetter.enabled) return;
        ThreatData d = data(p.getServer());
        ThreatData.Site s = d.sites.get(siteId);
        if (s == null || !s.dim.equals(dimOf(p.level())) || p.blockPosition().distSqr(s.pos) > 72 * 72 || s.pending) return;
        long day = day(p.getServer());
        if (day - s.lastLetterDay < Math.max(0, gl.challengeLetter.villageCooldownDays)) return;
        HordeConfigMultiData horde = null;
        for (HordeConfigMultiData h : InvasionManager.pool()) if (h.hordeName.equals(hordeName)) horde = h;
        if (horde == null) return;
        net.minecraft.world.InteractionHand hand = null;
        for (net.minecraft.world.InteractionHand hd : net.minecraft.world.InteractionHand.values())
            if (p.getItemInHand(hd).is(com.wavesurvivor.registry.ModItems.CHALLENGE_LETTER.get())) hand = hd;
        if (hand == null) { p.displayClientMessage(Component.literal(WSLang.t("threat.letter.need")), true); return; }
        if (!p.isCreative()) p.getItemInHand(hand).shrink(1);
        s.pending = true;
        s.pendingSince = day;
        s.pendingHorde = horde.hordeName;
        s.pendingNow = gl.challengeLetter.startImmediately;
        s.lastLetterDay = day;
        d.setDirty();
        p.level().playSound(null, s.pos, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2f, 0.8f);
        p.sendSystemMessage(Component.literal(WSLang.t(s.pendingNow ? "threat.letter.now" : "threat.letter.night", name(s), WSLang.t(horde.hordeName))));
    }

    // ─── Carnet, commande ───

    /** Villages connus vus par ce joueur : nom, distance (−1 = autre dimension), menace, rumeur, due, repoussées, perdues. */
    public static List<com.wavesurvivor.network.CarnetPacket.Village> villages(ServerPlayer p) {
        List<com.wavesurvivor.network.CarnetPacket.Village> out = new ArrayList<>();
        if (p.getServer() == null) return out;
        ThreatData d = data(p.getServer());
        String dim = dimOf(p.level());
        long day = day(p.getServer());
        for (ThreatData.Site s : d.sites.values()) {
            if (!isVillage(s) && !com.wavesurvivor.horde.hearth.HearthService.concerns(p, s)) continue;   // foyers : les siens seulement
            int dist = s.dim.equals(dim) ? (int) Math.sqrt(s.pos.distSqr(p.blockPosition())) : -1;
            int rumor = s.rumorDay >= 0 ? (int) Math.max(0, s.windowEnd - day) : -1;
            out.add(new com.wavesurvivor.network.CarnetPacket.Village(name(s), dist, (int) Math.round(s.threat), rumor, s.pending, s.won, s.lost, s.type));
        }
        out.sort(java.util.Comparator.comparingInt(v -> v.distance() < 0 ? Integer.MAX_VALUE : v.distance()));
        return out;
    }

    // ─── 2.3 — Lieux des foyers ───

    /** Crée ou met à jour un lieu suivi (foyer établi ou léger). */
    public static ThreatData.Site upsert(MinecraftServer srv, String id, String type, String dim, BlockPos pos, String label) {
        ThreatData d = data(srv);
        ThreatData.Site s = d.sites.get(id);
        if (s == null) {
            s = new ThreatData.Site();
            s.id = id;
            d.sites.put(id, s);
        }
        s.type = type;
        s.dim = dim;
        s.pos = pos.immutable();
        s.label = label == null ? "" : label;
        d.setDirty();
        return s;
    }

    public static ThreatData.Site site(MinecraftServer srv, String id) { return data(srv).sites.get(id); }

    public static void remove(MinecraftServer srv, String id) {
        ThreatData d = data(srv);
        if (d.sites.remove(id) != null) d.setDirty();
    }

    /** Gain de menace par jour d'un lieu : {gain avant réductions, gain final}. */
    public static double[] dailyGain(MinecraftServer srv, ThreatData.Site s) {
        double base = g().threat.perDay * gainMult(srv);
        return new double[]{base, com.wavesurvivor.horde.hearth.HearthService.adjustDailyGain(srv, s, base, day(srv))};
    }

    /** Variation ponctuelle (commande, tests). */
    public static void setThreat(MinecraftServer srv, ThreatData.Site s, double pct) {
        change(srv, data(srv), s, pct - s.threat, day(srv));
    }

    /** /ws threat list. */
    public static List<String> describe(MinecraftServer srv) {
        List<String> out = new ArrayList<>();
        ThreatData d = data(srv);
        long day = day(srv);
        for (ThreatData.Site s : d.sites.values()) {
            out.add(WSLang.t("threat.cmd.line", name(s), s.pos.toShortString(), s.dim, Math.round(s.threat),
                    s.rumorDay >= 0 ? WSLang.t("threat.cmd.rumor", Math.max(0, s.windowEnd - day)) : "",
                    s.pending ? WSLang.t("threat.cmd.pending") : "", s.won, s.lost));
        }
        return out;
    }

    /** /ws threat set <pourcentage> : village connu le plus proche du joueur. */
    public static String set(ServerPlayer p, double pct) {
        ThreatData d = data(p.getServer());
        ThreatData.Site s = siteNear(d, dimOf(p.level()), p.blockPosition(), 256);
        if (s == null) return null;
        change(p.getServer(), d, s, pct - s.threat, day(p.getServer()));
        return name(s);
    }

    /** /ws threat day : simule un jour de jeu sur tous les lieux. */
    public static void simulateDay(MinecraftServer srv) {
        ThreatData d = data(srv);
        daily(srv, d, day(srv));
    }

    /** /ws threat launch : invasion due tout de suite sur le village le plus proche (sans attendre la nuit). */
    public static String forceDue(ServerPlayer p) {
        ThreatData d = data(p.getServer());
        ThreatData.Site s = siteNear(d, dimOf(p.level()), p.blockPosition(), 256);
        if (s == null) return null;
        s.pending = true;
        s.pendingSince = day(p.getServer());
        s.pendingNow = true;
        d.setDirty();
        return name(s);
    }

    /** Remise à zéro des caches en mémoire (arrêt du serveur). */
    public static void clearCaches() {
        DWELL.clear();
        INSIDE.clear();
        PATROL_AT.clear();
    }
}
