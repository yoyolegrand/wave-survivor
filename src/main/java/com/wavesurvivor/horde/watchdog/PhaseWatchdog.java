package com.wavesurvivor.horde.watchdog;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * 2.3 — GARDE-FOU DE PHASE, commun à tous les modes à phases (Kingdom et Siège de la Faille, Faille, Invasions, Conquête ; Foyers
 * ensuite). Un mode DÉCLARE sa phase ({@link #phase}) ; chaque seconde, le service vérifie :
 * <ul>
 *   <li><b>phase trop longue et figée</b> (durée attendue × multiplicateur, ET rien n'a bougé depuis {@code frozenSeconds}) →
 *   le mode passe à la suite (si autorisé), sinon une ligne dans le log ;</li>
 *   <li><b>assaut / vague en trop</b> ({@link #allowLaunch}) → lancement refusé ;</li>
 *   <li><b>boss perdu</b> ({@link #trackBoss}) : son chunk reste chargé pendant sa phase ; absent (ni mort ni présent) plusieurs
 *   secondes → il réapparaît au point prévu ; mort hors champ → rien à faire (la phase le voit mort). L'ancien exemplaire, s'il
 *   revenait au rechargement d'un chunk, est refusé (jamais deux boss) ;</li>
 *   <li><b>unités bloquées</b> : voir {@link StuckTracker}.</li>
 * </ul>
 * Chaque intervention : {@code [WS-Watchdog] mode / phase / cause / action} dans le log, un compteur par mode et l'historique des
 * 10 dernières (lus par {@code /ws doctor} et {@code /ws watchdog}). Les joueurs ne sont prévenus que d'une phase sautée.
 * Réglages : {@link WatchdogConfig} ({@code config/wavesurvivor/watchdog.json}).
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class PhaseWatchdog {

    private PhaseWatchdog() {}

    /** Passe à la suite proprement (fournie par le mode). */
    public interface Skipper { void skip(); }

    /** Fait réapparaître le boss au point prévu ; renvoie le nouvel identifiant (null = échec). */
    public interface Respawner { UUID respawn(); }

    private static final class Watch {
        final String mode;
        String phase;
        int index, planned, lastCount = Integer.MIN_VALUE;
        long start, lastActivity;
        Skipper skipper;
        boolean reported;

        Watch(String mode) { this.mode = mode; }
    }

    private static final class TrackedBoss {
        final String mode;
        final ServerLevel level;
        final Respawner respawner;
        UUID id;
        ChunkPos lastChunk;
        int absentTicks;

        TrackedBoss(String mode, ServerLevel level, UUID id, Respawner r) {
            this.mode = mode;
            this.level = level;
            this.id = id;
            this.respawner = r;
        }
    }

    private static final Map<String, Watch> WATCHES = new LinkedHashMap<>();
    private static final List<TrackedBoss> BOSSES = new ArrayList<>();
    private static final Set<UUID> DEAD = new LinkedHashSet<>();
    private static final Set<UUID> REPLACED = new HashSet<>();
    private static final Map<String, Integer> COUNTS = new TreeMap<>();
    private static final Deque<String> HISTORY = new ArrayDeque<>();
    private static final TicketType<ChunkPos> TICKET = TicketType.create("wavesurvivor_watchdog", Comparator.comparingLong(ChunkPos::toLong), 60);
    private static final DateTimeFormatter HHMMSS = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static long now;

    private static WatchdogConfig cfg() { return WatchdogConfig.get(); }

    private static boolean on(String mode) {
        WatchdogConfig c = cfg();
        return c.enabled && c.mode(mode).enabled;
    }

    // ─── Déclarations des modes ───

    /**
     * Le mode entre dans une phase (remplace la précédente).
     * @param index   numéro de l'assaut / de la vague (0 si sans objet)
     * @param planned nombre prévu (0 = sans limite)
     * @param skipper passage propre à la suite (null = la phase ne peut pas être sautée : simple ligne dans le log)
     */
    public static void phase(String mode, String phase, int index, int planned, Skipper skipper) {
        Watch w = WATCHES.computeIfAbsent(mode, Watch::new);
        w.phase = phase;
        w.index = index;
        w.planned = planned;
        w.start = now;
        w.lastActivity = now;
        w.skipper = skipper;
        w.reported = false;
        w.lastCount = Integer.MIN_VALUE;
    }

    /** Fin du mode (ou de ses phases surveillées) : plus de contrôle, boss suivis oubliés. */
    public static void end(String mode) {
        WATCHES.remove(mode);
        BOSSES.removeIf(b -> b.mode.equals(mode));
    }

    /** Quelque chose a bougé (kill, unité qui avance, objectif) : la phase n'est pas figée. */
    public static void activity(String mode) {
        Watch w = WATCHES.get(mode);
        if (w != null) w.lastActivity = now;
    }

    /** Nombre d'unités en vie : un changement compte comme une activité. */
    public static void count(String mode, int alive) {
        Watch w = WATCHES.get(mode);
        if (w == null) return;
        if (w.lastCount != alive) w.lastActivity = now;
        w.lastCount = alive;
    }

    /** Lancement de l'assaut / de la vague {@code index} sur {@code planned} : refusé (et journalisé) s'il est en trop. */
    public static boolean allowLaunch(String mode, String phase, int index, int planned) {
        if (!on(mode) || !cfg().mode(mode).blockExtraLaunch || planned <= 0 || index <= planned) return true;
        record(mode, phase, "extra_launch " + index + "/" + planned, "blocked");
        return false;
    }

    /** Suit un boss de la phase : chunk gardé chargé, réapparition s'il est perdu. */
    public static void trackBoss(String mode, ServerLevel level, UUID id, Respawner respawner) {
        if (level == null || id == null) return;
        BOSSES.add(new TrackedBoss(mode, level, id, respawner));
    }

    /** Vrai si cette entité est morte (événement de mort reçu) — pour distinguer « mort hors champ » et « perdu ». */
    public static boolean diedRecently(UUID id) { return DEAD.contains(id); }

    // ─── Journal ───

    /** Une intervention : log, compteur, historique. */
    public static void record(String mode, String phase, String cause, String action) {
        WaveSurvivorMod.LOGGER.info("[WS-Watchdog] {} / {} / {} / {}", mode, phase, cause, action);
        COUNTS.merge(mode, 1, Integer::sum);
        HISTORY.addFirst(LocalTime.now().format(HHMMSS) + "  " + mode + " / " + phase + " / " + cause + " / " + action);
        while (HISTORY.size() > 10) HISTORY.removeLast();
    }

    public static Map<String, Integer> counts() { return new TreeMap<>(COUNTS); }

    public static List<String> history() { return new ArrayList<>(HISTORY); }

    // ─── Boucle ───

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        MinecraftServer srv = e.getServer();
        now = srv.getTickCount();
        if (now % 20 != 0) return;
        if (!cfg().enabled) return;
        if (srv.getPlayerList().getPlayerCount() == 0) {   // personne : aucun calcul, les phases ne vieillissent pas
            for (Watch w : WATCHES.values()) { w.start += 20; w.lastActivity += 20; }
            return;
        }
        tickWatches(srv);
        tickBosses();
    }

    private static void tickWatches(MinecraftServer srv) {
        WatchdogConfig c = cfg();
        for (Watch w : new ArrayList<>(WATCHES.values())) {
            if (!on(w.mode)) continue;
            int max = c.maxSeconds(w.mode);
            if (max <= 0) continue;
            boolean overlong = now - w.start > max * 20L;
            boolean frozen = now - w.lastActivity > Math.max(10, c.frozenSeconds) * 20L;
            if (!overlong || !frozen) continue;
            String ph = w.phase + (w.planned > 0 ? " " + w.index + "/" + w.planned : w.index > 0 ? " " + w.index : "");
            if (c.mode(w.mode).skipFrozenPhase && w.skipper != null) {
                record(w.mode, ph, "overlong_frozen " + (now - w.start) / 20 + "s", "skipped");
                Skipper s = w.skipper;
                w.start = now;
                w.lastActivity = now;
                com.wavesurvivor.network.EventFeedPacket.toAll(srv, WSLang.c("watchdog.phase_skipped"), "minecraft:clock",
                        com.wavesurvivor.network.EventFeedPacket.DANGER, false);
                try {
                    s.skip();
                } catch (Exception ex) {
                    WaveSurvivorMod.LOGGER.warn("[WS-Watchdog] Passage de phase impossible ({}) : {}", w.mode, ex.toString());
                }
            } else if (!w.reported) {
                w.reported = true;
                record(w.mode, ph, "overlong_frozen " + (now - w.start) / 20 + "s", "logged");
            }
        }
    }

    private static void tickBosses() {
        WatchdogConfig c = cfg();
        for (TrackedBoss b : new ArrayList<>(BOSSES)) {
            if (DEAD.contains(b.id)) { BOSSES.remove(b); continue; }
            Entity e = b.level.getEntity(b.id);
            if (e != null) {
                if (!e.isAlive()) { BOSSES.remove(b); continue; }
                b.lastChunk = e.chunkPosition();
                b.absentTicks = 0;
                b.level.getChunkSource().addRegionTicket(TICKET, b.lastChunk, 2, b.lastChunk);   // son chunk reste chargé
                continue;
            }
            if (b.lastChunk != null) b.level.getChunkSource().addRegionTicket(TICKET, b.lastChunk, 2, b.lastChunk);
            b.absentTicks += 20;
            if (b.absentTicks < Math.max(3, c.bossLostSeconds) * 20) continue;
            BOSSES.remove(b);
            if (!on(b.mode) || !c.mode(b.mode).respawnLostBoss || b.respawner == null) {
                record(b.mode, "boss", "boss_lost " + b.id, "logged");
                continue;
            }
            REPLACED.add(b.id);
            UUID n = null;
            try {
                n = b.respawner.respawn();
            } catch (Exception ex) {
                WaveSurvivorMod.LOGGER.warn("[WS-Watchdog] Réapparition du boss impossible : {}", ex.toString());
            }
            record(b.mode, "boss", "boss_lost " + b.id, n != null ? "respawned" : "respawn_failed");
            if (n != null) BOSSES.add(new TrackedBoss(b.mode, b.level, n, b.respawner));
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        if (e.getEntity().level().isClientSide()) return;
        DEAD.add(e.getEntity().getUUID());
        if (DEAD.size() > 512) {
            var it = DEAD.iterator();
            it.next();
            it.remove();
        }
    }

    /** Un boss déclaré perdu et remplacé qui reviendrait (chunk rechargé) : refusé, jamais deux boss. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide() || REPLACED.isEmpty()) return;
        if (REPLACED.remove(e.getEntity().getUUID())) {
            e.setCanceled(true);
            record("boss", "join", "old_copy " + e.getEntity().getUUID(), "refused");
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent e) {
        WATCHES.clear();
        BOSSES.clear();
        DEAD.clear();
        REPLACED.clear();
        StuckTracker.clear();
    }
}
